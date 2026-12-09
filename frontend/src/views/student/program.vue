<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { ref, computed, onMounted } from 'vue'
import { myProgramApi } from '@/api/program'

const data = ref(null)
const loading = ref(false)

const stateType = (state) => {
  if (state === '已修') return 'success'
  if (state === '在读') return 'primary'
  if (state === '未通过') return 'danger'
  return 'info'
}
const progress = computed(() => {
  if (!data.value || !Number(data.value.totalCredit)) return 0
  return Math.round((Number(data.value.earnedCredit) / Number(data.value.totalCredit)) * 100)
})

onMounted(async () => {
  loading.value = true
  const r = await myProgramApi()
  if (r.code) data.value = r.data
  loading.value = false
})
</script>

<template>
  <div class="page" v-loading="loading">
    <el-card shadow="never" v-if="data && data.programName">
      <div class="head">
        <div>
          <div class="title">{{ data.programName }}</div>
          <div class="sub">
            {{ data.major }} · {{ data.clazzName }} · 当前第 {{ data.currentTermNo }} 学期 / 共 {{ data.termCount }} 学期
          </div>
        </div>
        <div class="credit">
          <span class="num">{{ Number(data.earnedCredit).toFixed(1) }}</span>
          <span class="den">/ {{ Number(data.totalCredit).toFixed(1) }} 学分</span>
        </div>
      </div>
      <el-progress :percentage="progress" :stroke-width="10" style="margin-top: 12px" />
      <div class="legend">
        <el-tag size="small" type="success">已修</el-tag>
        <el-tag size="small" type="primary">在读</el-tag>
        <el-tag size="small" type="danger">未通过</el-tag>
        <el-tag size="small" type="info">未修</el-tag>
      </div>
    </el-card>

    <el-card shadow="never" v-else-if="data" style="margin-top: 12px">
      <el-empty :description="data.message || '暂无培养方案'" />
    </el-card>

    <el-card shadow="never" style="margin-top: 12px" v-if="data && data.terms && data.terms.length">
      <div class="term" v-for="t in data.terms" :key="t.termNo">
        <div class="term-head">
          第 {{ t.termNo }} 学期
          <el-tag v-if="t.termNo === data.currentTermNo" size="small" type="primary" effect="plain">当前学期</el-tag>
        </div>
        <el-table :data="t.courses" border size="small" @header-dragend="onHeaderDragend">
          <el-table-column prop="courseName" label="课程" min-width="180" />
          <el-table-column label="性质" width="80" align="center">
            <template #default="{ row }">
              {{ row.courseType === 2 ? '选修' : row.courseType === 3 ? '实践' : '必修' }}
            </template>
          </el-table-column>
          <el-table-column prop="credit" label="学分" width="80" align="center" />
          <el-table-column prop="hours" label="学时" width="90" align="center" />
          <el-table-column prop="teacherName" label="任课教师" width="110" align="center" />
          <el-table-column label="成绩" width="90" align="center">
            <template #default="{ row }">{{ row.score == null ? '—' : row.score }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="stateType(row.state)">{{ row.state }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.page { padding: 4px; }
.head { display: flex; justify-content: space-between; align-items: flex-start; }
.title { font-size: 16px; font-weight: 500; }
.sub { font-size: 12px; color: #909399; margin-top: 6px; }
.credit .num { font-size: 24px; font-weight: 500; }
.credit .den { font-size: 12px; color: #909399; margin-left: 4px; }
.legend { margin-top: 10px; display: flex; gap: 8px; }
.term { margin-bottom: 16px; }
.term-head { font-weight: 500; margin-bottom: 8px; display: flex; align-items: center; gap: 8px; }
</style>
