<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { init, use, type ECharts, type EChartsCoreOption } from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, AriaComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([BarChart, GridComponent, TooltipComponent, AriaComponent, CanvasRenderer])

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
    option: EChartsCoreOption | null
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
let chart: ECharts | null = null
let ro: ResizeObserver | null = null

function renderChart() {
  if (!props.option) {
    chart?.clear()
    return
  }
  if (!el.value || props.loading) return
  if (el.value.clientWidth === 0 && el.value.clientHeight === 0) return
  if (!chart) {
    chart = init(el.value, undefined, { renderer: 'canvas' })
  }
  const baseTooltip = {
    backgroundColor: 'rgba(255, 255, 255, 0.96)',
    borderColor: 'rgba(20, 21, 23, 0.08)',
    borderWidth: 1,
    padding: [10, 12],
    textStyle: {
      color: '#141517',
      fontSize: 12,
    },
    extraCssText:
      'border-radius: 12px; box-shadow: 0 10px 28px -6px rgba(15, 23, 42, 0.14); backdrop-filter: blur(8px);',
  }
  const userTooltip =
    typeof props.option === 'object' && props.option && 'tooltip' in props.option
      ? (props.option as Record<string, unknown>).tooltip
      : undefined
  chart.setOption(
    {
      aria: { enabled: true },
      animation: !window.matchMedia('(prefers-reduced-motion: reduce)').matches,
      animationDuration: 720,
      animationEasing: 'cubicOut',
      animationDurationUpdate: 480,
      animationEasingUpdate: 'cubicOut',
      animationDelay: (idx: number) => idx * 65,
      ...props.option,
      tooltip:
        userTooltip && typeof userTooltip === 'object'
          ? { ...baseTooltip, ...(userTooltip as Record<string, unknown>) }
          : baseTooltip,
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

watch(
  () => props.loading,
  async (isLoading, wasLoading) => {
    if (wasLoading && !isLoading) {
      await nextTick()
      if (chart) {
        chart.dispose()
        chart = null
      }
      renderChart()
      if (typeof ResizeObserver !== 'undefined' && el.value) {
        ro?.disconnect()
        ro = new ResizeObserver(() => chart?.resize())
        ro.observe(el.value)
      }
    }
  },
)

onUnmounted(() => {
  ro?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <section class="ui-card ui-card-interactive board-chart-card" :class="{ 'is-loading': loading }">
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

    <div v-if="loading" class="chart-skel" :style="{ height: `${height}px` }">
      <div class="ie-skeleton" style="height: 100%; width: 100%; border-radius: 14px" />
    </div>
    <div v-else ref="el" class="chart-canvas ie-refresh-enter" :style="{ height: `${height}px` }" />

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
  font-weight: 640;
  letter-spacing: -0.016em;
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
  font-size: 26px;
  font-weight: 680;
  letter-spacing: -0.032em;
  color: var(--ink);
  line-height: 1.1;
}

.chart-head-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.period-pill {
  white-space: nowrap;
  flex-shrink: 0;
  padding: 4px 11px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 560;
  color: var(--ink-secondary);
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  transition:
    background 0.18s var(--ease-smooth),
    color 0.18s var(--ease-smooth),
    border-color 0.18s var(--ease-smooth);
}

.board-chart-card:hover .period-pill {
  background: var(--obsidian);
  color: #ffffff;
  border-color: var(--obsidian);
}

.chart-canvas,
.chart-skel {
  width: 100%;
}

.chart-tiles {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  padding-top: 2px;
}

.chart-tile {
  background: #f8f9fa;
  border: 1px solid var(--border-hairline);
  border-radius: 13px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 3px;
  transition:
    transform 0.2s var(--ease-spring),
    background 0.18s var(--ease-smooth),
    border-color 0.18s var(--ease-smooth);
}

.chart-tile:hover {
  transform: translateY(-1.5px);
  background: #ffffff;
  border-color: var(--border-strong);
}

.tile-label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11.5px;
  color: var(--muted);
  font-weight: 540;
}

.tile-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  flex-shrink: 0;
}

.tile-val {
  font-size: 15px;
  font-weight: 660;
  color: var(--ink);
  letter-spacing: -0.02em;
}
</style>
