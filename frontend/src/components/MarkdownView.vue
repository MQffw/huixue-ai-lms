<script setup>
import { computed } from 'vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'

const props = defineProps({
  content: { type: String, default: '' }
})

// 流式输出时内容会不断变化，这里每次都重算：文本量小，开销可忽略
const html = computed(() => {
  const raw = marked.parse(props.content || '', { breaks: true, gfm: true, async: false })
  // 只保留安全标签，防止模型输出 <script>/onerror 之类
  return DOMPurify.sanitize(raw, {
    ALLOWED_TAGS: ['p', 'br', 'hr', 'strong', 'em', 'del', 'code', 'pre', 'blockquote',
      'ul', 'ol', 'li', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'table',
      'thead', 'tbody', 'tr', 'th', 'td', 'a', 'span'],
    ALLOWED_ATTR: ['href', 'title', 'colspan', 'rowspan', 'class'],
    ALLOWED_URI_REGEXP: /^(?:https?|mailto):/i
  })
})
</script>

<template>
  <div class="md" v-html="html"></div>
</template>

<style scoped>
.md { font-size: 14px; line-height: 1.75; color: var(--text-primary); word-break: break-word; }
.md :deep(p) { margin: 0 0 8px; }
.md :deep(p:last-child) { margin-bottom: 0; }
.md :deep(h1),
.md :deep(h2),
.md :deep(h3),
.md :deep(h4) { margin: 12px 0 8px; font-weight: 700; line-height: 1.4; }
.md :deep(h1) { font-size: 18px; }
.md :deep(h2) { font-size: 16px; }
.md :deep(h3),
.md :deep(h4) { font-size: 14px; }

.md :deep(ul),
.md :deep(ol) { margin: 4px 0 8px; padding-left: 20px; }
.md :deep(li) { margin: 2px 0; }

.md :deep(strong) { font-weight: 600; }
.md :deep(code) {
  background: rgba(0, 0, 0, 0.06); padding: 1px 5px; border-radius: 4px;
  font-size: 12.5px; font-family: ui-monospace, Menlo, Consolas, monospace;
}
.md :deep(pre) {
  background: #f6f7f9; padding: 10px 12px; border-radius: 8px; overflow-x: auto; margin: 8px 0;
}
.md :deep(pre code) { background: transparent; padding: 0; }

.md :deep(blockquote) {
  margin: 8px 0; padding: 6px 12px; border-left: 3px solid var(--brand-red, #e60012);
  background: rgba(230, 0, 18, 0.03); color: var(--text-secondary);
}

/* 表格：课表、成绩这类内容比列表清楚得多 */
.md :deep(table) {
  border-collapse: collapse; width: 100%; margin: 8px 0; font-size: 13px;
}
.md :deep(th),
.md :deep(td) {
  border: 1px solid #e6e8eb; padding: 6px 10px; text-align: left; vertical-align: top;
}
.md :deep(thead th) { background: #f5f7fa; font-weight: 600; color: var(--text-primary); }
.md :deep(tbody tr:nth-child(even)) { background: #fafbfc; }

.md :deep(hr) { border: 0; border-top: 1px solid #ebedf0; margin: 12px 0; }
.md :deep(a) { color: var(--brand-red, #e60012); text-decoration: none; }
</style>
