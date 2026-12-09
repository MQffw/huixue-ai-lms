<script setup>
import { onBeforeUnmount, onMounted, ref, watch, nextTick } from 'vue'
import * as echarts from 'echarts'

const props = defineProps({
  option: { type: Object, required: true },
  height: { type: String, default: '300px' }
})

const el = ref(null)
let chart = null

const render = () => {
  if (!el.value) return
  if (!chart) chart = echarts.init(el.value)
  chart.setOption(props.option, true)
  chart.resize()
}

const onResize = () => chart && chart.resize()

onMounted(() => {
  render()
  window.addEventListener('resize', onResize)
})

watch(() => props.option, () => nextTick(render), { deep: true })

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  if (chart) {
    chart.dispose()
    chart = null
  }
})
</script>

<template>
  <div ref="el" class="chart-box" :style="{ height }"></div>
</template>

<style scoped>
.chart-box { width: 100%; }
</style>
