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
  const duration = 520
  const tick = (now: number) => {
    if (!start) start = now
    const t = Math.max(0, Math.min(1, (now - start) / duration))
    // cubicOut easing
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
        }, 550)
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
  <article
    class="board-kpi ui-card ui-card-interactive"
    :class="[`tone-${tone}`, { 'is-pulsing': pulse }]"
  >
    <div class="kpi-top">
      <span class="kpi-label">{{ label }}</span>
      <span v-if="icon" class="kpi-icon" :class="`icon-${tone}`">
        <component :is="icon" :size="18" weight="duotone" />
      </span>
    </div>

    <div v-if="loading" class="kpi-skel">
      <div class="ie-skeleton" style="height: 30px; width: 62%" />
      <div class="ie-skeleton" style="height: 14px; width: 45%; margin-top: 10px" />
    </div>
    <template v-else>
      <div class="kpi-value tabular-nums">{{ formattedValue }}</div>
      <div class="kpi-foot">
        <span v-if="sub" class="kpi-sub">{{ sub }}</span>
        <span v-if="badge" class="ui-pill" :class="`ui-pill-${tone === 'info' ? 'accent' : tone}`">
          {{ badge }}
        </span>
      </div>
    </template>
  </article>
</template>

<style scoped>
.board-kpi {
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  position: relative;
  overflow: hidden;
}

.board-kpi.is-pulsing {
  animation: ieDataPulse 0.55s var(--ease-smooth);
}

.kpi-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.kpi-label {
  font-size: 13px;
  font-weight: 550;
  color: var(--muted);
  letter-spacing: -0.01em;
}

.kpi-icon {
  width: 34px;
  height: 34px;
  border-radius: 11px;
  display: grid;
  place-items: center;
  flex-shrink: 0;
}

.icon-accent {
  background: var(--accent-soft);
  color: var(--accent);
}
.icon-success {
  background: var(--success-soft);
  color: var(--success);
}
.icon-warn {
  background: var(--warn-soft);
  color: var(--warn);
}
.icon-danger {
  background: var(--danger-soft);
  color: var(--danger);
}
.icon-info {
  background: var(--info-soft);
  color: var(--info);
}

.kpi-value {
  font-size: 28px;
  line-height: 1.15;
  font-weight: 750;
  letter-spacing: -0.03em;
  color: var(--ink);
}

.kpi-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.kpi-sub {
  font-size: 12.5px;
  color: var(--muted);
}

.kpi-skel {
  padding: 4px 0;
}
</style>
