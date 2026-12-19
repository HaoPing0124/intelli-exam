<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  PhArrowsClockwise,
  PhChartBar,
  PhCheckCircle,
  PhLightbulb,
  PhSparkle,
  PhWarningCircle,
} from '@phosphor-icons/vue'
import type { EChartsOption } from 'echarts'
import { describeError } from '../../api/actions'
import { useCourses } from '../../api/courses'
import { learningReportApi, type AiLearningReportResponse } from '../../api/ai'
import BoardKpiCard from '../../components/BoardKpiCard.vue'
import BoardChartCard from '../../components/BoardChartCard.vue'

const { choices, courseId } = useCourses()
const busy = ref(false)
const error = ref('')
const result = ref<AiLearningReportResponse | null>(null)
const refreshKey = ref(0)

const metricList = computed(() => (result.value ? Object.values(result.value.metrics || {}) : []))

const numericChartOption = computed<EChartsOption>(() => {
  const items = metricList.value
    .map((m) => ({ label: m.label, val: Number(m.value), unit: m.unit }))
    .filter((m) => Number.isFinite(m.val))
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: 'rgba(15, 23, 42, 0.92)',
      borderWidth: 0,
      textStyle: { color: '#f8fafc', fontSize: 12 },
    },
    grid: { left: 16, right: 24, top: 18, bottom: 16, containLabel: true },
    xAxis: {
      type: 'category',
      data: items.map((i) => i.label),
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisTick: { show: false },
      axisLabel: { color: '#334155', fontSize: 12 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f1f5f9', type: 'dashed' } },
      axisLabel: { color: '#64748b', fontSize: 11 },
    },
    series: [
      {
        name: '真实统计值',
        type: 'bar',
        barMaxWidth: 40,
        itemStyle: {
          borderRadius: [10, 10, 2, 2],
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: '#0f766e' },
              { offset: 1, color: '#5eead4' },
            ],
          },
        },
        data: items.map((i) => i.val),
      },
    ],
  }
})

watch(courseId, () => {
  result.value = null
  error.value = ''
})

