<script setup>
import { computed, onMounted, ref } from 'vue'
import { teacherTimetableApi, myTimetableApi, teacherLoadsApi, termsApi } from '@/api/teacherTimetable'
import { onHeaderDragend } from '@/utils/elTable'
import { getLoginUser } from '@/utils/auth'
import TimetableGrid from '@/components/TimetableGrid.vue'

const loginUser = getLoginUser()
const role = (loginUser && loginUser.role) || ''
const isAdmin = role === 'ADMIN'

// ===== 筛选 =====
const terms = ref([])
const termId = ref(null)
const keyword = ref('')
const listLoading = ref(false)
const rows = ref([])
const limit = ref(12)

// ===== 教师列表分页（前端分页，教师数量最多几百条）=====
const page = ref(1)
const pageSize = ref(10)
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return rows.value.slice(start, start + pageSize.value)
})
const onSearch = () => { page.value = 1; loadList() }
const onReset = () => { keyword.value = ''; page.value = 1; loadList() }

// ===== 抽屉：某教师的课表 =====
const drawer = ref(false)
const current = ref(null)
const week = ref(null)
const ttLoading = ref(false)
const timetable = ref(null)

// ===== 教师端：本人课表 =====
const mine = ref(null)
const mineLoading = ref(false)

const weekOptions = computed(() => {
  const max = Math.max(timetable.value?.summary?.maxWeek || 18, 18)
  return Array.from({ length: max }, (_, i) => i + 1)
})

const printPage = () => window.print()

// ===== 数据加载 =====
const loadList = async () => {
  listLoading.value = true
  try {
    const r = await teacherLoadsApi({ termId: termId.value || undefined, keyword: keyword.value || undefined })
    if (r.code) {
      rows.value = r.data.rows || []
      limit.value = r.data.limit || 12
      page.value = 1
    }
  } finally {
    listLoading.value = false
  }
}

const loadTimetable = async () => {
  if (!current.value) return
  ttLoading.value = true
  try {
    const r = await teacherTimetableApi(current.value.id, { termId: termId.value || undefined, week: week.value || undefined })
    if (r.code) timetable.value = r.data
  } finally {
    ttLoading.value = false
  }
}

const loadMine = async () => {
  mineLoading.value = true
  try {
    const r = await myTimetableApi({ termId: termId.value || undefined, week: week.value || undefined })
    if (r.code) mine.value = r.data
  } finally {
    mineLoading.value = false
  }
}

const openTimetable = (row) => {
  current.value = row
  week.value = null
  timetable.value = null
  drawer.value = true
  loadTimetable()
}

onMounted(async () => {
  const t = await termsApi().catch(() => null)
  if (t && t.code) {
    terms.value = t.data || []
    const cur = terms.value.find(x => x.isCurrent === 1) || terms.value[0]
    termId.value = cur ? cur.id : null
  }
  if (isAdmin) await loadList()
  else await loadMine()
})
</script>

