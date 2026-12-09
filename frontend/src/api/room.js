import request from '@/utils/request'

// 教室列表（可按关键字/类型/状态筛）
export const queryListApi = (params) => request.get('/rooms', { params })
// 可用教室（排课、班级下拉）
export const queryAvailableApi = () => request.get('/rooms/available')
export const queryInfoApi = (id) => request.get(`/rooms/${id}`)
export const addApi = (data) => request.post('/rooms', data)
export const updateApi = (data) => request.put('/rooms', data)
export const deleteApi = (id) => request.delete(`/rooms/${id}`)
