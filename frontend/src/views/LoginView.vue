<script setup lang="ts">
import { computed, ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import {
  PhArrowRight,
  PhArrowUpRight,
  PhUser,
  PhKeyhole,
  PhEye,
  PhEyeSlash,
  PhPause,
  PhPlay,
  PhGraduationCap,
  PhX,
} from '@phosphor-icons/vue'
import { makeLighting } from '../solar/lighting.js'
import ServiceStatus from '../components/ServiceStatus.vue'
import { useAuth } from '../stores/auth'
import { normalizeError } from '../api/client'

type RoleHint = 'ADMIN' | 'TEACHER' | 'STUDENT'

const auth = useAuth()
const account = ref('')
const password = ref('')
const visible = ref(false)
const busy = ref(false)
const error = ref('')
const help = ref(false)
const roleHint = ref<RoleHint>('ADMIN')

const roleOptions: Array<{ id: RoleHint; label: string; placeholder: string; desc: string }> = [
  {
    id: 'ADMIN',
    label: '教务管理',
    placeholder: '请输入管理员账号（如 admin）',
    desc: '全校课程巡检、考务调度、角色权限与 AI 网关配额管理',
  },
  {
    id: 'TEACHER',
    label: '任课教师',
    placeholder: '请输入教职工工号',
    desc: '课件溯源命题、智能蓝图组卷、在线监考与成绩分析',
  },
  {
    id: 'STUDENT',
    label: '在校学生',
    placeholder: '请输入本人学号',
    desc: '在线闭卷考试、历史成绩查询、错题本与个性化学习报告',
  },
]

const currentRole = computed(
  () => roleOptions.find((r) => r.id === roleHint.value) ?? roleOptions[0],
)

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

const gate = ref<HTMLElement>()
const dialog = ref<HTMLDialogElement>()
const scene = 'glow' as const
const model = reactive({ reduced: false })
const opened = ref(false)
let light: ReturnType<typeof makeLighting> | undefined
function pause(value: boolean) {
  model.reduced = value
  light?.motion()
}
function show(role: RoleHint = roleHint.value) {
  roleHint.value = role
  dialog.value?.showModal()
  opened.value = true
  light?.freeze(true)
}
function close() {
  opened.value = false
  password.value = ''
  visible.value = help.value = false
  error.value = ''
  light?.freeze(false)
}
function replayGlow() {
  const el = gate.value
  if (el) {
    el.classList.remove('arriving')
    if (!model.reduced) {
      void el.offsetWidth
      el.classList.add('arriving')
    }
  }
  light?.start(scene, true)
}
function enterDemo() {
  window.location.href = '/demo.html?view=desk'
}
function fillAdmin() {
  roleHint.value = 'ADMIN'
  account.value = 'admin'
  help.value = true
  error.value = ''
  const pwd = dialog.value?.querySelector<HTMLInputElement>('#password')
  pwd?.focus()
}
onMounted(() => {
  // Motion is opt-out via the top-right pause button, matching the original Solar Wind login page
  model.reduced = false
  if (gate.value && window.ResizeObserver && gate.value.querySelector('canvas')?.getContext('2d')) {
    light = makeLighting(gate.value, model)
    light.start(scene, true)
  }
})
onBeforeUnmount(() => {
  light?.dispose()
  light = undefined
})
</script>
<template>
  <div class="entrance" :data-gate="scene" :class="{ reduce: model.reduced, 'auth-on': opened }">
    <main ref="gate" class="arriving" id="gate" aria-label="智考云登录">
      <div class="lobby-sky" aria-hidden="true"></div>
      <div id="frame">
        <div class="lobby-glow" aria-hidden="true">
          <div class="aura">
            <canvas id="spectrum"></canvas>
            <div class="lenses"></div>
          </div>
        </div>
        <header class="lobby-bar">
          <button
            type="button"
            id="gateBrand"
            aria-label="Solar Wind · 智考云，重播开场"
            title="重播开场"
            @click="replayGlow"
          >
            <img src="/solar-wind.svg" alt="" />
          </button>
          <div class="lobby-tools">
            <button
              id="motion"
              type="button"
              :aria-label="model.reduced ? '开启动效' : '暂停动效'"
              :title="model.reduced ? '开启动效' : '暂停动效'"
              @click="pause(!model.reduced)"
            >
              <component :is="model.reduced ? PhPlay : PhPause" weight="fill" :size="18" />
            </button>
            <button class="top-login" @click="show()" type="button">
              登录<span data-draw="ne"><PhArrowUpRight /></span>
            </button>
          </div>
        </header>
        <section class="lobby-copy">
          <div class="byline" aria-label="智考云 · 在线考试">
            <span class="book-icon" data-draw="cap"><PhGraduationCap /></span> 智考云 · 在线考试
          </div>
          <h1>
            <span class="line1">从出题到阅卷<span class="comma">，</span></span
            ><span class="line2">都在智考云<span class="fullstop">。</span></span>
          </h1>
          <p class="gate-note">
            <span>安排考试、批阅答卷，</span><span>了解每个班级的学习进展。</span>
          </p>
          <div class="lobby-actions">
            <button type="button" class="lobby-primary" @click="show()">
              账号登录<span data-draw="arrow"><PhArrowRight /></span>
            </button>
            <button type="button" class="lobby-secondary" @click="enterDemo">
              <span data-draw="play"><PhPlay weight="fill" :size="15" /></span>免登录体验
            </button>
          </div>
        </section>
        <button
          class="window-sample"
          type="button"
          aria-label="教师工作台示意图，点击登录"
          @click="show('TEACHER')"
        >
          <picture class="sample-glass"
            ><source
              media="(max-width: 650px) and (min-height: 451px)"
              srcset="../solar/pocket.webp" />
            <img
              id="sampleImage"
              aria-hidden="true"
              alt=""
              draggable="false"
              width="1440"
              height="900"
              src="../solar/workspace.webp"
          /></picture>
        </button>
      </div>
    </main>

    <dialog
      ref="dialog"
      id="auth"
      aria-labelledby="authHeading"
      @close="close"
      @cancel="busy && $event.preventDefault()"
    >
      <form id="access" @submit.prevent="login">
        <button
          type="button"
          class="auth-close"
          aria-label="关闭登录"
          :disabled="busy"
          @click="dialog?.close()"
        >
          <PhX :size="18" />
        </button>
        <div class="welcome-icon"><img src="/solar-wind.svg" alt="Solar Wind" /></div>
        <h2 id="authHeading">登录工作空间</h2>
        <p id="authNote">{{ currentRole.desc }}</p>
        <div class="role-tabs" role="group" aria-label="登录身份提示">
          <button
            v-for="r in roleOptions"
            :key="r.id"
            type="button"
            :aria-pressed="r.id === roleHint"
            @click="roleHint = r.id"
          >
            {{ r.label }}
          </button>
        </div>
        <div class="login-row">
          <label for="account">账号</label>
          <div class="input-shell">
            <PhUser :size="18" /><input
              id="account"
              v-model.trim="account"
              autofocus
              :placeholder="currentRole.placeholder"
              autocomplete="username"
              required
              maxlength="60"
              autocapitalize="off"
            />
          </div>
        </div>
        <div class="login-row">
          <label for="password">密码</label>
          <div class="input-shell">
            <PhKeyhole :size="18" /><input
              id="password"
              v-model="password"
              :type="visible ? 'text' : 'password'"
              autocomplete="current-password"
              placeholder="请输入登录密码"
              required
              maxlength="72"
            />
            <button
              id="peek"
              type="button"
              :aria-label="visible ? '隐藏密码' : '显示密码'"
              @click="visible = !visible"
            >
              <component :is="visible ? PhEyeSlash : PhEye" :size="18" />
            </button>
          </div>
        </div>
        <div class="login-hint">
          <p v-if="help">
            默认管理员账号为 <code>admin</code>，初始密码见项目 <code>.env</code> 中的
            <code>BOOTSTRAP_PASSWORD</code>；教师/学生账号由管理员登录后在「账号管理」创建。
          </p>
          <button id="help" type="button" :aria-expanded="help" @click="help = !help">
            默认账号说明
          </button>
        </div>
        <p v-if="error" id="accessError" role="alert">{{ error }}</p>
        <button id="logIn" :disabled="busy">
          {{ busy ? '正在验证身份…' : '进入工作台' }}<PhArrowRight />
        </button>
        <div class="login-demo-links">
          <button type="button" class="login-skip" @click="fillAdmin">填入管理员 admin</button>
          <span aria-hidden="true">·</span>
          <button type="button" class="login-skip" @click="enterDemo">免登录体验演示工作台</button>
        </div>
        <ServiceStatus />
      </form>
    </dialog>
  </div>
</template>
<style scoped src="../solar/login.css"></style>
