<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { applyLeaveApi, getMyLeaveDetailApi, getMyLeavesApi } from '@/api/me'
import LeaveChain from '@/components/LeaveChain.vue'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const formRef = ref()
const dialogVisible = ref(false)

// 进度抽屉
const drawer = ref(false)
const detail = ref(null)
const detailLoading = ref(false)

const typeMap = { 1: '事假', 2: '病假', 3: '其他' }

const form = reactive({
  leaveType: 1,
  range: [],
  reason: ''
})

const rules = {
  leaveType: [{ required: true, message: '请选择请假类型', trigger: 'change' }],
  range: [{ required: true, message: '请选择起止时间', trigger: 'change' }],
  reason: [{ required: true, message: '请填写请假事由', trigger: 'blur' }]
}

const load = async () => {
  loading.value = true
  try {
    const res = await getMyLeavesApi()
    if (res.code === 1) rows.value = res.data || []
  } finally {
    loading.value = false
  }
}

const openDetail = async (row) => {
  drawer.value = true
  detail.value = null
  detailLoading.value = true
  try {
    const res = await getMyLeaveDetailApi(row.id)
    if (res.code === 1) detail.value = res.data
    else ElMessage.error(res.msg || '加载失败')
  } finally {
    detailLoading.value = false
  }
}

const openApply = () => {
  form.leaveType = 1
  form.range = []
  form.reason = ''
  dialogVisible.value = true
}

const submit = async () => {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const res = await applyLeaveApi({
      leaveType: form.leaveType,
      startTime: form.range[0],
      endTime: form.range[1],
      reason: form.reason
    })
    if (res.code === 1) {
      ElMessage.success('已提交，等待审批')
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
        <h2><span class="title-accent"></span>请假申请</h2>
      </div>
      <div class="head-actions"><el-button type="primary" @click="openApply">+ 提交请假</el-button></div>
    </div>

    <div class="table-card">
      <el-table :data="rows" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
      <el-table-column label="类型" width="90" align="center">
        <template #default="scope">{{ typeMap[scope.row.leaveType] || '其他' }}</template>
      </el-table-column>
      <el-table-column label="起止时间" min-width="300">
        <template #default="scope">
          {{ String(scope.row.startTime).replace('T', ' ') }} 至 {{ String(scope.row.endTime).replace('T', ' ') }}
        </template>
      </el-table-column>
      <el-table-column prop="totalDays" label="天数" width="80" align="center" />
      <el-table-column prop="reason" label="事由" min-width="180" />
      <el-table-column label="状态" width="150" align="center">
        <template #default="scope">
          <el-tag
            size="small"
            :type="scope.row.status === 1 ? 'success' : scope.row.status === 2 ? 'danger' : 'warning'"
          >
            {{ scope.row.statusText }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="currentApproverName" label="当前审批人" width="120" align="center">
        <template #default="scope">{{ scope.row.currentApproverName || '-' }}</template>
      </el-table-column>
      <el-table-column label="提交时间" width="160">
        <template #default="scope">{{ String(scope.row.createTime).replace('T', ' ').slice(0, 16) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="110" align="center">
        <template #default="scope">
          <el-button size="small" class="btn-lookup" @click="openDetail(scope.row)">查看进度</el-button>
        </template>
      </el-table-column>
    </el-table>

    
    </div><div class="tip">
      审批规则：3 天以内由班主任终审；超过 3 天班主任通过后转学工主管审批。
    </div>

    <!-- 审批进度：流程图 + 审批过程 + 当前节点 -->
    <el-drawer v-model="drawer" title="审批进度" size="560px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="info-card">
            <div class="row"><span class="k">类型</span><span class="v">{{ typeMap[detail.leave.leaveType] || '其他' }}</span></div>
            <div class="row"><span class="k">起止</span><span class="v">{{ String(detail.leave.startTime).replace('T', ' ').slice(0, 16) }} 至 {{ String(detail.leave.endTime).replace('T', ' ').slice(0, 16) }}</span></div>
            <div class="row"><span class="k">天数</span><span class="v">{{ detail.leave.totalDays }} 天</span></div>
            <div class="row"><span class="k">事由</span><span class="v">{{ detail.leave.reason }}</span></div>
          </div>
          <LeaveChain :detail="detail" />
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="dialogVisible" title="提交请假" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="类型" prop="leaveType">
          <el-select v-model="form.leaveType" style="width: 100%">
            <el-option label="事假" :value="1" />
            <el-option label="病假" :value="2" />
            <el-option label="其他" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="起止时间" prop="range">
          <el-date-picker
            v-model="form.range"
            type="datetimerange"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="事由" prop="reason">
          <el-input v-model="form.reason" type="textarea" :rows="3" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>



.tip { margin-top: 12px; font-size: 12px; color: #8a8f99; }

.info-card { background: #f7f8fa; border-radius: 10px; padding: 14px 16px; margin-bottom: 20px; }
.info-card .row { display: flex; font-size: 13px; line-height: 2; }
.info-card .k { width: 52px; color: #8a8f99; flex: 0 0 auto; }
.info-card .v { color: #1a1a1a; }
</style>
