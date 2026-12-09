<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getEvaluableApi, getMyEvaluationsApi, submitEvaluationApi } from '@/api/me'

const loading = ref(false)
const items = ref([])
const mine = ref([])
const dialogVisible = ref(false)
const submitting = ref(false)

const form = reactive({
  evalType: 1,
  courseId: null,
  teacherId: null,
  title: '',
  dims: [5, 5, 5, 5, 5],
  comment: ''
})

const courseDims = ['教学内容', '教学方法', '课程安排', '教学效果', '总体满意度']
const teacherDims = ['教学态度', '教学能力', '课堂互动', '作业反馈', '总体满意度']
const dimLabels = computed(() => (form.evalType === 1 ? courseDims : teacherDims))

const load = async () => {
  loading.value = true
  try {
    const [evaluable, evaluations] = await Promise.all([getEvaluableApi(), getMyEvaluationsApi()])
    if (evaluable.code === 1) items.value = evaluable.data || []
    if (evaluations.code === 1) mine.value = evaluations.data || []
  } finally {
    loading.value = false
  }
}

const openRate = (item, type) => {
  form.evalType = type
  form.courseId = item.courseId
  form.teacherId = item.teacherId
  form.title = type === 1 ? `课程评价：${item.courseName}` : `教师评价：${item.teacherName}`
  form.dims = [5, 5, 5, 5, 5]
  form.comment = ''
  dialogVisible.value = true
}

const submit = async () => {
  submitting.value = true
  try {
    const res = await submitEvaluationApi({
      evalType: form.evalType,
      courseId: form.courseId,
      teacherId: form.teacherId,
      dim1: form.dims[0],
      dim2: form.dims[1],
      dim3: form.dims[2],
      dim4: form.dims[3],
      dim5: form.dims[4],
      comment: form.comment
    })
    if (res.code === 1) {
      ElMessage.success('评价已提交')
      dialogVisible.value = false
      load()
    } else {
      ElMessage.error(res.msg || '提交失败')
    }
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>教学评价</h2>
        <span class="page-subtitle">每门课程、每位任课教师各评一次，可重复提交覆盖</span>
      </div>
    </div>

    <div class="table-card">
      <el-table :data="items" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column prop="courseName" label="课程" min-width="180" />
      <el-table-column prop="teacherName" label="任课教师" width="130" />
      <el-table-column label="课程评价" width="140" align="center">
        <template #default="scope">
          <el-tag v-if="scope.row.courseRated" type="success" size="small">已评价</el-tag>
          <el-button v-else size="small" class="btn-edit" @click="openRate(scope.row, 1)">去评价</el-button>
        </template>
      </el-table-column>
      <el-table-column label="教师评价" width="140" align="center">
        <template #default="scope">
          <el-tag v-if="scope.row.teacherRated" type="success" size="small">已评价</el-tag>
          <el-button v-else size="small" class="btn-edit" @click="openRate(scope.row, 2)">去评价</el-button>
        </template>
      </el-table-column>
    </el-table>

    
    </div><h3 class="section">我提交过的评价</h3>
    <div class="table-card">
      <el-table :data="mine" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column label="类型" width="100" align="center">
        <template #default="scope">{{ scope.row.evalType === 1 ? '课程' : '教师' }}</template>
      </el-table-column>
      <el-table-column prop="courseName" label="课程" width="160">
        <template #default="scope">{{ scope.row.courseName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="teacherName" label="教师" width="120">
        <template #default="scope">{{ scope.row.teacherName || '-' }}</template>
      </el-table-column>
      <el-table-column label="评分" width="220">
        <template #default="scope">
          {{ [scope.row.dim1, scope.row.dim2, scope.row.dim3, scope.row.dim4, scope.row.dim5].join(' / ') }}
        </template>
      </el-table-column>
      <el-table-column prop="comment" label="评语" min-width="180" />
      <el-table-column prop="term" label="学期" width="100" />
    </el-table>

    
    </div><el-dialog v-model="dialogVisible" :title="form.title" width="520px">
      <div class="dim" v-for="(label, idx) in dimLabels" :key="label">
        <span class="dim-label">{{ label }}</span>
        <el-rate v-model="form.dims[idx]" />
      </div>
      <el-input
        v-model="form.comment"
        type="textarea"
        :rows="3"
        maxlength="200"
        show-word-limit
        placeholder="可补充文字评价（选填）"
        style="margin-top: 12px"
      />
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">提交评价</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>




.section { margin: 26px 0 12px; font-size: 15px; color: #1a1a1a; }
.dim { display: flex; align-items: center; justify-content: space-between; padding: 6px 0; }
.dim-label { font-size: 13px; color: #4b5563; }
</style>
