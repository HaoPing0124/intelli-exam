<script setup lang="ts">
import ScopeSlot from '../../components/ScopeSlot.vue'
import { computed, onMounted, ref } from 'vue'
import {
  PhArrowsClockwise,
  PhArrowUpRight,
  PhCpu,
  PhCoins,
  PhWarningCircle,
  PhSparkle,
  PhPulse,
  PhCheck,
} from '@phosphor-icons/vue'
import { aiAdminApi, type AiCallLog, type AiAdminOverview } from '../../api/ai'
import { describeError, formatTime } from '../../api/actions'
import type { Page } from '../../api/client'
import PagerNav from '../../components/PagerNav.vue'
import BoardChartCard, { type ChartStatTile } from '../../components/BoardChartCard.vue'
import BenchoSegmented from '../../components/BenchoSegmented.vue'

const days = ref(7)
const onlyPending = ref(false)
const loading = ref(false)
const error = ref('')
const overview = ref<AiAdminOverview | null>(null)
const calls = ref<Page<AiCallLog> | null>(null)
const refreshKey = ref(0)
const railTab = ref<'quota' | 'providers'>('quota')

const dayOptions = [
  { label: '近 1 天', value: 1 },
  { label: '近 7 天', value: 7 },
  { label: '近 30 天', value: 30 },
]

let requestId = 0
async function load(page = 1) {
  const current = ++requestId
  loading.value = true
  error.value = ''
  try {
    const [ov, list] = await Promise.all([
      aiAdminApi.overview(days.value),
      aiAdminApi.calls({ page, size: 20, days: days.value, pendingCostOnly: onlyPending.value }),
    ])
    if (current !== requestId) return
    overview.value = ov
    calls.value = list
    refreshKey.value += 1
  } catch (e) {
    if (current === requestId) error.value = describeError(e)
  } finally {
    if (current === requestId) loading.value = false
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
  if (!s || !s.successCalls && !s.failedCalls) return null
  return Number(((s.successCalls / (s.successCalls + s.failedCalls)) * 100).toFixed(1))
})

const todayAllocated = computed(() =>
  Number(overview.value?.todayQuotas.find((row) => row.scopeKey === 'system')?.allocated ?? 0),
)

const budgetPct = computed(() => {
  const limit = Number(overview.value?.budgets.dailyBudget ?? 0)
  return limit > 0 ? Number(((todayAllocated.value / limit) * 100).toFixed(2)) : 0
})

const openCircuits = computed(() =>
  overview.value?.providers.filter(p => p.circuitState !== 'CLOSED').length ?? 0,
)

const tokenChartOption = computed(() => {
  const rows = overview.value?.byProvider ?? []
  if (!rows.length) return null
  const totals = rows.map((r) => r.inputTokens + r.outputTokens)
  const maxVal = Math.max(...totals, 1)
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: { color: 'rgba(27, 36, 32, 0.035)' },
      },
    },
    grid: { top: 20, left: 6, right: 8, bottom: 6, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((r) => r.model || r.provider),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#6b7772', fontSize: 11.5, margin: 12 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: 'rgba(20, 32, 26, 0.055)', type: 'dashed' } },
      axisLabel: { color: '#84918c', fontSize: 11 },
    },
    series: [
      {
        name: '总 Tokens',
        type: 'bar',
        barMaxWidth: 34,
        data: totals.map((v) => ({
          value: v,
          itemStyle: {
            color: v === maxVal ? '#45bcde' : '#e2e8e4',
            borderRadius: [10, 10, 4, 4],
          },
        })),
        emphasis: {
          focus: 'series',
          itemStyle: {
            color: '#9ad954',
            shadowBlur: 14,
            shadowColor: 'rgba(154, 217, 84, 0.35)',
          },
        },
        blur: { itemStyle: { opacity: 0.38 } },
      },
    ],
  }
})

