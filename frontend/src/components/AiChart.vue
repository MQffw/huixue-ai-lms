<script setup>
import { computed } from 'vue'
import Chart from './Chart.vue'

const props = defineProps({
  raw: { type: String, default: '' }
})

/**
 * 只接受这几种结构，任何一项不合格就拒绝渲染：
 * {"type":"bar|line|pie","title":"...","labels":[...],"values":[...],"unit":"人"}
 * 目的是宁可不出图，也不能把模型编的数字画上去。
 */
const parsed = computed(() => {
  let spec
  try {
    spec = JSON.parse((props.raw || '').trim())
  } catch (e) {
    return { error: '图表数据不是合法 JSON，已隐藏' }
  }
  const type = String(spec.type || '').toLowerCase()
  if (!['bar', 'line', 'pie'].includes(type)) {
    return { error: `不支持的图表类型「${spec.type || '空'}」，已隐藏` }
  }
  if (!Array.isArray(spec.labels) || !Array.isArray(spec.values)) {
    return { error: '图表缺少 labels / values，已隐藏' }
  }
  if (spec.labels.length !== spec.values.length) {
    return { error: 'labels 与 values 数量不一致，已隐藏' }
  }
  if (spec.labels.length === 0) {
    return { error: '图表没有数据点，已隐藏' }
  }
  if (spec.labels.length > 20) {
    return { error: '图表数据点超过 20 个，已隐藏' }
  }
  const values = spec.values.map(v => Number(v))
  if (values.some(v => !Number.isFinite(v))) {
    return { error: '图表数值里存在非数字，已隐藏' }
  }
  return {
    spec: {
      type,
      title: String(spec.title || ''),
      labels: spec.labels.map(String),
      values,
      unit: String(spec.unit || '')
    }
  }
})

const COLORS = ['#e60012', '#ff7a45', '#ffb400', '#3b82f6', '#14b8a6', '#8b5cf6']

const option = computed(() => {
  const s = parsed.value.spec
  if (!s) return {}
  const tooltip = { trigger: s.type === 'pie' ? 'item' : 'axis' }

  if (s.type === 'pie') {
    return {
      color: COLORS,
      tooltip: { trigger: 'item', formatter: `{b}：{c}${s.unit}（{d}%）` },
      legend: { bottom: 0, itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 11, color: '#6b7280' } },
      series: [{
        type: 'pie',
        radius: ['46%', '68%'],
        center: ['50%', '44%'],
        label: { formatter: '{b}\n{c}', fontSize: 11, color: '#6b7280', lineHeight: 15 },
        labelLine: { length: 8, length2: 6 },
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        data: s.labels.map((l, i) => ({ name: l, value: s.values[i] }))
      }]
    }
  }

  const isBar = s.type === 'bar'
  return {
    color: [COLORS[0]],
    tooltip: { ...tooltip, valueFormatter: v => `${v}${s.unit}` },
    grid: { left: 8, right: 16, top: 16, bottom: 4, containLabel: true },
    xAxis: {
      type: 'category',
      data: s.labels,
      axisLine: { lineStyle: { color: '#e5e7eb' } },
      axisTick: { show: false },
      axisLabel: { color: '#6b7280', fontSize: 11, interval: 0, rotate: s.labels.length > 6 ? 20 : 0 }
    },
    yAxis: {
      type: 'value',
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#6b7280', fontSize: 11 },
      splitLine: { lineStyle: { color: '#f1f3f5' } }
    },
    series: [{
      type: s.type,
      data: s.values,
      barWidth: isBar ? '46%' : undefined,
      smooth: !isBar,
      symbolSize: 5,
      itemStyle: isBar ? { borderRadius: [4, 4, 0, 0] } : { color: COLORS[0] },
      lineStyle: isBar ? undefined : { width: 2 },
      areaStyle: isBar ? undefined : {
        color: {
          type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
          colorStops: [{ offset: 0, color: 'rgba(230,0,18,0.18)' }, { offset: 1, color: 'rgba(230,0,18,0.01)' }]
        }
      }
    }]
  }
})
</script>

<template>
  <div v-if="parsed.spec" class="chart-card">
    <div class="chart-title" v-if="parsed.spec.title">{{ parsed.spec.title }}</div>
    <Chart :option="option" height="220px" />
  </div>
  <div v-else class="chart-fail">
    <el-icon><WarningFilled /></el-icon>
    <span>{{ parsed.error }}</span>
  </div>
</template>

<style scoped>
.chart-card {
  margin: 8px 0;
  padding: 10px 12px 4px;
  background: #fff;
  border: 1px solid #edeff2;
  border-radius: 10px;
  max-width: 520px;
}
.chart-title { font-size: 13px; font-weight: 600; color: var(--text-primary); margin-bottom: 2px; }
.chart-fail {
  display: flex; align-items: center; gap: 6px;
  margin: 8px 0; padding: 8px 12px;
  font-size: 12px; color: #b26a00;
  background: #fff8e6; border: 1px dashed #f0d9a8; border-radius: 8px;
}
</style>
