/**
 * 日期时间显示格式化（后端 LocalDateTime 序列化为 "yyyy-MM-ddTHH:mm:ss"）
 */
/** "2026-12-04T15:30:00" → "2026-12-04" */
export function fmtDate(t) {
  return t ? String(t).replace('T', ' ').slice(0, 10) : '-'
}

/** "2026-12-04T15:30:00" → "2026-12-04 15:30" */
export function fmtDateTime(t) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : '-'
}
