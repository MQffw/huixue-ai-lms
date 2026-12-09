<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { computed, onMounted, ref } from 'vue'
import { getMyScoresApi, getProfileApi } from '@/api/me'

const loading = ref(false)
const rows = ref([])
const profile = ref({})

const stats = computed(() => {
  if (!rows.value.length) return { count: 0, avg: '-', max: '-', fail: 0 }
  const scores = rows.value.map(r => Number(r.score))
  const avg = scores.reduce((a, b) => a + b, 0) / scores.length
  return {
    count: scores.length,
    avg: avg.toFixed(1),
    max: Math.max(...scores),
    fail: scores.filter(s => s < 60).length
  }
})

const load = async () => {
  loading.value = true
  try {
    const [scoreRes, profileRes] = await Promise.all([getMyScoresApi(), getProfileApi()])
    if (scoreRes.code === 1) rows.value = scoreRes.data || []
    if (profileRes.code === 1) profile.value = profileRes.data || {}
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
        <h2><span class="title-accent"></span>成绩查询</h2>
        <span class="page-subtitle">{{ profile.name }} · {{ profile.no }} · {{ profile.clazzName }}</span>
      </div>
    </div>

    <div class="cards">
      <div class="card"><div class="num">{{ stats.count }}</div><div class="label">考试次数</div></div>
      <div class="card"><div class="num">{{ stats.avg }}</div><div class="label">平均分</div></div>
      <div class="card"><div class="num">{{ stats.max }}</div><div class="label">最高分</div></div>
      <div class="card warn"><div class="num">{{ stats.fail }}</div><div class="label">不及格科目</div></div>
    </div>

    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column prop="examName" label="考试" min-width="200" />
      <el-table-column prop="score" label="分数" width="100" align="center" />
      <el-table-column label="排名" width="100" align="center">
        <template #default="scope">{{ scope.row.rank ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="是否及格" width="110" align="center">
        <template #default="scope">
          <el-tag :type="Number(scope.row.score) >= 60 ? 'success' : 'danger'" size="small">
            {{ Number(scope.row.score) >= 60 ? '及格' : '不及格' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="160" />
    </el-table>
  
    </div></div>
</template>

<style scoped>




.cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; margin-bottom: 18px; }
.card { background: #fff; border: 1px solid #f0f0f0; border-radius: 12px; padding: 16px 18px; }
.card .num { font-size: 24px; font-weight: 700; color: #1a1a1a; }
.card .label { margin-top: 4px; font-size: 12px; color: #8a8f99; }
.card.warn .num { color: #e60012; }
</style>
