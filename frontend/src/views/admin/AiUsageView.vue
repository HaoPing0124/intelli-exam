<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  PhArrowsClockwise,
  PhArrowUpRight,
  PhCpu,
  PhCoins,
  PhShieldCheck,
  PhWarningCircle,
  PhSparkle,
  PhPulse,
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
const hasScopeSlot = ref(false)
const railTab = ref<'quota' | 'providers'>('quota')

const dayOptions = [
  { label: '近 1 天', value: 1 },
  { label: '近 7 天', value: 7 },
  { label: '近 30 天', value: 30 },
]

const railTabOptions = [
  { label: '配额分布', value: 'quota' },
  { label: '接入点', value: 'providers' },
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

const budgetPct = computed(() => {
  const s = overview.value?.summary
  const b = overview.value?.budgets
  if (!s || !b) return 0
  return Number(((Number(s.confirmedCost) / Math.max(1, Number(b.dailyBudget))) * 100).toFixed(1))
})

const pinLeftPct = computed(() => Math.max(18, Math.min(88, successRate.value - 8)))

const tokenChartOption = computed(() => {
  const rows = overview.value?.byProvider ?? []
  if (!rows.length) return null
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow',
        shadowStyle: { color: 'rgba(18, 19, 22, 0.035)' },
      },
    },
    legend: {
      top: 0,
      right: 0,
      icon: 'circle',
      itemWidth: 8,
      itemHeight: 8,
      textStyle: { color: '#7c828f', fontSize: 12 },
    },
    grid: { top: 36, left: 10, right: 12, bottom: 6, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((r) => r.model || r.provider),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#474d59', fontSize: 12, margin: 12 },
    },
    yAxis: {
      type: 'value',
      splitLine: { lineStyle: { color: 'rgba(18, 19, 22, 0.06)', type: 'dashed' } },
      axisLabel: { color: '#7c828f', fontSize: 11 },
    },
    series: [
      {
        name: '输入 Tokens',
        type: 'bar',
        barMaxWidth: 32,
        barGap: '20%',
        itemStyle: { color: '#18181b', borderRadius: [10, 10, 4, 4] },
        emphasis: {
          focus: 'series',
          itemStyle: {
            color: '#84a924',
            shadowBlur: 16,
            shadowColor: 'rgba(18, 19, 22, 0.16)',
          },
        },
        blur: { itemStyle: { opacity: 0.32 } },
        data: rows.map((r) => r.inputTokens),
      },
      {
        name: '输出 Tokens',
        type: 'bar',
        barMaxWidth: 32,
        itemStyle: { color: '#c9ea3b', borderRadius: [10, 10, 4, 4] },
        emphasis: {
          focus: 'series',
          itemStyle: {
            color: '#a3c639',
            shadowBlur: 14,
            shadowColor: 'rgba(163, 198, 57, 0.35)',
          },
        },
        blur: { itemStyle: { opacity: 0.32 } },
        data: rows.map((r) => r.outputTokens),
      },
    ],
  }
})

const quotaBars = computed(() => {
  const qs = overview.value?.todayQuotas ?? []
  const b = overview.value?.budgets
  if (!b) return []
  const limitOf = (key: string) => {
    const k = key.toUpperCase()
    if (k.startsWith('COURSE')) return Number(b.courseDailyBudget || 1)
    if (k.startsWith('USER')) return Number(b.userDailyBudget || 1)
    return Number(b.dailyBudget || 1)
  }
  const labelOf = (key: string) => {
    const k = key.toUpperCase()
    if (k.startsWith('COURSE')) return '单课程配额'
    if (k.startsWith('USER')) return '单用户配额'
    return '全局日预算'
  }
  return qs.map((q) => {
    const lim = Math.max(0.01, limitOf(q.scopeKey))
    const pct = Math.min(100, Number(((Number(q.allocated || 0) / lim) * 100).toFixed(1)))
    return {
      key: q.scopeKey,
      label: labelOf(q.scopeKey),
      allocated: Number(q.allocated || 0).toFixed(2),
      limit: lim,
      pct,
      requests: q.requests,
    }
  })
})

