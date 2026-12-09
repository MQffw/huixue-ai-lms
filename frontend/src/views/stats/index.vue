<script setup>
import { computed, onMounted, ref } from 'vue'
import { dashboardApi } from '@/api/stats'
import { termsApi } from '@/api/teacherTimetable'
import Chart from '@/components/Chart.vue'
import { C, grid, catAxis, valAxis, MUTED, LINE } from '@/utils/echarts-theme'

// ===== 统一视觉（来自 utils/echarts-theme.js）=====

// ===== 数据 =====
const terms = ref([])
const termId = ref(null)
const data = ref(null)
const loading = ref(false)

const load = async () => {
  loading.value = true
  try {
    const r = await dashboardApi({ termId: termId.value || undefined })
    if (r.code) data.value = r.data
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  const t = await termsApi().catch(() => null)
  if (t && t.code) {
    terms.value = t.data || []
    const cur = terms.value.find(x => x.isCurrent === 1) || terms.value[0]
    termId.value = cur ? cur.id : null
  }
  await load()
})

// ===== 总览 =====
const kpi = computed(() => data.value?.overview?.kpi || {})
const kpiCards = computed(() => {
  const k = kpi.value
  return [
    { label: '在校学生', value: k.studentCount ?? '-', unit: '人' },
    { label: '班级', value: k.clazzCount ?? '-', unit: '个' },
    { label: '教师', value: k.teacherCount ?? '-', unit: '人' },
    { label: '已排课', value: k.scheduledPairs ?? '-', unit: '门次', sub: `共 ${k.courseCount ?? '-'} 门课程` },
    {
      label: '成绩及格率',
      value: k.passRate == null ? '-' : Math.round(k.passRate * 100) + '%',
      unit: '',
      tone: k.passRate != null && k.passRate < 0.7 ? 'warn' : 'ok'
    },
    { label: '待处理预警', value: k.warningStudents ?? '-', unit: '人', tone: k.warningStudents > 0 ? 'warn' : 'ok' }
  ]
})

// ===== 图表（按数据密度与决策价值精选 6 张）=====

// 整学期开课节奏（排课 920 行聚合，教学节奏一图看全）
const weekSessionsOption = computed(() => {
  const rows = data.value?.overview?.weekSessions || []
  return {
    color: [C.blue],
    tooltip: { trigger: 'axis' },
    grid: grid({ bottom: 2 }),
    xAxis: catAxis(rows.map(r => `第${r.week}周`), { axisLabel: { color: MUTED, fontSize: 10, interval: 1 } }),
    yAxis: valAxis(),
    series: [{
      type: 'line',
      smooth: true,
      symbol: 'circle',
      symbolSize: 5,
      data: rows.map(r => r.cnt),
      lineStyle: { width: 2, color: C.blue },
      itemStyle: { color: C.blue },
      areaStyle: {
        color: {
          type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
          colorStops: [{ offset: 0, color: 'rgba(59,130,246,0.22)' }, { offset: 1, color: 'rgba(59,130,246,0.02)' }]
        }
      }
    }]
  }
})

// ===== 排课运行 =====
const teacherTopOption = computed(() => {
  const rows = data.value?.schedule?.teacherTop || []
  const limit = data.value?.schedule?.workloadLimit || 12
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: v => v + ' 节/周' },
    grid: grid(),
    xAxis: valAxis({ max: Math.max(limit + 4, ...rows.map(r => r.slots), 12) }),
    yAxis: catAxis(rows.map(r => r.name), { inverse: true }),
    series: [{
      type: 'bar',
      barWidth: 12,
      data: rows.map(r => ({ value: r.slots, itemStyle: { color: r.over ? C.red : C.blue, borderRadius: [0, 4, 4, 0] } })),
      label: { show: true, position: 'right', fontSize: 11, color: MUTED, formatter: '{c}' },
      markLine: {
        silent: true,
        symbol: 'none',
        lineStyle: { color: C.orange, type: 'dashed' },
        data: [{ xAxis: limit, label: { formatter: `软上限 ${limit}`, fontSize: 10, color: C.orange, position: 'end' } }]
      }
    }]
  }
})

