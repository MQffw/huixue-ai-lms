<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { computed, onMounted, ref } from 'vue'
import { getLedgerApi, getMyClazzsApi } from '@/api/score'

const clazzList = ref([])
const clazzId = ref(null)
const loading = ref(false)
const exams = ref([])
const rows = ref([])

const avgRow = computed(() => {
  if (!exams.value.length || !rows.value.length) return null
  const result = {}
  for (const exam of exams.value) {
    const values = rows.value
      .map(r => Number(r.scores?.[exam.id]))
      .filter(v => !Number.isNaN(v))
    result[exam.id] = values.length
      ? (values.reduce((a, b) => a + b, 0) / values.length).toFixed(1)
      : '-'
  }
  return result
})

const load = async () => {
  if (!clazzId.value) {
    exams.value = []
    rows.value = []
    return
  }
  loading.value = true
  try {
    const res = await getLedgerApi(clazzId.value)
    if (res.code === 1) {
      exams.value = res.data.exams || []
      rows.value = res.data.rows || []
    } else {
      exams.value = []
      rows.value = []
    }
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  const res = await getMyClazzsApi()
  if (res.code === 1) {
    clazzList.value = res.data || []
    if (clazzList.value.length) {
      clazzId.value = clazzList.value[0].id
      load()
    }
  }
})
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>成绩台账</h2>
      </div>
      <div class="head-actions"><div class="filter">
        <el-select v-model="clazzId" placeholder="选择班级" style="width: 220px" @change="load">
          <el-option v-for="c in clazzList" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-button type="primary" @click="load">刷新</el-button>
      </div></div>
    </div>

    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%" show-summary @header-dragend="onHeaderDragend">
      <el-table-column prop="no" label="学号" min-width="130" fixed />
      <el-table-column prop="name" label="姓名" width="110" fixed />
      <el-table-column
        v-for="exam in exams"
        :key="exam.id"
        :label="exam.name"
        width="130"
        align="center"
      >
        <template #default="scope">
          <span :class="{ fail: scope.row.scores?.[exam.id] != null && Number(scope.row.scores[exam.id]) < 60 }">
            {{ scope.row.scores?.[exam.id] ?? '-' }}
          </span>
        </template>
      </el-table-column>
      <template #append>
        <div v-if="avgRow" class="avg-row">
          <span class="avg-label">班级平均</span>
          <span v-for="exam in exams" :key="exam.id" class="avg-cell">{{ avgRow[exam.id] }}</span>
        </div>
      </template>
    </el-table>

    </div>
  </div>
</template>

<style scoped>




.fail { color: #e60012; font-weight: 600; }
.avg-row { display: flex; align-items: center; gap: 0; padding: 8px 12px; border-top: 1px solid #ebeef5; }
.avg-label { width: 240px; font-weight: 600; color: #4b5563; }
.avg-cell { width: 130px; text-align: center; color: #4b5563; }
</style>
