<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  PhSparkle,
  PhArrowsClockwise,
  PhArrowUpRight,
  PhChartBar,
  PhCheckCircle,
  PhLightbulb,
  PhWarningCircle,
  PhBookOpen,
} from '@phosphor-icons/vue'
import { useCourses } from '../../api/courses'
import { learningReportApi, type AiLearningReportResponse } from '../../api/ai'
import { describeError } from '../../api/actions'
import BoardChartCard from '../../components/BoardChartCard.vue'

const { choices, courseId } = useCourses()
const loading = ref(false)
const error = ref('')
const data = ref<AiLearningReportResponse | null>(null)
const refreshKey = ref(0)
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
})

async function load(force = false) {
  if (!courseId.value) return
  loading.value = true
  error.value = ''
  try {
    data.value = await learningReportApi.student(courseId.value, force)
    refreshKey.value += 1
  } catch (e) {
    error.value = describeError(e)
  } finally {
    loading.value = false
  }
}

watch(courseId, () => {
  data.value = null
  error.value = ''
})

const metricEntries = computed(() => {
  if (!data.value) return []
  return Object.values(data.value.metrics)
})

const heroMetric = computed(() => metricEntries.value[0] ?? null)
const sideMetrics = computed(() => metricEntries.value.slice(1))

const numericMetrics = computed(() =>
  metricEntries.value
    .map((m) => ({ ...m, num: Number(m.value) }))
    .filter((m) => Number.isFinite(m.num) && m.value.trim() !== ''),
)

const metricsChartOption = computed(() => {
  if (numericMetrics.value.length < 2) return null
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: { color: 'rgba(18, 19, 22, 0.035)' },
      },
    },
    grid: { top: 28, left: 10, right: 14, bottom: 10, containLabel: true },
    xAxis: {
      type: 'category',
      data: numericMetrics.value.map((m) => m.label),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#474d59', fontSize: 12, interval: 0 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: 'rgba(18, 19, 22, 0.06)', type: 'dashed' } },
      axisLabel: { color: '#7c828f', fontSize: 11 },
    },
    series: [
      {
        type: 'bar',
        barMaxWidth: 38,
        itemStyle: {
          color: '#18181b',
          borderRadius: [12, 12, 5, 5],
        },
        emphasis: {
          itemStyle: {
            color: '#84a924',
            shadowBlur: 16,
            shadowColor: 'rgba(132, 169, 36, 0.28)',
          },
        },
        label: {
          show: true,
          position: 'top',
          color: '#121316',
          fontWeight: 620,
          fontSize: 12,
        },
        data: numericMetrics.value.map((m, i) => ({
          value: m.num,
          itemStyle: i === numericMetrics.value.length - 1 ? { color: '#c9ea3b' } : undefined,
        })),
      },
    ],
  }
})
</script>

