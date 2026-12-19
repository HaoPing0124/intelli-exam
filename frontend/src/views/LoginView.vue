<script setup lang="ts">
import { ref } from 'vue'
import {
  PhArrowRight,
  PhUser,
  PhKeyhole,
  PhEye,
  PhEyeSlash,
  PhCircleNotch,
  PhInfo,
  PhSparkle,
  PhShieldCheck,
  PhChartLineUp,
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
    <!-- Left: BoardUI Obsidian Showcase with floating bento stat cards -->
    <section class="showcase">
      <div class="grid-bg" aria-hidden="true" />
      <div class="glow-orb" aria-hidden="true" />

      <div class="brand-wrap">
        <BrandMark />
      </div>

      <div class="hero-copy">
        <span class="eyebrow">IntelliExam · 智考云 2.0</span>
        <h1>面向高校的<br />智能考试与学情工作台</h1>
        <p>将课件溯源命题、智能组卷、防作弊监考与个体学情诊断收束于同一高密度工作空间。</p>
      </div>

      <!-- BoardUI-style floating live preview widgets -->
      <div class="bento-preview" aria-hidden="true">
        <div class="mini-card">
          <div class="mini-top">
            <span>课件溯源命中率</span>
            <span class="mini-delta">+12.4%</span>
          </div>
          <strong class="tabular-nums">98.6%</strong>
          <div class="mini-bars">
            <span style="height: 42%" />
            <span style="height: 62%" />
            <span style="height: 55%" />
            <span style="height: 78%" />
            <span style="height: 92%" class="hi" />
            <span style="height: 86%" class="hi" />
          </div>
        </div>

        <div class="mini-card">
          <div class="mini-top">
            <span>AI 网关可用性</span>
            <span class="mini-delta">CLOSED</span>
          </div>
          <strong class="tabular-nums">99.92%</strong>
          <div class="mini-list">
            <div><PhSparkle :size="13" /><span>R10 溯源出题与人工审核</span></div>
            <div><PhChartLineUp :size="13" /><span>R12 服务端量化诊断报告</span></div>
            <div><PhShieldCheck :size="13" /><span>R20 四维配额与熔断保护</span></div>
          </div>
        </div>
      </div>

      <p class="foot-note">BoardUI × Bencho Design System · Academic Edition</p>
    </section>

    <!-- Right: Crisp BoardUI Auth Card on #F7F7F8 canvas -->
    <section class="signin">
      <div class="card-shell">
        <form class="auth-card" @submit.prevent="login">
          <header class="card-top">
            <h2>登录智考云</h2>
            <p class="muted">使用学校或机构分配的账号继续</p>
          </header>

          <div class="field-group">
            <label for="account">账号</label>
            <div class="input-box">
              <PhUser :size="18" class="ico" />
              <input
                id="account"
                v-model.trim="account"
                placeholder="请输入学号、工号或管理员账号"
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
                :aria-expanded="help"
                @click="help = !help"
              >
                忘记密码？
              </button>
            </div>
            <div class="input-box">
              <PhKeyhole :size="18" class="ico" />
              <input
                id="password"
                v-model="password"
                :type="visible ? 'text' : 'password'"
                autocomplete="current-password"
                required
                maxlength="72"
                placeholder="请输入密码"
              />
              <button
                type="button"
                class="eye-btn"
                :aria-label="visible ? '隐藏密码' : '显示密码'"
                @click="visible = !visible"
              >
                <component :is="visible ? PhEyeSlash : PhEye" :size="18" />
              </button>
            </div>
          </div>

          <p v-if="help" class="ui-banner ui-banner-info hint">
            <PhInfo :size="16" weight="duotone" />
            <span>请联系教务管理员核验身份并重置密码。</span>
          </p>
          <p v-if="error" role="alert" class="ui-banner ui-banner-danger err">{{ error }}</p>

          <button class="ui-btn ui-btn-primary enter" :disabled="busy">
            <span>{{ busy ? '正在登录…' : '登录' }}</span>
            <component
              :is="busy ? PhCircleNotch : PhArrowRight"
              :size="17"
              :class="{ 'ie-spin': busy }"
            />
          </button>
        </form>
      </div>

      <footer>
        <ServiceStatus />
        <span>IntelliExam</span>
      </footer>
    </section>
  </main>
</template>

<style scoped>
.sign {
  min-height: 100dvh;
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  background: var(--bg-canvas);
  padding: 14px;
  gap: 14px;
}

.showcase {
  position: relative;
  overflow: hidden;
  border-radius: 22px;
  background: #09090b;
  color: #fafafa;
  padding: clamp(28px, 3.6vw, 52px);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  border: 1px solid rgba(255, 255, 255, 0.08);
}

.grid-bg {
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(255, 255, 255, 0.1) 1px, transparent 1px);
  background-size: 22px 22px;
  mask-image: radial-gradient(circle at 25% 25%, #000 30%, transparent 80%);
  pointer-events: none;
}

.glow-orb {
  position: absolute;
  width: 520px;
  height: 520px;
  right: -160px;
  top: -160px;
  border-radius: 999px;
  background: radial-gradient(circle, rgba(99, 102, 241, 0.34) 0%, rgba(79, 70, 229, 0.08) 45%, transparent 72%);
  pointer-events: none;
}

.brand-wrap {
  position: relative;
  z-index: 1;
}

.hero-copy {
  position: relative;
  z-index: 1;
  max-width: 480px;
  margin-top: 24px;
}

.eyebrow {
  display: inline-flex;
  align-items: center;
  padding: 4px 11px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: #c7d2fe;
  background: rgba(99, 102, 241, 0.16);
  border: 1px solid rgba(129, 140, 248, 0.28);
}

.hero-copy h1 {
  margin-top: 16px;
  font-size: clamp(32px, 3.2vw, 48px);
  font-weight: 750;
  letter-spacing: -0.032em;
  line-height: 1.15;
  color: #ffffff;
}

.hero-copy p {
  margin-top: 14px;
  font-size: 15px;
  line-height: 1.65;
  color: #a1a1aa;
}

.bento-preview {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 1fr 1.15fr;
  gap: 12px;
  margin-top: 28px;
}

.mini-card {
  background: rgba(255, 255, 255, 0.045);
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 16px;
  padding: 16px;
  backdrop-filter: blur(12px);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.mini-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
  color: #a1a1aa;
}

.mini-delta {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 650;
  background: rgba(16, 185, 129, 0.16);
  color: #34d399;
}

.mini-card strong {
  font-size: 26px;
  font-weight: 750;
  letter-spacing: -0.03em;
  color: #ffffff;
}

.mini-bars {
  display: grid;
  grid-template-columns: repeat(6, 1fr);
  gap: 6px;
  align-items: end;
  height: 54px;
  margin-top: 4px;
}

.mini-bars span {
  border-radius: 5px;
  background: rgba(255, 255, 255, 0.14);
}

.mini-bars span.hi {
  background: linear-gradient(180deg, #818cf8 0%, #4f46e5 100%);
}

.mini-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 2px;
}

.mini-list div {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12px;
  color: #d4d4d8;
}

.foot-note {
  position: relative;
  z-index: 1;
  font-size: 12px;
  color: #71717a;
  margin-top: 24px;
}

.signin {
  display: grid;
  grid-template-rows: 1fr auto;
  padding: 24px 32px 12px;
}

.card-shell {
  display: grid;
  place-items: center;
}

.auth-card {
  width: min(100%, 408px);
  background: var(--bg-surface);
  border: 1px solid var(--border-hairline);
  border-radius: 20px;
  padding: 34px 32px 30px;
  box-shadow: var(--shadow-card);
  animation: iePopIn 0.36s var(--ease-smooth) both;
}

.card-top {
  margin-bottom: 24px;
}

h2 {
  font-size: 23px;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--ink);
}

