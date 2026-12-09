import request from '@/utils/request'

// 模型注册表
export const listModelsApi = () => request.get('/ai/models')

// 新增/更新模型（按 type 判断）
export const saveModelApi = (data) => request.post('/ai/models', data)

// 删除模型
export const deleteModelApi = (type) => request.delete(`/ai/models/${type}`)
