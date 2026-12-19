<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  PhArrowsClockwise,
  PhCpu,
  PhCoins,
  PhLightning,
  PhPulse,
  PhShieldCheck,
  PhWarningCircle,
} from '@phosphor-icons/vue'
import { aiAdminApi, type AiCallLog, type AiAdminOverview } from '../../api/ai'
import { describeError, formatTime } from '../../api/actions'
import type { Page } from '../../api/client'
import PagerNav from '../../components/PagerNav.vue'
import BoardKpiCard from '../../components/BoardKpiCard.vue'
import BoardChartCard, { type ChartStatTile } from '../../components/BoardChartCard.vue'
import BenchoSegmented from '../../components/BenchoSegmented.vue'

const days = ref(7)
const onlyPending = ref(false)
const loading = ref(false)
const error = ref('')
const overview = ref<AiAdminOverview | null>(null)
const calls = ref<Page<AiCallLog> | null>(null)
const refreshKey = ref(0)

const dayOptions = [
  { label: '近 1 天', value: 1 },
  { label: '近 7 天', value: 7 },
  { label: '近 30 天', value: 30 },
]

async function load(page = 1) {
  loading.value = true
  error.value = ''
  try {
    const [ov, list] = await Promise.all([
      aiAdminApi.overview(days.value),
      aiAdminApi.calls({ page, size: 20, pendingCostOnly: onlyPending.value }),
    ])
    overview.value = ov
    calls.value = list
    refreshKey.value += 1
  } catch (e) {
    error.value = describeError(e)
  } finally {
    loading.value = false
  }
}

function switchDays(val: string | number) {
  days.value = Number(val)
  load(1)
}

function togglePending() {
  onlyPending.value = !onlyPending.value
  load(1)
}

const totalTokens = computed(() => {
  const s = overview.value?.summary
  return s ? s.inputTokens + s.outputTokens : 0
})

const successRate = computed(() => {
  const s = overview.value?.summary
  if (!s || !s.totalCalls) return 100
  return Number(((s.successCalls / s.totalCalls) * 100).toFixed(1))
})

const tokenChartOption = computed(() => {
  const rows = overview.value?.byProvider ?? []
  if (!rows.length) return null
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: { color: 'rgba(20, 21, 23, 0.04)' },
      },
    },
    legend: {
      top: 0,
      right: 0,
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: '#71717a', fontSize: 12 },
    },
    grid: { top: 34, left: 10, right: 10, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((r) => r.model || r.provider),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#52525b', fontSize: 12, margin: 12 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: '#f4f4f5', type: 'dashed' } },
      axisLabel: { color: '#71717a', fontSize: 11 },
    },
    series: [
      {
        name: '输入 Tokens',
        type: 'bar',
        barMaxWidth: 32,
        barGap: '18%',
        itemStyle: { color: '#1f2937', borderRadius: [8, 8, 0, 0] },
        emphasis: {
          focus: 'series',
          itemStyle: {
            color: '#6b8e23',
            shadowBlur: 14,
            shadowColor: 'rgba(20, 21, 23, 0.14)',
          },
        },
        blur: { itemStyle: { opacity: 0.35 } },
        data: rows.map((r) => r.inputTokens),
      },
      {
        name: '输出 Tokens',
        type: 'bar',
        barMaxWidth: 32,
        itemStyle: { color: '#cbd5e1', borderRadius: [8, 8, 0, 0] },
        emphasis: {
          focus: 'series',
          itemStyle: {
            color: '#a3c639',
            shadowBlur: 12,
            shadowColor: 'rgba(20, 21, 23, 0.12)',
          },
        },
        blur: { itemStyle: { opacity: 0.35 } },
        data: rows.map((r) => r.outputTokens),
      },
    ],
  }
})