const heatOption = computed(() => {
  const rows = data.value?.schedule?.heat || []
  const days = ['周一', '周二', '周三', '周四', '周五']
  const slots = ['一二节', '三四节', '五六节', '七八节']
  const hourIdx = { 8: 0, 10: 1, 14: 2, 16: 3 }
  const pts = rows
    .filter(r => hourIdx[r.hour] !== undefined && r.day < 5)
    .map(r => [r.day, hourIdx[r.hour], r.value ?? r.cnt])
  const max = Math.max(1, ...pts.map(p => p[2]))
  return {
    tooltip: { formatter: p => `${days[p.value[0]]} ${slots[p.value[1]]}<br/>占用 ${p.value[2]} 格` },
    grid: grid({ top: 12, bottom: 40 }),
    xAxis: catAxis(days, { splitArea: { show: true } }),
    yAxis: catAxis(slots, { splitArea: { show: true } }),
    visualMap: {
      min: 0, max, calculable: true, orient: 'horizontal', left: 'center', bottom: 0,
      itemWidth: 10, itemHeight: 70, textStyle: { fontSize: 10, color: MUTED },
      inRange: { color: ['#fff5f5', '#ffc9c9', C.red] }
    },
    series: [{
      type: 'heatmap',
      data: pts,
      label: { show: true, fontSize: 10, color: '#fff' },
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 3 }
    }]
  }
})

// ===== 学业质量 =====
const bandsOption = computed(() => {
  const rows = data.value?.score?.bands || []
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: v => v + ' 人次' },
    grid: grid(),
    xAxis: catAxis(rows.map(r => r.name)),
    yAxis: valAxis(),
    series: [{
      type: 'bar',
      barWidth: '46%',
      data: rows.map((r, i) => ({
        value: r.value,
        itemStyle: { color: i === 0 ? C.red : C.blue, borderRadius: [4, 4, 0, 0] }
      })),
      label: { show: true, position: 'top', fontSize: 11, color: MUTED }
    }]
  }
})

const clazzAvgOption = computed(() => {
  const rows = data.value?.score?.clazzAvg || []
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: v => v + ' 分' },
    grid: grid({ bottom: 24 }),
    xAxis: catAxis(rows.map(r => r.name), { axisLabel: { color: MUTED, fontSize: 10, interval: 0, rotate: 20 } }),
    yAxis: valAxis({ max: 100 }),
    series: [{
      type: 'bar',
      barWidth: '46%',
      data: rows.map(r => ({
        value: r.value,
        itemStyle: { color: Number(r.value) < 60 ? C.red : C.blue, borderRadius: [4, 4, 0, 0] }
      })),
      label: { show: true, position: 'top', fontSize: 11, color: MUTED },
      markLine: {
        silent: true,
        symbol: 'none',
        lineStyle: { color: C.orange, type: 'dashed' },
        data: [{ yAxis: 60, label: { formatter: '及格 60', fontSize: 10, color: C.orange } }]
      }
    }]
  }
})

// ===== 平台使用 =====
const activeHourOption = computed(() => {
  const rows = data.value?.platform?.activeHours || []
  const days = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']
  const hours = Array.from({ length: 24 }, (_, i) => i)
  const pts = rows.map(r => [r.day, r.hour, r.value])
  const max = Math.max(1, ...pts.map(p => p[2]))
  return {
    tooltip: { formatter: p => `${days[p.value[0]]} ${p.value[1]}:00<br/>操作 ${p.value[2]} 次` },
    grid: grid({ left: 10, right: 20, top: 12, bottom: 42 }),
    xAxis: catAxis(days, { splitArea: { show: true } }),
    yAxis: catAxis(hours.map(h => h + '时'), { axisLabel: { color: MUTED, fontSize: 10, interval: 1 } }),
    visualMap: {
      min: 0, max, calculable: true, orient: 'horizontal', left: 'center', bottom: 0,
      itemWidth: 10, itemHeight: 70, textStyle: { fontSize: 10, color: MUTED },
      inRange: { color: ['#f5f8ff', '#c7dbff', C.blue] }
    },
    series: [{
      type: 'heatmap',
      data: pts,
      itemStyle: { borderColor: '#fff', borderWidth: 1, borderRadius: 2 }
    }]
  }
})
</script>