const quotaBars = computed(() => {
  const qs = overview.value?.todayQuotas ?? []
  const b = overview.value?.budgets
  if (!b) return []
  return qs.map((q) => {
    const id = q.scopeKey.slice(q.scopeKey.indexOf('/') + 1)
    let label = '全局日预算'
    let limit: number | string | undefined = b.dailyBudget
    if (q.scopeKey.startsWith('course/')) {
      label = '课程 ' + id
      limit = b.courseDailyBudget
    } else if (q.scopeKey.startsWith('user/')) {
      label = '用户 ' + id
      limit = b.userDailyBudget
    } else if (q.scopeKey.startsWith('provider/')) {
      label = '供应商 ' + id
      limit = overview.value?.providers.find(p => p.id === id)?.dailyBudget
    }
    const pct = Number(limit) > 0 ? Number(((Number(q.allocated) / Number(limit)) * 100).toFixed(2)) : null
    return {
      key: q.scopeKey,
      label,
      allocated: money(q.allocated),
      limit,
      pct,
      requests: q.requests,
    }
  })
})

const quotaTiles = computed<ChartStatTile[]>(() => {
  const b = overview.value?.budgets
  if (!b) return []
  return [
    { label: '全局日限额', value: `¥${b.dailyBudget}`, color: '#1b2420' },
    { label: '单课程限额', value: `¥${b.courseDailyBudget}`, color: '#b8eb78' },
    { label: '单用户限额', value: `¥${b.userDailyBudget}`, color: '#94a3b8' },
  ]
})

const weekDays = computed(() => (overview.value?.lastSevenDays ?? []).map(d => ({
  ...d,
  brief: d.usageDate.slice(5).replace('-', '/'),
  title: `${d.usageDate} UTC · ${d.totalCalls} 次调用，成功 ${d.successCalls} 次，失败 ${d.failedCalls} 次`,
})))

function money(v?: number | string | null) {
  if (v === undefined || v === null) return '—'
  return '¥' + Number(v).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 6 })
}

onMounted(() => {
  load(1)
})
</script>

