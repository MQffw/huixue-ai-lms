import request from '@/utils/request'

// 预警列表（教师/管理员，status 可选：0未处理 1已处理 2已忽略）
export const listWarningsApi = (status) => request.get(`/warnings${status != null && status !== '' ? `?status=${status}` : ''}`)

// 手动扫描
export const scanWarningsApi = () => request.post('/warnings/scan')

// 处理预警：status 1已处理 2已忽略
export const handleWarningApi = (id, status, remark) => request.post(`/warnings/${id}/handle`, { status, remark })
