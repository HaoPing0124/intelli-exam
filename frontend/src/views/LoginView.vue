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
      <BrandMark />
      <div class="intro">
        <h1>在线考试与<br />智能题库</h1>
        <p>从备课、组卷到考试与复习</p>
      </div>
      <img src="/campus.svg" alt="" />
    </section>
    <section class="signin">
      <form @submit.prevent="login">
        <h2>登录智考云</h2>
        <p class="muted">使用学校或机构分配的账号登录</p>
        <label for="account">账号</label>
        <div class="input">
          <PhUser :size="21" /><input
            id="account"
            v-model.trim="account"
            placeholder="请输入账号"
            autocomplete="username"
            required
            maxlength="60"
            autocapitalize="off"
          />
        </div>
        <label for="password">密码</label>
        <div class="input">
          <PhKeyhole :size="21" /><input
            id="password"
            v-model="password"
            :type="visible ? 'text' : 'password'"
            autocomplete="current-password"
            required
            maxlength="72"
            placeholder="请输入密码"
          /><button
            type="button"
            :aria-label="visible ? '隐藏密码' : '显示密码'"
            @click="visible = !visible"
          >
            <component :is="visible ? PhEyeSlash : PhEye" :size="21" />
          </button>
        </div>
        <div class="help">
          <button type="button" @click="help = !help" :aria-expanded="help">忘记密码？</button>
        </div>
        <p v-if="help" class="hint"><PhInfo :size="20" />请联系教务管理员核验身份并重置密码。</p>
        <p v-if="error" role="alert" class="error">{{ error }}</p>
        <button class="enter" :disabled="busy">
          {{ busy ? '正在登录…' : '登录'
          }}<component :is="busy ? PhCircleNotch : PhArrowRight" :size="20" />
        </button>
      </form>
      <footer><ServiceStatus /><span>IntelliExam</span></footer>
    </section>
  </main>
</template>
<style scoped>
.sign {
  min-height: 100dvh;
  display: grid;
  grid-template-columns: 1.04fr 1fr;
  background: #fff;
}
.art {
  isolation: isolate;
  position: relative;
  overflow: hidden;
  padding: clamp(34px, 4vw, 78px) 5vw;
  background: linear-gradient(162deg, #092640 5%, #123f5c 50%, #2d7980);
  color: white;
  display: flex;
  flex-direction: column;
}
.art:before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -2;
  background-image: radial-gradient(#c8e3ee30 0.8px, transparent 0.8px);
  background-size: 24px 24px;
  mask-image: linear-gradient(95deg, transparent, #000);
}
.art img {
  width: 100%;
  position: absolute;
  bottom: 0;
  left: 0;
  z-index: -1;
}
.intro {
  margin-top: clamp(48px, 10vh, 128px);
  text-shadow: 0 2px 20px #092d53;
}
h1 {
  font-size: clamp(42px, min(4.25vw, 7.5vh), 88px);
  letter-spacing: 0.035em;
  line-height: 1.25;
}
.intro p {
  font-size: clamp(16px, 1.2vw, 24px);
  margin-top: 20px;
  letter-spacing: 0.07em;
  color: #bbdddf;
}
.signin {
  display: grid;
  grid-template-rows: 1fr auto;
  padding: 68px 40px 22px;
}
form {
  width: min(100%, 392px);
  place-self: center;
}
h2 {
  font-size: 32px;
  letter-spacing: 0.015em;
  line-height: 1.35;
}
form > .muted {
  margin: 10px 0 38px;
}
label {
  font-weight: 600;
  font-size: 14px;
  display: block;
  margin: 22px 0 8px;
}
.input {
  display: flex;
  align-items: center;
  border: 1px solid #cbd8e2;
  padding-left: 16px;
  gap: 12px;
  border-radius: 10px;
  color: #627d91;
  transition: 0.18s;
}
.input:focus-within {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px #0a80751c;
}
input {
  background: transparent;
  border: 0;
  padding: 13px 0;
  outline: 0;
  color: var(--ink);
  flex: 1;
  min-width: 0;
}
.input button {
  display: grid;
  place-items: center;
  width: 48px;
  height: 48px;
}
.help {
  text-align: right;
  margin: 4px 0 14px;
}
.help button {
  font-size: 14px;
  color: var(--accent);
  min-height: 44px;
}
.hint {
  padding: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--tint);
  font-size: 13px;
  margin-bottom: 18px;
}
.error {
  margin-bottom: 14px;
  font-size: 14px;
}
.enter {
  background: var(--accent);
  color: white;
  display: flex;
  gap: 12px;
  justify-content: center;
  align-items: center;
  width: 100%;
  height: 52px;
  border-radius: 10px;
  font-weight: 650;
  font-size: 16px;
  transition: 0.18s;
}
.enter:hover {
  background: #045f59;
}
footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: var(--muted);
  font-size: 12px;
  letter-spacing: 0.025em;
}
@media (max-aspect-ratio: 1/1) {
  .art img {
    width: 145%;
    left: -28%;
  }
}
@media (min-aspect-ratio: 7/4) {
  .art img {
    width: 80%;
    left: auto;
    right: 0;
    mask-image: linear-gradient(to right, transparent, #000 25%);
  }
  .intro {
    margin-top: 5vh;
  }
}
@media (max-width: 800px) {
  .sign {
    grid-template-columns: 1fr;
    grid-template-rows: 120px 1fr;
  }
  .art {
    padding: 0 7%;
    justify-content: center;
  }
  .art img {
    width: 214px;
    left: auto;
    right: -38px;
    mask-image: linear-gradient(to right, transparent 12%, #000 53%);
  }
  .intro {
    display: none;
  }
  .signin {
    padding: 30px 7% 12px;
  }
  form {
    padding-block: 20px;
  }
  h2 {
    font-size: 27px;
  }
}
</style>