<template>
  <section class="ui-page">
    <header class="ui-hero-head">
      <div>
        <h1>模型与用量</h1>
        <p>实时观测 AI 供应商熔断健康度、四维配额消耗与费用核销审计</p>
      </div>
      <ScopeSlot>
        <div class="head-actions">
          <BenchoSegmented
            :model-value="days"
            :options="dayOptions"
            @update:model-value="switchDays"
          />
          <button class="ui-btn ui-btn-accent" type="button" :disabled="loading" @click="load(1)">
            <PhArrowsClockwise :size="15" :class="{ 'ie-spin': loading }" />
            <span>{{ loading ? '同步中…' : '刷新数据' }}</span>
          </button>
        </div>
      </ScopeSlot>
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

    <!-- Editorial Asymmetric Dashboard: Left Airy White Stage | Right Sunset-to-Ocean Vertical Panel -->
    <div v-if="overview" :key="`dash-${refreshKey}`" class="asym-dashboard">
      <!-- LEFT MAIN COLUMN -->
      <div class="asym-main">
        <!-- Slim Subtle Status Ticker Bar -->
        <div class="status-ticker">
          <div class="ticker-left">
            <span class="ticker-dot" />
            <strong class="ticker-hi">失败 {{ overview.summary.failedCalls }} 次</strong>
            <span class="ticker-desc">费用待核对 {{ overview.summary.pendingCostCalls }} 次，含进行中预留 {{ money(overview.summary.pendingReserved) }}</span>
          </div>
          <div class="ticker-right">
            <span>{{ overview.providers.length }} 个已配置接入点 · {{ overview.budgets.rpm }} RPM</span>
            <button type="button" class="ticker-link" @click="togglePending">
              {{ onlyPending ? '查看全部' : '核对明细' }} →
            </button>
          </div>
        </div>

        <!-- Top Hero Row: Oversized Light-Weight Anchor + 2x2 Crisp White Grid -->
        <div class="hero-asym-row">
          <!-- Left Oversized Number Visual Anchor -->
          <section class="anchor-zone">
            <div class="anchor-head">
              <span class="anchor-kicker">调用成功率 · 近 {{ overview.days }} 天</span>
              <span class="anchor-chip tabular-nums">{{ overview.summary.successCalls }} / {{ overview.summary.successCalls + overview.summary.failedCalls }} 已结束请求成功</span>
            </div>
            <div class="anchor-figure-row">
              <strong class="anchor-giant tabular-nums">{{ successRate ?? '—' }}<small v-if="successRate !== null">%</small></strong>
            </div>
            <p v-if="successRate === null" class="anchor-caption">所选时段内暂无已结束的调用。</p>
            <p v-else class="anchor-caption">按网关请求统计，业务端另行校验操作权限和评分证据。</p>

            <!-- Smooth Pastel-Spectrum Progress Bar -->
            <div class="spectrum-wrap" aria-hidden="true">
              <div class="spectrum-bar">
                <span v-if="successRate !== null" class="spectrum-pin" :style="{ left: `${successRate}%` }" />
              </div>
              <div class="spectrum-scale tabular-nums">
                <span>0%</span>
                <span>25%</span>
                <span>50%</span>
                <span>75%</span>
                <strong>100%</strong>
              </div>
            </div>

            <div class="anchor-foot">
              <span class="tabular-nums">{{ overview.summary.totalCalls }} 次调用 · 近 {{ overview.days }} 天</span>
              <button type="button" class="anchor-detail-btn" @click="load(1)">
                刷新快照 <PhArrowUpRight :size="13" />
              </button>
            </div>
          </section>

          <!-- Right 2x2 Crisp Pure-White Auxiliary Stat Grid -->
          <div class="compact-quad-grid ie-stagger">
            <article class="ui-card ui-card-interactive quad-tile" :class="{ 'is-loading': loading }">
              <div class="quad-top">
                <span class="quad-label">Token 总量</span>
                <span class="quad-ico"><PhCpu :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val tabular-nums">{{ totalTokens.toLocaleString('en-US') }}</strong>
              <span class="quad-sub tabular-nums">
                入 {{ overview.summary.inputTokens.toLocaleString('en-US') }} · 出 {{ overview.summary.outputTokens.toLocaleString('en-US') }}
              </span>
            </article>

            <article class="ui-card ui-card-interactive quad-tile" :class="{ 'is-loading': loading }">
              <div class="quad-top">
                <span class="quad-label">平均响应耗时</span>
                <span class="quad-ico"><PhSparkle :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val tabular-nums">
                {{ successRate === null ? '—' : Math.round(overview.summary.avgElapsedMs).toLocaleString('en-US') }}<small>ms</small>
              </strong>
              <span class="quad-sub">网关已结束调用</span>
            </article>

            <article class="ui-card ui-card-interactive quad-tile" :class="{ 'is-loading': loading }">
              <div class="quad-top">
                <span class="quad-label">已核销估算</span>
                <span class="quad-ico"><PhCoins :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val quad-money tabular-nums">{{ money(overview.summary.confirmedCost) }}</strong>
              <span class="quad-sub tabular-nums">按价格版本和实际用量估算</span>
            </article>

            <article
              class="ui-card ui-card-interactive quad-tile quad-tile-attn"
              :class="{ 'is-loading': loading }"
              @click="togglePending"
            >
              <div class="quad-top">
                <span class="quad-label">费用待核对</span>
                <span class="quad-ico quad-ico-warn"><PhWarningCircle :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val quad-val-amber tabular-nums">{{ overview.summary.pendingCostCalls }}</strong>
              <span class="quad-sub">点击筛选费用待核对调用</span>
            </article>
          </div>
        </div>

        <!-- Bottom Asymmetric Dual Cards: Chart (left) + Audit Pipeline Table (right) -->
        <div class="bottom-asym-row">
          <BoardChartCard
            title="供应商 Token 分布"
            :headline="totalTokens.toLocaleString('en-US')"
            :delta="`${overview.byProvider.length} 个活跃模型`"
            delta-tone="accent"
            :period="`近 ${days} 天`"
            :option="tokenChartOption"
            :height="215"
            :loading="loading"
          />

          <section class="ui-card audit-card">
            <div class="ui-card-head">
              <div>
                <h3>调用审计记录</h3>
                <p class="audit-sub">追踪每次 AI 调用的供应商、Token 与费用核销</p>
              </div>
              <div class="audit-pills">
                <button
                  class="audit-pill"
                  :class="{ active: !onlyPending }"
                  type="button"
                  @click="onlyPending && togglePending()"
                >
                  全部调用
                </button>
                <button
                  class="audit-pill"
                  :class="{ active: onlyPending }"
                  type="button"
                  @click="!onlyPending && togglePending()"
                >
                  费用待核对
                </button>
              </div>
            </div>

            <div v-if="loading && !calls" class="skel-rows">
              <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 36px; margin-bottom: 8px" />
            </div>

            <div v-else-if="calls?.items.length" class="audit-well">
              <div class="ui-table-wrap">
                <table class="ui-table">
                  <thead>
                    <tr>
                      <th>时间</th>
                      <th>任务</th>
                      <th>模型</th>
                      <th>Token</th>
                      <th>费用</th>
                      <th>结果</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="c in calls.items" :key="c.id">
                      <td class="muted-cell">{{ formatTime(c.createdAt) }}</td>
                      <td>
                        <strong>{{ c.task }}</strong>
                      </td>
                      <td class="muted-cell">{{ c.model }}</td>
                      <td class="tabular-nums">{{ c.inputTokens ?? '—' }}/{{ c.outputTokens ?? '—' }}</td>
                      <td class="tabular-nums" :title="`价格版本 ${c.priceVersion} · 预留 ${money(c.reserved)}`">
                        {{ c.cost != null ? money(c.cost) : c.finishedAt ? '待核对' : '预留中' }}
                      </td>
                      <td>
                        <span class="ui-pill" :class="c.failure ? 'ui-pill-danger' : c.finishedAt ? 'ui-pill-success' : 'ui-pill-warn'">
                          {{ c.failure || (c.finishedAt ? 'OK' : '未结束') }}
                        </span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
            <p v-else class="empty-note">暂无符合条件的 AI 调用记录</p>

            <PagerNav v-if="calls" :page="calls" @change="load" />
          </section>
        </div>
      </div>

      <!-- RIGHT INDEPENDENT ATMOSPHERIC VERTICAL PANEL (Dusk-Rose → Lavender-Slate → Nordic Ocean-Teal) -->
      <aside class="vertical-panel">
        <div class="vp-head">
          <span class="vp-pill-tag">
            <PhPulse :size="14" weight="duotone" />
            <span>配额与网关纵览</span>
          </span>
          <button
            class="vp-circle-btn"
            type="button"
            title="刷新纵览"
            :disabled="loading"
            @click="load(1)"
          >
            <PhArrowsClockwise :size="14" :class="{ 'ie-spin': loading }" />
          </button>
        </div>

        <div class="vp-hero">
          <span class="vp-eyebrow">智考云 · 统一 AI 网关</span>
          <h2 class="vp-headline">今日预算占用</h2>
          <div class="vp-hero-row">
            <strong class="tabular-nums">{{ money(todayAllocated) }}</strong>
            <span class="vp-hero-unit">含预留</span>
          </div>
          <div class="vp-meter-meta tabular-nums">
            <span>每日 UTC 零点重置</span>
            <span>{{ budgetPct }}% / ¥{{ overview.budgets.dailyBudget }}</span>
          </div>
          <div class="vp-meter">
            <div class="vp-meter-fill" :style="{ width: `${Math.min(100, budgetPct)}%` }" />
          </div>
        </div>

        <!-- Minimalist Underline Text Tabs -->
        <div class="vp-underline-tabs" role="tablist">
          <button
            type="button"
            class="vp-utab"
            :class="{ active: railTab === 'quota' }"
            @click="railTab = 'quota'"
          >
            配额分布
          </button>
          <button
            type="button"
            class="vp-utab"
            :class="{ active: railTab === 'providers' }"
            @click="railTab = 'providers'"
          >
            接入点 ({{ overview.providers.length }})
          </button>
        </div>

        <div class="vp-week-strip">
          <div class="vp-week-head">
            <span>近 7 日调用 · UTC</span>
            <span class="tabular-nums">{{ weekDays.filter(d => d.failedCalls > 0).length }} 天有失败</span>
          </div>
          <div class="vp-week-grid">
            <div v-for="d in weekDays" :key="d.usageDate" class="vp-day-cell"
              :title="d.title" :aria-label="d.title" role="img"
              :class="{ active: d.totalCalls > 0 && d.totalCalls === d.successCalls, failed: d.failedCalls > 0 }">
              <span class="vp-day-name">{{ d.brief }}</span>
              <span class="vp-day-badge">
                <PhWarningCircle v-if="d.failedCalls" :size="13" weight="bold" />
                <PhCheck v-else-if="d.totalCalls && d.totalCalls === d.successCalls" :size="11" weight="bold" />
                <span v-else>{{ d.totalCalls ? '…' : '—' }}</span>
              </span>
            </div>
          </div>
        </div>

        <div v-if="railTab === 'quota'" class="vp-list ie-refresh-enter">
          <div v-for="q in quotaBars" :key="q.key" class="vp-quota-item">
            <div class="vp-q-top">
              <strong>{{ q.label }}</strong>
              <span class="tabular-nums">{{ q.allocated }} / {{ money(q.limit) }}</span>
            </div>
            <div v-if="q.pct !== null" class="vp-q-track">
              <div class="vp-q-fill" :style="{ width: `${Math.min(100, q.pct)}%` }" />
            </div>
            <div class="vp-q-foot tabular-nums">
              <span>本分钟 {{ q.requests }} 次请求</span>
              <strong>{{ q.pct === null ? '暂无可用限额' : q.pct + '%' }}</strong>
            </div>
          </div>

          <div class="vp-tiles">
            <div v-for="t in quotaTiles" :key="t.label" class="vp-tile">
              <span>{{ t.label }}</span>
              <strong class="tabular-nums">{{ t.value }}</strong>
            </div>
          </div>
        </div>

        <div v-else class="vp-list ie-refresh-enter">
          <p v-if="!overview.providers.length">暂无已配置的接入点</p>
          <p v-else>熔断或恢复探测中 {{ openCircuits }} 个</p>
          <div v-for="p in overview.providers" :key="p.id" class="vp-prov-item">
            <div class="vp-p-top">
              <strong>{{ p.id }}</strong>
              <span class="vp-state" :class="p.circuitState === 'CLOSED' ? 'is-ok' : 'is-err'">
                {{ p.circuitState }}
              </span>
            </div>
            <div class="vp-p-model">{{ p.model }} · {{ p.policy }}</div>
            <div class="vp-p-meta tabular-nums">
              <span>日预算 ¥{{ p.dailyBudget }}</span>
              <span>{{ p.timeoutMs }}ms / {{ p.concurrency }}并发</span>
            </div>
          </div>
        </div>

        <div class="vp-foot">
          <button
            class="vp-action vp-action-white"
            type="button"
            :class="{ active: onlyPending }"
            @click="togglePending"
          >
            {{ onlyPending ? '查看全部审计' : '筛选待核对' }}
          </button>
          <button class="vp-action vp-action-glass" type="button" :disabled="loading" @click="load(1)">
            <span>立即同步 →</span>
          </button>
        </div>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

