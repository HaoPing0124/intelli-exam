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
    <section class="art">
      <div class="art-glow" aria-hidden="true" />
      <BrandMark />
      <div class="intro">
        <span class="eyebrow">IntelliExam · 智考云</span>
        <h1>在线考试与<br />智能题库</h1>
        <p>从课件溯源备课、智能组卷到在线考试与学情诊断</p>
        <ul class="highlights">
          <li><PhSparkle :size="15" weight="duotone" /><span>课件溯源出题与审核入库</span></li>
          <li><PhChartLineUp :size="15" weight="duotone" /><span>多维度学情洞察与量化报告</span></li>
          <li><PhShieldCheck :size="15" weight="duotone" /><span>统一模型网关与配额审计</span></li>
        </ul>
      </div>
      <img src="/campus.svg" alt="" />
    </section>

    <section class="signin">
      <div class="card-shell">
        <form class="login-card" @submit.prevent="login">
          <header class="card-top">
            <h2>登录智考云</h2>
            <p class="muted">使用学校或机构分配的账号登录</p>
          </header>

          <div class="field-group">
            <label for="account">账号</label>
            <div class="input-box">
              <PhUser :size="19" class="ico" />
              <input
                id="account"
                v-model.trim="account"
                placeholder="请输入账号"
                autocomplete="username"
                required
                maxlength="60"
                autocapitalize="off"
              />
            </div>
          </div>

          <div class="field-group">
            <label for="password">密码</label>
            <div class="input-box">
              <PhKeyhole :size="19" class="ico" />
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
                <component :is="visible ? PhEyeSlash : PhEye" :size="19" />
              </button>
            </div>
          </div>

          <div class="help">
            <button type="button" :aria-expanded="help" @click="help = !help">忘记密码？</button>
          </div>

          <p v-if="help" class="ui-banner ui-banner-info hint">
            <PhInfo :size="18" weight="duotone" />
            <span>请联系教务管理员核验身份并重置密码。</span>
          </p>
          <p v-if="error" role="alert" class="ui-banner ui-banner-danger err">{{ error }}</p>

          <button class="ui-btn ui-btn-primary enter" :disabled="busy">
            <span>{{ busy ? '正在登录…' : '登录' }}</span>
            <component
              :is="busy ? PhCircleNotch : PhArrowRight"
              :size="18"
              :class="{ 'ie-spin': busy }"
            />
          </button>
        </form>
      </div>

      <footer>
        <ServiceStatus />
        <span>IntelliExam · Academic Workspace</span>
      </footer>
    </section>
  </main>
</template>

