<script setup lang="ts" generic="T extends string | number">
import { computed } from 'vue'

export interface SegmentOption<V = string | number> {
  label: string
  value: V
}

const props = defineProps<{
  modelValue: T
  options: SegmentOption<T>[]
  disabled?: boolean
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: T): void
  (e: 'change', value: T): void
}>()

const activeIndex = computed(() =>
  Math.max(
    0,
    props.options.findIndex((o) => o.value === props.modelValue),
  ),
)

const thumbStyle = computed(() => {
  const count = Math.max(1, props.options.length)
  return {
    width: `calc((100% - 8px) / ${count})`,
    transform: `translateX(${activeIndex.value * 100}%)`,
  }
})

function pick(v: T) {
  if (props.disabled) return
  emit('update:modelValue', v)
  emit('change', v)
}
</script>

<template>
  <div class="bencho-seg" role="tablist" :class="{ 'is-disabled': disabled }">
    <div class="bencho-seg-thumb" :style="thumbStyle" aria-hidden="true" />
    <button
      v-for="opt in options"
      :key="String(opt.value)"
      type="button"
      role="tab"
      :aria-selected="modelValue === opt.value"
      class="bencho-seg-btn"
      :class="{ active: modelValue === opt.value }"
      :disabled="disabled"
      @click="pick(opt.value)"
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
  padding: 4px;
  border-radius: var(--radius-pill);
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  user-select: none;
}

.bencho-seg-thumb {
  position: absolute;
  top: 4px;
  left: 4px;
  bottom: 4px;
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  box-shadow:
    0 2px 6px rgba(15, 23, 42, 0.08),
    0 1px 2px rgba(15, 23, 42, 0.04);
  transition: transform 0.34s var(--ease-spring);
  pointer-events: none;
}

.bencho-seg-btn {
  position: relative;
  z-index: 1;
  height: 30px;
  padding: 0 14px;
  border-radius: var(--radius-pill);
  font-size: 13px;
  font-weight: 600;
  color: var(--muted);
  white-space: nowrap;
  transition:
    color 0.2s var(--ease-smooth),
    transform 0.14s var(--ease-spring);
}

.bencho-seg-btn:hover:not(.active):not(:disabled) {
  color: var(--ink);
}

.bencho-seg-btn:active:not(:disabled) {
  transform: scale(0.95);
}

.bencho-seg-btn.active {
  color: var(--accent);
}
</style>