/* Asymmetric 2-Zone Editorial Dashboard */
.asym-dashboard {
  display: grid;
  grid-template-columns: minmax(0, 1fr) clamp(356px, 22vw, 430px);
  gap: 22px;
  align-items: stretch;
  min-height: calc(100dvh - 186px);
}

.asym-main {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
}

/* Slim Status Ticker */
.status-ticker {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 8px 14px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid rgba(20, 32, 26, 0.055);
  font-size: 12.2px;
  color: var(--muted);
}

.ticker-left,
.ticker-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.ticker-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  background: #d99b26;
  box-shadow: 0 0 0 3px rgba(217, 155, 38, 0.16);
}

.ticker-hi {
  color: #b47812;
  font-weight: 600;
}

.ticker-desc {
  color: var(--ink-secondary);
}

.ticker-link {
  border: none;
  background: transparent;
  color: var(--ink);
  font-weight: 600;
  font-size: 12px;
  cursor: pointer;
  padding: 2px 4px;
  border-radius: 6px;
  transition: background 0.18s var(--ease-smooth);
}

.ticker-link:hover {
  background: rgba(20, 32, 26, 0.06);
}

/* Top Hero Row: Oversized Light Anchor + 2x2 Pure White Grid */
.hero-asym-row {
  display: grid;
  grid-template-columns: 1.02fr 1.24fr;
  gap: 18px;
  align-items: stretch;
}

