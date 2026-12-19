<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { EChartsOption } from 'echarts'

const props = withDefaults(
  defineProps<{
    title: string
    subtitle?: string
    option: EChartsOption
    height?: number
    loading?: boolean
    emptyText?: string
    empty?: boolean
  }>(),
  {
    subtitle: '',
    height: 250,
    loading: false,
    emptyText: '暂无可视化数据',
    empty: false,
  },
)

const el = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null
let ro: ResizeObserver | null = null

function renderChart() {
  if (!el.value || props.empty || props.loading) return
  if (typeof window === 'undefined' || !el.value.clientWidth) return
  if (!chart) {
    chart = echarts.init(el.value)
  }
  chart.setOption(
    {
      animation: true,
      animationDuration: 720,
      animationDurationUpdate: 480,
      animationEasing: 'cubicOut',
      animationEasingUpdate: 'cubicInOut',
      ...props.option,
    },
    true,
  )
}

onMounted(() => {
  renderChart()
  if (typeof ResizeObserver !== 'undefined' && el.value) {
    ro = new ResizeObserver(() => {
      if (chart) chart.resize()
      else renderChart()
    })
    ro.observe(el.value)
  }
})

watch(
  () => [props.option, props.loading, props.empty],
  () => {
    setTimeout(renderChart, 20)
  },
  { deep: true },
)

onUnmounted(() => {
  ro?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <section class="ui-card board-chart-card">
    <header class="ui-card-head">
      <div>
        <h2>{{ title }}</h2>
        <p v-if="subtitle" class="chart-sub">{{ subtitle }}</p>
      </div>
      <slot name="action" />
    </header>

    <div v-if="loading" class="chart-skel" :style="{ height: `${height}px` }">
      <div class="ie-skeleton" style="width: 100%; height: 100%; border-radius: 14px" />
    </div>
    <div v-else-if="empty" class="chart-empty" :style="{ height: `${height}px` }">
      {{ emptyText }}
    </div>
    <div v-else ref="el" class="chart-canvas" :style="{ height: `${height}px` }" />
  </section>
</template>

<style scoped>
.board-chart-card {
  display: flex;
  flex-direction: column;
}

.chart-sub {
  margin-top: 3px;
  font-size: 12.5px;
  color: var(--muted);
}

.chart-canvas {
  width: 100%;
}

.chart-empty {
  display: grid;
  place-items: center;
  border-radius: var(--radius-panel);
  background: var(--bg-subtle);
  color: var(--muted);
  font-size: 13.5px;
}
</style>
