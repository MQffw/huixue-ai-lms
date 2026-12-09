import request from '@/utils/request'

// ===== 培养方案 =====
export const queryPageApi = (params) => request.get('/programs', { params })
export const queryAllApi = () => request.get('/programs/list')
export const queryInfoApi = (id) => request.get(`/programs/${id}`)
export const addApi = (program) => request.post('/programs', program)
export const updateApi = (program) => request.put('/programs', program)
export const deleteApi = (id) => request.delete(`/programs/${id}`)

// ===== 方案课程 =====
export const queryCoursesApi = (programId) => request.get(`/programs/${programId}/courses`)
export const addCourseApi = (programId, item) => request.post(`/programs/${programId}/courses`, item)
export const updateCourseApi = (programId, pcId, item) => request.put(`/programs/${programId}/courses/${pcId}`, item)
export const deleteCourseApi = (programId, pcId) => request.delete(`/programs/${programId}/courses/${pcId}`)

// ===== 班级绑定 =====
export const bindClazzApi = (clazzId, body) => request.post(`/clazzs/${clazzId}/bind-program`, body)

// ===== 学生端 =====
export const myProgramApi = () => request.get('/me/program')