<template>
  <div class="page-container">
    <div class="page-header-bar">
      <div class="page-title-group" style="flex-direction: column; align-items: flex-start; gap: 2px">
        <h2><span class="title-accent"></span>{{ isAdmin ? '教师课表' : '我的课表' }}</h2>
        <div class="page-subtitle">
          教师课表是排课结果的派生视图：按教师切同一份排课数据，天然不会撞课
        </div>
      </div>
      <div class="head-actions">
        <el-tag v-if="!isAdmin && mine && mine.summary.overLimit" type="warning" effect="plain">
          周课时 {{ mine.summary.peakWeekly }} 节，超过软上限 {{ limit }} 节
        </el-tag>
        <el-button @click="printPage">打印</el-button>
      </div>
    </div>

    <!-- 筛选条件 -->
    <div class="filter-card">
      <el-form :inline="true">
        <el-form-item label="教师姓名" v-if="isAdmin">
          <el-input v-model="keyword" placeholder="输入姓名或工号，支持模糊" clearable
                    style="width: 200px" @keyup.enter="onSearch" @clear="onSearch" />
        </el-form-item>
        <el-form-item label="学期">
          <el-select v-model="termId" style="width: 180px" @change="isAdmin ? loadList() : loadMine()">
            <el-option v-for="t in terms" :key="t.id" :label="`${t.name}${t.isCurrent ? '（当前）' : ''}`" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="周次" v-if="!isAdmin">
          <el-select v-model="week" clearable placeholder="整学期" style="width: 140px" @change="loadMine">
            <el-option v-for="w in weekOptions" :key="w" :label="`第 ${w} 周`" :value="w" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="isAdmin">
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button type="danger" @click="onReset">清空</el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 教师课时汇总表 -->
    <template v-if="isAdmin">
      <div class="table-card">
        <el-table :data="pagedRows" v-loading="listLoading" border stripe @header-dragend="onHeaderDragend">
          <el-table-column type="index" label="序号" width="60" align="center"
                           :index="i => (page - 1) * pageSize + i + 1" />
          <el-table-column prop="name" label="教师" min-width="130" show-overflow-tooltip />
          <el-table-column prop="empNo" label="工号" width="140" />
          <el-table-column prop="courseCount" label="课程数" width="90" align="center" />
          <el-table-column prop="clazzCount" label="班级数" width="90" align="center" />
          <el-table-column label="周课时" width="110" align="center">
            <template #default="{ row }">
              <el-tag :type="row.overLimit ? 'warning' : 'success'" size="small" effect="plain">
                {{ row.weeklySlots }} 节
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="sessionCount" label="学期课次" width="100" align="center" />
          <el-table-column label="操作" width="120" align="center" fixed="right">
            <template #default="{ row }">
              <el-button size="small" class="btn-edit" @click="openTimetable(row)">查看课表</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty description="没有匹配的教师，换个姓名或工号试试" />
          </template>
        </el-table>
      </div>

      <el-pagination
        style="margin-top: 16px; justify-content: flex-end"
        background layout="total, sizes, prev, pager, next, jumper"
        :page-sizes="[10, 20, 50]"
        :total="rows.length"
        v-model:current-page="page"
        v-model:page-size="pageSize"
        @size-change="page = 1" />
    </template>

    <!-- 教师端：直接看本人课表（课表完整展示，滚动交给整页） -->
    <div class="table-card tt-card" v-else v-loading="mineLoading">
      <template v-if="mine">
        <div class="summary">
          <span>周课时 <b>{{ mine.summary.peakWeekly }}</b> 节</span>
          <span>课程 <b>{{ mine.summary.courseCount }}</b> 门</span>
          <span>班级 <b>{{ mine.summary.clazzCount }}</b> 个</span>
          <span>学期共 <b>{{ mine.summary.sessionCount }}</b> 次课</span>
        </div>
        <TimetableGrid :cells="mine.cells" :show-teacher="false" />
      </template>
      <el-empty v-else description="本学期还没有排课" />
    </div>

    <!-- 抽屉：点击「查看课表」才展开 -->
    <el-drawer v-model="drawer" size="70%" :title="current ? `${current.name} · 教师课表` : '教师课表'">
      <div class="drawer-bar">
        <div class="summary">
          <template v-if="timetable">
            <span>周课时 <b>{{ timetable.summary.peakWeekly }}</b> 节</span>
            <span>课程 <b>{{ timetable.summary.courseCount }}</b> 门</span>
            <span>班级 <b>{{ timetable.summary.clazzCount }}</b> 个</span>
            <span>学期共 <b>{{ timetable.summary.sessionCount }}</b> 次课</span>
          </template>
        </div>
        <el-select v-model="week" clearable placeholder="整学期" style="width: 140px" @change="loadTimetable">
          <el-option v-for="w in weekOptions" :key="w" :label="`第 ${w} 周`" :value="w" />
        </el-select>
      </div>

      <div v-loading="ttLoading">
        <TimetableGrid v-if="timetable" :cells="timetable.cells" :show-teacher="false" />
        <el-empty v-else description="暂无课表数据" />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
/* 我的课表：放开 table-card 内部滚动约束，与「我的课表」学生端一致 */
.tt-card { flex: none; overflow: visible; }
.summary { display: flex; gap: 22px; flex-wrap: wrap; font-size: 13px; color: var(--text-secondary); }
.summary b { color: var(--text-primary); }
.drawer-bar { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 12px; flex-wrap: wrap; }
.week-grid { width: 100%; border-collapse: collapse; table-layout: fixed; }
.week-grid th, .week-grid td { border: 1px solid rgba(0, 0, 0, 0.08); vertical-align: top; overflow-wrap: anywhere; word-break: break-word; }
.week-grid thead th {
  background: #faf8f8; color: var(--text-primary); font-weight: 600; font-size: 12.5px;
  padding: 6px 2px; text-align: center;
}
.week-grid th.corner { width: 72px; }
.week-grid th.muted { color: var(--text-muted); background: #f7f7f7; }
.week-grid tbody td { height: 84px; padding: 4px 5px; font-size: 12px; }
.week-grid td.muted { background: #fbfbfb; }
.slot-cell { background: #faf8f8; text-align: center; }
.slot-name { font-size: 12px; font-weight: 600; color: var(--text-primary); line-height: 1.3; }
.slot-time { font-size: 10.5px; color: var(--text-tertiary); margin-top: 3px; }
.entry + .entry { margin-top: 6px; padding-top: 6px; border-top: 1px dashed rgba(0, 0, 0, 0.12); }
.c-name { font-size: 12.5px; font-weight: 600; color: var(--text-primary); line-height: 1.3; }
.c-clazz { font-size: 11.5px; color: var(--brand-red); margin-top: 2px; }
.c-meta { font-size: 11.5px; color: var(--text-secondary); margin-top: 2px; }
.c-week { font-size: 11px; color: var(--text-tertiary); margin-top: 2px; }
.dash { color: var(--text-muted); }
</style>
