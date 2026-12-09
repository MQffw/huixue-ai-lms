/**
 * ECharts 统一视觉主题：调色板 + 坐标轴/网格/标题工厂
 * stats 大屏、报表页、首页概览图共用，保证全站图表风格一致
 */
export const PALETTE = ['#e60012', '#ff7a45', '#ffb400', '#3b82f6', '#14b8a6', '#8b5cf6']
export const C = { red: '#e60012', orange: '#ff7a45', yellow: '#ffb400', blue: '#3b82f6', teal: '#14b8a6', purple: '#8b5cf6' }
export const TEXT = '#1f2937'
export const MUTED = '#6b7280'
export const LINE = '#f1f3f5'

/** 通用网格 */
export const grid = (extra = {}) => ({ left: 10, right: 20, top: 34, bottom: 6, containLabel: true, ...extra })

/** 类目轴（x 或 y 由调用方放入 xAxis/yAxis） */
export const catAxis = (data, extra = {}) => ({
  type: 'category',
  data,
  axisLine: { lineStyle: { color: '#e5e7eb' } },
  axisTick: { show: false },
  axisLabel: { color: MUTED, fontSize: 11 },
  ...extra
})

/** 数值轴 */
export const valAxis = (extra = {}) => ({
  type: 'value',
  axisLine: { show: false },
  axisTick: { show: false },
  axisLabel: { color: MUTED, fontSize: 11 },
  splitLine: { lineStyle: { color: LINE } },
  ...extra
})

/** 卡片内小标题 */
export const chartTitle = (text) => ({ text, left: 0, top: 0, textStyle: { fontSize: 13, fontWeight: 600, color: TEXT } })

/** 横向/纵向参考线（及格线/软上限），如 markLineValue(60, '及格 60') */
export const markLineValue = (value, label, color = C.orange, horizontal = true) => ({
  silent: true,
  symbol: 'none',
  lineStyle: { color, type: 'dashed' },
  data: [horizontal
    ? { yAxis: value, label: { formatter: label, fontSize: 10, color } }
    : { xAxis: value, label: { formatter: label, fontSize: 10, color, position: 'end' } }]
})
