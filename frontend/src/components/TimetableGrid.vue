<script setup>
import { computed } from 'vue'

const props = defineProps({
  // 后端 groupCells 产出的「一格一条」：{ courseName, teacherName, roomName, dayIdx, startHm, weekLabel }
  cells: { type: Array, default: () => [] },
  showTeacher: { type: Boolean, default: true }
})

const WEEK_DAYS = ['星期一', '星期二', '星期三', '星期四', '星期五', '星期六', '星期日']
const SLOTS = [
  { name: '第一二节', time: '08:00-09:40', hour: 8, text: '01-02' },
  { name: '第三四节', time: '10:00-11:40', hour: 10, text: '03-04' },
  { name: '第五六节', time: '14:00-15:40', hour: 14, text: '05-06' },
  { name: '第七八节', time: '16:00-17:40', hour: 16, text: '07-08' }
]

const slotIdxOf = (hm) => {
  const h = Number(String(hm || '').split(':')[0])
  return SLOTS.findIndex(s => s.hour === h)
}

const grid = computed(() => {
  const map = {}
  for (const c of props.cells || []) {
    const si = slotIdxOf(c.startHm)
    if (si < 0) continue
    const key = `${c.dayIdx}-${si}`
    ;(map[key] || (map[key] = [])).push(c)
  }
  return map
})

const at = (day, si) => grid.value[`${day}-${si}`] || []

// "第 3-17 周(单)" → "3-17(周)(单)"
const fmtWeek = (label) => (label || '').replace(/^第\s*/, '').replace(/\s*周/, '(周)').replace(/\s+/g, '')
const slotText = (c) => {
  const si = slotIdxOf(c.startHm)
  return si >= 0 ? SLOTS[si].text : ''
}
</script>

<template>
  <table class="tt">
    <thead>
      <tr>
        <th class="corner">节次</th>
        <th v-for="(d, i) in WEEK_DAYS" :key="i" :class="{ weekend: i > 4 }">{{ d }}</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="(s, si) in SLOTS" :key="si">
        <td class="slot">
          <div class="slot-name">{{ s.name }}</div>
          <div class="slot-time">{{ s.time }}</div>
        </td>
        <td v-for="(d, di) in WEEK_DAYS" :key="di" :class="{ weekend: di > 4 }">
          <div v-for="(c, ci) in at(di, si)" :key="ci" class="entry">
            <div class="c-name">{{ c.courseName }}</div>
            <div class="c-teacher" v-if="showTeacher && c.teacherName">{{ c.teacherName }}</div>
            <div class="c-week">{{ fmtWeek(c.weekLabel) }}({{ slotText(c) }}节)</div>
            <div class="c-room">{{ c.roomName || '教室待定' }}</div>
          </div>
        </td>
      </tr>
    </tbody>
  </table>
</template>

<style scoped>
.tt {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 12px;
  background: #fff;
}
.tt th,
.tt td {
  border: 1px solid #e6e8eb;
  vertical-align: top;
  overflow-wrap: anywhere;
  word-break: break-word;
}

/* 表头：浅灰底 + 蓝字，和主流教务系统一致 */
.tt thead th {
  background: #f5f7fa;
  color: #1a73e8;
  font-weight: 600;
  font-size: 13px;
  padding: 10px 4px;
  text-align: center;
}
.tt th.corner { width: 104px; color: #909399; font-weight: 500; }
.tt th.weekend { color: #b8bcc4; background: #f7f8fa; }

/* 节次列 */
.tt td.slot {
  background: #f5f7fa;
  text-align: center;
  padding: 14px 6px;
}
.slot-name { font-size: 13px; font-weight: 600; color: #1a73e8; line-height: 1.4; }
.slot-time { font-size: 12px; color: #909399; margin-top: 6px; }

/* 课程格 */
.tt tbody td { height: 104px; padding: 6px 5px; }
.tt td.weekend { background: #fafbfc; }

.entry {
  text-align: center;
  padding: 4px 2px;
}
.entry + .entry {
  margin-top: 6px;
  padding-top: 8px;
  border-top: 1px dashed #dcdfe6;
}
.c-name { font-size: 13px; font-weight: 600; color: #303133; line-height: 1.4; }
.c-teacher { font-size: 12px; color: #606266; margin-top: 3px; }
.c-week { font-size: 12px; color: #1a73e8; margin-top: 3px; }
.c-room { font-size: 12px; color: #909399; margin-top: 3px; }

@media print {
  .tt th, .tt td { border-color: #999; }
  .tt thead th { background: #eee !important; -webkit-print-color-adjust: exact; }
}
</style>
