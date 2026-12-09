<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { ref, computed, onMounted } from 'vue'
import { checkApi, previewApi, applyApi, termsApi } from '@/api/schedulePlan'
import { queryAllApi as queryAllClazzApi } from '@/api/clazz'
import { queryAllApi as queryAllCourseApi } from '@/api/course'
import { queryAvailableApi as queryAvailableRoomApi } from '@/api/room'
import { ElMessage, ElMessageBox } from 'element-plus'

const days = ['周一', '周二', '周三', '周四', '周五']
const slots = ['1-2 节', '3-4 节', '5-6 节', '7-8 节']

const terms = ref([])
const clazzList = ref([])
const courseList = ref([])
const roomList = ref([])

// 排课范围：all=整学期全部班级；custom=仅重排选中班级
const scope = ref('all')
const form = ref({
  termId: null,
  clazzIds: [],
  roomIds: [],
  maxOccupancy: 0.9,
  weekFrom: null,
  weekTo: null
})
// bans[day] = ['MORNING','AFTERNOON']
const bans = ref([[], [], [], [], []])
const courseRules = ref([])
const newRule = ref({ courseId: null, timePreference: 'MORNING' })

const precheck = ref(null)
const preview = ref(null)
const loading = ref(false)
const lastApplied = ref(null)

const buildBody = () => ({
  termId: form.value.termId,
  clazzIds: scope.value === 'custom' ? form.value.clazzIds : [],
  roomIds: form.value.roomIds,
  maxOccupancy: form.value.maxOccupancy,
  weekFrom: form.value.weekFrom,
  weekTo: form.value.weekTo,
  fromProgram: true,
  bans: bans.value
    .map((halves, day) => halves.map(half => ({ day, half })))
    .flat(),
  courseRules: courseRules.value
})

const rateText = (v) => `${Math.round((v || 0) * 100)}%`
const rateStatus = (v) => (v >= 0.9 ? 'exception' : v >= 0.75 ? 'warning' : 'success')

// ===== 表单交互辅助（分区式配置） =====
// 周次快捷档
const setWeeks = (from, to) => {
  form.value.weekFrom = from
  form.value.weekTo = to
}

// 禁排矩阵：行=上午/下午，列=周一..周五
const toggleBan = (day, half, checked) => {
  const arr = bans.value[day] || []
  if (checked && !arr.includes(half)) arr.push(half)
  if (!checked) bans.value[day] = arr.filter(h => h !== half)
}

// 安全线滑杆（百分比视图 <-> 0.5~1 小数）
const safetyPct = computed({
  get: () => Math.round((form.value.maxOccupancy || 0.9) * 100),
  set: (v) => { form.value.maxOccupancy = v / 100 }
})

