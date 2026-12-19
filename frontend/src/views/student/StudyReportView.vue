<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  PhSparkle,
  PhArrowsClockwise,
  PhChartBar,
  PhCheckCircle,
  PhLightbulb,
  PhWarningCircle,
  PhBookOpen,
} from '@phosphor-icons/vue'
import { useCourses } from '../../api/courses'
import { learningReportApi, type AiLearningReportResponse } from '../../api/ai'
import { describeError } from '../../api/actions'
import BoardKpiCard from '../../components/BoardKpiCard.vue'
import BoardChartCard from '../../components/BoardChartCard.vue'

const { choices, courseId } = useCourses()
const loading = ref(false)
const error = ref('')
const data = ref<AiLearningReportResponse | null>(null)
const refreshKey = ref(0)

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
        shadowStyle: { color: 'rgba(20, 21, 23, 0.04)' },
      },
    },
    grid: { top: 24, left: 10, right: 14, bottom: 10, containLabel: true },
    xAxis: {
      type: 'category',
      data: numericMetrics.value.map((m) => m.label),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#52525b', fontSize: 12, interval: 0 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f4f4f5', type: 'dashed' } },
      axisLabel: { color: '#71717a', fontSize: 11 },
    },
    series: [
      {
        type: 'bar',
        barMaxWidth: 36,
        itemStyle: {
          color: '#1f2937',
          borderRadius: [9, 9, 0, 0],
        },
        emphasis: {
          itemStyle: {
            color: '#6b8e23',
            shadowBlur: 14,
            shadowColor: 'rgba(20, 21, 23, 0.14)',
          },
        },
        label: {
          show: true,
          position: 'top',
          color: '#141517',
          fontWeight: 620,
          fontSize: 12,
        },
        data: numericMetrics.value.map((m, i) => ({
          value: m.num,
          itemStyle: i === numericMetrics.value.length - 1 ? { color: '#7c9a32' } : undefined,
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
        <h1>个人 AI 学情诊断报告</h1>
        <p>所有成绩与掌握度指标均由服务端真实统计注入，杜绝模型编造数字</p>
      </div>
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
    </header>

    <div v-if="error" class="ui-banner ui-banner-danger">
      <PhWarningCircle :size="17" weight="duotone" />
      <span>{{ error }}</span>
    </div>

    <div v-if="loading && !data" class="skel-stack">
      <div class="ui-card">
        <div class="ie-skeleton" style="height: 24px; width: 42%" />
        <div class="ie-skeleton" style="height: 15px; width: 78%; margin-top: 12px" />
      </div>
      <div class="kpi-grid">
        <div v-for="i in 4" :key="i" class="ui-card">
          <div class="ie-skeleton" style="height: 14px; width: 45%" />
          <div class="ie-skeleton" style="height: 28px; width: 65%; margin-top: 12px" />
        </div>
      </div>
    </div>

    <div v-else-if="!data && !error" class="ui-card empty-hero">
      <span class="empty-icon"><PhBookOpen :size="26" weight="duotone" /></span>
      <h3>准备就绪</h3>
      <p>选择课程后点击“生成/查看报告”，系统将基于已公布成绩与错题记录生成可追溯的量化诊断。</p>
    </div>

    <template v-else-if="data">
      <!-- Top Hero Diagnosis + Sample Status -->
      <section :key="`hero-${refreshKey}`" class="ui-card diag-hero ie-refresh-enter">
        <div class="diag-top">
          <div class="diag-copy">
            <div class="diag-eyebrow">
              <span class="ui-pill ui-pill-accent">
                {{ data.cached ? '缓存命中' : '实时诊断' }}
              </span>
              <span class="ui-pill">{{ data.model }} · {{ data.templateVersion }}</span>
              <span v-if="data.insufficientSample" class="ui-pill ui-pill-warn">
                样本量不足（仅供参考）
              </span>
            </div>
            <h2>{{ data.report.headline }}</h2>
            <p>{{ data.report.overview }}</p>
          </div>
        </div>
      </section>

      <!-- BoardUI 4-column Stat Cards -->
      <div v-if="metricEntries.length" :key="`kpi-${refreshKey}`" class="kpi-grid ie-stagger">
        <BoardKpiCard
          v-for="m in metricEntries"
          :key="m.id"
          :label="m.label"
          :value="m.value"
          :decimals="m.value.includes('.') ? 1 : 0"
          :suffix="m.unit ? ` ${m.unit}` : ''"
          :sub="`指标 ID: ${m.id}`"
          :icon="PhChartBar"
          tone="accent"
          :loading="loading"
        />
      </div>

      <!-- Asymmetric 7.5fr : 4.5fr Chart + Action Plan -->
      <div class="report-bento">
        <div class="bento-main">
          <BoardChartCard
            v-if="metricsChartOption"
            title="核心学习指标可视化"
            subtitle="服务端真实统计数据实时渲染"
            period="本课程累计"
            :option="metricsChartOption"
            :height="220"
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
              <span class="ui-pill ui-pill-accent">{{ data.report.findings.length }} 项结论</span>
            </div>
            <div class="findings-grid ie-stagger">
              <article v-for="(f, idx) in data.report.findings" :key="idx" class="finding-card">
                <h4>{{ f.title }}</h4>
                <p>{{ f.detail }}</p>
                <div v-if="f.metricIds?.length" class="metric-tags">
                  <span v-for="id in f.metricIds" :key="id" class="ui-pill">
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
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.course-select {
  width: 220px;
}

.skel-stack {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.empty-hero {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 48px 24px;
  gap: 10px;
}

.empty-icon {
  width: 52px;
  height: 52px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent);
}

.empty-hero h3 {
  font-size: 16px;
  font-weight: 650;
  color: var(--ink);
}

.empty-hero p {
  max-width: 460px;
  font-size: 13.5px;
  color: var(--muted);
}

.diag-hero {
  border-left: 3px solid var(--accent);
}

.diag-eyebrow {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}

.diag-copy h2 {
  font-size: 19px;
  font-weight: 700;
  letter-spacing: -0.024em;
  color: var(--ink);
  margin: 0;
}

.diag-copy p {
  margin-top: 6px;
  font-size: 13.5px;
  line-height: 1.65;
  color: var(--ink-secondary);
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

/* Asymmetric 7.5fr : 4.5fr Layout */
.report-bento {
  display: grid;
  grid-template-columns: minmax(0, 7.5fr) minmax(0, 4.5fr);
  gap: 14px;
  align-items: start;
}

.bento-main {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.head-ico {
  color: var(--accent);
}

.findings-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.finding-card {
  background: #fafafa;
  border: 1px solid var(--border-hairline);
  border-radius: 12px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.finding-card h4 {
  margin: 0;
  font-size: 14px;
  font-weight: 650;
  color: var(--ink);
}

.finding-card p {
  margin: 0;
  font-size: 13px;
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
  gap: 10px;
  padding: 11px 13px;
  border-radius: 11px;
  background: #fafafa;
  border: 1px solid var(--border-hairline);
  font-size: 13px;
  line-height: 1.6;
  color: var(--ink);
}

.rec-num {
  width: 22px;
  height: 22px;
  border-radius: 7px;
  background: var(--obsidian);
  color: #ffffff;
  font-size: 11.5px;
  font-weight: 700;
  display: grid;
  place-items: center;
  flex-shrink: 0;
  margin-top: 1px;
}

@media (max-width: 1100px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .report-bento {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .kpi-grid,
  .findings-grid {
    grid-template-columns: 1fr;
  }
}
</style>
