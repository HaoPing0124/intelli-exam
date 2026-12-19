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

const budgetPct = computed(() => {
  const s = overview.value?.summary
  const b = overview.value?.budgets
  if (!s || !b) return 0
  return Number(((Number(s.confirmedCost) / Math.max(1, Number(b.dailyBudget))) * 100).toFixed(1))
})

const pinLeftPct = computed(() => Math.max(12, Math.min(92, successRate.value)))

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
    grid: { top: 38, left: 10, right: 12, bottom: 8, containLabel: true },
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
        barMaxWidth: 34,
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
        barMaxWidth: 34,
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
        shadowStyle: { color: 'rgba(18, 19, 22, 0.035)' },
      },
    },
    grid: { top: 12, left: 10, right: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: 'value',
      max: 100,
      splitLine: { lineStyle: { color: 'rgba(18, 19, 22, 0.06)', type: 'dashed' } },
      axisLabel: { color: '#7c828f', fontSize: 11, formatter: '{value}%' },
    },
    yAxis: {
      type: 'category',
      data: qs.map((q) => labelOf(q.scopeKey)),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#3f4450', fontSize: 12, fontWeight: 560 },
    },
    series: [
      {
        name: '已消耗占比',
        type: 'bar',
        barWidth: 16,
        showBackground: true,
        backgroundStyle: { color: 'rgba(18, 19, 22, 0.055)', borderRadius: 999 },
        itemStyle: { color: '#18181b', borderRadius: 999 },
        emphasis: {
          itemStyle: {
            color: '#84a924',
            shadowBlur: 12,
            shadowColor: 'rgba(132, 169, 36, 0.3)',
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
    { label: '全局日限额', value: `¥${b.dailyBudget}`, color: '#121316' },
    { label: '单课程限额', value: `¥${b.courseDailyBudget}`, color: '#a3c639' },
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
    <!-- Spatial Header Bar -->
    <header class="ui-hero-head">
      <div>
        <h1>你好，管理员</h1>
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

    <!-- Spatial Asymmetric Hero Bento (Breaks rigid 4-equal-box grid) -->
    <section v-if="overview" :key="`hero-${refreshKey}`" class="spatial-hero ie-stagger">
      <!-- Left: Open Borderless Hero Metric + Segmented Range Track -->
      <div class="hero-focal">
        <div class="focal-eyebrow">
          <span class="ui-pill ui-pill-lime">服务健康度</span>
          <span class="ui-pill">近 {{ days }} 天统计</span>
        </div>

        <div class="focal-number-row">
          <strong class="focal-big tabular-nums">{{ successRate }}<small>%</small></strong>
          <div class="focal-meta">
            <span class="focal-delta">成功 {{ overview.summary.successCalls }} 次</span>
            <span class="focal-sub">
              总调用 {{ overview.summary.totalCalls }} · 失败 {{ overview.summary.failedCalls }}
            </span>
          </div>
        </div>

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
            <span class="rpin" :style="{ left: `${Math.max(20, Math.min(86, pinLeftPct - 12))}%` }">
              <em />
            </span>
          </div>
        </div>
        <div class="range-scale tabular-nums" aria-hidden="true">
          <span>60%</span>
          <span>85%</span>
          <span>95%</span>
          <strong>{{ successRate }}%</strong>
        </div>

        <!-- Twin Organic Frosted Gradient Feature Cards right under Hero -->
        <div class="organic-pair">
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
              <span v-for="n in 14" :key="n" :class="{ active: n === 6 }" />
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
      </div>

      <!-- Right: Floating Frosted Glass Bento Metrics + Token Chart -->
      <div class="hero-side">
        <div class="mini-glass-row">
          <article class="ui-card ui-card-interactive mini-glass" :class="{ 'is-loading': loading }">
            <div class="mg-top">
              <span class="mg-ico"><PhCpu :size="16" weight="duotone" /></span>
              <span class="ui-arrow-btn"><PhArrowUpRight :size="15" /></span>
            </div>
            <div class="mg-label">Token 消耗总量</div>
            <div class="mg-val-row">
              <strong class="tabular-nums">{{ totalTokens.toLocaleString('en-US') }}</strong>
              <span class="ui-pill ui-pill-lime">Tokens</span>
            </div>
            <div class="mg-sub tabular-nums">
              输入 {{ overview.summary.inputTokens.toLocaleString('en-US') }} · 输出
              {{ overview.summary.outputTokens.toLocaleString('en-US') }}
            </div>
          </article>

          <article class="ui-card ui-card-interactive mini-glass" :class="{ 'is-loading': loading }">
            <div class="mg-top">
              <span class="mg-ico"><PhSparkle :size="16" weight="duotone" /></span>
              <span class="ui-arrow-btn"><PhArrowUpRight :size="15" /></span>
            </div>
            <div class="mg-label">平均响应与核销</div>
            <div class="mg-val-row">
              <strong class="tabular-nums">{{ (overview.summary.avgElapsedMs ?? 0).toLocaleString('en-US') }}<small>ms</small></strong>
              <span
                class="ui-pill"
                :class="overview.summary.pendingCostCalls > 0 ? 'ui-pill-warn' : 'ui-pill-success'"
              >
                {{ overview.summary.pendingCostCalls > 0 ? `待核对 ${overview.summary.pendingCostCalls}` : '已结清' }}
              </span>
            </div>
            <div class="mg-dots" aria-hidden="true">
              <span v-for="i in 8" :key="i" :class="{ on: i <= 6 }" />
            </div>
          </article>
        </div>

        <BoardChartCard
          title="供应商 Token 消耗分布"
          :headline="totalTokens.toLocaleString('en-US')"
          :delta="`${overview.byProvider.length} 个活跃模型`"
          delta-tone="accent"
          :period="`近 ${days} 天`"
          :option="tokenChartOption"
          :height="205"
          :loading="loading"
        />
      </div>
    </section>

    <!-- Asymmetric Quota + Providers Row -->
    <div v-if="overview" class="mid-bento">
      <BoardChartCard
        title="今日四维配额消耗"
        :headline="`¥${Number(overview.summary.confirmedCost).toFixed(2)}`"
        :delta="`占比 ${budgetPct}%`"
        delta-tone="success"
        period="实时限流"
        :option="quotaChartOption"
        :tiles="quotaTiles"
        :height="175"
        :loading="loading"
      />

      <section class="ui-card ui-card-interactive">
        <div class="ui-card-head">
          <h3>
            <PhShieldCheck :size="17" weight="duotone" class="head-ico" />
            <span>已配置供应商与熔断状态</span>
          </h3>
          <span class="ui-pill ui-pill-lime">{{ overview.providers.length }} 个接入点</span>
        </div>
        <div class="ui-table-wrap">
          <table class="ui-table">
            <thead>
              <tr>
                <th>供应商</th>
                <th>模型</th>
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
    </div>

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
              <th>能力 / 数据类</th>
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
              <td>
                <span class="ui-pill">{{ c.capability }} · {{ c.dataType }}</span>
              </td>
              <td class="tabular-nums">{{ c.inputTokens }} / {{ c.outputTokens }}</td>
              <td class="tabular-nums">
                {{ money(c.cost) }}
                <span class="muted-cell">({{ money(c.reserved) }})</span>
              </td>
              <td class="tabular-nums">{{ c.elapsedMs ?? 0 }} ms</td>
              <td>
                <span
                  class="ui-pill"
                  :class="!c.failure ? 'ui-pill-success' : 'ui-pill-danger'"
                >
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
  </section>
</template>

<style scoped>
.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

/* Spatial Hero Bento */
.spatial-hero {
  display: grid;
  grid-template-columns: 5.3fr 6.7fr;
  gap: 20px;
  align-items: stretch;
}

.hero-focal {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 14px;
  padding: 6px 4px 2px;
}

.focal-eyebrow {
  display: flex;
  align-items: center;
  gap: 8px;
}

.focal-number-row {
  display: flex;
  align-items: baseline;
  gap: 16px;
  flex-wrap: wrap;
}

.focal-big {
  font-size: clamp(44px, 4.2vw, 56px);
  font-weight: 560;
  letter-spacing: -0.042em;
  line-height: 1;
  color: var(--ink);
}

.focal-big small {
  font-size: 22px;
  font-weight: 500;
  color: var(--muted);
  margin-left: 2px;
}

.focal-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.focal-delta {
  font-size: 13px;
  font-weight: 620;
  color: var(--accent);
}

.focal-sub {
  font-size: 12px;
  color: var(--muted);
}

/* Segmented range bar */
.range-track {
  display: grid;
  grid-template-columns: 1fr 0.95fr 1.15fr;
  gap: 7px;
}

.rseg {
  position: relative;
  height: 26px;
  border-radius: 10px;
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
  margin-top: -6px;
}

.range-scale strong {
  color: var(--ink);
  font-weight: 640;
}

/* Organic Twin Cards */
.organic-pair {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin-top: 4px;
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
  width: 30px;
  height: 30px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  display: grid;
  place-items: center;
}

.og-arrow {
  width: 30px;
  height: 30px;
  border-radius: 999px;
  background: rgba(18, 19, 22, 0.52);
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
  height: 16px;
}

.og-ruler span {
  width: 1.5px;
  height: 8px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.34);
}

.og-ruler span.active {
  height: 16px;
  width: 2.5px;
  background: var(--accent-vivid);
}

/* Right Floating Glass Column */
.hero-side {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.mini-glass-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.mini-glass {
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.mg-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.mg-ico {
  width: 34px;
  height: 34px;
  border-radius: 999px;
  background: var(--bg-subtle);
  color: var(--ink);
  display: grid;
  place-items: center;
}

.mg-label {
  font-size: 12.5px;
  color: var(--muted);
  font-weight: 540;
  margin-top: 2px;
}

.mg-val-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.mg-val-row strong {
  font-size: 28px;
  font-weight: 640;
  letter-spacing: -0.035em;
  color: var(--ink);
  line-height: 1.1;
}

.mg-val-row strong small {
  font-size: 14px;
  font-weight: 520;
  color: var(--muted);
  margin-left: 2px;
}

.mg-sub {
  font-size: 11.5px;
  color: var(--muted);
}

.mg-dots {
  display: flex;
  gap: 5px;
  margin-top: 4px;
}

.mg-dots span {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  background: rgba(18, 19, 22, 0.12);
}

.mg-dots span.on {
  background: var(--obsidian);
}

/* Middle Asymmetric Row */
.mid-bento {
  display: grid;
  grid-template-columns: 5fr 7fr;
  gap: 16px;
}

.head-ico {
  color: var(--accent);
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

@media (max-width: 1120px) {
  .spatial-hero,
  .mid-bento {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .organic-pair,
  .mini-glass-row {
    grid-template-columns: 1fr;
  }
}
</style>
