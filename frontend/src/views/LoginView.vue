<script setup lang="ts">
import { ref } from 'vue'
import {
  PhArrowRight,
  PhArrowUpRight,
  PhUser,
  PhKeyhole,
  PhEye,
  PhEyeSlash,
  PhCircleNotch,
  PhInfo,
  PhSparkle,
  PhShieldCheck,
  PhBookOpenText,
} from '@phosphor-icons/vue'
import BrandMark from '../components/BrandMark.vue'
import ServiceStatus from '../components/ServiceStatus.vue'
import { useAuth } from '../stores/auth'
import { normalizeError } from '../api/client'

const auth = useAuth()
const account = ref('')
const password = ref('')
const visible = ref(false)
const busy = ref(false)
const error = ref('')
const help = ref(false)

async function login() {
  if (busy.value) return
  error.value = ''
  busy.value = true
  try {
    await auth.login(account.value.trim(), password.value)
  } catch (e) {
    error.value = normalizeError(e).message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <main class="sign">
    <!-- Subtle organic pearl-sage ambient mist -->
    <div class="ambient ambient-a" aria-hidden="true" />
    <div class="ambient ambient-b" aria-hidden="true" />

    <!-- Left: Airy Editorial Showcase inspired by quiet-luxury glass dashboards -->
    <section class="showcase">
      <div class="showcase-top">
        <BrandMark />
        <span class="edition-pill">
          <span class="live-dot" />
          教研版 · 2026
        </span>
      </div>

      <div class="hero-copy">
        <h1>
          让命题、监考与学情，<br />
          回归清晰与秩序
        </h1>
        <p>
          智考云将课件溯源命题、智能组卷与服务端量化诊断收束于同一安静、高密度的教研空间。
        </p>
      </div>

      <!-- Tactile Bento Preview inspired by organic glass dashboards -->
      <div class="bento-stack ie-stagger">
        <!-- Hero Metric Card with segmented range indicator -->
        <article class="glass-metric">
          <div class="gm-head">
            <div class="gm-score">
              <strong class="tabular-nums">98.6<small>%</small></strong>
              <div class="gm-meta">
                <span class="gm-delta">+12.4% 较上月</span>
                <span class="gm-sub">课件原句溯源命中率 · 实时校验</span>
              </div>
            </div>
            <span class="arrow-circle" aria-hidden="true">
              <PhArrowUpRight :size="15" />
            </span>
          </div>

          <!-- Segmented range dot track -->
          <div class="range-track" aria-hidden="true">
            <div class="seg seg-stone">
              <i style="left: 26%; top: 58%" />
              <i style="left: 62%; top: 40%" />
            </div>
            <div class="seg seg-sand">
              <i style="left: 34%; top: 48%" />
              <i style="left: 72%; top: 55%" />
            </div>
            <div class="seg seg-sage">
              <i style="left: 30%; top: 52%" />
              <span class="pin" style="left: 76%">
                <em />
              </span>
            </div>
          </div>
          <div class="range-scale tabular-nums" aria-hidden="true">
            <span>60%</span>
            <span>80%</span>
            <span>90%</span>
            <strong>98.6%</strong>
          </div>
        </article>

        <!-- Twin Organic Tinted Frosted Cards (Muted Olive-Sage & Warm Taupe) -->
        <div class="twin-cards">
          <article class="organic-card organic-sage">
            <div class="oc-top">
              <div class="oc-title">
                <span class="oc-ico"><PhBookOpenText :size="15" weight="duotone" /></span>
                <span>AI 溯源题库</span>
              </div>
              <span class="oc-arrow" aria-hidden="true">
                <PhArrowUpRight :size="14" />
              </span>
            </div>
            <div class="oc-body">
              <span class="oc-k">已入库校验题目</span>
              <div class="oc-val-row">
                <strong class="tabular-nums">12,340</strong>
                <span>人工审核通过</span>
              </div>
            </div>
            <div class="oc-ruler" aria-hidden="true">
              <span v-for="n in 14" :key="n" :class="{ active: n === 10 }" />
            </div>
          </article>

          <article class="organic-card organic-taupe">
            <div class="oc-top">
              <div class="oc-title">
                <span class="oc-ico"><PhShieldCheck :size="15" weight="duotone" /></span>
                <span>AI 网关守护</span>
              </div>
              <span class="oc-arrow" aria-hidden="true">
                <PhArrowUpRight :size="14" />
              </span>
            </div>
            <div class="oc-body">
              <span class="oc-k">四维配额与熔断可用性</span>
              <div class="oc-val-row">
                <strong class="tabular-nums">99.92%</strong>
                <span>CLOSED</span>
              </div>
            </div>
            <div class="oc-ruler" aria-hidden="true">
              <span v-for="n in 14" :key="n" :class="{ active: n === 12 }" />
            </div>
          </article>
        </div>
      </div>

      <div class="showcase-foot">
        <span><PhSparkle :size="13" weight="duotone" /> 服务端真实统计注入，杜绝模型编造分数</span>
      </div>
    </section>

    <!-- Right: Floating Frosted White Auth Card -->
    <section class="signin">
      <div class="card-shell">
        <form class="auth-card" @submit.prevent="login">
          <header class="card-top">
            <span class="welcome-tag">欢迎回来</span>
            <h2>登录智考云</h2>
            <p class="muted">使用学校或教务处分配的账号进入工作空间</p>
          </header>

          <div class="field-group">
            <label for="account">账号</label>
            <div class="input-box">
              <PhUser :size="17" class="ico" />
              <input
                id="account"
                v-model.trim="account"
                placeholder="学号、工号或管理员账号"
                autocomplete="username"
                required
                maxlength="60"
                autocapitalize="off"
              />
            </div>
          </div>

          <div class="field-group">
            <div class="label-row">
              <label for="password">密码</label>
              <button
                type="button"
                class="forgot"
                tabindex="-1"
                :aria-expanded="help"
                @click="help = !help"
              >
                忘记密码？
              </button>
            </div>
            <div class="input-box">
              <PhKeyhole :size="17" class="ico" />
              <input
                id="password"
                v-model="password"
                :type="visible ? 'text' : 'password'"
                autocomplete="current-password"
                required
                maxlength="72"
                placeholder="请输入登录密码"
              />
              <button
                type="button"
                class="eye-btn"
                tabindex="-1"
                :aria-label="visible ? '隐藏密码' : '显示密码'"
                @click="visible = !visible"
              >
                <component :is="visible ? PhEyeSlash : PhEye" :size="17" />
              </button>
            </div>
          </div>

          <p v-if="help" class="ui-banner ui-banner-info hint">
            <PhInfo :size="16" weight="duotone" />
            <span>请联系教务管理员核验身份并重置密码。</span>
          </p>
          <p v-if="error" role="alert" class="ui-banner ui-banner-danger err">{{ error }}</p>

          <button class="ui-btn ui-btn-accent enter" :disabled="busy">
            <span>{{ busy ? '正在验证身份…' : '进入工作台' }}</span>
            <component
              :is="busy ? PhCircleNotch : PhArrowRight"
              :size="16"
              class="enter-arrow"
              :class="{ 'ie-spin': busy }"
            />
          </button>
        </form>
      </div>

      <footer>
        <ServiceStatus />
        <span>IntelliExam · 智考云</span>
      </footer>
    </section>
  </main>
</template>

<style scoped>
.sign {
  position: relative;
  min-height: 100dvh;
  display: grid;
  grid-template-columns: minmax(0, 1.28fr) minmax(420px, 0.88fr);
  background:
    radial-gradient(circle at 12% 14%, rgba(214, 238, 226, 0.55) 0%, transparent 45%),
    radial-gradient(circle at 86% 18%, rgba(218, 232, 244, 0.48) 0%, transparent 46%),
    #f3f6f4;
  padding: 18px;
  gap: 18px;
  overflow: hidden;
}

/* Soft organic ambient washes — quiet sage & warm pearl, zero purple/red */
.ambient {
  position: absolute;
  border-radius: 999px;
  filter: blur(80px);
  pointer-events: none;
  z-index: 0;
}

.ambient-a {
  width: 520px;
  height: 520px;
  top: -160px;
  left: -120px;
  background: radial-gradient(circle, rgba(184, 235, 120, 0.24) 0%, rgba(184, 235, 120, 0) 70%);
}

.ambient-b {
  width: 480px;
  height: 480px;
  bottom: -160px;
  right: 12%;
  background: radial-gradient(circle, rgba(109, 138, 168, 0.18) 0%, rgba(109, 138, 168, 0) 70%);
}

/* Left Airy Editorial Showcase */
.showcase {
  position: relative;
  z-index: 1;
  border-radius: 26px;
  background: linear-gradient(145deg, rgba(255, 255, 255, 0.78) 0%, rgba(246, 247, 245, 0.68) 100%);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border: 1px solid rgba(255, 255, 255, 0.85);
  box-shadow: 0 12px 40px -16px rgba(15, 23, 42, 0.08);
  padding: clamp(26px, 3.2vw, 44px);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 22px;
}

.showcase-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.edition-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.9);
  border: 1px solid var(--border-hairline);
  font-size: 11.5px;
  font-weight: 560;
  color: var(--ink-secondary);
  box-shadow: var(--shadow-xs);
}