const quotaTiles = computed<ChartStatTile[]>(() => {
  const b = overview.value?.budgets
  if (!b) return []
  return [
    { label: '全局日限额', value: `¥${b.dailyBudget}`, color: '#121316' },
    { label: '单课程限额', value: `¥${b.courseDailyBudget}`, color: '#c9ea3b' },
    { label: '单用户限额', value: `¥${b.userDailyBudget}`, color: '#9ca3af' },
  ]
})

function money(v?: number | string | null) {
  if (v === undefined || v === null) return '—'
  return `¥${Number(v).toFixed(4)}`
}

onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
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
      <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
        <div class="head-actions">
          <BenchoSegmented
            :model-value="days"
            :options="dayOptions"
            @update:model-value="switchDays"
          />
          <button class="ui-btn ui-btn-primary" type="button" :disabled="loading" @click="load(1)">
            <PhArrowsClockwise :size="15" :class="{ 'ie-spin': loading }" />
            <span>{{ loading ? '同步中…' : '刷新' }}</span>
          </button>
        </div>
      </Teleport>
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

    <!-- Asymmetric Dashboard: Left Anchor + Compact Grid | Right Independent Vertical Panel -->
    <div v-if="overview" :key="`dash-${refreshKey}`" class="asym-dashboard">
      <!-- LEFT MAIN COLUMN -->
      <div class="asym-main">
        <!-- Giant Oversized Number Visual Anchor -->
        <section class="anchor-zone">
          <div class="anchor-top">
            <div class="anchor-num-block">
              <div class="anchor-eyebrow">
                <span class="ui-pill ui-pill-lime">服务健康度</span>
                <span class="ui-pill">近 {{ days }} 天</span>
              </div>
              <div class="anchor-figure-row">
                <strong class="anchor-giant tabular-nums">{{ successRate }}<small>%</small></strong>
                <div class="anchor-meta">
                  <span class="anchor-delta">成功 {{ overview.summary.successCalls }} 次</span>
                  <span class="anchor-sub">
                    总调用 {{ overview.summary.totalCalls }} · 失败 {{ overview.summary.failedCalls }}
                  </span>
                </div>
              </div>
            </div>

            <!-- Compact 2x1 Auxiliary Stat Strip right next to Anchor -->
            <div class="compact-aux-grid ie-stagger">
              <article class="ui-card ui-card-interactive aux-tile" :class="{ 'is-loading': loading }">
                <div class="aux-head">
                  <span class="aux-ico"><PhCpu :size="15" weight="duotone" /></span>
                  <span class="ui-arrow-btn aux-arr"><PhArrowUpRight :size="13" /></span>
                </div>
                <span class="aux-label">Token 总量</span>
                <strong class="aux-val tabular-nums">{{ totalTokens.toLocaleString('en-US') }}</strong>
                <span class="aux-sub tabular-nums">
                  入 {{ overview.summary.inputTokens.toLocaleString('en-US') }} · 出
                  {{ overview.summary.outputTokens.toLocaleString('en-US') }}
                </span>
              </article>

              <article class="ui-card ui-card-interactive aux-tile" :class="{ 'is-loading': loading }">
                <div class="aux-head">
                  <span class="aux-ico"><PhSparkle :size="15" weight="duotone" /></span>
                  <span class="ui-arrow-btn aux-arr"><PhArrowUpRight :size="13" /></span>
                </div>
                <span class="aux-label">平均响应耗时</span>
                <strong class="aux-val tabular-nums">
                  {{ (overview.summary.avgElapsedMs ?? 0).toLocaleString('en-US') }}<small>ms</small>
                </strong>
                <div class="aux-dots" aria-hidden="true">
                  <span v-for="i in 7" :key="i" :class="{ on: i <= 5 }" />
                </div>
              </article>
            </div>
          </div>

          <!-- Segmented Range Dot Track -->
          <div class="range-track" aria-hidden="true">
            <div class="rseg rseg-stone">
              <i style="left: 28%; top: 55%" />
              <i style="left: 66%; top: 42%" />
            </div>
            <div class="rseg rseg-sand">
              <i style="left: 36%; top: 52%" />
              <i style="left: 74%; top: 44%" />
            </div>
            <div class="rseg rseg-sage">
              <i style="left: 30%; top: 56%" />
              <span class="rpin" :style="{ left: `${pinLeftPct}%` }"><em /></span>
            </div>
          </div>
          <div class="range-scale tabular-nums" aria-hidden="true">
            <span>60%</span>
            <span>85%</span>
            <span>95%</span>
            <strong>{{ successRate }}%</strong>
          </div>
        </section>

        <!-- Compact Organic Dual Cards -->
        <div class="compact-organic-row ie-stagger">
          <article class="organic-glass organic-glass-sage">
            <div class="og-top">
              <div class="og-title">
                <span class="og-ico"><PhCoins :size="15" weight="duotone" /></span>
                <span>全局日预算消耗</span>
              </div>
              <span class="og-arrow"><PhArrowUpRight :size="14" /></span>
            </div>
            <div class="og-body">
              <span class="og-k">已确认费用 · 日限额 ¥{{ overview.budgets.dailyBudget }}</span>
              <div class="og-val-row">
                <strong class="tabular-nums">¥{{ Number(overview.summary.confirmedCost).toFixed(2) }}</strong>
                <span>占比 {{ budgetPct }}%</span>
              </div>
            </div>
            <div class="og-ruler" aria-hidden="true">
              <span v-for="n in 14" :key="n" :class="{ active: n === 5 }" />
            </div>
          </article>

          <article class="organic-glass organic-glass-taupe">
            <div class="og-top">
              <div class="og-title">
                <span class="og-ico"><PhShieldCheck :size="15" weight="duotone" /></span>
                <span>网关与并发守护</span>
              </div>
              <span class="og-arrow"><PhArrowUpRight :size="14" /></span>
            </div>
            <div class="og-body">
              <span class="og-k">活跃模型接入点 · 限流阈值</span>
              <div class="og-val-row">
                <strong class="tabular-nums">{{ overview.providers.length }} 个接入点</strong>
                <span>{{ overview.budgets.rpm }} RPM</span>
              </div>
            </div>
            <div class="og-ruler" aria-hidden="true">
              <span v-for="n in 14" :key="n" :class="{ active: n === 11 }" />
            </div>
          </article>
        </div>

        <!-- Token Distribution Chart -->
        <BoardChartCard
          title="供应商 Token 消耗分布"
          :headline="totalTokens.toLocaleString('en-US')"
          :delta="`${overview.byProvider.length} 个活跃模型`"
          delta-tone="accent"
          :period="`近 ${days} 天`"
          :option="tokenChartOption"
          :height="210"
          :loading="loading"
        />

        <!-- Audit Logs -->
        <section class="ui-card">
          <div class="ui-card-head">
            <h3>调用审计记录</h3>
            <button
              class="ui-btn ui-btn-sm"
              :class="{ 'ui-btn-primary': onlyPending }"
              type="button"
              @click="togglePending"
            >
              {{ onlyPending ? '显示全部调用' : '仅看费用待核对' }}
            </button>
          </div>

          <div v-if="loading && !calls" class="skel-rows">
            <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 36px; margin-bottom: 8px" />
          </div>

          <div v-else-if="calls?.items.length" class="ui-table-wrap">
            <table class="ui-table">
              <thead>
                <tr>
                  <th>时间</th>
                  <th>任务 / 模板</th>
                  <th>供应商 / 模型</th>
                  <th>Token (入/出)</th>
                  <th>费用 (确认/预留)</th>
                  <th>耗时</th>
                  <th>结果</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="c in calls.items" :key="c.id">
                  <td class="muted-cell">{{ formatTime(c.createdAt) }}</td>
                  <td>
                    <strong>{{ c.task }}</strong>
                    <span v-if="c.templateVersion" class="muted-cell"> / {{ c.templateVersion }}</span>
                  </td>
                  <td>{{ c.provider }} · {{ c.model }}</td>
                  <td class="tabular-nums">{{ c.inputTokens }} / {{ c.outputTokens }}</td>
                  <td class="tabular-nums">
                    {{ money(c.cost) }}
                    <span class="muted-cell">({{ money(c.reserved) }})</span>
                  </td>
                  <td class="tabular-nums">{{ c.elapsedMs ?? 0 }} ms</td>
                  <td>
                    <span class="ui-pill" :class="!c.failure ? 'ui-pill-success' : 'ui-pill-danger'">
                      {{ c.failure ? c.failure : 'OK' }}
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-else class="empty-note">暂无符合条件的 AI 调用记录</p>

          <PagerNav v-if="calls" :page="calls" @change="load" />
        </section>
      </div>

      <!-- RIGHT INDEPENDENT VERTICAL PANEL -->
      <aside class="vertical-panel">
        <div class="vp-head">
          <div class="vp-title-wrap">
            <span class="vp-ico"><PhPulse :size="16" weight="duotone" /></span>
            <div>
              <h2>配额与网关纵览</h2>
              <span>实时四维限流监控</span>
            </div>
          </div>
          <span class="ui-pill ui-pill-lime">实时</span>
        </div>

        <div class="vp-hero">
          <span class="vp-hero-label">今日已确认消耗</span>
          <div class="vp-hero-row">
            <strong class="tabular-nums">¥{{ Number(overview.summary.confirmedCost).toFixed(2) }}</strong>
            <span class="vp-hero-pct">占比 {{ budgetPct }}%</span>
          </div>
          <div class="vp-meter">
            <div class="vp-meter-fill" :style="{ width: `${Math.min(100, budgetPct)}%` }" />
          </div>
          <div class="vp-tiles">
            <div v-for="t in quotaTiles" :key="t.label" class="vp-tile">
              <span>{{ t.label }}</span>
              <strong class="tabular-nums">{{ t.value }}</strong>
            </div>
          </div>
        </div>

        <div class="vp-tabs">
          <BenchoSegmented
            :model-value="railTab"
            :options="railTabOptions"
            @update:model-value="(v) => (railTab = v as 'quota' | 'providers')"
          />
        </div>

        <div v-if="railTab === 'quota'" class="vp-list ie-refresh-enter">
          <div v-for="q in quotaBars" :key="q.key" class="vp-quota-item">
            <div class="vp-q-top">
              <strong>{{ q.label }}</strong>
              <span class="tabular-nums">¥{{ q.allocated }} / ¥{{ q.limit }}</span>
            </div>
            <div class="vp-q-track">
              <div class="vp-q-fill" :style="{ width: `${q.pct}%` }" />
            </div>
            <div class="vp-q-foot tabular-nums">
              <span>{{ q.requests }} 次请求</span>
              <strong>{{ q.pct }}%</strong>
            </div>
          </div>
          <p v-if="!quotaBars.length" class="vp-empty">今日暂无配额消耗记录</p>
        </div>

        <div v-else class="vp-list ie-refresh-enter">
          <div v-for="p in overview.providers" :key="p.id" class="vp-prov-item">
            <div class="vp-p-top">
              <strong>{{ p.id }}</strong>
              <span
                class="vp-state"
                :class="p.circuitState === 'CLOSED' ? 'is-ok' : 'is-err'"
              >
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
            class="vp-action"
            type="button"
            :class="{ active: onlyPending }"
            @click="togglePending"
          >
            {{ onlyPending ? '查看全部审计' : '筛选待核对费用' }}
          </button>
          <button class="vp-action vp-action-primary" type="button" :disabled="loading" @click="load(1)">
            <PhArrowsClockwise :size="14" :class="{ 'ie-spin': loading }" />
            <span>立即同步</span>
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

