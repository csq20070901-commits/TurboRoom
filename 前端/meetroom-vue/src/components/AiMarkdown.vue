<template><div class="ai-markdown" v-html="html"></div></template>

<script setup>
import { computed } from 'vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'

const props = defineProps({ content: { type: String, default: '' } })
// 模型输出视为不可信文本；只允许排版，不允许脚本、图片或任意 HTML。
const html = computed(() => DOMPurify.sanitize(marked.parse(props.content, { breaks: true, gfm: true }), {
  ALLOWED_TAGS: ['p', 'br', 'strong', 'em', 'del', 'ul', 'ol', 'li', 'blockquote', 'pre', 'code', 'h1', 'h2', 'h3', 'h4', 'table', 'thead', 'tbody', 'tr', 'th', 'td', 'hr'],
  ALLOWED_ATTR: []
}))
</script>

<style scoped>
.ai-markdown{line-height:1.8;overflow-wrap:anywhere;overflow-x:auto;max-width:100%}
.ai-markdown :deep(p){white-space:normal;margin:0 0 .8em}
.ai-markdown :deep(p:last-child){margin-bottom:0}
.ai-markdown :deep(h1),.ai-markdown :deep(h2),.ai-markdown :deep(h3){font-size:1.1em;line-height:1.5;margin:1em 0 .5em}
.ai-markdown :deep(ul),.ai-markdown :deep(ol){padding-left:1.6em;margin:.5em 0}
.ai-markdown :deep(pre){padding:12px;background:#f0f4f1;border-radius:8px;white-space:pre;overflow:auto}
.ai-markdown :deep(code){font-family:monospace;background:#f0f4f1}
.ai-markdown :deep(blockquote){margin:10px 0;padding-left:12px;border-left:3px solid #6ba58c;color:#52665b}
.ai-markdown :deep(table){border-collapse:collapse;min-width:100%;font-size:.9em}
.ai-markdown :deep(th),.ai-markdown :deep(td){padding:7px 10px;border:1px solid #dce4de;text-align:left}
</style>
