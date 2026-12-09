<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { computed, onMounted, ref } from 'vue'
import { analysisApi } from '@/api/evaluation'
import { getLoginRole } from '@/utils/auth'

const isTeacher = computed(() => getLoginRole() === 'TEACHER')

const loading = ref(false)
const data = ref({ teacherSummary: [], courseSummary: [], comments: [], suggestions: [] })

// 教师评价维度
const teacherDims = ['教学态度', '教学能力', '课堂互动', '作业反馈', '总体满意度']
// 课程评价维度
const courseDims = ['教学内容', '教学方法', '课程安排', '教学效果', '总体满意度']

const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '-')
const barColor = (v) => {
  const n = Number(v) || 0
  if (n >= 4.5) return '#67c23a'
  if (n >= 4.0) return '#409eff'
  if (n >= 3.5) return '#e6a23c'
  return '#f56c6c'
}
const pct = (v) => Math.round((Number(v) || 0) / 5 * 100) + '%'

const load = async () => {
  loading.value = true
  try {
    const r = await analysisApi()
    if (r.code === 1) data.value = r.data || {}
  } finally {
    loading.value = false
  }
}

const hasTeacher = computed(() => data.value.teacherSummary?.length > 0)
const hasCourse = computed(() => data.value.courseSummary?.length > 0)

onMounted(load)
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>评教分析</h2>
      </div>
    </div>

    <div v-loading="loading">
      <!-- 建议卡片 -->
      <div class="suggest-card" v-if="data.suggestions?.length">
        <div class="suggest-title">💡 智能建议</div>
        <div v-for="(s, i) in data.suggestions" :key="i" class="suggest-item">{{ s }}</div>
      </div>

      <!-- 教师评价维度 -->
      <div class="section">
        <div class="section-title">教师评价维度均值</div>
        <div class="table-card">
      <el-table :data="data.teacherSummary" border v-if="hasTeacher" style="width: 100%" @header-dragend="onHeaderDragend">
          <el-table-column prop="teacherName" label="教师" min-width="120" />
          <el-table-column prop="count" label="评价数" width="90" align="center" />
          <el-table-column v-for="(d, i) in teacherDims" :key="i" :label="d" min-width="130" align="center">
            <template #default="{ row }">
              <div class="bar-cell">
                <span class="bar-num">{{ row['dim' + (i + 1)] ?? '-' }}</span>
                <div class="bar-track"><div class="bar-fill" :style="{ width: pct(row['dim' + (i + 1)]), background: barColor(row['dim' + (i + 1)]) }"></div></div>
              </div>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!hasTeacher" description="暂无教师评价数据" :image-size="70" />
      
    </div></div>

      <!-- 课程评价维度 -->
      <div class="section" v-if="hasCourse">
        <div class="section-title">课程评价维度均值</div>
        <div class="table-card">
      <el-table :data="data.courseSummary" border style="width: 100%" @header-dragend="onHeaderDragend">
          <el-table-column prop="courseName" label="课程" min-width="160" />
          <el-table-column prop="count" label="评价数" width="90" align="center" />
          <el-table-column v-for="(d, i) in courseDims" :key="i" :label="d" min-width="130" align="center">
            <template #default="{ row }">
              <div class="bar-cell">
                <span class="bar-num">{{ row['dim' + (i + 1)] ?? '-' }}</span>
                <div class="bar-track"><div class="bar-fill" :style="{ width: pct(row['dim' + (i + 1)]), background: barColor(row['dim' + (i + 1)]) }"></div></div>
              </div>
            </template>
          </el-table-column>
        </el-table>
      
    </div></div>

      <!-- 留言：仅被评教师可见，管理员只看总体评分 -->
      <div class="section" v-if="isTeacher">
        <div class="section-title">学生留言</div>
        <div v-if="data.comments?.length" class="comment-list">
          <div v-for="c in data.comments" :key="c.id" class="comment-item">
            <div class="comment-head">
              <el-tag size="small" :type="c.eval_type === 1 ? 'primary' : 'warning'">{{ c.eval_type === 1 ? '课程评价' : '教师评价' }}</el-tag>
              <span class="comment-who">{{ c.studentName }} · {{ c.courseName || c.teacherName }}</span>
              <span class="comment-time">{{ fmt(c.createTime) }}</span>
            </div>
            <div class="comment-body">{{ c.comment }}</div>
          </div>
        </div>
        <el-empty v-else description="暂无留言" :image-size="70" />
      </div>
    </div>
  </div>
</template>

<style scoped>





.suggest-card { background: #fff8ec; border: 1px solid #f5dab1; border-radius: 10px; padding: 14px 16px; margin-bottom: 20px; }
.suggest-title { font-weight: 600; color: #b88230; margin-bottom: 6px; }
.suggest-item { font-size: 13px; color: #6b5a3e; line-height: 1.7; }

.section { margin-bottom: 24px; }
.section-title { font-weight: 600; font-size: 15px; color: #1a1a1a; margin-bottom: 10px; padding-left: 10px; border-left: 3px solid #e60012; }

.bar-cell { display: flex; align-items: center; gap: 6px; }
.bar-num { font-size: 12px; color: #333; width: 30px; text-align: right; }
.bar-track { flex: 1; height: 8px; background: #f0f0f0; border-radius: 4px; overflow: hidden; }
.bar-fill { height: 100%; border-radius: 4px; }

.comment-list { display: flex; flex-direction: column; gap: 10px; }
.comment-item { background: #fff; border: 1px solid #f0f0f0; border-radius: 10px; padding: 12px 14px; }
.comment-head { display: flex; align-items: center; gap: 10px; margin-bottom: 6px; }
.comment-who { font-size: 13px; color: #333; }
.comment-time { font-size: 12px; color: #c0c4cc; margin-left: auto; }
.comment-body { font-size: 13px; color: #555; line-height: 1.7; }
</style>