.anchor-zone {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 6px 8px;
}

.anchor-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.anchor-kicker {
  font-size: 12.5px;
  font-weight: 540;
  color: var(--ink-secondary);
}

.anchor-chip {
  font-size: 11.5px;
  font-weight: 560;
  color: var(--ink-secondary);
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid rgba(20, 32, 26, 0.08);
  padding: 4px 10px;
  border-radius: 999px;
}

.anchor-figure-row {
  display: flex;
  align-items: baseline;
  margin: 4px 0 0;
}

.anchor-giant {
  font-size: clamp(54px, 5vw, 70px);
  font-weight: 420;
  letter-spacing: -0.045em;
  line-height: 0.96;
  color: var(--ink);
}

.anchor-giant small {
  font-size: 24px;
  font-weight: 420;
  color: var(--muted);
  margin-left: 3px;
}

.anchor-caption {
  margin: 0;
  font-size: 12.8px;
  color: var(--muted);
}

/* Smooth Pastel-Spectrum Progress Bar */
.spectrum-wrap {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 4px;
}

.spectrum-bar {
  position: relative;
  height: 14px;
  border-radius: 999px;
  background: linear-gradient(
    90deg,
    #f18f7e 0%,
    #f5b971 26%,
    #f4dc7a 48%,
    #88cfa8 74%,
    #6fd08c 100%
  );
  box-shadow: inset 0 1px 2px rgba(255, 255, 255, 0.45);
}

