import request from '@/utils/request'
import { getLoginUser } from '@/utils/auth'

// ===== 统计报表（管理员首页） =====

//统计各个职位员工的人数
export const queryEmpJobDataApi = () => request.get(`/report/empJobData`)

//统计每一个班级的人数
export const queryStudentCountDataApi = () => request.get(`/report/studentCountData`)

// ===== 学情分析报告 =====

// 生成报告
export const generateReportApi = (reportType, targetId) => request.post('/reports/generate', { reportType, targetId })

// 报告列表
export const listReportsApi = (reportType) => request.get(`/reports${reportType ? `?reportType=${reportType}` : ''}`)

// 报告详情
export const reportDetailApi = (id) => request.get(`/reports/${id}`)

// 导出 docx（blob 下载，绕过 request 拦截器）
export const downloadReportApi = async (id, filename) => {
  const loginUser = getLoginUser() || {}
  const res = await fetch(`/api/reports/${id}/export`, { headers: { token: loginUser.token || '' } })
  if (!res.ok) throw new Error('导出失败')
  const blob = await res.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename || '报告.docx'
  a.click()
  URL.revokeObjectURL(url)
}
