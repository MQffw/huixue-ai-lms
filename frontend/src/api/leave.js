import request from '@/utils/request'

// 待我审批的请假
export const getPendingLeavesApi = () => request.get('/leaves/pending')

// 我审批过的请假
export const getHandledLeavesApi = () => request.get('/leaves/handled')

// 请假详情（含审批流水）
export const getLeaveDetailApi = (id) => request.get(`/leaves/${id}`)

// 审批：action 1 通过 / 2 驳回
export const approveLeaveApi = (id, action, remark) =>
  request.post(`/leaves/${id}/approve`, { action, remark })
