<script setup lang="ts">
import DOMPurify from 'dompurify'
import { computed } from 'vue'
const props = defineProps<{ html: string }>()
const content = computed(() =>
  DOMPurify.sanitize(props.html || '', {
    ALLOWED_TAGS: [
      'p',
      'b',
      'i',
      'u',
      's',
      'strong',
      'em',
      'blockquote',
      'ol',
      'ul',
      'li',
      'br',
      'pre',
      'code',
      'h2',
      'h3',
      'h4',
      'sup',
      'sub',
      'span',
      'hr',
    ],
    ALLOWED_ATTR: [],
    ALLOW_DATA_ATTR: false,
  }),
)
</script>
<template>
  <!-- eslint-disable-next-line vue/no-v-html -->
  <div class="rich" v-html="content"></div>
</template>
<style>
.rich,
.tiptap {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  line-height: 1.85;
}
.rich pre,
.tiptap pre {
  padding: 14px;
  overflow: auto;
  border-radius: 8px;
  background: #132e44;
  color: #d9f4ee;
  white-space: pre-wrap;
}
.rich p + p {
  margin-top: 6px;
}
</style>