.card-top .muted {
  margin-top: 5px;
  font-size: 13.5px;
  color: var(--muted);
}

.field-group {
  margin-bottom: 16px;
}

.label-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

label {
  font-weight: 600;
  font-size: 13px;
  color: var(--ink);
  display: block;
  margin-bottom: 6px;
}

.label-row label {
  margin-bottom: 0;
}

.forgot {
  font-size: 12.5px;
  font-weight: 550;
  color: var(--accent);
}

.forgot:hover {
  text-decoration: underline;
}

.input-box {
  display: flex;
  align-items: center;
  border: 1px solid var(--border-strong);
  padding-left: 12px;
  gap: 9px;
  border-radius: 11px;
  background: var(--bg-surface);
  color: var(--muted);
  box-shadow: var(--shadow-xs);
  transition:
    border-color var(--dur-fast) var(--ease-smooth),
    box-shadow var(--dur-fast) var(--ease-smooth);
}

.input-box:hover {
  border-color: rgba(9, 9, 11, 0.24);
}

.input-box:focus-within {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-ring);
  color: var(--accent);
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
  font-size: 14px;
  flex: 1;
  min-width: 0;
}

.eye-btn {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  color: var(--muted);
  border-radius: 9px;
  transition: color var(--dur-fast), transform var(--dur-fast) var(--ease-spring);
}

.eye-btn:hover {
  color: var(--ink);
}

.eye-btn:active {
  transform: scale(0.92);
}

.hint,
.err {
  margin-bottom: 14px;
  font-size: 12.5px;
}

.enter {
  width: 100%;
  height: 44px;
  border-radius: 11px;
  font-size: 14.5px;
  margin-top: 6px;
}

footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: var(--muted);
  font-size: 12px;
}

@media (max-width: 900px) {
  .sign {
    grid-template-columns: 1fr;
    padding: 10px;
  }
  .showcase {
    display: none;
  }
}
</style>