.spectrum-pin {
  position: absolute;
  top: -5px;
  bottom: -5px;
  width: 3px;
  border-radius: 999px;
  background: var(--ink);
  transform: translateX(-50%);
  box-shadow: 0 0 0 2px #f3f6f4;
}

.spectrum-pin::before {
  content: '';
  position: absolute;
  top: -5px;
  left: 50%;
  width: 7px;
  height: 7px;
  border-radius: 999px;
  background: var(--ink);
  transform: translateX(-50%);
}

.spectrum-scale {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--muted);
}

.spectrum-scale strong {
  color: var(--ink);
  font-weight: 640;
}

.anchor-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--muted);
  padding-top: 6px;
  border-top: 1px solid rgba(20, 32, 26, 0.06);
}

.anchor-detail-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  color: var(--ink);
  font-size: 12px;
  font-weight: 580;
  cursor: pointer;
  padding: 2px 6px;
  border-radius: 8px;
  transition: background 0.18s var(--ease-smooth);
}

.anchor-detail-btn:hover {
  background: rgba(20, 32, 26, 0.06);
}

/* 2x2 Crisp Pure-White Auxiliary Stat Grid */
.compact-quad-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.quad-tile {
  padding: 16px 18px;
  border-radius: 20px;
  background: #ffffff;
  border: 1px solid rgba(20, 32, 26, 0.06);
  box-shadow: 0 2px 12px -4px rgba(15, 23, 42, 0.045);
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.quad-tile-attn {
  cursor: pointer;
}

.quad-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.quad-label {
  font-size: 12px;
  font-weight: 520;
  color: var(--muted);
}

.quad-ico {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  display: grid;
  place-items: center;
  background: #f3f6f4;
  color: var(--ink-secondary);
}

.quad-ico-warn {
  background: #fdf5e4;
  color: #c4841d;
}

.quad-val {
  font-size: 26px;
  font-weight: 540;
  letter-spacing: -0.03em;
  line-height: 1.15;
  color: var(--ink);
  margin-top: 2px;
}

.quad-val small {
  font-size: 13px;
  font-weight: 460;
  color: var(--muted);
  margin-left: 3px;
}

.quad-val-amber {
  color: #d08c1e;
}

.quad-sub {
  font-size: 11.5px;
  color: var(--muted);
}

/* Bottom Asymmetric Dual Row */
.bottom-asym-row {
  flex: 1;
  display: grid;
  grid-template-columns: 0.92fr 1.32fr;
  gap: 16px;
  align-items: start;
}

.audit-card {
  padding: 20px 22px;
}

.audit-sub {
  margin: 3px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.audit-pills {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.audit-pill {
  height: 28px;
  padding: 0 11px;
  border-radius: 999px;
  border: 1px solid rgba(20, 32, 26, 0.08);
  background: #f5f8f6;
  color: var(--ink-secondary);
  font-size: 11.8px;
  font-weight: 540;
  cursor: pointer;
  transition: all 0.18s var(--ease-smooth);
}

.audit-pill.active {
  background: var(--ink);
  border-color: var(--ink);
  color: #ffffff;
}

.audit-well {
  background: #f6f9f7;
  border: 1px solid rgba(20, 32, 26, 0.05);
  border-radius: 16px;
  padding: 6px 10px;
}

/* RIGHT INDEPENDENT VERTICAL PANEL (Dusk-Rose → Lavender-Slate → Nordic Ocean-Teal) */
.vertical-panel {
  position: sticky;
  top: 64px;
  border-radius: 28px;
  padding: 22px 20px 18px;
  color: #ffffff;
  background:
    radial-gradient(circle at 86% 12%, rgba(235, 190, 146, 0.52) 0%, transparent 44%),
    radial-gradient(circle at 12% 10%, rgba(202, 108, 138, 0.56) 0%, transparent 46%),
    radial-gradient(circle at 20% 92%, rgba(34, 128, 152, 0.65) 0%, transparent 54%),
    linear-gradient(166deg, #b86c86 0%, #997994 28%, #5e6d92 56%, #357691 82%, #296b85 100%);
  border: 1px solid rgba(255, 255, 255, 0.24);
  box-shadow:
    0 24px 48px -18px rgba(38, 65, 88, 0.34),
    inset 0 1px 0 rgba(255, 255, 255, 0.34);
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 680px;
}

.vp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.vp-pill-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.2);
  font-size: 12px;
  font-weight: 540;
  color: #ffffff;
}

.vp-circle-btn {
  width: 32px;
  height: 32px;
  border-radius: 999px;
  display: grid;
  place-items: center;
  border: 1px solid rgba(255, 255, 255, 0.22);
  background: rgba(255, 255, 255, 0.14);
  color: #ffffff;
  cursor: pointer;
  transition: transform 0.22s var(--ease-spring), background 0.18s var(--ease-smooth);
}

.vp-circle-btn:hover {
  background: rgba(255, 255, 255, 0.24);
  transform: scale(1.06);
}

.vp-hero {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.vp-eyebrow {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.72);
}

.vp-headline {
  margin: 0;
  font-size: 18px;
  font-weight: 480;
  letter-spacing: -0.02em;
  color: #ffffff;
}

.vp-hero-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-top: 4px;
}

.vp-hero-row strong {
  font-size: 44px;
  font-weight: 380;
  letter-spacing: -0.04em;
  line-height: 1;
  color: #ffffff;
}

.vp-hero-unit {
  font-size: 13px;
  color: rgba(255, 255, 255, 0.78);
}

.vp-meter-meta {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: rgba(255, 255, 255, 0.76);
  margin-top: 4px;
}

.vp-meter {
  height: 5px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.2);
  overflow: hidden;
}

