import request from '@/utils/request'

// 评教分析数据
export const analysisApi = () => request.get('/evaluations/analysis')