async function generate(refresh: boolean) {
  if (!courseId.value) return
  busy.value = true
  error.value = ''
  try {
    result.value = await learningReportApi.student(courseId.value, refresh)
    refreshKey.value += 1
  } catch (e) {
    error.value = describeError(e)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="ui-page">
    <header class="ui-hero-head">
      <div>
        <h1>个人 AI 学情诊断报告</h1>
        <p>所有成绩与掌握度指标均由服务端真实统计注入，杜绝模型编造数字</p>
      </div>
      <div class="head-controls">
        <select v-model="courseId" class="ui-select course-select" aria-label="选择课程">
          <option v-for="c in choices" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <button
          class="ui-btn ui-btn-primary ui-btn-pill"
          type="button"
          :disabled="busy || !courseId"
          @click="generate(false)"
        >
          <PhSparkle :size="16" :class="{ 'ie-spin': busy }" />
          {{ busy ? '生成中…' : '生成/查看报告' }}
        </button>
        <button
          v-if="result"
          class="ui-btn ui-btn-pill"
          type="button"
          :disabled="busy || !courseId"
          @click="generate(true)"
        >
          <PhArrowsClockwise :size="15" :class="{ 'ie-spin': busy }" />
          强制刷新
        </button>
      </div>
    </header>

    <div v-if="error" class="ui-banner ui-banner-danger" role="alert">
      <PhWarningCircle :size="18" />
      <span>{{ error }}</span>
    </div>

    <div v-if="busy && !result" class="skel-stack">
      <div class="ie-skeleton" style="height: 120px; border-radius: 20px" />
      <div class="kpi-grid">
        <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 108px; border-radius: 20px" />
      </div>
    </div>

    <div v-else-if="!result" class="ui-card empty-state">
      <div class="empty-icon"><PhSparkle :size="28" weight="duotone" /></div>
      <p>选择课程后点击“生成/查看报告”，即可基于已公布成绩与错题记录生成个性化复习建议。</p>
    </div>

    <div v-else :key="refreshKey" class="stack ie-stagger">
      <section class="ui-card summary-hero">
        <div class="summary-top">
          <div>
            <h2>{{ result.report.headline }}</h2>
            <p class="overview-text">{{ result.report.overview }}</p>
          </div>
          <div class="tag-row">
            <span v-if="result.insufficientSample" class="ui-pill ui-pill-warn">样本量不足（仅供参考）</span>
            <span class="ui-pill" :class="result.cached ? 'ui-pill-accent' : 'ui-pill-success'">
              {{ result.cached ? '命中缓存' : '实时生成' }}
            </span>
            <span class="ui-pill">{{ result.model }} · {{ result.templateVersion }}</span>
          </div>
        </div>
      </section>

      <div v-if="metricList.length" class="kpi-grid">
        <BoardKpiCard
          v-for="m in metricList"
          :key="m.id"
          :label="m.label"
          :value="m.value"
          :decimals="m.value.includes('.') ? 1 : 0"
          :suffix="m.unit ? ` ${m.unit}` : ''"
          :sub="`指标 ID: ${m.id}`"
          tone="accent"
          :loading="busy"
          :icon="PhChartBar"
        />
      </div>

      <BoardChartCard
        v-if="metricList.length"
        title="核心学习指标可视化"
        subtitle="服务端真实统计数据实时渲染"
        :option="numericChartOption"
        :height="220"
        :loading="busy"
      />

      <section v-if="result.report.findings?.length" class="ui-card">
        <header class="ui-card-head">
          <h2><PhCheckCircle :size="18" weight="duotone" />核心诊断发现</h2>
          <span class="ui-pill ui-pill-accent">{{ result.report.findings.length }} 项结论</span>
        </header>
        <div class="findings-grid">
          <article v-for="(f, idx) in result.report.findings" :key="idx" class="finding-card">
            <h4>{{ f.title }}</h4>
            <p>{{ f.detail }}</p>
            <div v-if="f.metricIds?.length" class="metric-refs">
              <span v-for="id in f.metricIds" :key="id" class="ui-pill">
                {{ result.metrics[id]?.label || id }}：{{ result.metrics[id]?.value ?? '' }}{{ result.metrics[id]?.unit ?? '' }}
              </span>
            </div>
          </article>
        </div>
      </section>

      <section v-if="result.report.recommendations?.length" class="ui-card">
        <header class="ui-card-head">
          <h2><PhLightbulb :size="18" weight="duotone" />后续巩固建议</h2>
        </header>
        <ol class="rec-list">
          <li v-for="(rec, i) in result.report.recommendations" :key="i">
            <span class="rec-idx">{{ i + 1 }}</span>
            <span>{{ rec }}</span>
          </li>
        </ol>
      </section>
    </div>
  </section>
</template>

<style scoped>
.head-controls {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}

.course-select {
  width: auto;
  min-width: 220px;
}

.stack,
.skel-stack {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.empty-state {
  text-align: center;
  padding: 52px 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 14px;
  color: var(--muted);
}

.empty-icon {
  width: 56px;
  height: 56px;
  border-radius: 18px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent);
}

.summary-hero {
  position: relative;
  overflow: hidden;
  border-top: 3px solid var(--accent);
}

.summary-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  flex-wrap: wrap;
}

.summary-top h2 {
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--ink);
}

.overview-text {
  margin-top: 8px;
  color: var(--ink-secondary);
  line-height: 1.7;
  max-width: 820px;
}

.tag-row {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: 14px;
}

.findings-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 14px;
}

.finding-card {
  padding: 16px 18px;
  border-radius: var(--radius-panel);
  background: var(--bg-subtle);
  border: 1px solid var(--border-hairline);
  transition: transform var(--dur-base) var(--ease-smooth), box-shadow var(--dur-base);
}

.finding-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-card);
}

.finding-card h4 {
  font-size: 15px;
  font-weight: 650;
  color: var(--ink);
  margin-bottom: 6px;
}

.finding-card p {
  font-size: 13.5px;
  color: var(--ink-secondary);
  line-height: 1.65;
}

.metric-refs {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.rec-list {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.rec-list li {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 12px 14px;
  border-radius: var(--radius-control);
  background: var(--bg-subtle);
  font-size: 14px;
  line-height: 1.6;
  color: var(--ink);
}

.rec-idx {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: var(--accent);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: inline-grid;
  place-items: center;
  flex-shrink: 0;
  margin-top: 1px;
}
</style>
