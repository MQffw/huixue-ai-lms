<script setup>
import { onMounted, ref, computed } from 'vue'
import { getMyTimetableApi } from '@/api/me'
import TimetableGrid from '@/components/TimetableGrid.vue'

const loading = ref(false)
const cells = ref([])
const summary = ref({})
const termName = ref('')
const week = ref(null)

const weekOptions = computed(() => {
  const max = Math.max(summary.value.maxWeek || 18, 18)
  return Array.from({ length: max }, (_, i) => i + 1)
})

const load = async () => {
  loading.value = true
  try {
    const r = await getMyTimetableApi({ week: week.value || undefined })
    if (r.code) {
      cells.value = r.data.cells || []
      summary.value = r.data.summary || {}
      termName.value = r.data.term ? r.data.term.name : ''
    }
  } finally {
    loading.value = false
  }
}

const printPage = () => window.print()

onMounted(load)
</script>

<template>
  <div class="page-container">
    <div class="page-header-bar">
      <div class="page-title-group" style="flex-direction: column; align-items: flex-start; gap: 2px">
        <h2><span class="title-accent"></span>我的课表</h2>
        <div class="page-subtitle">
          {{ summary.clazzName || '所在班级' }} · {{ termName }}
          <template v-if="summary.peakWeekly"> · 每周 {{ summary.peakWeekly }} 个大节</template>
        </div>
      </div>
      <div class="head-actions">
        <el-select v-model="week" clearable placeholder="全部周次" size="default" style="width: 140px" @change="load">
          <el-option v-for="w in weekOptions" :key="w" :label="`第 ${w} 周`" :value="w" />
        </el-select>
        <el-button @click="printPage">打印</el-button>
      </div>
    </div>

    <div class="table-card" v-loading="loading">
      <TimetableGrid v-if="cells.length" :cells="cells" />
      <el-empty v-else description="本学期还没有排课" />
    </div>

    <div class="tip">
      说明：单双周课程会在格子里标注「单 / 双」；同一格出现两门课，表示单双周交替上课。
    </div>
  </div>
</template>

<style scoped>
/* 课表完整展示：放开 table-card 的内部滚动约束，滚动条交给整页 */
.table-card { flex: none; overflow: visible; }
.tip { margin-top: 12px; font-size: 12px; color: var(--text-tertiary); line-height: 1.8; }
@media print {
  .head-actions, .tip { display: none; }
  .table-card { border: 0; box-shadow: none; padding: 0; }
}
</style>
