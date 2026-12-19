<script setup lang="ts">
import { computed, onUnmounted, ref, watch, type Component } from 'vue'

const props = withDefaults(
  defineProps<{
    label: string
    value: number | string
    decimals?: number
    suffix?: string
    sub?: string
    badge?: string
    tone?: 'accent' | 'success' | 'warn' | 'danger' | 'info'
    loading?: boolean
    icon?: Component
  }>(),
  {
    decimals: 0,
    suffix: '',
    sub: '',
    badge: '',
    tone: 'accent',
    loading: false,
  },
)

const numericTarget = computed(() => {
  if (typeof props.value === 'number') return Number.isFinite(props.value) ? props.value : null
  const parsed = Number(props.value)
  return Number.isFinite(parsed) && props.value.trim() !== '' ? parsed : null
})

const displayNum = ref<number>(numericTarget.value ?? 0)
const pulse = ref(false)
let rafId = 0

function animateTo(target: number) {
  if (rafId) cancelAnimationFrame(rafId)
  if (typeof window === 'undefined' || typeof performance === 'undefined') {
    displayNum.value = target
    return
  }
  const from = displayNum.value
  if (Math.abs(target - from) < 1e-9) {
    displayNum.value = target
    return
  }
  let start = 0
  const duration = 480
  const tick = (now: number) => {
    if (!start) start = now
    const t = Math.max(0, Math.min(1, (now - start) / duration))
    const eased = 1 - Math.pow(1 - t, 3)
    displayNum.value = from + (target - from) * eased
    if (t < 1) {
      rafId = requestAnimationFrame(tick)
    } else {
      displayNum.value = target
      rafId = 0
    }
  }
  rafId = requestAnimationFrame(tick)
}

watch(
  numericTarget,
  (next, prev) => {
    if (next !== null) {
      animateTo(next)
      if (prev !== undefined && prev !== next) {
        pulse.value = true
        setTimeout(() => {
          pulse.value = false
        }, 500)
      }
    }
  },
  { immediate: true },
)

onUnmounted(() => {
  if (rafId) cancelAnimationFrame(rafId)
})

const formattedValue = computed(() => {
  if (numericTarget.value === null) return String(props.value)
  const fixed =
    props.decimals > 0
      ? displayNum.value.toFixed(props.decimals)
      : Math.round(displayNum.value).toLocaleString('en-US')
  return props.suffix ? `${fixed}${props.suffix}` : fixed
})
</script>

<template>
  <article class="board-kpi ui-card ui-card-interactive" :class="{ 'is-pulsing': pulse }">
    <div class="kpi-top">
      <div class="kpi-head-left">
        <span v-if="icon" class="kpi-icon">
          <component :is="icon" :size="16" weight="duotone" />
        </span>
        <span class="kpi-label">{{ label }}</span>
      </div>
      <span v-if="badge" class="ui-pill" :class="`ui-pill-${tone === 'info' ? 'accent' : tone}`">
        {{ badge }}
      </span>
    </div>

    <div v-if="loading" class="kpi-skel">
      <div class="ie-skeleton" style="height: 28px; width: 58%" />
      <div class="ie-skeleton" style="height: 13px; width: 42%; margin-top: 8px" />
    </div>
    <template v-else>
      <div class="kpi-value tabular-nums">{{ formattedValue }}</div>
      <div v-if="sub" class="kpi-sub">{{ sub }}</div>
    </template>
  </article>
</template>

<style scoped>
.board-kpi {
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  position: relative;
}

.board-kpi.is-pulsing {
  animation: ieDataPulse 0.5s var(--ease-smooth);
}

.kpi-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.kpi-head-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

/* BoardUI signature neutral icon tile */
.kpi-icon {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  color: var(--ink-secondary);
}

.kpi-label {
  font-size: 13px;
  font-weight: 550;
  color: var(--muted);
  letter-spacing: -0.01em;
}

.kpi-value {
  font-size: 26px;
  line-height: 1.15;
  font-weight: 750;
  letter-spacing: -0.032em;
  color: var(--ink);
  margin-top: 2px;
}

.kpi-sub {
  font-size: 12px;
  color: var(--muted);
}

.kpi-skel {
  padding: 2px 0;
}
</style>
