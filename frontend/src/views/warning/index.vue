<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listWarningsApi, scanWarningsApi, handleWarningApi } from '@/api/warning'

const loading = ref(false)
const scanning = ref(false)
const rows = ref([])
const statusFilter = ref(0)

const statusMap = { 0: { text: '未处理', type: 'danger' }, 1: { text: '已处理', type: 'success' }, 2: { text: '已忽略', type: 'info' } }
const levelMap = { WARN: { text: '预警', type: 'warning' }, DANGER: { text: '严重', type: 'danger' } }
const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '-')

const load = async () => {
  loading.value = true
  try {
    const r = await listWarningsApi(statusFilter.value)
    if (r.code === 1) rows.value = r.data || []
    else ElMessage.error(r.msg || '加载失败')
  } finally {
    loading.value = false
  }
}

const scan = async () => {
  scanning.value = true
  try {
    const r = await scanWarningsApi()
    if (r.code === 1) {
      ElMessage.success(`扫描完成，新增 ${r.data?.created ?? 0} 条预警`)
      load()
    } else {
      ElMessage.error(r.msg || '扫描失败')
    }
  } finally {
    scanning.value = false
  }
}

const handle = async (row, status) => {
  const label = status === 1 ? '处理' : '忽略'
  try {
    const { value } = await ElMessageBox.prompt(`请输入${label}意见（可留空）`, `${label}预警`, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputPlaceholder: status === 1 ? '如：已约谈学生' : '如：情况正常，无需处理'
    })
    const r = await handleWarningApi(row.id, status, value)
    if (r.code === 1) {
      ElMessage.success(`已${label}`)
      load()
    } else {
      ElMessage.error(r.msg || '操作失败')
    }
  } catch (e) {
    // 取消或报错（拦截器已提示）
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>学业预警</h2>
      </div>
      <div class="head-actions"><div class="actions">
        <el-select v-model="statusFilter" style="width: 140px" @change="load">
          <el-option :value="0" label="未处理" />
          <el-option :value="1" label="已处理" />
          <el-option :value="2" label="已忽略" />
        </el-select>
        <el-button type="primary" :loading="scanning" @click="scan">立即扫描</el-button>
      </div></div>
    </div>

    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column prop="studentName" label="学生" width="90" />
      <el-table-column prop="studentNo" label="学号" width="120" />
      <el-table-column prop="clazzName" label="班级" min-width="130" />
      <el-table-column prop="ruleName" label="预警规则" min-width="130" />
      <el-table-column label="等级" width="80" align="center">
        <template #default="scope">
          <el-tag :type="levelMap[scope.row.level]?.type || 'info'" size="small">
            {{ levelMap[scope.row.level]?.text || scope.row.level }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="detail" label="详情" min-width="200" show-overflow-tooltip />
      <el-table-column label="状态" width="90" align="center">
        <template #default="scope">
          <el-tag :type="statusMap[scope.row.status]?.type || 'info'" size="small">
            {{ statusMap[scope.row.status]?.text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="时间" width="160">
        <template #default="scope"><span style="white-space:nowrap">{{ fmt(scope.row.createTime) }}</span></template>
      </el-table-column>
      <el-table-column label="操作" width="170" align="center" fixed="right">
        <template #default="scope">
          <template v-if="scope.row.status === 0">
            <el-button size="small" type="success" @click="handle(scope.row, 1)">处理</el-button>
            <el-button size="small" type="info" plain @click="handle(scope.row, 2)">忽略</el-button>
          </template>
          <span v-else style="color:#999;font-size:12px">{{ scope.row.handleRemark || '—' }}</span>
        </template>
      </el-table-column>
    </el-table>
  
    </div></div>
</template>

<style scoped>




</style>
