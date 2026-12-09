<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { generateReportApi, listReportsApi, reportDetailApi, downloadReportApi } from '@/api/report'
import { queryAllApi as queryAllClazzApi } from '@/api/clazz'
import { queryAllApi as queryAllCourseApi } from '@/api/course'
import { queryAllApi as queryAllStuApi } from '@/api/stu'

const loading = ref(false)
const generating = ref(false)
const rows = ref([])
const clazzList = ref([])
const courseList = ref([])
const stuList = ref([])

const form = ref({ reportType: 1, targetId: null })

const typeMap = { 1: '班级', 2: '课程', 3: '个人' }
const typeTag = { 1: 'primary', 2: 'warning', 3: 'success' }
const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '-')

const targetOptions = () => {
  if (form.value.reportType === 1) return clazzList.value.map(c => ({ id: c.id, name: c.name }))
  if (form.value.reportType === 2) return courseList.value.map(c => ({ id: c.id, name: c.name }))
  return stuList.value.map(s => ({ id: s.id, name: s.name + (s.no ? ' (' + s.no + ')' : '') }))
}

const load = async () => {
  loading.value = true
  try {
    const r = await listReportsApi()
    if (r.code === 1) rows.value = r.data || []
  } finally {
    loading.value = false
  }
}

const loadOptions = async () => {
  const [c, co, s] = await Promise.all([queryAllClazzApi(), queryAllCourseApi(), queryAllStuApi()])
  if (c.code === 1) clazzList.value = c.data || []
  if (co.code === 1) courseList.value = co.data || []
  if (s.code === 1) stuList.value = s.data || []
}

const onTypeChange = () => { form.value.targetId = null }

const generate = async () => {
  if (!form.value.targetId) return ElMessage.warning('请选择报告对象')
  generating.value = true
  try {
    const r = await generateReportApi(form.value.reportType, form.value.targetId)
    if (r.code === 1) {
      ElMessage.success('报告生成成功')
      load()
    } else {
      ElMessage.error(r.msg || '生成失败')
    }
  } finally {
    generating.value = false
  }
}

// 查看详情
const detailVisible = ref(false)
const detail = ref(null)
const view = async (row) => {
  const r = await reportDetailApi(row.id)
  if (r.code === 1) { detail.value = r.data; detailVisible.value = true }
}

const download = async (row) => {
  try {
    await downloadReportApi(row.id, row.title + '.docx')
  } catch (e) {
    ElMessage.error('导出失败')
  }
}

onMounted(async () => {
  await loadOptions()
  load()
})
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>学情分析报告</h2>
      </div>
    </div>

    <!-- 生成区 -->
    <div class="gen-card">
      <el-form :inline="true">
        <el-form-item label="报告类型">
          <el-radio-group v-model="form.reportType" @change="onTypeChange">
            <!-- EP 2.4.4 的 el-radio-button 用 label 作为选中值（:value 是 2.6+ API，不生效） -->
            <el-radio-button :label="1">班级</el-radio-button>
            <el-radio-button :label="2">课程</el-radio-button>
            <el-radio-button :label="3">个人</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="报告对象">
          <el-select v-model="form.targetId" placeholder="请选择" clearable filterable style="width: 260px">
            <el-option v-for="o in targetOptions()" :key="o.id" :label="o.name" :value="o.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="generating" @click="generate">生成报告</el-button>
        </el-form-item>
      </el-form>
    </div>

    <!-- 历史列表 -->
    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%"
                empty-text="暂无报告，选择上方对象后点击「生成报告」"
                @header-dragend="onHeaderDragend">
      <el-table-column prop="title" label="报告标题" min-width="240" show-overflow-tooltip />
      <el-table-column label="类型" width="90" align="center">
        <template #default="scope">
          <el-tag :type="typeTag[scope.row.reportType]" size="small">{{ typeMap[scope.row.reportType] }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="generatorName" label="生成人" width="110" align="center">
        <template #default="scope">{{ scope.row.generatorName || '-' }}</template>
      </el-table-column>
      <el-table-column label="生成时间" width="160">
        <template #default="scope"><span style="white-space:nowrap">{{ fmt(scope.row.createTime) }}</span></template>
      </el-table-column>
      <el-table-column label="操作" width="170" align="center">
        <template #default="scope">
          <el-button size="small" class="btn-lookup" @click="view(scope.row)">查看</el-button>
          <el-button size="small" type="primary" @click="download(scope.row)">导出 Word</el-button>
        </template>
      </el-table-column>
    </el-table>
    </div><!-- 详情 -->
    <el-dialog v-model="detailVisible" :title="detail?.title" width="640px">
      <div class="report-content">{{ detail?.content }}</div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button type="primary" @click="download(detail)">导出 Word</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>





.gen-card { background: #fff; border: 1px solid #f0f0f0; border-radius: 10px; padding: 18px 20px; margin-bottom: 20px; }
.gen-card :deep(.el-form-item) { margin-bottom: 0; }

.report-content { white-space: pre-wrap; line-height: 1.8; font-size: 14px; color: #333; max-height: 60vh; overflow-y: auto; }
</style>
