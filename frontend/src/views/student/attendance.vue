<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { computed, onMounted, ref } from 'vue'
import { getMyAttendanceApi } from '@/api/me'

const loading = ref(false)
const rows = ref([])
const range = ref([])

const statusMap = { 1: '正常', 2: '迟到', 3: '早退', 4: '请假', 5: '旷课' }
const tagType = { 1: 'success', 2: 'warning', 3: 'warning', 4: 'info', 5: 'danger' }

const summary = computed(() => {
  const total = rows.value.length
  const normal = rows.value.filter(r => r.status === 1).length
  const absent = rows.value.filter(r => r.status === 5).length
  return {
    total,
    normal,
    absent,
    rate: total ? ((normal / total) * 100).toFixed(1) : '-'
  }
})

const load = async () => {
  loading.value = true
  try {
    const [start, end] = range.value || []
    const res = await getMyAttendanceApi(start, end)
    if (res.code === 1) rows.value = res.data || []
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
        <h2><span class="title-accent"></span>考勤查询</h2>
      </div>
      <div class="head-actions"><div class="filter">
        <el-date-picker
          v-model="range"
          type="daterange"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          @change="load"
        />
        <el-button type="primary" @click="load">查询</el-button>
      </div></div>
    </div>

    <div class="cards">
      <div class="card"><div class="num">{{ summary.total }}</div><div class="label">考勤记录</div></div>
      <div class="card"><div class="num">{{ summary.normal }}</div><div class="label">正常出勤</div></div>
      <div class="card warn"><div class="num">{{ summary.absent }}</div><div class="label">旷课</div></div>
      <div class="card"><div class="num">{{ summary.rate }}%</div><div class="label">出勤率</div></div>
    </div>

    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column prop="attendDate" label="日期" width="140" />
      <el-table-column label="状态" width="120" align="center">
        <template #default="scope">
          <el-tag :type="tagType[scope.row.status] || 'info'" size="small">
            {{ statusMap[scope.row.status] || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="200" />
    </el-table>
  
    </div></div>
</template>

<style scoped>




.cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; margin-bottom: 18px; }
.card { background: #fff; border: 1px solid #f0f0f0; border-radius: 12px; padding: 16px 18px; }
.card .num { font-size: 24px; font-weight: 700; }
.card .label { margin-top: 4px; font-size: 12px; color: #8a8f99; }
.card.warn .num { color: #e60012; }
</style>
