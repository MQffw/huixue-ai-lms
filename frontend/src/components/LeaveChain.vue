<script setup>
import { computed } from 'vue'

/**
 * 请假审批链路展示：流程图 + 当前节点 + 审批过程时间线。
 * 审批链路上的任何人（学生本人、班主任、学工主管、管理员）看到的是同一份数据。
 */
const props = defineProps({
  detail: { type: Object, default: null }
})

const chain = computed(() => props.detail?.chain || [])
const leave = computed(() => props.detail?.leave || null)

/** 结束节点由前端拼出，让流程图闭环 */
const nodes = computed(() => {
  const list = [...chain.value]
  const finished = props.detail?.finished
  const rejected = leave.value && leave.value.status === 2
  list.push({
    level: 3,
    title: '结束',
    status: finished ? (rejected ? 'rejected' : 'done') : 'waiting',
    statusText: finished ? (rejected ? '已驳回' : '已通过') : '进行中',
    approverName: '',
    approverRole: '',
    time: rejected || finished ? leave.value?.approveTime : null
  })
  return list
})

/** el-steps 的当前进度索引 */
const activeStep = computed(() => {
  const idx = nodes.value.findIndex(n => n.status === 'current')
  if (idx >= 0) return idx
  if (props.detail?.finished) return nodes.value.length
  return 0
})

const mapStatus = (s) => ({
  done: 'success',
  current: 'process',
  waiting: 'wait',
  rejected: 'error',
  skipped: 'wait'
}[s] || 'wait')

const stepDesc = (n) => {
  if (n.status === 'skipped') return n.statusText
  const who = n.approverName || ''
  // 已完成显示处理时间；未完成显示"未开始/待审批"，让链路上的人一眼看出进度
  const tail = n.time ? fmtTime(n.time).slice(5, 16) : (n.status === 'current' ? '待审批' : '未开始')
  return [who, tail].filter(Boolean).join(' · ')
}

const dotType = (s) => ({
  done: 'success',
  current: 'primary',
  waiting: 'info',
  rejected: 'danger',
  skipped: 'info'
}[s] || 'info')

const tagType = (s) => ({
  done: 'success',
  current: 'warning',
  rejected: 'danger',
  skipped: 'info',
  waiting: 'info'
}[s] || 'info')

/** 时间线只展示「已发生 / 正在发生」的节点，未开始的放在步骤条里就够 */
const timelineNodes = computed(() =>
  nodes.value.filter(n => n.status === 'done' || n.status === 'rejected' || n.status === 'current')
)

const fmtTime = (t) => (t ? String(t).replace('T', ' ').slice(0, 16) : '')

const bannerClass = computed(() => {
  const s = leave.value?.status
  if (s === 1) return 'ok'
  if (s === 2) return 'danger'
  return 'pending'
})

const leaveStatusTag = computed(() => {
  const s = leave.value?.status
  return s === 1 ? 'success' : s === 2 ? 'danger' : 'warning'
})
</script>

<template>
  <div v-if="detail" class="leave-chain">
    <!-- 当前节点提示 -->
    <div class="banner" :class="bannerClass">
      <span class="dot"></span>
      <span class="txt">{{ detail.currentNode }}</span>
      <span class="pill" :class="'st-' + (leave?.status === 1 ? 'done' : leave?.status === 2 ? 'rejected' : 'current')">
        {{ leave?.statusText }}
      </span>
    </div>

    <!-- 流程图 -->
    <el-steps :active="activeStep" align-center class="steps">
      <el-step
        v-for="(n, i) in nodes"
        :key="i"
        :title="n.title"
        :status="mapStatus(n.status)"
        :description="stepDesc(n)"
      />
    </el-steps>

    <el-divider content-position="left">审批过程</el-divider>

    <!-- 审批过程时间线 -->
    <el-timeline class="timeline">
      <el-timeline-item
        v-for="(n, i) in timelineNodes"
        :key="i"
        :timestamp="fmtTime(n.time)"
        placement="top"
        :type="dotType(n.status)"
        :hollow="n.status === 'current'"
      >
        <div class="tl-head">
          <strong>{{ n.title }}</strong>
          <span class="pill" :class="'st-' + n.status">{{ n.statusText }}</span>
        </div>
        <div v-if="n.approverName || n.approverNo" class="tl-meta">
          <span>{{ n.approverRole }}：{{ n.approverName }}</span>
          <span v-if="n.approverNo" class="no">{{ n.approverNo }}</span>
        </div>
        <div v-if="n.remark" class="tl-remark">
          {{ n.level === 0 ? '事由' : '意见' }}：{{ n.remark }}
        </div>
      </el-timeline-item>
    </el-timeline>

    <div v-if="!timelineNodes.length" class="empty">暂无审批记录</div>
  </div>
  <el-empty v-else description="加载中…" />
</template>

<style scoped>
.leave-chain { padding: 4px 2px 8px; }

.banner {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  border-radius: 10px;
  margin-bottom: 22px;
  font-size: 14px;
}
.banner.pending { background: #fdf6ec; color: #b88230; }
.banner.ok { background: #f0f9eb; color: #529b2e; }
.banner.danger { background: #fef0f0; color: #c45656; }
.banner .dot {
  width: 8px; height: 8px; border-radius: 50%;
  background: currentColor; flex: 0 0 auto;
  box-shadow: 0 0 0 4px rgba(0, 0, 0, 0.04);
}
.banner .txt { flex: 1; }
.banner .pill { flex: 0 0 auto; }

.steps { margin: 6px 0 4px; }
.steps :deep(.el-step__title) { font-size: 13px; }
.steps :deep(.el-step__description) { font-size: 11px; line-height: 1.5; padding: 0 2px; }
.steps :deep(.el-step__icon.is-text) { font-size: 12px; }

.timeline { padding-left: 2px; }
.tl-head { display: flex; align-items: center; gap: 8px; margin-bottom: 4px; }
.tl-head .pill { flex: 0 0 auto; }
.tl-head strong { font-size: 14px; color: #1a1a1a; }
.tl-meta { font-size: 12px; color: #8a8f99; display: flex; gap: 10px; }
.tl-meta .no { font-family: monospace; }
.tl-remark {
  margin-top: 6px;
  font-size: 13px;
  color: #4a4f59;
  background: #f7f8fa;
  padding: 6px 10px;
  border-radius: 6px;
  line-height: 1.6;
}
.empty { text-align: center; color: #b0b4bb; font-size: 13px; padding: 12px 0; }

/* 状态徽标：不依赖组件库主题色，保证任何主题下都清晰可读 */
.pill {
  display: inline-block;
  font-size: 12px;
  line-height: 20px;
  padding: 0 9px;
  border-radius: 10px;
  white-space: nowrap;
  border: 1px solid transparent;
}
.pill.st-done { background: #edf8e8; color: #3f8a1f; border-color: #b7e0a4; }
.pill.st-current { background: #fff6e6; color: #a86b12; border-color: #f3d19e; }
.pill.st-rejected { background: #fdeeee; color: #b83b3b; border-color: #f3bcbc; }
.pill.st-waiting,
.pill.st-skipped { background: #f4f4f5; color: #7a7f88; border-color: #e3e4e8; }
</style>