/* Asymmetric 2-Zone Dashboard: Left Fluid Anchor+Grid | Right Independent Vertical Panel */
.asym-dashboard {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 348px;
  gap: 20px;
  align-items: start;
}

.asym-main {
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-width: 0;
}

/* Oversized Number Visual Anchor Zone */
.anchor-zone {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 4px 2px;
}

.anchor-top {
  display: grid;
  grid-template-columns: 1.05fr 1.15fr;
  gap: 18px;
  align-items: center;
}

.anchor-num-block {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.anchor-eyebrow {
  display: flex;
  align-items: center;
  gap: 8px;
}

.anchor-figure-row {
  display: flex;
  align-items: baseline;
  gap: 14px;
  flex-wrap: wrap;
}

.anchor-giant {
  font-size: clamp(50px, 4.8vw, 66px);
  font-weight: 540;
  letter-spacing: -0.045em;
  line-height: 0.96;
  color: var(--ink);
}

.anchor-giant small {
  font-size: 24px;
  font-weight: 480;
  color: var(--muted);
  margin-left: 2px;
}

.anchor-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.anchor-delta {
  font-size: 13px;
  font-weight: 620;
  color: var(--accent);
}

.anchor-sub {
  font-size: 12px;
  color: var(--muted);
}

/* Compact Auxiliary Data Grid */
.compact-aux-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.aux-tile {
  padding: 15px 16px;
  border-radius: 22px;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.aux-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 2px;
}

.aux-ico {
  width: 28px;
  height: 28px;
  border-radius: 999px;
  background: var(--bg-subtle);
  color: var(--ink);
  display: grid;
  place-items: center;
}

.aux-arr {
  width: 28px;
  height: 28px;
}

.aux-label {
  font-size: 12px;
  color: var(--muted);
  font-weight: 520;
}

.aux-val {
  font-size: 24px;
  font-weight: 620;
  letter-spacing: -0.032em;
  color: var(--ink);
  line-height: 1.1;
}

.aux-val small {
  font-size: 13px;
  font-weight: 500;
  color: var(--muted);
  margin-left: 2px;
}

.aux-sub {
  font-size: 11px;
  color: var(--muted);
}

.aux-dots {
  display: flex;
  gap: 4px;
  margin-top: 3px;
}

.aux-dots span {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  background: rgba(18, 19, 22, 0.12);
}

.aux-dots span.on {
  background: var(--obsidian);
}

/* Segmented Range Track */
.range-track {
  display: grid;
  grid-template-columns: 1fr 0.95fr 1.15fr;
  gap: 7px;
}

.rseg {
  position: relative;
  height: 24px;
  border-radius: 9px;
}

.rseg-stone {
  background: linear-gradient(90deg, rgba(168, 162, 158, 0.16), rgba(168, 162, 158, 0.25));
}

.rseg-sand {
  background: linear-gradient(90deg, rgba(214, 184, 140, 0.2), rgba(214, 184, 140, 0.3));
}

.rseg-sage {
  background: linear-gradient(90deg, rgba(163, 198, 57, 0.2), rgba(163, 198, 57, 0.34));
}

.rseg i {
  position: absolute;
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: rgba(18, 19, 22, 0.28);
  transform: translate(-50%, -50%);
}

.rpin {
  position: absolute;
  top: -5px;
  bottom: -4px;
  width: 1.5px;
  background: var(--obsidian);
}

.rpin em {
  position: absolute;
  top: -3px;
  left: 50%;
  width: 7px;
  height: 7px;
  border-radius: 999px;
  background: var(--obsidian);
  transform: translateX(-50%);
}

.range-scale {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--muted);
  margin-top: -8px;
}