.live-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  background: var(--accent-vivid);
  box-shadow: 0 0 0 3px rgba(163, 198, 57, 0.22);
}

.hero-copy {
  max-width: 500px;
}

.hero-copy h1 {
  font-size: clamp(28px, 2.8vw, 40px);
  font-weight: 680;
  letter-spacing: -0.032em;
  line-height: 1.18;
  color: var(--ink);
}

.hero-copy p {
  margin-top: 12px;
  font-size: 13.8px;
  line-height: 1.65;
  color: var(--ink-secondary);
}

/* Bento Preview Stack */
.bento-stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.glass-metric {
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid var(--border-hairline);
  border-radius: 22px;
  padding: 18px 20px;
  box-shadow: var(--shadow-card);
  transition:
    transform 0.26s var(--ease-spring),
    box-shadow 0.26s var(--ease-smooth),
    border-color 0.22s var(--ease-smooth);
}

.glass-metric:hover {
  transform: translateY(-2.5px);
  box-shadow: var(--shadow-card-hover);
  border-color: var(--border-strong);
}

.gm-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.gm-score {
  display: flex;
  align-items: baseline;
  gap: 14px;
  flex-wrap: wrap;
}

.gm-score strong {
  font-size: 36px;
  font-weight: 680;
  letter-spacing: -0.036em;
  line-height: 1;
  color: var(--ink);
}

