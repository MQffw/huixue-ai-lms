import request from '@/utils/request'

// 数据看板：一次拿全部主题，前端切 tab 不再请求
export const dashboardApi = (params) => request.get('/stats/dashboard', { params })