.range-scale strong {
  color: var(--ink);
  font-weight: 640;
}

/* Compact Organic Dual Cards */
.compact-organic-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.og-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.og-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 560;
}

.og-ico {
  width: 28px;
  height: 28px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  display: grid;
  place-items: center;
}

.og-arrow {
  width: 28px;
  height: 28px;
  border-radius: 999px;
  background: rgba(18, 19, 22, 0.5);
  display: grid;
  place-items: center;
  transition: transform 0.24s var(--ease-spring), background 0.18s;
}

.organic-glass:hover .og-arrow {
  background: var(--obsidian);
  transform: translate(2px, -2px) scale(1.06);
}

.og-body {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.og-k {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.78);
}

.og-val-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-wrap: wrap;
}

.og-val-row strong {
  font-size: 24px;
  font-weight: 640;
  letter-spacing: -0.03em;
}

.og-val-row span {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.84);
}

.og-ruler {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  height: 15px;
}

.og-ruler span {
  width: 1.5px;
  height: 7px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.34);
}

.og-ruler span.active {
  height: 15px;
  width: 2.5px;
  background: var(--accent-vivid);
}

/* RIGHT INDEPENDENT VERTICAL PANEL (Reference Signature Tall Organic Glass Panel) */
.vertical-panel {
  position: sticky;
  top: 72px;
  border-radius: 28px;
  padding: 22px 20px;
  color: #ffffff;
  background: linear-gradient(162deg, #4b5c34 0%, #68734d 42%, #8e7b6a 78%, #9f7c72 100%);
  border: 1px solid rgba(255, 255, 255, 0.26);
  box-shadow: 0 24px 54px -20px rgba(15, 23, 42, 0.34);
  display: flex;
  flex-direction: column;
  gap: 18px;
  min-height: 640px;
}

.vp-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}

