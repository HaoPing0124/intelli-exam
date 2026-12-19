<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'

export interface ChartStatTile {
  label: string
  value: string
  color?: string
}

const props = withDefaults(
  defineProps<{
    title: string
    subtitle?: string
    headline?: string
    delta?: string
    deltaTone?: 'success' | 'danger' | 'accent' | 'warn'
    period?: string
    option: echarts.EChartsCoreOption | null
    height?: number
    loading?: boolean
    tiles?: ChartStatTile[]
  }>(),
  {
    subtitle: '',
    headline: '',
    delta: '',
    deltaTone: 'success',
    period: '',
    height: 230,
    loading: false,
    tiles: () => [],
  },
)

const el = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null
let ro: ResizeObserver | null = null

function renderChart() {
  if (!el.value || !props.option) return
  if (el.value.clientWidth === 0 && el.value.clientHeight === 0) return
  if (!chart) {
    chart = echarts.init(el.value)
  }
  chart.setOption(
    {
      animation: true,
      animationDuration: 680,
      animationEasing: 'cubicOut',
      ...props.option,
    },
    true,
  )
}

onMounted(() => {
  renderChart()
  if (typeof ResizeObserver !== 'undefined' && el.value) {
    ro = new ResizeObserver(() => chart?.resize())
    ro.observe(el.value)
  }
})

watch(
  () => props.option,
  () => {
    renderChart()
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
    <header class="chart-head">
      <div class="chart-head-left">
        <div class="chart-title-row">
          <h3>{{ title }}</h3>
          <p v-if="subtitle" class="chart-sub">{{ subtitle }}</p>
        </div>
        <div v-if="headline" class="chart-headline-row">
          <strong class="chart-headline tabular-nums">{{ headline }}</strong>
          <span v-if="delta" class="ui-pill" :class="`ui-pill-${deltaTone}`">{{ delta }}</span>
        </div>
      </div>
      <div class="chart-head-right">
        <span v-if="period" class="period-pill">{{ period }}</span>
        <slot name="action" />
      </div>
    </header>

    <div v-if="loading" class="ie-skeleton" :style="{ height: `${height}px` }" />
    <div v-else ref="el" class="chart-canvas" :style="{ height: `${height}px` }" />

    <div v-if="tiles && tiles.length" class="chart-tiles">
      <div v-for="t in tiles" :key="t.label" class="chart-tile">
        <div class="tile-label">
          <span v-if="t.color" class="tile-dot" :style="{ background: t.color }" />
          <span>{{ t.label }}</span>
        </div>
        <strong class="tile-val tabular-nums">{{ t.value }}</strong>
      </div>
    </div>
  </section>
</template>

<style scoped>
.board-chart-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.chart-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.chart-head-left {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.chart-title-row h3 {
  font-size: 14.5px;
  font-weight: 650;
  letter-spacing: -0.015em;
  color: var(--ink);
  margin: 0;
}

.chart-sub {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.chart-headline-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.chart-headline {
  font-size: 24px;
  font-weight: 750;
  letter-spacing: -0.03em;
  color: var(--ink);
  line-height: 1.1;
}

.chart-head-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.period-pill {
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--ink-secondary);
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
}

.chart-canvas {
  width: 100%;
}

/* BoardUI bottom stat tiles */
.chart-tiles {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  padding-top: 4px;
}

.chart-tile {
  background: #fafafa;
  border: 1px solid var(--border-hairline);
  border-radius: 10px;
  padding: 9px 11px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.tile-label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  color: var(--muted);
  font-weight: 550;
}

.tile-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  flex-shrink: 0;
}

.tile-val {
  font-size: 15px;
  font-weight: 700;
  color: var(--ink);
  letter-spacing: -0.02em;
}
</style>
