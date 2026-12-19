<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  PhArrowsClockwise,
  PhCoins,
  PhCpu,
  PhLightning,
  PhPulse,
  PhShieldCheck,
  PhWarningCircle,
} from '@phosphor-icons/vue'
import type { EChartsOption } from 'echarts'
import { aiAdminApi, type AiAdminOverview, type AiCallLog } from '../../api/ai'
import { formatTime, useAction } from '../../api/actions'
import type { Page } from '../../api/client'
import PagerNav from '../../components/PagerNav.vue'
import BoardKpiCard from '../../components/BoardKpiCard.vue'
import BoardChartCard from '../../components/BoardChartCard.vue'
import BenchoSegmented from '../../components/BenchoSegmented.vue'

const days = ref(7)
const dayOptions = [
  { label: '近 1 天', value: 1 },
  { label: '近 7 天', value: 7 },
  { label: '近 30 天', value: 30 },
]

const pendingOnly = ref(false)
const overview = ref<AiAdminOverview | null>(null)
const calls = ref<Page<AiCallLog> | null>(null)
const refreshKey = ref(0)
const { busy, error, run } = useAction()

async function load(nextPage = 1) {
  await run(async () => {
    const [ov, pg] = await Promise.all([
      aiAdminApi.overview(days.value),
      aiAdminApi.calls({ page: nextPage, size: 20, pendingCostOnly: pendingOnly.value || undefined }),
    ])
    overview.value = ov
    calls.value = pg
    refreshKey.value += 1
  })
}

function setDays(d: number) {
  days.value = d
  void load(1)
}

function togglePending() {
  pendingOnly.value = !pendingOnly.value
  void load(1)
}

function num(v: number | string | null | undefined): number {
  if (v === null || v === undefined) return 0
  const n = Number(v)
  return Number.isFinite(n) ? n : 0
}

function money(v: number | string | null | undefined) {
  if (v === null || v === undefined) return '待核对'
  const n = Number(v)
  return Number.isFinite(n) ? `¥${n.toFixed(4)}` : String(v)
}

const totalTokens = computed(
  () => num(overview.value?.summary.inputTokens) + num(overview.value?.summary.outputTokens),
)

const successRate = computed(() => {
  const total = num(overview.value?.summary.totalCalls)
  if (!total) return '100%'
  return `${((num(overview.value?.summary.successCalls) / total) * 100).toFixed(1)}%`
})

const tokenChartOption = computed<EChartsOption>(() => {
  const rows = overview.value?.byProvider || []
  const labels = rows.map((r) => `${r.provider}\n${r.model}`)
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: 'rgba(15, 23, 42, 0.92)',
      borderWidth: 0,
      textStyle: { color: '#f8fafc', fontSize: 12 },
    },
    legend: {
      top: 0,
      right: 0,
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: '#64748b', fontSize: 12 },
    },
    grid: { left: 16, right: 16, top: 36, bottom: 16, containLabel: true },
    xAxis: {
      type: 'category',
      data: labels,
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisTick: { show: false },
      axisLabel: { color: '#475569', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f1f5f9', type: 'dashed' } },
      axisLabel: { color: '#64748b', fontSize: 11 },
    },
    series: [
      {
        name: '输入 Token',
        type: 'bar',
        barMaxWidth: 32,
        itemStyle: { color: '#0f766e', borderRadius: [8, 8, 2, 2] },
        data: rows.map((r) => num(r.inputTokens)),
      },
      {
        name: '输出 Token',
        type: 'bar',
        barMaxWidth: 32,
        itemStyle: { color: '#38bdf8', borderRadius: [8, 8, 2, 2] },
        data: rows.map((r) => num(r.outputTokens)),
      },
    ],
  }
})

