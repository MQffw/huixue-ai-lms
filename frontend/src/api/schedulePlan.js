import request from '@/utils/request'

// 资源体检：只算利用率，不排课
export const checkApi = (body) => request.post('/schedules/auto-plan/check', body)

// 试排预览：返回课表格子与指标，不写库
export const previewApi = (body) => request.post('/schedules/auto-plan/preview', body)

// 确认落库
export const applyApi = (body) => request.post('/schedules/auto-plan/apply', body)

// 学期列表复用 @/api/teacherTimetable 的 termsApi（同一后端 /terms 端点，勿重复封装）
export { termsApi } from '@/api/teacherTimetable'