.gm-score strong small {
  font-size: 18px;
  font-weight: 560;
  color: var(--muted);
  margin-left: 2px;
}

.gm-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.gm-delta {
  font-size: 12px;
  font-weight: 620;
  color: var(--accent);
}

.gm-sub {
  font-size: 11.8px;
  color: var(--muted);
}

.arrow-circle {
  width: 30px;
  height: 30px;
  border-radius: 999px;
  display: grid;
  place-items: center;
  background: var(--bg-subtle);
  color: var(--ink);
  border: 1px solid var(--border-hairline);
  transition:
    transform 0.24s var(--ease-spring),
    background 0.18s var(--ease-smooth),
    color 0.18s var(--ease-smooth);
}

.glass-metric:hover .arrow-circle {
  background: var(--obsidian);
  color: #ffffff;
  transform: translate(1.5px, -1.5px);
}

/* Segmented range bar inspired by reference screenshot */
.range-track {
  display: grid;
  grid-template-columns: 1fr 0.9fr 1.1fr;
  gap: 6px;
  margin-top: 16px;
}

.seg {
  position: relative;
  height: 24px;
  border-radius: 8px;
  overflow: visible;
}

.seg-stone {
  background: linear-gradient(90deg, rgba(168, 162, 158, 0.16), rgba(168, 162, 158, 0.24));
}

