<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { PhArrowClockwise } from '@phosphor-icons/vue'
import { get, normalizeError } from '../api/client'

const busy = ref(false)
const time = ref('')
const failure = ref('')
async function check() {
  busy.value = true
  try {
    const data = await get<{ serverTime: string }>('/health')
    time.value = new Date(data.serverTime).toLocaleString('zh-CN', { hour12: false })
    failure.value = ''
  } catch (e) {
    failure.value = normalizeError(e).message
    time.value = ''
  } finally {
    busy.value = false
  }
}
onMounted(check)
</script>

<template>
  <div class="service" aria-live="polite" :class="{ error: failure }">
    <span v-if="busy">正在连接服务…</span>
    <span v-else-if="failure">{{ failure }}</span>
    <span v-else :title="'服务器时间 ' + time">服务已连接</span>
    <button type="button" aria-label="重新检查服务" :disabled="busy" @click="check">
      <PhArrowClockwise :size="16" />
    </button>
  </div>
</template>

<style scoped>
.service {
  display: flex;
  align-items: center;
  font-size: 13px;
  gap: 4px;
}
.service::before {
  content: '';
  background: currentColor;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  margin-right: 4px;
}
.service:not(.error) {
  color: var(--accent);
}
.service button {
  display: grid;
  place-items: center;
  width: 40px;
  height: 44px;
}
</style>