const quotaChartOption = computed(() => {
  const qs = overview.value?.todayQuotas ?? []
  const budgets = overview.value?.budgets
  if (!qs.length || !budgets) return null
  const limitOf = (key: string) => {
    const k = key.toUpperCase()
    if (k.startsWith('COURSE')) return Number(budgets.courseDailyBudget || 1)
    if (k.startsWith('USER')) return Number(budgets.userDailyBudget || 1)
    return Number(budgets.dailyBudget || 1)
  }
  const labelOf = (key: string) => {
    const k = key.toUpperCase()
    if (k.startsWith('COURSE')) return '单课程配额'
    if (k.startsWith('USER')) return '单用户配额'
    return '全局日预算'
  }
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: { color: 'rgba(20, 21, 23, 0.04)' },
      },
    },
    grid: { top: 12, left: 10, right: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: 'value',
      max: 100,
      splitLine: { lineStyle: { color: '#f4f4f5', type: 'dashed' } },
      axisLabel: { color: '#71717a', fontSize: 11, formatter: '{value}%' },
    },
    yAxis: {
      type: 'category',
      data: qs.map((q) => labelOf(q.scopeKey)),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#3f3f46', fontSize: 12, fontWeight: 600 },
    },
    series: [
      {
        name: '已消耗占比',
        type: 'bar',
        barWidth: 14,
        showBackground: true,
        backgroundStyle: { color: '#f4f4f5', borderRadius: 8 },
        itemStyle: { color: '#27272a', borderRadius: 8 },
        emphasis: {
          itemStyle: {
            color: '#6b8e23',
            shadowBlur: 10,
            shadowColor: 'rgba(20, 21, 23, 0.14)',
          },
        },
        data: qs.map((q) => {
          const lim = Math.max(0.01, limitOf(q.scopeKey))
          return Number(((Number(q.allocated || 0) / lim) * 100).toFixed(1))
        }),
      },
    ],
  }
})

const quotaTiles = computed<ChartStatTile[]>(() => {
  const b = overview.value?.budgets
  if (!b) return []
  return [
    { label: '全局日限额', value: `¥${b.dailyBudget}`, color: '#18181b' },
    { label: '单课程限额', value: `¥${b.courseDailyBudget}`, color: '#7c9a32' },
    { label: '单用户限额', value: `¥${b.userDailyBudget}`, color: '#9ca3af' },
  ]
})

function money(v?: number | string | null) {
  if (v === undefined || v === null) return '—'
  return `¥${Number(v).toFixed(4)}`
}

onMounted(() => load(1))
</script>