.seg-sand {
  background: linear-gradient(90deg, rgba(196, 178, 146, 0.18), rgba(196, 178, 146, 0.28));
}

.seg-sage {
  background: linear-gradient(90deg, rgba(163, 198, 57, 0.18), rgba(132, 178, 36, 0.28));
}

.seg i {
  position: absolute;
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: rgba(20, 21, 23, 0.26);
  transform: translate(-50%, -50%);
}

.pin {
  position: absolute;
  top: -5px;
  bottom: -4px;
  width: 1.5px;
  background: var(--obsidian);
  transition: transform 0.3s var(--ease-spring);
}

.glass-metric:hover .pin {
  transform: translateX(3px);
}

.pin em {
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
  margin-top: 6px;
  font-size: 11px;
  color: var(--muted);
}

.range-scale strong {
  color: var(--ink);
  font-weight: 640;
}

/* Twin Organic Tinted Glass Cards */
.twin-cards {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.organic-card {
  border-radius: 22px;
  padding: 16px 18px;
  color: #ffffff;
  display: flex;
  flex-direction: column;
  gap: 14px;
  position: relative;
  overflow: hidden;
  transition:
    transform 0.26s var(--ease-spring),
    box-shadow 0.26s var(--ease-smooth);
}

.organic-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 18px 34px -14px rgba(15, 23, 42, 0.26);
}

.organic-sage {
  background:
    radial-gradient(circle at 86% 14%, rgba(235, 190, 146, 0.48) 0%, transparent 48%),
    radial-gradient(circle at 14% 12%, rgba(202, 108, 138, 0.52) 0%, transparent 50%),
    linear-gradient(150deg, #b86c86 0%, #6d7496 52%, #2f7490 100%);
  border: 1px solid rgba(255, 255, 255, 0.26);
  box-shadow: 0 18px 36px -16px rgba(47, 116, 144, 0.36);
}

.organic-taupe {
  background:
    radial-gradient(circle at 88% 16%, rgba(184, 235, 120, 0.34) 0%, transparent 50%),
    linear-gradient(148deg, #274857 0%, #2f6c82 55%, #3d8594 100%);
  border: 1px solid rgba(255, 255, 255, 0.22);
  box-shadow: 0 18px 36px -16px rgba(39, 72, 87, 0.34);
}

.oc-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.oc-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 560;
}

.oc-ico {
  width: 28px;
  height: 28px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.16);
  display: grid;
  place-items: center;
}

.oc-arrow {
  width: 28px;
  height: 28px;
  border-radius: 999px;
  background: rgba(20, 21, 23, 0.56);
  display: grid;
  place-items: center;
  transition:
    transform 0.24s var(--ease-spring),
    background 0.18s var(--ease-smooth);
}

.organic-card:hover .oc-arrow {
  background: var(--obsidian);
  transform: translate(1.5px, -1.5px) scale(1.06);
}

.oc-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.oc-k {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.76);
}

.oc-val-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.oc-val-row strong {
  font-size: 24px;
  font-weight: 660;
  letter-spacing: -0.03em;
}

.oc-val-row span {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.8);
}

.oc-ruler {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  height: 16px;
  padding-top: 2px;
}

.oc-ruler span {
  width: 1.5px;
  height: 8px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.34);
  transition: height 0.22s var(--ease-spring);
}

.oc-ruler span.active {
  height: 15px;
  width: 2.5px;
  background: #e5f39c;
}

.organic-card:hover .oc-ruler span.active {
  height: 18px;
}