const quotaChartOption = computed<EChartsOption>(() => {
  const rows = overview.value?.todayQuotas || []
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: 'rgba(15, 23, 42, 0.92)',
      borderWidth: 0,
      textStyle: { color: '#f8fafc', fontSize: 12 },
    },
    grid: { left: 12, right: 24, top: 14, bottom: 14, containLabel: true },
    xAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f1f5f9', type: 'dashed' } },
      axisLabel: { color: '#64748b', fontSize: 11 },
    },
    yAxis: {
      type: 'category',
      data: rows.map((r) => r.scopeKey),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#334155', fontSize: 12, fontWeight: 500 },
    },
    series: [
      {
        name: '今日请求数',
        type: 'bar',
        barMaxWidth: 20,
        showBackground: true,
        backgroundStyle: { color: '#f1f5f9', borderRadius: 8 },
        itemStyle: {
          borderRadius: 8,
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 1,
            y2: 0,
            colorStops: [
              { offset: 0, color: '#0f766e' },
              { offset: 1, color: '#2dd4bf' },
            ],
          },
        },
        data: rows.map((r) => num(r.requests)),
      },
    ],
  }
})

onMounted(() => void load(1))
</script>

<template>
  <section class="ui-page">
    <header class="ui-hero-head">
      <div>
        <h1>模型与用量</h1>
        <p>实时观测 AI 供应商熔断健康度、四维配额消耗、Token 分布与费用核销审计</p>
      </div>
      <div class="head-actions">
        <BenchoSegmented :model-value="days" :options="dayOptions" :disabled="busy" @change="setDays" />
        <button type="button" class="ui-btn ui-btn-pill" :disabled="busy" @click="load(1)">
          <PhArrowsClockwise :size="16" :class="{ 'ie-spin': busy }" />
          {{ busy ? '刷新中…' : '刷新' }}
        </button>
      </div>
    </header>

    <div v-if="error" class="ui-banner ui-banner-danger" role="alert">
      <PhWarningCircle :size="18" />
      <span>{{ error }}</span>
    </div>

    <div v-if="overview && !overview.configured" class="ui-banner ui-banner-warn">
      <PhWarningCircle :size="18" />
      <span>
        当前处于<strong>无密钥安全降级模式</strong>：未配置任何外部 AI 供应商，所有 AI 入口均已安全禁用，不影响核心考试与阅卷功能。
      </span>
    </div>

    <div v-if="overview" class="kpi-grid ie-stagger" :key="`kpi-${refreshKey}`">
      <BoardKpiCard
        label="总调用次数"
        :value="num(overview.summary.totalCalls)"
        :sub="`成功 ${overview.summary.successCalls} · 失败 ${overview.summary.failedCalls}`"
        :badge="`成功率 ${successRate}`"
        tone="accent"
        :loading="busy && !overview"
        :icon="PhPulse"
      />
      <BoardKpiCard
        label="已确认费用"
        :value="num(overview.summary.confirmedCost)"
        :decimals="4"
        suffix=" 元"
        :sub="`待核对调用 ${overview.summary.pendingCostCalls} 次`"
        :badge="overview.summary.pendingCostCalls ? '有待核对' : '已全额核销'"
        :tone="overview.summary.pendingCostCalls ? 'warn' : 'success'"
        :loading="busy && !overview"
        :icon="PhCoins"
      />
      <BoardKpiCard
        label="Token 消耗总量"
        :value="totalTokens"
        :sub="`输入 ${overview.summary.inputTokens} · 输出 ${overview.summary.outputTokens}`"
        tone="info"
        :loading="busy && !overview"
        :icon="PhCpu"
      />
      <BoardKpiCard
        label="平均响应耗时"
        :value="Math.round(num(overview.summary.avgElapsedMs))"
        suffix=" ms"
        :sub="`系统日预算 ${overview.budgets.dailyBudget} / 限流 ${overview.budgets.rpm} RPM`"
        tone="accent"
        :loading="busy && !overview"
        :icon="PhLightning"
      />
    </div>

    <div v-if="overview" class="chart-grid">
      <BoardChartCard
        title="供应商 Token 消耗分布"
        :subtitle="`统计窗口：近 ${overview.days} 天`"
        :option="tokenChartOption"
        :loading="busy"
        :empty="!overview.byProvider.length"
        empty-text="当前窗口暂无模型调用记录"
      />
      <BoardChartCard
        title="今日四维配额请求分布"
        subtitle="SYSTEM · PROVIDER · COURSE · USER 实时限流统计"
        :option="quotaChartOption"
        :loading="busy"
        :empty="!overview.todayQuotas.length"
        empty-text="今日暂无配额消耗记录"
      />
    </div>

    <section v-if="overview" class="ui-card">
      <header class="ui-card-head">
        <h2><PhShieldCheck :size="18" weight="duotone" />已配置供应商与熔断状态</h2>
        <span class="ui-pill ui-pill-accent">{{ overview.providers.length }} 个接入点</span>
      </header>
      <div v-if="!overview.providers.length" class="empty-box">暂无已启用供应商</div>
      <div v-else class="ui-table-wrap">
        <table class="ui-table">
          <thead>
            <tr>
              <th>供应商</th>
              <th>模型</th>
              <th>能力</th>
              <th>允许数据类型</th>
              <th>数据政策</th>
              <th>日预算</th>
              <th>超时 / 并发</th>
              <th>熔断状态</th>
            </tr>
          </thead>
          <tbody :key="`prov-${refreshKey}`" class="ie-refresh-enter">
            <tr v-for="p in overview.providers" :key="p.id">
              <td><strong>{{ p.id }}</strong></td>
              <td>{{ p.model }}</td>
              <td>{{ p.capabilities.join(', ') }}</td>
              <td>{{ p.allowedData.join(', ') }}</td>
              <td>{{ p.policy }}</td>
              <td>¥{{ p.dailyBudget }}</td>
              <td>{{ p.timeoutMs }} ms / {{ p.concurrency }}</td>
              <td>
                <span
                  class="ui-pill"
                  :class="p.circuitState === 'CLOSED' ? 'ui-pill-success' : 'ui-pill-danger'"
                >
                  {{ p.circuitState }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <section class="ui-card">
      <header class="ui-card-head">
        <h2>调用审计记录</h2>
        <button
          type="button"
          class="ui-btn ui-btn-sm ui-btn-pill"
          :class="{ 'ui-btn-primary': pendingOnly }"
          @click="togglePending"
        >
          {{ pendingOnly ? '✓ 仅看费用待核对' : '仅看费用待核对' }}
        </button>
      </header>

      <div v-if="busy && !calls" class="skel-rows">
        <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 44px" />
      </div>
      <div v-else-if="!calls?.items.length" class="empty-box">暂无调用审计记录</div>
      <div v-else class="ui-table-wrap">
        <table class="ui-table">
          <thead>
            <tr>
              <th>时间</th>
              <th>任务 / 模板</th>
              <th>供应商 / 模型</th>
              <th>能力 / 数据类</th>
              <th>Token (入/出)</th>
              <th>费用 (确认/预留)</th>
              <th>耗时</th>
              <th>结果</th>
            </tr>
          </thead>
          <tbody :key="`calls-${refreshKey}`" class="ie-refresh-enter">
            <tr v-for="c in calls.items" :key="c.id">
              <td>{{ formatTime(c.createdAt) }}</td>
              <td><strong>{{ c.task }}</strong> <span class="muted">/ {{ c.templateVersion }}</span></td>
              <td>{{ c.provider }} · {{ c.model }}</td>
              <td><span class="ui-pill">{{ c.capability }} · {{ c.dataType }}</span></td>
              <td>{{ c.inputTokens ?? '—' }} / {{ c.outputTokens ?? '—' }}</td>
              <td>{{ money(c.cost) }} <span class="muted">({{ money(c.reserved) }})</span></td>
              <td>{{ c.elapsedMs != null ? `${c.elapsedMs} ms` : '—' }}</td>
              <td>
                <span class="ui-pill" :class="c.failure ? 'ui-pill-danger' : 'ui-pill-success'">
                  {{ c.failure || 'OK' }}
                </span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <PagerNav :page="calls ?? undefined" @change="load" />
    </section>
  </section>
</template>

<style scoped>
.head-actions {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
  gap: 16px;
}

.chart-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(380px, 1fr));
  gap: 16px;
}

.empty-box {
  padding: 28px;
  text-align: center;
  border-radius: var(--radius-panel);
  background: var(--bg-subtle);
  color: var(--muted);
  font-size: 13.5px;
}

.skel-rows {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
</style>