const doCheck = async () => {
  if (scope.value === 'custom' && !form.value.clazzIds.length) return ElMessage.warning('请选择要排课的班级')
  loading.value = true
  try {
    const r = await checkApi(buildBody())
    if (r.code) {
      precheck.value = r.data
      preview.value = null
      lastApplied.value = null
      ElMessage[r.data.ok ? 'success' : 'warning'](r.data.ok ? '资源校验通过，可以排课' : '资源校验未通过')
    } else {
      ElMessage.error(r.msg || '体检失败')
    }
  } catch (e) {
    if (!e.userMessage) ElMessage.error('体检请求失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const doPreview = async () => {
  if (scope.value === 'custom' && !form.value.clazzIds.length) return ElMessage.warning('请选择要排课的班级')
  loading.value = true
  try {
    const r = await previewApi(buildBody())
    if (r.code) {
      preview.value = r.data
      precheck.value = r.data.precheck
      lastApplied.value = null
      const stats = r.data.classStats || []
      activeClazz.value = stats.length ? stats[0].clazzId : null
      ElMessage[r.data.ok ? 'success' : 'error'](r.data.message)
    } else {
      ElMessage.error(r.msg || '试排失败')
    }
  } catch (e) {
    // 拦截器已弹出具体原因（超时/无权限/500），这里只兜底避免按钮卡在 loading
    if (!e.userMessage) ElMessage.error('试排请求失败，请稍后重试')
    preview.value = null
  } finally {
    loading.value = false
  }
}

const doApply = () => {
  if (!preview.value || !preview.value.ok) return ElMessage.warning('请先试排成功')
  ElMessageBox.confirm(
    '将清空所选班级在当前学期的旧排课，并按周次展开写入新排课。该操作会覆盖原有课表，是否继续？',
    '确认落库', { type: 'warning', confirmButtonText: '确认写入' }
  ).then(async () => {
    loading.value = true
    try {
      const r = await applyApi(buildBody())
      if (r.code) {
        lastApplied.value = r.data
        ElMessage.success(r.data.message)
      } else {
        ElMessage.error(r.msg || '写入失败')
      }
    } catch (e) {
      if (!e.userMessage) ElMessage.error('落库请求失败，请稍后重试')
    } finally {
      loading.value = false
    }
  }).catch(() => {})
}

const addRule = () => {
  if (!newRule.value.courseId) return ElMessage.warning('请选择课程')
  if (courseRules.value.some(r => r.courseId === newRule.value.courseId)) return ElMessage.warning('该课程已设置')
  courseRules.value.push({ ...newRule.value })
}
const removeRule = (i) => courseRules.value.splice(i, 1)

const courseName = (id) => courseList.value.find(c => c.id === id)?.name || `课程 ${id}`

// ===== 网格 =====
const gridClazzIds = computed(() => {
  if (!preview.value || !preview.value.ok) return []
  return [...new Set(preview.value.assignments.map(a => a.clazzId))]
})
const activeClazz = ref(null)
const cellOf = (clazzId, day, slotOfDay) => {
  if (!preview.value) return null
  return preview.value.assignments.find(a =>
    a.clazzId === clazzId && a.day === day && a.slotOfDay === slotOfDay)
}
// bans 只覆盖排课日（周一~周五，5 组），课表却渲染到周日：
// 周六/周日取到的是 undefined，必须兜底，否则整块课表渲染抛 TypeError（表现为点试排无反应）
const blocked = (day, slotOfDay) => (bans.value[day] || []).includes(slotOfDay < 2 ? 'MORNING' : 'AFTERNOON')

// 点击概览行 → 看该班课表
const onPickClazz = (row) => {
  if (row && row.clazzId) activeClazz.value = row.clazzId
}
const activeClazzName = computed(() => {
  const stats = preview.value?.classStats || []
  const hit = stats.find(x => x.clazzId === activeClazz.value)
  return hit ? hit.clazzName : ''
})

// 课表网格：行=大节（含时间），列=周一..周日
const slotRows = [
  { label: '第一二节', time: '08:00-09:40' },
  { label: '第三四节', time: '10:00-11:40' },
  { label: '第五六节', time: '14:00-15:40' },
  { label: '第七八节', time: '16:00-17:40' }
]
const weekDays = ['星期一', '星期二', '星期三', '星期四', '星期五', '星期六', '星期日']

// 顶部展示用的学期名
const currentTermName = computed(() => {
  const t = terms.value.find(x => x.id === form.value.termId) || terms.value.find(x => x.isCurrent === 1)
  return t ? t.name : ''
})
const schedulableDays = 5

const cellList = (clazzId, day, slotOfDay) => {
  if (!preview.value || !preview.value.assignments) return []
  return preview.value.assignments.filter(a =>
    a.clazzId === clazzId && a.day === day && a.slotOfDay === slotOfDay)
}

// 节次文案：01-02节
const slotText = (a) => {
  const start = a.slotOfDay * 2 + 1
  const end = start + (a.lengthSlots || 1) * 2 - 1
  return `${String(start).padStart(2, '0')}-${String(end).padStart(2, '0')}节`
}

// 周次文案：1-17周 / 1-17周(单) / 2-16周(双)
const weekText = (a) => {
  const from = a.weekFrom || preview.value?.weekFrom || 1
  const to = a.weekTo || preview.value?.weekTo || 17
  const parity = a.weekParity || 3
  if (parity === 3) return `${from}-${to}周`
  const start = parity === 1 ? (from % 2 === 1 ? from : from + 1) : (from % 2 === 0 ? from : from + 1)
  const end = parity === 1 ? (to % 2 === 1 ? to : to - 1) : (to % 2 === 0 ? to : to - 1)
  return `${start}-${end}周(${parity === 1 ? '单' : '双'})`
}

// 课时核对：实排学时（每周大节 × 2 × 周数）与方案学时不一致的课
const auditBad = computed(() => (preview.value?.loadAudit || []).filter(r => !r.ok))
const teacherWorkloads = computed(() => preview.value?.teacherWorkloads || [])
const workloadLimit = computed(() => preview.value?.workloadLimit || 12)

onMounted(async () => {
  // 用 allSettled：任何一个下拉数据源失败都不该拖垮整页（否则 termId 不赋值 → 试排参数为空）
  const [t, c, co, rm] = await Promise.allSettled([
    termsApi(), queryAllClazzApi(), queryAllCourseApi(), queryAvailableRoomApi()
  ])
  if (t.status === 'fulfilled' && t.value.code) {
    terms.value = t.value.data
    const current = t.value.data.find(x => x.isCurrent === 1)
    form.value.termId = current ? current.id : (t.value.data[0]?.id ?? null)
  }
  if (c.status === 'fulfilled' && c.value.code) clazzList.value = c.value.data
  if (co.status === 'fulfilled' && co.value.code) courseList.value = co.value.data
  if (rm.status === 'fulfilled' && rm.value.code) roomList.value = rm.value.data
})
</script>

<template>
  <div class="page-container">
    <div class="page-header-bar">
      <div class="page-title-group" style="flex-direction: column; align-items: flex-start; gap: 2px">
        <h2><span class="title-accent"></span>一键排课</h2>
        <div class="page-subtitle">约束全部来自左侧配置：禁排时段、课程时间要求、资源安全线；算法不内置任何教学偏好</div>
      </div>
      <div class="head-actions">
        <el-button type="primary" :loading="loading" @click="doCheck">资源体检</el-button>
        <el-button class="btn-edit" :loading="loading" @click="doPreview">试排预览</el-button>
        <el-button class="btn-add" :disabled="!preview || !preview.ok" :loading="loading" @click="doApply">确认落库</el-button>
      </div>
    </div>

    <div class="layout">
      <!-- 左列：条件、规则、体检、落库结果 -->
      <div class="col">
        <div class="filter-card">
          <!-- ① 排课范围 -->
          <div class="cfg-block">
            <div class="cfg-title"><span class="cfg-no">1</span>排课范围</div>

            <div class="cfg-row">
              <span class="cfg-label">学期</span>
              <el-select v-model="form.termId" style="width: 210px">
                <el-option v-for="t in terms" :key="t.id" :label="`${t.name}${t.isCurrent ? '（当前）' : ''}`" :value="t.id" />
              </el-select>
            </div>

            <div class="cfg-row">
              <span class="cfg-label">范围</span>
              <el-radio-group v-model="scope">
                <el-radio-button label="all">整学期全部班级</el-radio-button>
                <el-radio-button label="custom">指定班级</el-radio-button>
              </el-radio-group>
            </div>

            <div class="cfg-row" v-if="scope === 'custom'">
              <span class="cfg-label">班级</span>
              <el-select v-model="form.clazzIds" multiple collapse-tags filterable placeholder="选择要重排的班级" style="flex: 1">
                <el-option v-for="c in clazzList" :key="c.id" :label="c.programName ? `${c.name}（${c.programName}）` : c.name" :value="c.id" />
              </el-select>
            </div>
            <div class="cfg-hint" v-if="scope === 'all'">
              💡 教师与教室是全局资源，整学期一起排才能发现跨班冲突；只想微调某个班时再切「指定班级」
            </div>

            <div class="cfg-row">
              <span class="cfg-label">周次</span>
              <div class="week-picker">
                <div class="week-inputs">
                  <el-input-number v-model="form.weekFrom" :min="1" :max="30" controls-position="right" placeholder="起" style="width: 90px" />
                  <span class="week-sep">—</span>
                  <el-input-number v-model="form.weekTo" :min="1" :max="30" controls-position="right" placeholder="止" style="width: 90px" />
                </div>
                <div class="week-presets">
                  <span class="preset" :class="{ active: form.weekFrom === 1 && form.weekTo === 17 }" @click="setWeeks(1, 17)">整学期 1-17</span>
                  <span class="preset" :class="{ active: form.weekFrom === 1 && form.weekTo === 8 }" @click="setWeeks(1, 8)">前半段 1-8</span>
                  <span class="preset" :class="{ active: form.weekFrom === 9 && form.weekTo === 17 }" @click="setWeeks(9, 17)">后半段 9-17</span>
                </div>
              </div>
            </div>
            <div class="cfg-hint">留空则按培养方案默认周次排课</div>
          </div>

          <!-- ② 排课规则 -->
          <div class="cfg-block">
            <div class="cfg-title"><span class="cfg-no">2</span>排课规则</div>

            <div class="rule-label">禁排时段<span class="rule-hint">勾选的半天全校不排课（例会、教研活动等）</span></div>
            <div class="ban-matrix">
              <div class="bm-corner"></div>
              <div class="bm-head" v-for="d in days" :key="d">{{ d }}</div>

              <div class="bm-row-label">上午</div>
              <div class="bm-cell" v-for="(d, i) in days" :key="'m' + i" :class="{ on: bans[i].includes('MORNING') }">
                <el-checkbox :model-value="bans[i].includes('MORNING')" @change="v => toggleBan(i, 'MORNING', v)" />
              </div>

              <div class="bm-row-label">下午</div>
              <div class="bm-cell" v-for="(d, i) in days" :key="'a' + i" :class="{ on: bans[i].includes('AFTERNOON') }">
                <el-checkbox :model-value="bans[i].includes('AFTERNOON')" @change="v => toggleBan(i, 'AFTERNOON', v)" />
              </div>
            </div>

            <div class="rule-label" style="margin-top: 16px">课程时间要求<span class="rule-hint">指定某门课只能排在上午/下午</span></div>
            <div class="rules">
              <el-select v-model="newRule.courseId" filterable placeholder="选择课程" style="width: 170px">
                <el-option v-for="c in courseList" :key="c.id" :label="c.name" :value="c.id" />
              </el-select>
              <el-select v-model="newRule.timePreference" style="width: 110px">
                <el-option label="只能上午" value="MORNING" />
                <el-option label="只能下午" value="AFTERNOON" />
              </el-select>
              <el-button class="btn-add" size="small" @click="addRule">+ 添加</el-button>
            </div>
            <div class="tags" v-if="courseRules.length">
              <el-tag v-for="(r, i) in courseRules" :key="i" closable effect="plain" @close="removeRule(i)">
                {{ courseName(r.courseId) }} · {{ r.timePreference === 'MORNING' ? '只能上午' : '只能下午' }}
              </el-tag>
            </div>
            <div class="rule-empty" v-else>未设置，所有课程不限时段</div>
          </div>

          <!-- ③ 资源约束 -->
          <div class="cfg-block">
            <div class="cfg-title"><span class="cfg-no">3</span>资源约束</div>

            <div class="cfg-row">
              <span class="cfg-label">教室</span>
              <el-select v-model="form.roomIds" multiple collapse-tags collapse-tags-tooltip filterable
                         placeholder="不选 = 使用全部可用教室" style="flex: 1">
                <el-option v-for="r in roomList" :key="r.id" :label="`${r.code}（${r.capacity}座）`" :value="r.id" />
              </el-select>
            </div>

            <div class="cfg-col">
              <span class="cfg-label">安全线<span class="cfg-label-val">{{ safetyPct }}%</span></span>
              <el-slider v-model="safetyPct" :min="50" :max="100" :step="5"
                         :marks="{ 50: '50%', 75: '75%', 90: '90%', 100: '100%' }" />
              <div class="cfg-hint">教室占用率低于此值判定「宽松」；达到 <b>90% 以上体检标红</b>，建议保持 75%~90%</div>
            </div>
          </div>
        </div>

        <div class="filter-card" v-if="precheck">
          <div class="block-title">资源体检</div>
          <div class="rates">
            <div class="rate">
              <el-progress type="dashboard" :percentage="Math.round((precheck.teacherRate || 0) * 100)" :status="rateStatus(precheck.teacherRate)" :width="82" />
              <div class="label">教师峰值</div>
            </div>
            <div class="rate">
              <el-progress type="dashboard" :percentage="Math.round((precheck.roomRate || 0) * 100)" :status="rateStatus(precheck.roomRate)" :width="82" />
              <div class="label">教室占用</div>
            </div>
            <div class="rate">
              <el-progress type="dashboard" :percentage="Math.round((precheck.classRate || 0) * 100)" :status="rateStatus(precheck.classRate)" :width="82" />
              <div class="label">最满班级</div>
            </div>
          </div>
          <el-alert :type="precheck.ok ? 'success' : 'error'" :closable="false" show-icon style="margin-top: 12px" :title="precheck.message" />
          <div class="detail" v-if="precheck.totalSlotNeed">
            需求 {{ precheck.totalSlotNeed }} 格 / 容量 {{ precheck.capacity }} 格 · 教室 {{ precheck.roomCount }} 间 · 安全线 {{ rateText(precheck.threshold) }}
          </div>

          <div class="workload" v-if="teacherWorkloads.length">
            <div class="workload-title">教师工作量（周课时，软上限 {{ workloadLimit }} 节）</div>
            <el-table :data="teacherWorkloads" size="small" border max-height="230" @header-dragend="onHeaderDragend">
              <el-table-column prop="teacherName" label="教师" min-width="100" />
              <el-table-column prop="courseCount" label="课程" width="70" align="center" />
              <el-table-column prop="clazzCount" label="班级" width="70" align="center" />
              <el-table-column label="周课时" width="110" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.over ? 'danger' : 'success'" size="small" effect="plain">
                    {{ row.weeklySlots }} 节
                  </el-tag>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>

        <div class="filter-card" v-if="lastApplied">
          <div class="block-title">落库结果</div>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="写入学期">{{ lastApplied.term?.name }}</el-descriptions-item>
            <el-descriptions-item label="写入条数">{{ lastApplied.inserted }}</el-descriptions-item>
            <el-descriptions-item label="清除旧排课">{{ lastApplied.removed }}</el-descriptions-item>
            <el-descriptions-item label="周次范围">{{ lastApplied.weekFrom }} - {{ lastApplied.weekTo }}</el-descriptions-item>
            <el-descriptions-item label="排课会话">{{ lastApplied.sessions }}</el-descriptions-item>
          </el-descriptions>
        </div>
      </div>

      <!-- 右列：整周课表，页面整体向下延展，卡片内部不滚动 -->
      <div class="col">
        <div class="filter-card preview-card">
          <div class="preview-head">
            <div class="preview-title">学期理论课表</div>
            <div class="preview-meta">
              <span>周次：{{ preview?.weekFrom || form.weekFrom || 1 }}-{{ preview?.weekTo || form.weekTo || '（整学期）' }}</span>
              <span>学期：{{ preview?.term?.name || currentTermName || '—' }}</span>
              <span v-if="preview?.ok">共 {{ preview.assignments.length }} 次课</span>
            </div>
          </div>

          <el-alert v-if="preview && preview.warnings && preview.warnings.length" type="warning" :closable="false"
                    show-icon style="margin-bottom: 10px"
                    :title="`${preview.warnings.length} 个班已跳过：${preview.warnings.join('；')}`" />

          <template v-if="preview && preview.ok">
            <div class="preview-sub">班级概览 · 点击任意一行查看该班本学期理论课表</div>
            <el-table :data="preview.classStats" size="small" border highlight-current-row
                      @row-click="onPickClazz" @header-dragend="onHeaderDragend" style="margin-bottom: 14px">
              <el-table-column prop="clazzName" label="班级" min-width="120" show-overflow-tooltip />
              <el-table-column prop="programName" label="培养方案" min-width="150" show-overflow-tooltip />
              <el-table-column prop="courseCount" label="课程数" width="74" align="center" />
              <el-table-column prop="weeklySlots" label="周大节" width="74" align="center" />
              <el-table-column prop="weeklyHours" label="周学时" width="74" align="center" />
              <el-table-column label="课表" width="78" align="center">
                <template #default="{ row }">
                  <el-button size="small" class="btn-edit" @click.stop="onPickClazz(row)">查看</el-button>
                </template>
              </el-table-column>
            </el-table>

            <div class="grid-title">{{ activeClazzName }} · 本学期理论课表</div>

            <table class="week-grid">
              <thead>
                <tr>
                  <th class="corner">节次</th>
                  <th v-for="(d, di) in weekDays" :key="di" :class="{ muted: di >= schedulableDays }">{{ d }}</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(row, si) in slotRows" :key="si">
                  <td class="slot-cell">
                    <div class="slot-name">{{ row.label }}</div>
                    <div class="slot-time">{{ row.time }}</div>
                  </td>
                  <td v-for="(d, di) in weekDays" :key="di" :class="{ muted: di >= schedulableDays, blocked: blocked(di, si) }">
                    <div v-for="(a, ai) in cellList(activeClazz, di, si)" :key="ai" class="entry">
                      <div class="c-name">{{ a.courseName }}</div>
                      <div class="c-teacher">{{ a.teacherName || '未指定教师' }}</div>
                      <div class="c-weeks">{{ weekText(a) }}({{ slotText(a) }})</div>
                      <div class="c-room">{{ a.roomName || '教室待定' }}</div>
                    </div>
                    <span v-if="!cellList(activeClazz, di, si).length && blocked(di, si)" class="blocked-text">禁排</span>
                  </td>
                </tr>
              </tbody>
            </table>
          </template>

          <template v-else-if="preview">
            <el-alert type="error" :closable="false" show-icon :title="preview.message" />
            <div class="audit" v-if="auditBad.length" style="margin-top: 14px">
              <div class="audit-title">课时核对：{{ auditBad.length }} 门课的实排学时与方案学时不一致</div>
              <el-table :data="auditBad" border size="small" @header-dragend="onHeaderDragend">
                <el-table-column prop="clazzName" label="班级" min-width="110" />
                <el-table-column prop="courseName" label="课程" min-width="140" />
                <el-table-column label="周次区间" width="110" align="center">
                  <template #default="{ row }">{{ row.weekFrom }}-{{ row.weekTo }}周</template>
                </el-table-column>
                <el-table-column prop="weekLabel" label="每周" width="120" align="center" />
                <el-table-column prop="plannedHours" label="实排学时" width="90" align="center" />
                <el-table-column prop="declaredHours" label="方案学时" width="90" align="center" />
                <el-table-column label="差额" width="80" align="center">
                  <template #default="{ row }">
                    <el-tag :type="row.diff > 0 ? 'warning' : 'danger'" size="small">
                      {{ row.diff > 0 ? '+' : '' }}{{ row.diff }}
                    </el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </template>

          <el-empty v-else description="选好学期与班级后，点右上角「资源体检」，通过后试排预览" />
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 左右两栏：左侧条件与体检，右侧整周课表 */
.layout { display: grid; grid-template-columns: minmax(360px, 420px) minmax(0, 1fr); gap: 16px; align-items: start; }
@media (max-width: 1280px) { .layout { grid-template-columns: 1fr; } }
.col { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
.col > .filter-card { margin-bottom: 0; }
/* 右侧课表卡片不滚动，随内容向下延展（滚动交给页面） */
.preview-card { overflow: visible; }
/* 滑杆下方留出刻度文字空间 */
.cfg-col :deep(.el-slider) { padding-bottom: 22px; margin: 0 4px; }
.week-sep { margin: 0 6px; color: var(--text-tertiary); }
.rule-label { font-size: 13px; font-weight: 600; color: var(--text-secondary); margin-bottom: 8px; }
.rule-label .rule-hint { font-weight: 400; font-size: 12px; color: var(--text-tertiary); margin-left: 8px; }
.rules { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.tags { margin-top: 10px; display: flex; flex-wrap: wrap; gap: 8px; }
.rule-empty { margin-top: 8px; font-size: 12px; color: var(--text-tertiary); }

/* ===== 分区式配置（① 范围 ② 规则 ③ 资源） ===== */
.cfg-block { padding: 4px 0 16px; }
.cfg-block + .cfg-block { border-top: 1px dashed rgba(0, 0, 0, 0.08); padding-top: 16px; }
.cfg-title { display: flex; align-items: center; gap: 8px; font-size: 14px; font-weight: 600; color: var(--text-primary); margin-bottom: 14px; }
.cfg-no {
  width: 20px; height: 20px; border-radius: 50%; background: var(--brand-red); color: #fff;
  font-size: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0;
}
.cfg-row { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; }
.cfg-label { width: 46px; flex-shrink: 0; font-size: 13px; color: var(--text-secondary); }
.cfg-label-val { margin-left: 8px; color: var(--brand-red); font-weight: 600; }
.cfg-col { display: flex; flex-direction: column; align-items: stretch; gap: 8px; margin-top: 4px; }
.cfg-col .cfg-label { width: auto; }
.cfg-hint { font-size: 12px; color: var(--text-tertiary); line-height: 1.7; margin: -4px 0 12px 56px; }
.cfg-col .cfg-hint { margin-left: 0; }

/* 周次快捷档 */
.week-picker { display: flex; flex-direction: column; gap: 6px; }
.week-inputs { display: flex; align-items: center; }
.week-presets { display: flex; gap: 6px; }
.preset {
  font-size: 12px; color: var(--text-secondary); background: #f5f5f5; border-radius: 4px;
  padding: 2px 10px; cursor: pointer; transition: all 0.2s ease; user-select: none;
}
.preset:hover { color: var(--brand-red); background: #fdeaea; }
.preset.active { color: #fff; background: var(--brand-red); }

/* 禁排矩阵：行=上午/下午，列=周一..周五 */
.ban-matrix {
  display: grid; grid-template-columns: 44px repeat(5, 1fr); gap: 6px;
  max-width: 340px; margin-bottom: 4px;
}
.bm-head { font-size: 12px; color: var(--text-secondary); text-align: center; }
.bm-row-label { font-size: 12px; color: var(--text-secondary); display: flex; align-items: center; }
.bm-cell {
  height: 32px; border: 1px solid rgba(0, 0, 0, 0.1); border-radius: 6px;
  display: flex; align-items: center; justify-content: center; transition: all 0.2s ease;
}
.bm-cell.on { background: #fdeaea; border-color: var(--brand-red); }
.bm-cell :deep(.el-checkbox__inner) { width: 16px; height: 16px; }
.bm-cell :deep(.el-checkbox__inner::after) { height: 8px; left: 5px; }

.block-title { display: flex; align-items: center; gap: 10px; font-size: 15px; font-weight: 600; margin-bottom: 14px; color: var(--text-primary); }
.block-title::before { content: ''; width: 3px; height: 15px; background: var(--brand-red); border-radius: 2px; }
.rates { display: flex; gap: 16px; align-items: flex-start; }
.rate { text-align: center; flex: 1; }
.rate .label { font-size: 12px; color: var(--text-tertiary); margin-top: 2px; }
.detail { font-size: 12px; color: var(--text-tertiary); margin-top: 10px; }
.workload { margin-top: 14px; }
.workload-title { font-size: 13px; font-weight: 600; color: var(--text-secondary); margin-bottom: 8px; }

/* 课表头部 */
.preview-head { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 6px; }
.preview-title { font-size: 15px; font-weight: 600; color: var(--text-primary); }
.preview-meta { display: flex; gap: 16px; font-size: 12px; color: var(--text-tertiary); flex-wrap: wrap; }
.preview-sub { font-size: 13px; font-weight: 600; color: var(--text-secondary); margin-bottom: 8px; }
.grid-title { font-size: 14px; font-weight: 600; color: var(--text-primary); margin: 4px 0 6px; }
.clazz-tabs :deep(.el-tabs__header) { margin-bottom: 10px; }

/* 整周课表：table-layout: fixed + 100% 宽，单元格内允许断词，避免把容器撑出横向滚动条 */
.week-grid { width: 100%; border-collapse: collapse; table-layout: fixed; margin-top: 4px; }
.week-grid th, .week-grid td { border: 1px solid rgba(0, 0, 0, 0.08); vertical-align: top; overflow-wrap: anywhere; word-break: break-word; }
.week-grid thead th {
  background: #faf8f8; color: var(--text-primary); font-weight: 600; font-size: 12.5px;
  padding: 6px 2px; text-align: center;
}
.week-grid th.corner { width: 72px; }
.week-grid th.muted { color: var(--text-muted); background: #f7f7f7; }
.week-grid tbody td { height: 84px; padding: 4px 5px; font-size: 12px; }
.week-grid td.muted { background: #fbfbfb; }
.week-grid td.blocked { background: repeating-linear-gradient(45deg, #fafafa, #fafafa 6px, #f3f3f3 6px, #f3f3f3 12px); }
.slot-cell { background: #faf8f8; text-align: center; }
.slot-name { font-size: 12px; font-weight: 600; color: var(--text-primary); line-height: 1.3; }
.slot-time { font-size: 10.5px; color: var(--text-tertiary); margin-top: 3px; }
.entry + .entry { margin-top: 6px; padding-top: 6px; border-top: 1px dashed rgba(0, 0, 0, 0.12); }
.c-name { font-size: 12.5px; font-weight: 600; color: var(--text-primary); line-height: 1.3; }
.c-teacher { font-size: 11.5px; color: var(--text-secondary); margin-top: 2px; }
.c-weeks { font-size: 11.5px; color: var(--brand-red); margin-top: 2px; }
.c-room { font-size: 11.5px; color: var(--text-tertiary); margin-top: 2px; }
.blocked-text { display: block; text-align: center; font-size: 11.5px; color: var(--text-muted); padding-top: 26px; }
.audit-title { font-size: 13px; font-weight: 600; color: #e6a23c; margin-bottom: 8px; }
</style>
