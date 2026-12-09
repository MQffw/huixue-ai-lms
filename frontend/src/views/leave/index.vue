<script setup>
import { onHeaderDragend } from '@/utils/elTable'
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveLeaveApi,
  getHandledLeavesApi,
  getLeaveDetailApi,
  getPendingLeavesApi
} from '@/api/leave'
import LeaveChain from '@/components/LeaveChain.vue'

const loading = ref(false)
const tab = ref('pending')
const pending = ref([])
const handled = ref([])

// 详情抽屉
const drawer = ref(false)
const detail = ref(null)
const detailLoading = ref(false)
const acting = ref(false)

const typeMap = { 1: '事假', 2: '病假', 3: '其他' }
const fmt = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '-')

const load = async () => {
  loading.value = true
  try {
    const [p, h] = await Promise.all([getPendingLeavesApi(), getHandledLeavesApi()])
    if (p.code === 1) pending.value = p.data || []
    if (h.code === 1) handled.value = h.data || []
  } finally {
    loading.value = false
  }
}

const openDetail = async (row) => {
  drawer.value = true
  detail.value = null
  detailLoading.value = true
  try {
    const res = await getLeaveDetailApi(row.id)
    if (res.code === 1) {
      detail.value = res.data
    } else {
      ElMessage.error(res.msg || '加载失败')
    }
  } finally {
    detailLoading.value = false
  }
}

const refreshDetail = async () => {
  if (!detail.value?.leave) return
  const res = await getLeaveDetailApi(detail.value.leave.id)
  if (res.code === 1) detail.value = res.data
}

const act = async (row, action) => {
  const label = action === 1 ? '通过' : '驳回'
  try {
    const { value } = await ElMessageBox.prompt(`请输入${label}意见（可留空）`, `${label}请假`, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputPlaceholder: action === 1 ? '如：同意，注意补课' : '如：事由不充分'
    })
    const res = await approveLeaveApi(row.id, action, value)
    if (res.code === 1) {
      ElMessage.success(`已${label}`)
      load()
      refreshDetail()
    } else {
      ElMessage.error(res.msg || '操作失败')
    }
  } catch (e) {
    // 取消或接口报错（拦截器已提示）
  }
}

const approveInDrawer = async (action) => {
  if (!detail.value?.leave) return
  const row = detail.value.leave
  acting.value = true
  try {
    await act(row, action)
  } finally {
    acting.value = false
  }
}

const canAct = computed(() => detail.value && detail.value.canApprove)

onMounted(load)
</script>

<template>
  <div class="page-container">
        <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>请假审批</h2>
        <span class="page-subtitle">3 天以内由班主任终审；超过 3 天班主任通过后转学工主管，链路上所有人都能看到进度</span>
      </div>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="待我审批" name="pending">
        <div class="table-card">
      <el-table :data="pending" v-loading="loading" border style="width: 100%" @header-dragend="onHeaderDragend">
          <el-table-column prop="studentName" label="学生" width="100" />
          <el-table-column prop="studentNo" label="学号" width="130" />
          <el-table-column prop="clazzName" label="班级" width="150" />
          <el-table-column label="类型" width="80" align="center">
            <template #default="scope">{{ typeMap[scope.row.leaveType] }}</template>
          </el-table-column>
          <el-table-column label="起止时间" min-width="280">
            <template #default="scope">
              {{ fmt(scope.row.startTime) }} 至 {{ fmt(scope.row.endTime) }}
            </template>
          </el-table-column>
          <el-table-column prop="totalDays" label="天数" width="70" align="center" />
          <el-table-column prop="reason" label="事由" min-width="150" show-overflow-tooltip />
          <el-table-column label="当前节点" width="140" align="center">
            <template #default="scope">
              <el-tag size="small" :type="scope.row.currentLevel === 2 ? 'warning' : 'primary'">
                {{ scope.row.statusText }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="220" align="center">
            <template #default="scope">
              <el-button size="small" class="btn-lookup" @click="openDetail(scope.row)">链路</el-button>
              <el-button size="small" type="success" @click="act(scope.row, 1)">通过</el-button>
              <el-button size="small" type="danger" @click="act(scope.row, 2)">驳回</el-button>
            </template>
          </el-table-column>
        </el-table>
      
    </div></el-tab-pane>

      <el-tab-pane label="我已审批" name="handled">
        <div class="table-card">
      <el-table :data="handled" border style="width: 100%" @header-dragend="onHeaderDragend">
          <el-table-column prop="studentName" label="学生" width="100" />
          <el-table-column prop="clazzName" label="班级" width="150" />
          <el-table-column label="类型" width="80" align="center">
            <template #default="scope">{{ typeMap[scope.row.leaveType] }}</template>
          </el-table-column>
          <el-table-column prop="totalDays" label="天数" width="70" align="center" />
          <el-table-column prop="reason" label="事由" min-width="150" show-overflow-tooltip />
          <el-table-column label="最终状态" width="130" align="center">
            <template #default="scope">
              <el-tag
                size="small"
                :type="scope.row.status === 1 ? 'success' : scope.row.status === 2 ? 'danger' : 'warning'"
              >
                {{ scope.row.statusText }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" align="center">
            <template #default="scope">
              <el-button size="small" class="btn-lookup" @click="openDetail(scope.row)">查看链路</el-button>
            </template>
          </el-table-column>
        </el-table>
      
    </div></el-tab-pane>
    </el-tabs>

    <!-- 审批链路抽屉 -->
    <el-drawer v-model="drawer" title="请假审批链路" size="560px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="info-card">
            <div class="row">
              <span class="k">学生</span>
              <span class="v">{{ detail.leave.studentName }}（{{ detail.leave.studentNo }}）</span>
            </div>
            <div class="row">
              <span class="k">班级</span>
              <span class="v">{{ detail.leave.clazzName }}</span>
            </div>
            <div class="row">
              <span class="k">类型</span>
              <span class="v">{{ typeMap[detail.leave.leaveType] || '其他' }}</span>
            </div>
            <div class="row">
              <span class="k">起止</span>
              <span class="v">{{ fmt(detail.leave.startTime) }} 至 {{ fmt(detail.leave.endTime) }}（{{ detail.leave.totalDays }} 天）</span>
            </div>
          </div>

          <LeaveChain :detail="detail" />

          <div v-if="canAct" class="drawer-actions">
            <el-button type="danger" plain :loading="acting" @click="approveInDrawer(2)">驳回</el-button>
            <el-button type="success" :loading="acting" @click="approveInDrawer(1)">
              {{ detail.leave.currentLevel === 1 && Number(detail.leave.totalDays) > 3 ? '通过并转学工主管' : '通过' }}
            </el-button>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>





/* 空数据时表格卡片也要撑满页面，而不是只剩表头一行 */
.el-tabs { flex: 1; display: flex; flex-direction: column; }
:deep(.el-tabs__content) { flex: 1; }
:deep(.el-tab-pane) { height: 100%; }
.table-card { height: 100%; }
/* 空态提示区拉高，视觉上填满卡片 */
.table-card :deep(.el-table__empty-block) { min-height: 56vh; }

.info-card {
  background: #f7f8fa;
  border-radius: 10px;
  padding: 14px 16px;
  margin-bottom: 20px;
}
.info-card .row { display: flex; font-size: 13px; line-height: 2; }
.info-card .k { width: 56px; color: #8a8f99; flex: 0 0 auto; }
.info-card .v { color: #1a1a1a; }

.drawer-actions {
  position: sticky;
  bottom: 0;
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 0 4px;
  background: #fff;
  border-top: 1px solid #f0f1f3;
  margin-top: 8px;
}
</style>
