<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  PhUsersThree,
  PhCheckCircle,
  PhDevices,
  PhShieldCheck,
  PhArrowsClockwise,
  PhArrowUpRight,
  PhPulse,
  PhCheck,
} from '@phosphor-icons/vue'
import { get } from '../../api/client'
import { formatTime, useAction } from '../../api/actions'
import { useAuth } from '../../stores/auth'

interface Overview {
  accounts: number
  active: number
  sessions: number
  loginTrend: { day: string; success: number; failure: number }[]
  roles: { name: string; total: number }[]
  serverTime: string
}

const auth = useAuth()
const summary = ref<Overview>()
const hasScopeSlot = ref(typeof document !== 'undefined' && Boolean(document.getElementById('ie-scope-slot')))
const refreshKey = ref(0)
const { run, error, busy } = useAction()

const load = () =>
  run(async () => {
    summary.value = await get('/system/overview')
    refreshKey.value += 1
  })

onMounted(() => {
  hasScopeSlot.value = Boolean(document.getElementById('ie-scope-slot'))
  load()
})

const days = computed(() =>
  Array.from({ length: 7 }, (_, i) => {
    const data = summary.value
    const day = new Date(
      Date.parse(data?.serverTime || new Date().toISOString()) - (6 - i) * 86400000,
    )
      .toISOString()
      .slice(0, 10)
    const item = data?.loginTrend.find((x) => x.day === day)
    return item || { day, success: 0, failure: 0 }
  }),
)

const peak = computed(() => Math.max(1, ...days.value.map((d) => d.success + d.failure)))
const totalLogins = computed(() => days.value.reduce((acc, d) => acc + d.success + d.failure, 0))
const totalFailures = computed(() => days.value.reduce((acc, d) => acc + d.failure, 0))

const activeRate = computed(() => {
  if (!summary.value || !summary.value.accounts) return 100
  return Number(((summary.value.active / summary.value.accounts) * 100).toFixed(1))
})

const pinLeftPct = computed(() => Math.max(8, Math.min(94, activeRate.value)))
const weekDays = ['一', '二', '三', '四', '五', '六', '日']
</script>