<template>
  <section class="ui-page">
    <header class="ui-hero-head">
      <div>
        <h1>模型与用量</h1>
        <p>实时观测 AI 供应商熔断健康度、四维配额消耗、Token 分布与费用核销审计</p>
      </div>
      <div class="head-actions">
        <BenchoSegmented
          :model-value="days"
          :options="dayOptions"
          @update:model-value="switchDays"
        />
        <button class="ui-btn" type="button" :disabled="loading" @click="load(1)">
          <PhArrowsClockwise :size="15" :class="{ 'ie-spin': loading }" />
          <span>{{ loading ? '刷新中…' : '刷新' }}</span>
        </button>
      </div>
    </header>

    <div v-if="error" class="ui-banner ui-banner-danger">
      <PhWarningCircle :size="17" weight="duotone" />
      <span>{{ error }}</span>
    </div>

    <div v-if="overview && !overview.configured" class="ui-banner ui-banner-warn">
      <PhWarningCircle :size="17" weight="duotone" />
      <span>
        当前处于 <strong>无密钥安全降级模式</strong>（未配置任何可用 AI 供应商密钥）；所有 AI
        能力会返回清晰降级提示而不影响核心考试流程。
      </span>
    </div>

    <!-- BoardUI 4-column Stat Cards -->
    <div v-if="overview" class="kpi-grid ie-stagger">
      <BoardKpiCard
        label="总调用次数"
        :value="overview.summary.totalCalls"
        :sub="`成功 ${overview.summary.successCalls} · 失败 ${overview.summary.failedCalls}`"
        :badge="`${successRate}%`"
        :tone="successRate >= 95 ? 'success' : 'warn'"
        :icon="PhPulse"
        :loading="loading"
      />
      <BoardKpiCard
        label="已确认费用"
        :value="overview.summary.confirmedCost"
        :decimals="4"
        suffix=" 元"
        :sub="`待核对调用 ${overview.summary.pendingCostCalls} 次`"
        :badge="overview.summary.pendingCostCalls > 0 ? '待核对' : '已结清'"
        :tone="overview.summary.pendingCostCalls > 0 ? 'warn' : 'success'"
        :icon="PhCoins"
        :loading="loading"
      />
      <BoardKpiCard
        label="Token 消耗总量"
        :value="totalTokens"
        :sub="`输入 ${overview.summary.inputTokens.toLocaleString()} · 输出 ${overview.summary.outputTokens.toLocaleString()}`"
        badge="Tokens"
        tone="accent"
        :icon="PhCpu"
        :loading="loading"
      />
      <BoardKpiCard
        label="平均响应耗时"
        :value="overview.summary.avgElapsedMs"
        suffix=" ms"
        :sub="`日预算 ¥${overview.budgets.dailyBudget} · 限流 ${overview.budgets.rpm} RPM`"
        tone="info"
        :icon="PhLightning"
        :loading="loading"
      />
    </div>

    <!-- BoardUI Asymmetric 7fr : 5fr Chart Row -->
    <div v-if="overview && (tokenChartOption || quotaChartOption)" class="charts-asym">
      <BoardChartCard
        v-if="tokenChartOption"
        title="供应商 Token 消耗分布"
        :headline="totalTokens.toLocaleString()"
        :delta="`${overview.byProvider.length} 个活跃模型`"
        delta-tone="accent"
        :period="`近 ${days} 天`"
        :option="tokenChartOption"
        :height="236"
        :loading="loading"
      />
      <BoardChartCard
        v-if="quotaChartOption"
        title="今日四维配额消耗"
        :headline="`¥${Number(overview.summary.confirmedCost || 0).toFixed(2)}`"
        :delta="`占比 ${((Number(overview.summary.confirmedCost || 0) / Math.max(1, Number(overview.budgets.dailyBudget || 1))) * 100).toFixed(1)}%`"
        delta-tone="success"
        period="实时限流"
        :option="quotaChartOption"
        :tiles="quotaTiles"
        :height="168"
        :loading="loading"
      />
    </div>

    <!-- Providers Table -->
    <section v-if="overview" class="ui-card">
      <div class="ui-card-head">
        <h2>
          <PhShieldCheck :size="17" weight="duotone" class="head-ico" />
          <span>已配置供应商与熔断状态</span>
        </h2>
        <span class="ui-pill ui-pill-accent">{{ overview.providers.length }} 个接入点</span>
      </div>
      <div v-if="!overview.providers.length" class="empty-tip">尚未在环境变量中配置任何供应商</div>
      <div v-else :key="`prov-${refreshKey}`" class="ui-table-wrap ie-refresh-enter">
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
          <tbody>
            <tr v-for="p in overview.providers" :key="p.id">
              <td><strong>{{ p.id }}</strong></td>
              <td>{{ p.model }}</td>
              <td>{{ p.capabilities.join(', ') }}</td>
              <td>{{ p.allowedData.join(', ') }}</td>
              <td><span class="ui-pill">{{ p.policy }}</span></td>
              <td class="tabular-nums">¥{{ p.dailyBudget }}</td>
              <td class="tabular-nums">{{ p.timeoutMs }} ms / {{ p.concurrency }}</td>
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

    <!-- Audit Calls Table -->
    <section class="ui-card">
      <div class="ui-card-head">
        <h2>调用审计记录</h2>
        <button
          class="ui-btn ui-btn-sm"
          :class="onlyPending ? 'ui-btn-primary' : ''"
          type="button"
          @click="togglePending"
        >
          {{ onlyPending ? '✓ 仅看费用待核对' : '仅看费用待核对' }}
        </button>
      </div>

      <div v-if="loading && !calls" class="skel-rows">
        <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 40px" />
      </div>
      <div v-else-if="!calls || !calls.items.length" class="empty-tip">暂无符合条件的 AI 调用记录</div>
      <div v-else :key="`calls-${refreshKey}`" class="ui-table-wrap ie-refresh-enter">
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
          <tbody>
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
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.head-ico {
  color: var(--accent);
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

/* BoardUI Asymmetric 7fr : 5fr Dashboard Split */
.charts-asym {
  display: grid;
  grid-template-columns: minmax(0, 7fr) minmax(0, 5fr);
  gap: 14px;
  align-items: stretch;
}

.skel-rows {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.empty-tip {
  padding: 28px 0;
  text-align: center;
  color: var(--muted);
  font-size: 13px;
}

.muted {
  color: var(--muted);
  font-size: 12px;
}

@media (max-width: 1120px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .charts-asym {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