<template>
  <section class="ui-page">
    <header class="ui-hero-head">
      <div>
        <h1>个人 AI 学情诊断</h1>
        <p>所有成绩与掌握度指标均由服务端真实统计注入，杜绝模型编造数字</p>
      </div>
      <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
        <div class="head-controls">
          <select v-model="courseId" class="ui-select course-select" aria-label="选择课程">
            <option v-for="c in choices" :key="c.id" :value="c.id">{{ c.name }}</option>
          </select>
          <button
            class="ui-btn ui-btn-primary"
            type="button"
            :disabled="loading || !courseId"
            @click="load(false)"
          >
            <PhSparkle :size="15" weight="duotone" :class="{ 'ie-spin': loading }" />
            <span>{{ loading ? '分析中…' : '生成/查看报告' }}</span>
          </button>
          <button
            class="ui-btn"
            type="button"
            :disabled="loading || !courseId"
            @click="load(true)"
          >
            <PhArrowsClockwise :size="15" :class="{ 'ie-spin': loading }" />
            <span>强制刷新</span>
          </button>
        </div>
      </Teleport>
    </header>

    <div v-if="error" class="ui-banner ui-banner-danger">
      <PhWarningCircle :size="17" weight="duotone" />
      <span>{{ error }}</span>
    </div>

    <div v-if="loading && !data" class="skel-stack">
      <div class="ui-card is-loading">
        <div class="ie-skeleton" style="height: 28px; width: 42%" />
        <div class="ie-skeleton" style="height: 15px; width: 78%; margin-top: 12px" />
      </div>
    </div>

    <div v-else-if="!data && !error" class="ui-card empty-hero">
      <span class="empty-icon"><PhBookOpen :size="26" weight="duotone" /></span>
      <h3>准备就绪</h3>
      <p>选择课程后点击“生成/查看报告”，系统将基于已公布成绩与错题记录生成可追溯的量化诊断。</p>
    </div>

    <template v-else-if="data">
      <!-- Spatial Asymmetric Hero Diagnosis -->
      <section :key="`hero-${refreshKey}`" class="report-hero ie-stagger">
        <div class="hero-left">
          <div class="diag-eyebrow">
            <span class="ui-pill ui-pill-lime">
              {{ data.cached ? '缓存命中' : '实时诊断' }}
            </span>
            <span class="ui-pill">{{ data.model }} · {{ data.templateVersion }}</span>
            <span v-if="data.insufficientSample" class="ui-pill ui-pill-warn">
              样本量不足（仅供参考）
            </span>
          </div>

          <div v-if="heroMetric" class="hero-score-row">
            <strong class="hero-big tabular-nums">
              {{ heroMetric.value }}<small>{{ heroMetric.unit || '' }}</small>
            </strong>
            <div class="hero-score-meta">
              <span class="hs-label">{{ heroMetric.label }}</span>
              <span class="hs-sub">指标 ID: {{ heroMetric.id }}</span>
            </div>
          </div>

          <h2 class="diag-title">{{ data.report.headline }}</h2>
          <p class="diag-desc">{{ data.report.overview }}</p>
        </div>

        <div class="hero-right">
          <article
            v-for="(m, idx) in sideMetrics"
            :key="m.id"
            class="metric-tile"
            :class="
              idx === 0
                ? 'organic-glass organic-glass-sage'
                : idx === 1
                  ? 'organic-glass organic-glass-taupe'
                  : 'ui-card ui-card-interactive light-tile'
            "
          >
            <div class="mt-top">
              <span class="mt-label">{{ m.label }}</span>
              <span :class="idx < 2 ? 'og-arrow' : 'ui-arrow-btn'">
                <PhArrowUpRight :size="14" />
              </span>
            </div>
            <div class="mt-val tabular-nums">
              {{ m.value }}<small v-if="m.unit">{{ m.unit }}</small>
            </div>
            <div class="mt-sub">指标 ID: {{ m.id }}</div>
          </article>
        </div>
      </section>

      <!-- Asymmetric 7fr : 5fr Chart + Findings vs Action Plan -->
      <div class="report-bento">
        <div class="bento-main">
          <BoardChartCard
            v-if="metricsChartOption"
            title="核心学习指标可视化"
            subtitle="服务端真实统计数据实时渲染 · 悬停查看各项指标详情"
            period="本课程累计"
            :option="metricsChartOption"
            :height="225"
            :loading="loading"
          />

          <section
            v-if="data.report.findings.length"
            :key="`find-${refreshKey}`"
            class="ui-card ie-refresh-enter"
          >
            <div class="ui-card-head">
              <h3>
                <PhCheckCircle :size="17" weight="duotone" class="head-ico" />
                <span>核心诊断发现</span>
              </h3>
              <span class="ui-pill ui-pill-lime">{{ data.report.findings.length }} 项结论</span>
            </div>
            <div class="findings-grid ie-stagger">
              <article v-for="(f, idx) in data.report.findings" :key="idx" class="finding-card">
                <h4>{{ f.title }}</h4>
                <p>{{ f.detail }}</p>
                <div v-if="f.metricIds?.length" class="metric-tags">
                  <span v-for="id in f.metricIds" :key="id" class="ui-pill">
                    <PhChartBar :size="12" />
                    {{ data.metrics[id]?.label || id }}：{{ data.metrics[id]?.value ?? ''
                    }}{{ data.metrics[id]?.unit || '' }}
                  </span>
                </div>
              </article>
            </div>
          </section>
        </div>

        <section
          v-if="data.report.recommendations.length"
          :key="`rec-${refreshKey}`"
          class="ui-card rec-card ie-refresh-enter"
        >
          <div class="ui-card-head">
            <h3>
              <PhLightbulb :size="17" weight="duotone" class="head-ico" />
              <span>可执行复习建议</span>
            </h3>
            <span class="ui-pill">{{ data.report.recommendations.length }} 步行动</span>
          </div>
          <ol class="rec-list ie-stagger">
            <li v-for="(r, idx) in data.report.recommendations" :key="idx">
              <span class="rec-num tabular-nums">{{ idx + 1 }}</span>
              <span>{{ r }}</span>
            </li>
          </ol>
        </section>
      </div>
    </template>
  </section>
</template>