.vp-title-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
}

.vp-ico {
  width: 34px;
  height: 34px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  display: grid;
  place-items: center;
}

.vp-title-wrap h2 {
  font-size: 14.5px;
  font-weight: 620;
  color: #ffffff;
  margin: 0;
}

.vp-title-wrap span {
  font-size: 11.2px;
  color: rgba(255, 255, 255, 0.72);
}

.vp-hero {
  background: rgba(255, 255, 255, 0.11);
  backdrop-filter: blur(12px);
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 20px;
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.vp-hero-label {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.76);
}

.vp-hero-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.vp-hero-row strong {
  font-size: 34px;
  font-weight: 600;
  letter-spacing: -0.036em;
  line-height: 1;
}

.vp-hero-pct {
  font-size: 12px;
  font-weight: 600;
  color: var(--accent-vivid);
}

.vp-meter {
  height: 7px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.18);
  overflow: hidden;
}

.vp-meter-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--accent-vivid);
  transition: width 0.5s var(--ease-smooth);
}

.vp-tiles {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
  margin-top: 2px;
}

.vp-tile {
  background: rgba(18, 19, 22, 0.22);
  border-radius: 12px;
  padding: 8px 9px;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.vp-tile span {
  font-size: 10.5px;
  color: rgba(255, 255, 255, 0.72);
}

.vp-tile strong {
  font-size: 13.5px;
  font-weight: 620;
}

.vp-tabs {
  display: flex;
  justify-content: center;
}

.vp-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex: 1;
}

