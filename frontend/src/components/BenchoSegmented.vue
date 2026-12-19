<script setup lang="ts">
import { computed } from 'vue'

export interface SegmentedOption {
  value: string | number
  label: string
}

const props = defineProps<{
  modelValue: string | number
  options: SegmentedOption[]
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: string | number): void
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
    width: `calc((100% - 6px) / ${count})`,
    transform: `translateX(${activeIndex.value * 100}%)`,
  }
})
</script>

<template>
  <div class="bencho-seg" role="tablist">
    <div class="bencho-seg-thumb" :style="thumbStyle" aria-hidden="true" />
    <button
      v-for="opt in options"
      :key="String(opt.value)"
      type="button"
      role="tab"
      class="bencho-seg-btn"
      :class="{ active: opt.value === modelValue }"
      :aria-selected="opt.value === modelValue"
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
  padding: 3px;
  border-radius: 999px;
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  user-select: none;
}

.bencho-seg-thumb {
  position: absolute;
  top: 3px;
  left: 3px;
  bottom: 3px;
  border-radius: 999px;
  background: var(--bg-surface);
  box-shadow:
    0 1px 3px rgba(15, 23, 42, 0.08),
    0 1px 1px rgba(15, 23, 42, 0.04);
  transition: transform 0.28s var(--ease-spring);
  pointer-events: none;
}

.bencho-seg-btn {
  position: relative;
  z-index: 1;
  border: 0;
  background: transparent;
  padding: 5px 14px;
  font-size: 12.2px;
  font-weight: 560;
  color: var(--muted);
  border-radius: 999px;
  white-space: nowrap;
  cursor: pointer;
  transition:
    color 0.18s var(--ease-smooth),
    transform 0.16s var(--ease-spring);
}

.bencho-seg-btn:hover {
  color: var(--ink);
}

.bencho-seg-btn:active {
  transform: scale(0.95);
}

.bencho-seg-btn.active {
  color: var(--ink);
  font-weight: 620;
}
</style>
