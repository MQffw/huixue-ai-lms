import request from '@/utils/request'

// 教师课表（管理员查任意教师，教师只能查自己）
export const teacherTimetableApi = (teacherId, params) => request.get(`/schedules/teacher/${teacherId}`, { params })
// 教师端「我的课表」
export const myTimetableApi = (params) => request.get('/schedules/my', { params })
// 教师下拉
export const teachersApi = () => request.get('/schedules/teachers')
// 教师课时汇总（教师课表列表页）
export const teacherLoadsApi = (params) => request.get('/schedules/teacher-loads', { params })
// 学期列表
export const termsApi = () => request.get('/terms')
