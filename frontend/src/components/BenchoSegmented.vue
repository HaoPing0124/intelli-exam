<script setup lang="ts">
import { computed } from 'vue'

export interface SegmentedOption {
  label: string
  value: string | number
}

const props = defineProps<{
  modelValue: string | number
  options: SegmentedOption[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: string | number): void
}>()

const activeIndex = computed(() => {
  const idx = props.options.findIndex((o) => o.value === props.modelValue)
  return idx >= 0 ? idx : 0
})

const thumbStyle = computed(() => {
  const count = Math.max(1, props.options.length)
  const pct = 100 / count
  return {
    width: `calc(${pct}% - 3px)`,
    transform: `translateX(${activeIndex.value * 100}%)`,
  }
})
</script>

<template>
  <div class="bencho-seg" role="tablist">
    <div class="bencho-thumb" :style="thumbStyle" aria-hidden="true" />
    <button
      v-for="opt in options"
      :key="String(opt.value)"
      type="button"
      role="tab"
      class="bencho-item"
      :aria-selected="opt.value === modelValue"
      :class="{ active: opt.value === modelValue }"
      @click="emit('update:modelValue', opt.value)"
    >
      {{ opt.label }}
    </button>
  </div>
</template>

<style scoped>
.bencho-seg {
  position: relative;
  display: inline-grid;
  grid-auto-flow: column;
  grid-auto-columns: 1fr;
  align-items: center;
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  border-radius: 10px;
  padding: 3px;
  user-select: none;
}

.bencho-thumb {
  position: absolute;
  top: 3px;
  left: 3px;
  bottom: 3px;
  border-radius: 7px;
  background: var(--bg-surface);
  box-shadow:
    0 1px 2px rgba(9, 9, 11, 0.08),
    0 2px 6px rgba(9, 9, 11, 0.04);
  transition: transform 0.3s var(--ease-spring);
  pointer-events: none;
}

.bencho-item {
  position: relative;
  z-index: 1;
  height: 28px;
  padding: 0 13px;
  border-radius: 7px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--muted);
  white-space: nowrap;
  transition:
    color 0.18s var(--ease-smooth),
    transform 0.14s var(--ease-spring);
}

.bencho-item:hover {
  color: var(--ink);
}

.bencho-item:active {
  transform: scale(0.95);
}

.bencho-item.active {
  color: var(--ink);
}
</style>