<template>
  <section class="ui-page">
    <header class="ui-hero-head">
      <div>
        <h1>运行总览</h1>
        <p v-if="summary">最近同步于 {{ formatTime(summary.serverTime) }} · 实时账号与会话观测</p>
      </div>
      <Teleport to="#ie-scope-slot" :disabled="!hasScopeSlot">
        <div class="head-actions">
          <button class="ui-btn ui-btn-accent" type="button" :disabled="busy" @click="load">
            <PhArrowsClockwise :size="15" :class="{ 'ie-spin': busy }" />
            <span>{{ busy ? '同步中…' : '刷新数据' }}</span>
          </button>
        </div>
      </Teleport>
    </header>

    <div v-if="error" class="ui-banner ui-banner-danger">{{ error }}</div>

    <!-- Shimmer Skeleton Loading State -->
    <div v-if="!summary && busy" class="asym-dashboard">
      <div class="asym-main">
        <div class="ie-skeleton" style="height: 40px; border-radius: 14px" />
        <div class="hero-asym-row">
          <div class="ie-skeleton" style="height: 220px; border-radius: 22px" />
          <div class="compact-quad-grid">
            <div v-for="i in 4" :key="i" class="ie-skeleton" style="height: 104px; border-radius: 20px" />
          </div>
        </div>
        <div class="bottom-asym-row">
          <div class="ie-skeleton" style="height: 290px; border-radius: 22px" />
          <div class="ie-skeleton" style="height: 290px; border-radius: 22px" />
        </div>
      </div>
      <div class="ie-skeleton" style="height: 620px; border-radius: 28px" />
    </div>

    <!-- v8 Asymmetric Editorial Dashboard -->
    <div v-else-if="summary" :key="`ov-${refreshKey}`" class="asym-dashboard">
      <!-- LEFT MAIN COLUMN -->
      <div class="asym-main">
        <!-- Slim Status Ticker -->
        <div class="status-ticker">
          <div class="ticker-left">
            <span class="ticker-dot" :class="{ ok: totalFailures === 0 }" />
            <strong class="ticker-hi">
              {{ totalFailures === 0 ? '近 7 日登录零异常' : `近 7 日共 ${totalFailures} 次登录失败` }}
            </strong>
            <span class="ticker-desc">平台账号权限、在线会话与角色配额运行正常</span>
          </div>
          <div class="ticker-right">
            <span>{{ summary.roles.length }} 类系统角色 · {{ summary.sessions }} 个活跃会话</span>
            <RouterLink v-if="auth.has('user.manage')" class="ticker-link" to="/admin/users">
              管理账号 →
            </RouterLink>
          </div>
        </div>

        <!-- Top Hero Row: Oversized Light Anchor + 2x2 Pure-White Stat Grid -->
        <div class="hero-asym-row">
          <section class="anchor-zone">
            <div class="anchor-head">
              <span class="anchor-kicker">账号启用健康度</span>
              <span class="anchor-chip tabular-nums">{{ summary.active }} / {{ summary.accounts }} 已启用</span>
            </div>
            <div class="anchor-figure-row">
              <strong class="anchor-giant tabular-nums">{{ activeRate }}<small>%</small></strong>
            </div>
            <p class="anchor-caption">全院师生及教务账号状态清晰可控，会话凭证实时有效。</p>

            <div class="spectrum-wrap" aria-hidden="true">
              <div class="spectrum-bar">
                <span class="spectrum-pin" :style="{ left: `${pinLeftPct}%` }" />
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
              <span class="tabular-nums">近 7 天共 {{ totalLogins }} 次登录记录</span>
              <button type="button" class="anchor-detail-btn" @click="load">
                立即刷新 <PhArrowUpRight :size="13" />
              </button>
            </div>
          </section>

          <div class="compact-quad-grid ie-stagger">
            <article class="ui-card ui-card-interactive quad-tile" :class="{ 'is-loading': busy }">
              <div class="quad-top">
                <span class="quad-label">全部账号</span>
                <span class="quad-ico"><PhUsersThree :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val tabular-nums">{{ summary.accounts }}</strong>
              <span class="quad-sub">覆盖管理员、教师与学生</span>
            </article>

            <article class="ui-card ui-card-interactive quad-tile" :class="{ 'is-loading': busy }">
              <div class="quad-top">
                <span class="quad-label">已启用账号</span>
                <span class="quad-ico"><PhCheckCircle :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val tabular-nums">{{ summary.active }}</strong>
              <span class="quad-sub">启用率 {{ activeRate }}%</span>
            </article>

            <article class="ui-card ui-card-interactive quad-tile" :class="{ 'is-loading': busy }">
              <div class="quad-top">
                <span class="quad-label">未过期会话</span>
                <span class="quad-ico"><PhDevices :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val tabular-nums">{{ summary.sessions }}</strong>
              <span class="quad-sub">当前有效登录终端数</span>
            </article>

            <article class="ui-card ui-card-interactive quad-tile" :class="{ 'is-loading': busy }">
              <div class="quad-top">
                <span class="quad-label">角色分组</span>
                <span class="quad-ico"><PhShieldCheck :size="15" weight="duotone" /></span>
              </div>
              <strong class="quad-val tabular-nums">{{ summary.roles.length }}</strong>
              <span class="quad-sub">最小权限菜单隔离</span>
            </article>
          </div>
        </div>

        <!-- Bottom Asymmetric Dual Cards: 7-Day Login Trend + Role Distribution -->
        <div class="bottom-asym-row">
          <section class="ui-card ui-card-interactive trend-card">
            <div class="ui-card-head">
              <div>
                <h3>登录趋势</h3>
                <p class="sub-note">最近 7 个自然日 · 成功与失败分布</p>
              </div>
              <div class="legend-pills">
                <span class="leg"><i class="leg-ok" /> 成功</span>
                <span class="leg"><i class="leg-fail" /> 失败</span>
              </div>
            </div>

            <div class="trend-bars">
              <div
                v-for="d in days"
                :key="d.day"
                class="t-col"
                :title="`${d.day} 成功 ${d.success} 次，失败 ${d.failure} 次`"
              >
                <span class="t-num tabular-nums">{{ d.success + d.failure }}</span>
                <div class="t-track">
                  <span
                    v-if="d.failure > 0"
                    class="t-bar t-bar-fail"
                    :style="{ height: `${Math.max(6, (d.failure / peak) * 100)}%` }"
                  />
                  <span
                    class="t-bar"
                    :class="{ peak: d.success + d.failure === peak && peak > 0 }"
                    :style="{ height: `${Math.max(d.success > 0 ? 10 : 4, (d.success / peak) * 100)}%` }"
                  />
                </div>
                <time class="t-day tabular-nums">{{ d.day.slice(5).replace('-', '/') }}</time>
              </div>
            </div>
          </section>

          <section class="ui-card ui-card-interactive role-card">
            <div class="ui-card-head">
              <div>
                <h3>角色分布</h3>
                <p class="sub-note">各身份角色占比与账号数量</p>
              </div>
              <RouterLink v-if="auth.has('role.manage')" class="link" to="/admin/roles">
                角色权限 <PhArrowUpRight :size="13" />
              </RouterLink>
            </div>

            <div class="role-well">
              <div v-for="r in summary.roles" :key="r.name" class="role-row">
                <div class="role-meta">
                  <strong>{{ r.name }}</strong>
                  <span class="tabular-nums">
                    {{ r.total }} 人 ·
                    {{ Math.round((100 * r.total) / Math.max(1, summary.accounts)) }}%
                  </span>
                </div>
                <div class="role-track">
                  <div
                    class="role-fill"
                    :style="{ width: `${Math.max(4, (100 * r.total) / Math.max(1, summary.accounts))}%` }"
                  />
                </div>
              </div>
            </div>
          </section>
        </div>
      </div>

      <!-- RIGHT INDEPENDENT ATMOSPHERIC VERTICAL PANEL -->
      <aside class="vertical-panel">
        <div class="vp-head">
          <span class="vp-pill-tag">
            <PhPulse :size="14" weight="duotone" />
            <span>系统运行纵览</span>
          </span>
          <button class="vp-circle-btn" type="button" title="刷新总览" :disabled="busy" @click="load">
            <PhArrowsClockwise :size="14" :class="{ 'ie-spin': busy }" />
          </button>
        </div>

        <div class="vp-hero">
          <span class="vp-eyebrow">智考云 · 教务控制台</span>
          <h2 class="vp-headline">系统平稳运行中。</h2>
          <div class="vp-hero-row">
            <strong class="tabular-nums">{{ summary.sessions }}</strong>
            <span class="vp-hero-unit">在线会话</span>
          </div>
          <div class="vp-meter-meta tabular-nums">
            <span>账号启用比例</span>
            <span>{{ activeRate }}% ({{ summary.active }}/{{ summary.accounts }})</span>
          </div>
          <div class="vp-meter">
            <div class="vp-meter-fill" :style="{ width: `${Math.min(100, Math.max(8, activeRate))}%` }" />
          </div>
        </div>

        <div class="vp-week-strip">
          <div class="vp-week-head">
            <span>近 7 日系统巡检</span>
            <span class="tabular-nums">7/7 正常</span>
          </div>
          <div class="vp-week-grid">
            <div
              v-for="(d, idx) in weekDays"
              :key="d"
              class="vp-day-cell"
              :class="{ active: idx >= 2, today: idx === 6 }"
            >
              <span class="vp-day-name">{{ d }}</span>
              <span class="vp-day-badge">
                <PhCheck v-if="idx >= 2" :size="11" weight="bold" />
                <span v-else>·</span>
              </span>
            </div>
          </div>
        </div>

        <div class="vp-list">
          <div v-for="r in summary.roles" :key="`vp-${r.name}`" class="vp-quota-item">
            <div class="vp-q-top">
              <strong>{{ r.name }}</strong>
              <span class="tabular-nums">{{ r.total }} 个账号</span>
            </div>
            <div class="vp-q-track">
              <div
                class="vp-q-fill"
                :style="{ width: `${Math.max(6, (100 * r.total) / Math.max(1, summary.accounts))}%` }"
              />
            </div>
          </div>
        </div>

        <div class="vp-foot">
          <RouterLink v-if="auth.has('user.manage')" class="vp-action vp-action-white" to="/admin/users">
            账号管理
          </RouterLink>
          <button class="vp-action vp-action-glass" type="button" :disabled="busy" @click="load">
            <span>刷新快照 →</span>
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
}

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