<style scoped>
.sign {
  min-height: 100dvh;
  display: grid;
  grid-template-columns: 1.06fr 1fr;
  background: var(--bg-canvas);
}
.art {
  isolation: isolate;
  position: relative;
  overflow: hidden;
  padding: clamp(32px, 4vw, 68px) 5vw;
  background: linear-gradient(155deg, #071d32 0%, #0d324d 48%, #0f6b66 100%);
  color: #ffffff;
  display: flex;
  flex-direction: column;
}
.art:before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -2;
  background-image: radial-gradient(rgba(200, 227, 238, 0.22) 1px, transparent 1px);
  background-size: 24px 24px;
  mask-image: linear-gradient(110deg, transparent 10%, #000 85%);
}
.art-glow {
  position: absolute;
  width: 440px;
  height: 440px;
  right: -110px;
  top: -110px;
  border-radius: 999px;
  background: radial-gradient(circle, rgba(45, 212, 191, 0.24) 0%, transparent 70%);
  pointer-events: none;
  z-index: -1;
}
.art img {
  width: 100%;
  position: absolute;
  bottom: 0;
  left: 0;
  z-index: -1;
  opacity: 0.92;
}
.intro {
  margin-top: clamp(44px, 9vh, 112px);
  max-width: 520px;
  animation: ieFadeUp 0.45s var(--ease-smooth) both;
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  padding: 5px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.12);
  border: 1px solid rgba(255, 255, 255, 0.18);
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: #ccf3ee;
  backdrop-filter: blur(8px);
}
h1 {
  margin-top: 18px;
  font-size: clamp(38px, min(3.9vw, 6.8vh), 68px);
  font-weight: 750;
  letter-spacing: -0.025em;
  line-height: 1.16;
  text-shadow: 0 6px 24px rgba(5, 24, 42, 0.35);
}
.intro p {
  font-size: clamp(15px, 1.15vw, 19px);
  margin-top: 16px;
  line-height: 1.6;
  color: #c5e6e4;
}
.highlights {
  list-style: none;
  padding: 0;
  margin: 26px 0 0;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.highlights li {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 13px;
  border-radius: 999px;
  background: rgba(7, 29, 50, 0.45);
  border: 1px solid rgba(255, 255, 255, 0.14);
  font-size: 13px;
  color: #e6f7f5;
  backdrop-filter: blur(8px);
}

.signin {
  display: grid;
  grid-template-rows: 1fr auto;
  padding: 40px 36px 24px;
  background: var(--bg-canvas);
}
.card-shell {
  display: grid;
  place-items: center;
}
.login-card {
  width: min(100%, 424px);
  background: var(--bg-surface);
  border: 1px solid var(--border-hairline);
  border-radius: 24px;
  padding: 36px 34px 32px;
  box-shadow: var(--shadow-card);
  animation: iePopIn 0.4s var(--ease-smooth) both;
}
.card-top {
  margin-bottom: 26px;
}
h2 {
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -0.025em;
  line-height: 1.3;
  color: var(--ink);
}
.card-top .muted {
  margin-top: 6px;
  font-size: 14px;
  color: var(--muted);
}
.field-group {
  margin-bottom: 16px;
}
label {
  font-weight: 600;
  font-size: 13.5px;
  color: var(--ink-secondary);
  display: block;
  margin-bottom: 7px;
}
.input-box {
  display: flex;
  align-items: center;
  border: 1px solid var(--border-strong);
  padding-left: 14px;
  gap: 10px;
  border-radius: 14px;
  background: var(--bg-surface);
  color: var(--muted);
  transition:
    border-color var(--dur-fast) var(--ease-smooth),
    box-shadow var(--dur-fast) var(--ease-smooth);
}
.input-box:hover {
  border-color: rgba(15, 23, 42, 0.28);
}
.input-box:focus-within {
  border-color: var(--accent);
  box-shadow: 0 0 0 3.5px var(--accent-ring);
  color: var(--accent);
}
.ico {
  flex: none;
}
.input-box input {
  background: transparent;
  border: 0;
  padding: 12px 10px 12px 0;
  outline: 0;
  color: var(--ink);
  font-size: 14.5px;
  flex: 1;
  min-width: 0;
}
.eye-btn {
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  color: var(--muted);
  border-radius: 10px;
  transition: color var(--dur-fast), transform var(--dur-fast) var(--ease-spring);
}
.eye-btn:hover {
  color: var(--ink);
}
.eye-btn:active {
  transform: scale(0.92);
}
.help {
  text-align: right;
  margin: -4px 0 14px;
}
.help button {
  font-size: 13.5px;
  font-weight: 500;
  color: var(--accent);
  padding: 6px 4px;
  border-radius: 8px;
}
.help button:hover {
  text-decoration: underline;
}
.hint,
.err {
  margin-bottom: 16px;
  font-size: 13px;
}
.enter {
  width: 100%;
  height: 48px;
  border-radius: 14px;
  font-size: 15.5px;
  font-weight: 650;
}
footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: var(--muted);
  font-size: 12px;
  letter-spacing: 0.02em;
  padding-top: 16px;
}

@media (max-aspect-ratio: 1/1) {
  .art img {
    width: 145%;
    left: -28%;
  }
}
@media (min-aspect-ratio: 7/4) {
  .art img {
    width: 78%;
    left: auto;
    right: 0;
    mask-image: linear-gradient(to right, transparent, #000 25%);
  }
  .intro {
    margin-top: 4vh;
  }
}
@media (max-width: 840px) {
  .sign {
    grid-template-columns: 1fr;
    grid-template-rows: 112px 1fr;
  }
  .art {
    padding: 0 7%;
    justify-content: center;
  }
  .art img {
    width: 210px;
    left: auto;
    right: -36px;
    mask-image: linear-gradient(to right, transparent 12%, #000 53%);
  }
  .intro {
    display: none;
  }
  .signin {
    padding: 24px 6% 16px;
  }
  .login-card {
    padding: 28px 24px;
  }
}
</style>