.vp-quota-item,
.vp-prov-item {
  background: rgba(255, 255, 255, 0.12);
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 16px;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 7px;
  transition: transform 0.22s var(--ease-spring), background 0.18s;
}

.vp-quota-item:hover,
.vp-prov-item:hover {
  transform: translateY(-2px);
  background: rgba(255, 255, 255, 0.18);
}

.vp-q-top,
.vp-q-foot,
.vp-p-top,
.vp-p-meta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
}

.vp-q-top strong,
.vp-p-top strong {
  font-weight: 600;
}

.vp-q-top span,
.vp-q-foot span,
.vp-p-model,
.vp-p-meta {
  font-size: 11.2px;
  color: rgba(255, 255, 255, 0.78);
}

.vp-q-track {
  height: 6px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.2);
  overflow: hidden;
}

.vp-q-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--accent-vivid);
}

.vp-state {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 640;
}

.vp-state.is-ok {
  background: var(--accent-vivid);
  color: var(--obsidian);
}

.vp-state.is-err {
  background: rgba(252, 238, 238, 0.9);
  color: var(--danger);
}

.vp-empty {
  text-align: center;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.72);
  padding: 20px 0;
}

.vp-foot {
  margin-top: auto;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  padding-top: 4px;
}

.vp-action {
  height: 36px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.24);
  background: rgba(255, 255, 255, 0.14);
  color: #ffffff;
  font-size: 12px;
  font-weight: 560;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
  transition: transform 0.2s var(--ease-spring), background 0.18s;
}

.vp-action:hover:not(:disabled) {
  background: rgba(255, 255, 255, 0.24);
  transform: translateY(-1.5px);
}

.vp-action:active:not(:disabled) {
  transform: scale(0.95);
}

.vp-action-primary {
  background: #ffffff;
  border-color: #ffffff;
  color: var(--obsidian);
  font-weight: 620;
}

.vp-action-primary:hover:not(:disabled) {
  background: #f4f6f0;
}

.muted-cell {
  color: var(--muted);
  font-size: 12px;
}

.empty-note {
  margin: 12px 0;
  color: var(--muted);
  font-size: 13px;
  text-align: center;
  padding: 20px 0;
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

@media (max-width: 760px) {
  .anchor-top,
  .compact-aux-grid,
  .compact-organic-row {
    grid-template-columns: 1fr;
  }
}
</style>