<style scoped>
.head-controls {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.course-select {
  width: auto;
  min-width: 210px;
  border-radius: 999px;
}

.empty-hero {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 52px 24px;
  gap: 8px;
}

.empty-icon {
  width: 54px;
  height: 54px;
  border-radius: 999px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent);
  margin-bottom: 4px;
}

.empty-hero h3 {
  font-size: 16px;
  font-weight: 650;
  color: var(--ink);
}

.empty-hero p {
  max-width: 440px;
  font-size: 13px;
  color: var(--muted);
}

/* Spatial Hero */
.report-hero {
  display: grid;
  grid-template-columns: 5.4fr 6.6fr;
  gap: 20px;
  align-items: stretch;
}

.hero-left {
  padding: 6px 4px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 10px;
}

.diag-eyebrow {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.hero-score-row {
  display: flex;
  align-items: baseline;
  gap: 14px;
  margin-top: 4px;
}

.hero-big {
  font-size: clamp(44px, 4.2vw, 56px);
  font-weight: 560;
  letter-spacing: -0.042em;
  line-height: 1;
  color: var(--ink);
}

.hero-big small {
  font-size: 22px;
  font-weight: 500;
  color: var(--muted);
  margin-left: 2px;
}

.hero-score-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.hs-label {
  font-size: 13.5px;
  font-weight: 620;
  color: var(--ink);
}

.hs-sub {
  font-size: 11.5px;
  color: var(--muted);
}

.diag-title {
  font-size: 19px;
  font-weight: 640;
  letter-spacing: -0.025em;
  color: var(--ink);
  margin-top: 4px;
}

.diag-desc {
  font-size: 13.2px;
  line-height: 1.65;
  color: var(--ink-secondary);
}

.hero-right {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(175px, 1fr));
  gap: 12px;
}

.metric-tile {
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 12px;
}

.mt-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.mt-label {
  font-size: 12.5px;
  font-weight: 550;
  opacity: 0.88;
}

.og-arrow {
  width: 30px;
  height: 30px;
  border-radius: 999px;
  background: rgba(18, 19, 22, 0.48);
  display: grid;
  place-items: center;
  transition: transform 0.24s var(--ease-spring), background 0.18s;
}

.organic-glass:hover .og-arrow {
  background: var(--obsidian);
  transform: translate(2px, -2px) scale(1.06);
}

.mt-val {
  font-size: 30px;
  font-weight: 620;
  letter-spacing: -0.035em;
  line-height: 1.1;
}

.mt-val small {
  font-size: 15px;
  font-weight: 520;
  opacity: 0.78;
  margin-left: 3px;
}

.mt-sub {
  font-size: 11.2px;
  opacity: 0.72;
}

.light-tile .mt-label,
.light-tile .mt-sub {
  color: var(--muted);
  opacity: 1;
}

.light-tile .mt-val {
  color: var(--ink);
}

/* Bottom Bento */
.report-bento {
  display: grid;
  grid-template-columns: 7.2fr 4.8fr;
  gap: 16px;
  align-items: start;
}

.bento-main {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.head-ico {
  color: var(--accent);
}

.findings-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 12px;
}

.finding-card {
  padding: 16px 18px;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid var(--border-hairline);
  display: flex;
  flex-direction: column;
  gap: 6px;
  transition:
    transform 0.24s var(--ease-spring),
    background 0.18s var(--ease-smooth),
    box-shadow 0.2s var(--ease-smooth);
}

.finding-card:hover {
  transform: translateY(-2px);
  background: #ffffff;
  box-shadow: var(--shadow-card);
}

.finding-card h4 {
  font-size: 14px;
  font-weight: 620;
  color: var(--ink);
}

.finding-card p {
  font-size: 12.8px;
  line-height: 1.6;
  color: var(--ink-secondary);
}

.metric-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 4px;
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
  gap: 11px;
  padding: 13px 15px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid var(--border-hairline);
  font-size: 13px;
  line-height: 1.55;
  color: var(--ink);
  transition:
    transform 0.24s var(--ease-spring),
    background 0.18s var(--ease-smooth);
}

.rec-list li:hover {
  transform: translateX(3px);
  background: #ffffff;
}

.rec-num {
  width: 24px;
  height: 24px;
  border-radius: 999px;
  background: var(--obsidian);
  color: #ffffff;
  font-size: 11.5px;
  font-weight: 650;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  margin-top: 1px;
}

@media (max-width: 1080px) {
  .report-hero,
  .report-bento {
    grid-template-columns: 1fr;
  }
}
</style>
