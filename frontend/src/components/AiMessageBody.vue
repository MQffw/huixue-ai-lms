<script setup>
import { computed } from 'vue'
import MarkdownView from './MarkdownView.vue'
import AiChart from './AiChart.vue'

const props = defineProps({
  content: { type: String, default: '' }
})

/**
 * 把回答拆成「Markdown 文本」与「```chart 图表块」两类片段。
 * 未闭合的代码块（流式输出中）留在文本里，等本次输出完成再变成图。
 */
const parts = computed(() => {
  const text = props.content || ''
  const re = /```chart[ \t]*\r?\n([\s\S]*?)```/g
  const out = []
  let last = 0
  let m
  while ((m = re.exec(text)) !== null) {
    if (m.index > last) {
      out.push({ type: 'md', text: text.slice(last, m.index) })
    }
    out.push({ type: 'chart', raw: m[1] })
    last = m.index + m[0].length
  }
  if (last < text.length) {
    out.push({ type: 'md', text: text.slice(last) })
  }
  return out.length ? out : [{ type: 'md', text }]
})
</script>

<template>
  <template v-for="(p, i) in parts" :key="i">
    <MarkdownView v-if="p.type === 'md'" :content="p.text" />
    <AiChart v-else :raw="p.raw" />
  </template>
</template>