.vp-meter-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #f5a486 0%, #f5d678 52%, #9feaff 100%);
  transition: width 0.5s var(--ease-smooth);
}

/* Underline Text Tabs */
.vp-underline-tabs {
  display: flex;
  align-items: center;
  gap: 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.16);
  padding-bottom: 2px;
}

.vp-utab {
  position: relative;
  border: none;
  background: transparent;
  padding: 6px 0 8px;
  font-size: 12.5px;
  font-weight: 520;
  color: rgba(255, 255, 255, 0.66);
  cursor: pointer;
  transition: color 0.18s var(--ease-smooth);
}

.vp-utab.active {
  color: #ffffff;
  font-weight: 600;
}

.vp-utab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -2px;
  height: 2px;
  border-radius: 999px;
  background: #ffffff;
}

/* 7-Day Health Matrix Strip */
.vp-week-strip {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.vp-week-head {
  display: flex;
  justify-content: space-between;
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.78);
}

.vp-week-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 6px;
}

.vp-day-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
  padding: 7px 2px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.12);
  color: rgba(255, 255, 255, 0.78);
  font-size: 11px;
}

.vp-day-cell.active {
  background: #9feaff;
  border-color: #d9f8a6;
  color: #1b2420;
  font-weight: 620;
}

.vp-day-cell.failed {
  background: #ffe3ad;
  border-color: #ffdb94;
  color: #1b2420;
  box-shadow: 0 6px 14px -4px rgba(15, 23, 42, 0.25);
}