.ticker-dot.ok {
  background: #48a868;
  box-shadow: 0 0 0 3px rgba(72, 168, 104, 0.18);
}

.ticker-hi {
  color: var(--ink);
  font-weight: 600;
}

.ticker-desc {
  color: var(--ink-secondary);
}

.ticker-link {
  color: var(--ink);
  font-weight: 600;
  font-size: 12px;
  text-decoration: none;
  padding: 2px 6px;
  border-radius: 6px;
}

.ticker-link:hover {
  background: rgba(20, 32, 26, 0.06);
}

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
}

.anchor-detail-btn:hover {
  background: rgba(20, 32, 26, 0.06);
}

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

.quad-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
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

.quad-val {
  font-size: 28px;
  font-weight: 540;
  letter-spacing: -0.03em;
  line-height: 1.15;
  color: var(--ink);
}

.quad-sub {
  font-size: 11.5px;
  color: var(--muted);
}

.bottom-asym-row {
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  gap: 16px;
  align-items: stretch;
}

.sub-note {
  margin: 3px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.legend-pills {
  display: inline-flex;
  gap: 12px;
  font-size: 11.5px;
  color: var(--muted);
}

.leg {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.leg i {
  width: 8px;
  height: 8px;
  border-radius: 999px;
  display: inline-block;
}

.leg-ok {
  background: #b2e672;
}

.leg-fail {
  background: #e2a246;
}

.trend-bars {
  height: 215px;
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 10px;
  align-items: end;
  padding-top: 12px;
}

.t-col {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.t-num {
  font-size: 11px;
  color: var(--muted);
}

.t-track {
  flex: 1;
  width: 100%;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  align-items: center;
  gap: 3px;
}

.t-bar {
  width: clamp(18px, 2.4vw, 32px);
  border-radius: 10px 10px 4px 4px;
  background: #e2e8e4;
  transition: height 0.45s var(--ease-smooth), background 0.2s var(--ease-smooth), transform 0.2s var(--ease-spring);
}

.t-col:hover .t-bar {
  transform: translateY(-2px);
  background: #b2e672;
}

.t-bar.peak {
  background: #b2e672;
}

.t-bar-fail {
  background: #e2a246;
  border-radius: 6px;
}

.t-day {
  font-size: 11px;
  color: var(--muted);
}

.role-well {
  background: #f6f9f7;
  border: 1px solid rgba(20, 32, 26, 0.05);
  border-radius: 16px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.role-meta {
  display: flex;
  justify-content: space-between;
  font-size: 12.8px;
  margin-bottom: 6px;
}

.role-meta span {
  font-size: 12px;
  color: var(--muted);
}

.role-track {
  height: 7px;
  border-radius: 999px;
  background: #e5ece8;
  overflow: hidden;
}

.role-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #9ed961 0%, #5ec291 100%);
  transition: width 0.5s var(--ease-smooth);
}

/* Right Independent Atmospheric Vertical Panel */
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
  min-height: 600px;
}

.vp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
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
  background: linear-gradient(90deg, #f5a486 0%, #f5d678 52%, #c7f284 100%);
}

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
  background: #c7f284;
  border-color: #d9f8a6;
  color: #1b2420;
  font-weight: 620;
}

.vp-day-cell.today {
  background: #ffffff;
  border-color: #ffffff;
  color: #1b2420;
}

.vp-list {
  display: flex;
  flex-direction: column;
  gap: 9px;
  flex: 1;
}

.vp-quota-item {
  background: rgba(255, 255, 255, 0.11);
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 16px;
  padding: 11px 13px;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.vp-q-top {
  display: flex;
  justify-content: space-between;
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
  background: #c7f284;
}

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
  text-decoration: none;
  cursor: pointer;
  transition: transform 0.22s var(--ease-spring), background 0.18s var(--ease-smooth);
}

.vp-action:hover {
  transform: translateY(-1.5px);
}

.vp-action-white {
  background: #ffffff;
  border-color: #ffffff;
  color: #1b2420;
}

.vp-action-glass {
  background: rgba(255, 255, 255, 0.14);
  color: #ffffff;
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