<template>
  <div class="dash" v-loading="loading">
    <div class="page-header-bar">
      <div class="page-title-group">
        <h2><span class="title-accent"></span>教务数据看板
          <span class="dash-term" v-if="data?.term">{{ data.term.name }}</span>
        </h2>
      </div>
      <div class="head-actions">
        <el-select v-model="termId" size="small" style="width: 160px" @change="load">
          <el-option v-for="t in terms" :key="t.id" :label="t.name" :value="t.id" />
        </el-select>
      </div>
    </div>

    <div class="kpi-row">
      <div class="kpi" v-for="(c, i) in kpiCards" :key="i" :class="c.tone">
        <div class="kpi-val">{{ c.value }}<span class="kpi-unit">{{ c.unit }}</span></div>
        <div class="kpi-label">{{ c.label }}</div>
        <div class="kpi-sub" v-if="c.sub">{{ c.sub }}</div>
      </div>
    </div>

    <div class="grid">
      <div class="card">
        <div class="card-title">整学期开课节奏<span class="card-sub">按教学周统计课次</span></div>
        <Chart :option="weekSessionsOption" height="300px" />
      </div>
      <div class="card">
        <div class="card-title">教师周课时 TOP10<span class="card-sub">超过软上限标红</span></div>
        <Chart :option="teacherTopOption" height="300px" />
      </div>
      <div class="card">
        <div class="card-title">上课时段热力<span class="card-sub">看哪几天哪几节最挤、哪块还空着</span></div>
        <Chart :option="heatOption" height="320px" />
      </div>
      <div class="card">
        <div class="card-title">用户活跃时段<span class="card-sub">星期 × 小时的操作次数</span></div>
        <Chart :option="activeHourOption" height="320px" />
      </div>
      <div class="card">
        <div class="card-title">成绩分数段分布<span class="card-sub">不及格标红</span></div>
        <Chart :option="bandsOption" height="300px" />
      </div>
      <div class="card">
        <div class="card-title">班级平均分<span class="card-sub">虚线为及格线 60</span></div>
        <Chart :option="clazzAvgOption" height="300px" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.dash {
  display: flex; flex-direction: column; gap: 14px;
  height: 100%; overflow-y: auto; padding: 24px 32px; box-sizing: border-box;
}
.dash-term { font-size: 13px; font-weight: 500; color: var(--text-tertiary); margin-left: 2px; }

.kpi-row { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 12px; }
@media (max-width: 1280px) { .kpi-row { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
.kpi {
  background: #fff; border: 1px solid rgba(0,0,0,.05); border-radius: 12px; padding: 14px 16px;
  box-shadow: 0 2px 10px rgba(0,0,0,.03); position: relative; overflow: hidden;
}
.kpi::before { content: ''; position: absolute; left: 0; top: 14px; width: 3px; height: 26px; border-radius: 2px; background: var(--brand-red); }
.kpi.warn::before { background: var(--brand-red); }
.kpi.ok::before { background: #14b8a6; }
.kpi-val { font-size: 24px; font-weight: 700; color: var(--text-primary); line-height: 1.2; padding-left: 8px; }
.kpi-unit { font-size: 12px; font-weight: 500; color: var(--text-tertiary); margin-left: 3px; }
.kpi-label { font-size: 12px; color: var(--text-secondary); margin-top: 4px; padding-left: 8px; }
.kpi-sub { font-size: 11px; color: var(--text-tertiary); margin-top: 2px; padding-left: 8px; }

.grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.grid .wide { grid-column: span 2; }
@media (max-width: 1100px) {
  .grid { grid-template-columns: minmax(0, 1fr); }
  .grid .wide { grid-column: span 1; }
}

.card {
  background: #fff; border: 1px solid rgba(0,0,0,.05); border-radius: 12px; padding: 16px 18px 12px;
  box-shadow: 0 2px 10px rgba(0,0,0,.03); min-width: 0;
}
.card-title { font-size: 13px; font-weight: 600; color: var(--text-primary); display: flex; align-items: baseline; gap: 8px; margin-bottom: 6px; }
.card-sub { font-size: 11px; font-weight: 400; color: var(--text-tertiary); }
</style>
