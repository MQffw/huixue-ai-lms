import request from '@/utils/request'

// 我的基本信息
export const getProfileApi = () => request.get('/me/profile')

// 我的成绩
export const getMyScoresApi = () => request.get('/me/scores')

// 我的考勤
export const getMyAttendanceApi = (start, end) =>
  request.get(`/me/attendance?start=${start || ''}&end=${end || ''}`)

// 我的课表
export const getMyScheduleApi = (begin, end) =>
  request.get(`/me/schedule?begin=${begin || ''}&end=${end || ''}`)

// 我的课表（周课表视图：按班级聚合，返回格子）
export const getMyTimetableApi = (params) => request.get('/schedules/student/my', { params })

// 我的请假
export const getMyLeavesApi = () => request.get('/me/leaves')

// 提交请假
export const applyLeaveApi = (data) => request.post('/me/leaves', data)

// 可评价的课程与教师
export const getEvaluableApi = () => request.get('/me/evaluable')

// 我提交过的评价
export const getMyEvaluationsApi = () => request.get('/me/evaluations')

// 提交评价
export const submitEvaluationApi = (data) => request.post('/me/evaluations', data)

// 我的请假详情（含审批链路）
export const getMyLeaveDetailApi = (id) => request.get(`/me/leaves/${id}`)

// 我的学业预警
export const getMyWarningsApi = () => request.get('/me/warnings')