.showcase-foot {
  font-size: 12px;
  color: var(--muted);
  display: flex;
  align-items: center;
  gap: 6px;
}

.showcase-foot span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

/* Right Auth Section */
.signin {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-rows: 1fr auto;
  padding: 18px 16px 8px;
}

.card-shell {
  display: grid;
  place-items: center;
}

.auth-card {
  width: min(100%, 396px);
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
  border: 1px solid rgba(255, 255, 255, 0.95);
  border-radius: 26px;
  padding: 34px 30px 30px;
  box-shadow: 0 18px 46px -16px rgba(15, 23, 42, 0.1), 0 1px 2px rgba(15, 23, 42, 0.04);
  animation: iePopIn 0.42s var(--ease-spring) both;
}

.card-top {
  margin-bottom: 24px;
}

.welcome-tag {
  display: inline-flex;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  background: var(--accent-soft);
  color: var(--accent);
  border: 1px solid rgba(63, 98, 18, 0.14);
  margin-bottom: 10px;
}

h2 {
  font-size: 22px;
  font-weight: 680;
  letter-spacing: -0.028em;
  color: var(--ink);
}

.card-top .muted {
  margin-top: 5px;
  font-size: 13px;
  color: var(--muted);
}

.field-group {
  margin-bottom: 15px;
}

.label-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

label {
  font-weight: 580;
  font-size: 12.5px;
  color: var(--ink);
  display: block;
  margin-bottom: 6px;
}

.label-row label {
  margin-bottom: 0;
}

.forgot {
  font-size: 12px;
  font-weight: 550;
  color: var(--ink-secondary);
  padding: 2px 7px;
  border-radius: 999px;
  cursor: pointer;
  transition:
    background 0.16s var(--ease-smooth),
    color 0.16s var(--ease-smooth),
    transform 0.16s var(--ease-spring);
}

.forgot:hover {
  background: var(--bg-subtle);
  color: var(--ink);
}

.forgot:active {
  transform: scale(0.95);
}

.input-box {
  display: flex;
  align-items: center;
  border: 1px solid var(--border-strong);
  padding-left: 13px;
  gap: 9px;
  border-radius: 13px;
  background: #fafafa;
  color: var(--muted);
  transition:
    border-color var(--dur-fast) var(--ease-smooth),
    box-shadow var(--dur-fast) var(--ease-smooth),
    background var(--dur-fast) var(--ease-smooth);
}

.input-box:hover {
  border-color: rgba(20, 21, 23, 0.24);
  background: #ffffff;
}

.input-box:focus-within {
  border-color: var(--obsidian);
  background: #ffffff;
  box-shadow: 0 0 0 3px var(--accent-ring);
  color: var(--ink);
}

.ico {
  flex: none;
}

.input-box input {
  background: transparent;
  border: 0;
  padding: 11px 10px 11px 0;
  outline: 0;
  color: var(--ink);
  font-size: 13.5px;
  flex: 1;
  min-width: 0;
}

.eye-btn {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  color: var(--muted);
  border-radius: 999px;
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-smooth),
    background var(--dur-fast) var(--ease-smooth),
    transform var(--dur-fast) var(--ease-spring);
}

.eye-btn:hover {
  color: var(--ink);
  background: var(--bg-subtle);
}

.eye-btn:active {
  transform: scale(0.9);
}

.hint,
.err {
  margin-bottom: 14px;
  font-size: 12px;
}

.enter {
  width: 100%;
  height: 42px;
  font-size: 13.8px;
  margin-top: 8px;
}

.enter:hover:not(:disabled) .enter-arrow:not(.ie-spin) {
  transform: translateX(3px);
}

footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: var(--muted);
  font-size: 11.8px;
  padding: 0 6px;
}

@media (max-width: 960px) {
  .sign {
    grid-template-columns: 1fr;
    padding: 12px;
  }
  .showcase {
    display: none;
  }
}
</style>
