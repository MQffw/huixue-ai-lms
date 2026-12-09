/**
 * Element Plus 表格列宽拖拽的统一修正（配合 el-table 的 @header-dragend 使用）。
 *
 * 背景：EP 的 fit 模式靠「弹性列」（只设 min-width、没有 width 的列）吸收剩余空间。
 * 用户一拖列宽，EP 就把该列写成固定 px 宽（column.width = 新宽度）；
 * 若它恰好是唯一的弹性列，弹性列消失 → 表格缩回各列宽度之和，右侧出现空白，
 * 而且表头与表体是两张独立的 <table>，重排不一致时列和内容就会错位。
 *
 * 处理：把拖拽结果记成「最小宽度」，并清掉固定宽度让该列继续承担弹性职责。
 * 这样拖动变宽时严格按拖拽宽度生效，拖动变窄时也不会让表格缩水、右侧留白。
 *
 * 用法：
 *   import { onHeaderDragend } from '@/utils/elTable'
 *   <el-table border @header-dragend="onHeaderDragend">
 */
export function onHeaderDragend(newWidth, oldWidth, column) {
  if (!column || !newWidth) return
  column.width = undefined
  column.minWidth = Math.max(80, Math.round(newWidth))
}
