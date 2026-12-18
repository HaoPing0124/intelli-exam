<script setup lang="ts">
import { ref, watch } from 'vue'
import { privateImage } from '../api/questions'
const props = defineProps<{ id: string }>()
const src = ref(''),
  failed = ref(false),
  retry = ref(0)
watch(
  [() => props.id, retry],
  async ([id], _, cleanup) => {
    let active = true
    cleanup(() => {
      active = false
      if (src.value) URL.revokeObjectURL(src.value)
      src.value = ''
    })
    failed.value = false
    try {
      const url = await privateImage(id)
      if (active) src.value = url
      else URL.revokeObjectURL(url)
    } catch {
      if (active) failed.value = true
    }
  },
  { immediate: true },
)
</script>
<template>
  <img
    v-if="src"
    :src="src"
    alt="题目配图"
    style="max-width: 100%; max-height: 380px; object-fit: contain"
  />
  <button v-else-if="failed" type="button" class="link" @click="retry++">
    配图暂时无法加载，点击重试
  </button>
  <small v-else>正在加载配图…</small>
</template>