.vp-day-badge {
  display: grid;
  place-items: center;
  height: 14px;
}

/* Quota & Provider List inside Vertical Panel */
.vp-list {
  display: flex;
  flex-direction: column;
  gap: 9px;
  flex: 1;
  max-height: 460px;
  overflow-y: auto;
  scrollbar-width: thin;
}

.quad-money {
  font-size: clamp(17px, 1.6vw, 28px);
  overflow-wrap: anywhere;
}

.vp-q-top strong, .vp-hero-row strong {
  min-width: 0;
  overflow-wrap: anywhere;
}

.vp-quota-item,
.vp-prov-item {
  background: rgba(255, 255, 255, 0.11);
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 16px;
  padding: 11px 13px;
  display: flex;
  flex-direction: column;
  gap: 7px;
  transition: background 0.18s var(--ease-smooth), transform 0.22s var(--ease-spring);
}

.vp-quota-item:hover,
.vp-prov-item:hover {
  background: rgba(255, 255, 255, 0.17);
  transform: translateY(-1px);
}

.vp-q-top,
.vp-p-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  font-size: 12.2px;
}

.vp-q-top span {
  font-size: 11.2px;
  color: rgba(255, 255, 255, 0.76);
}

.vp-q-track {
  height: 5px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  overflow: hidden;
}

.vp-q-fill {
  height: 100%;
  border-radius: 999px;
  background: #9feaff;
}

.vp-q-foot {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: rgba(255, 255, 255, 0.74);
}

.vp-q-foot strong {
  color: #ffffff;
}

.vp-tiles {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px;
  margin-top: 2px;
}

.vp-tile {
  background: rgba(255, 255, 255, 0.1);
  border-radius: 12px;
  padding: 8px 9px;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.vp-tile span {
  font-size: 10px;
  color: rgba(255, 255, 255, 0.72);
}

.vp-tile strong {
  font-size: 13px;
  font-weight: 600;
  color: #ffffff;
}

.vp-p-model {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.8);
}

.vp-p-meta {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: rgba(255, 255, 255, 0.7);
}

.vp-state {
  font-size: 10.5px;
  font-weight: 640;
  padding: 2px 8px;
  border-radius: 999px;
}

.vp-state.is-ok {
  background: rgba(199, 242, 132, 0.24);
  color: #dff9b4;
}

.vp-state.is-err {
  background: rgba(248, 113, 113, 0.28);
  color: #fee2e2;
}

/* Bottom Dual Action Bar */
.vp-foot {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  margin-top: auto;
  padding-top: 8px;
}

.vp-action {
  height: 38px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.22);
  font-size: 12.2px;
  font-weight: 580;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
  transition: transform 0.22s var(--ease-spring), background 0.18s var(--ease-smooth);
}

.vp-action:hover {
  transform: translateY(-1.5px);
}

.vp-action:active {
  transform: scale(0.95);
}

.vp-action-white {
  background: #ffffff;
  border-color: #ffffff;
  color: #1b2420;
  box-shadow: 0 8px 18px -6px rgba(15, 23, 42, 0.25);
}

.vp-action-glass {
  background: rgba(255, 255, 255, 0.14);
  color: #ffffff;
}

.vp-action-glass:hover {
  background: rgba(255, 255, 255, 0.22);
}

.muted-cell {
  color: var(--muted);
  font-size: 12px;
}

.empty-note {
  color: var(--muted);
  font-size: 13px;
  padding: 20px 0;
  text-align: center;
}

@media (max-width: 1180px) {
  .asym-dashboard {
    grid-template-columns: 1fr;
  }
  .vertical-panel {
    position: static;
    min-height: auto;
  }
}

@media (max-width: 900px) {
  .hero-asym-row,
  .bottom-asym-row {
    grid-template-columns: 1fr;
  }
}
</style>
