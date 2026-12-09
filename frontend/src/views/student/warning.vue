<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, ref } from 'vue'
import { getMyWarningsApi } from '@/api/me'

const loading = ref(false)
const rows = ref([])

const statusMap = { 0: { text: '未处理', type: 'danger' }, 1: { text: '已处理', type: 'success' }, 2: { text: '已忽略', type: 'info' } }
const levelMap = { WARN: { text: '预警', type: 'warning' }, DANGER: { text: '严重', type: 'danger' } }
const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '-')

const load = async () => {
  loading.value = true
  try {
    const r = await getMyWarningsApi()
    if (r.code === 1) rows.value = r.data || []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>学业预警</h2>
        <span class="page-subtitle">老师会根据你的出勤、成绩情况发起提醒，请及时关注</span>
      </div>
    </div>

    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column prop="ruleName" label="预警规则" min-width="140" />
      <el-table-column label="等级" width="90" align="center">
        <template #default="scope">
          <el-tag :type="levelMap[scope.row.level]?.type || 'info'" size="small">
            {{ levelMap[scope.row.level]?.text || scope.row.level }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="detail" label="详情" min-width="240" show-overflow-tooltip />
      <el-table-column label="状态" width="100" align="center">
        <template #default="scope">
          <el-tag :type="statusMap[scope.row.status]?.type || 'info'" size="small">
            {{ statusMap[scope.row.status]?.text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="handleRemark" label="老师意见" min-width="160" show-overflow-tooltip>
        <template #default="scope">{{ scope.row.handleRemark || '-' }}</template>
      </el-table-column>
      <el-table-column label="时间" width="160">
        <template #default="scope">{{ fmt(scope.row.createTime) }}</template>
      </el-table-column>
    </el-table>
  
    </div></div>
</template>

<style scoped>




</style>
