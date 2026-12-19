<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  PhArrowRight,
  PhArrowUpRight,
  PhUser,
  PhKeyhole,
  PhEye,
  PhEyeSlash,
  PhCircleNotch,
  PhInfo,
  PhShieldCheck,
  PhBookOpenText,
  PhCheckCircle,
  PhBroadcast,
  PhChartLineUp,
  PhLockKey,
  PhDesktop,
} from '@phosphor-icons/vue'
import BrandMark from '../components/BrandMark.vue'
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

const liveActivities = [
  {
    course: '《数据结构与算法》期末机考',
    meta: '计科 2024 级 · 128/132 人在线',
    tag: '监考正常',
    tone: 'live',
  },
  {
    course: '《操作系统原理》AI 溯源组卷',
    meta: '已校验 42 题 · 引用 6 份课程课件',
    tag: '已审核',
    tone: 'ok',
  },
  {
    course: '《计算机网络》学情诊断报告',
    meta: '班均分 84.6 · 3 项薄弱知识点已标定',
    tag: '已生成',
    tone: 'info',
  },
]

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
    <!-- Subtle luminous architectural washes -->
    <div class="ambient ambient-a" aria-hidden="true" />
    <div class="ambient ambient-b" aria-hidden="true" />

    <!-- Centered Editorial Split Stage: stays balanced & rich even on 2K/4K displays -->
    <div class="sign-frame">
      <!-- Left: Rich Product & Academic Operations Showcase -->
      <section class="showcase">
        <header class="showcase-top">
          <BrandMark />
          <span class="edition-pill">
            <span class="live-dot" />
            2026 学年 · 教务生产集群
          </span>
        </header>

        <div class="hero-copy">
          <h1>
            让命题、监考与学情，<br />
            回归清晰与秩序
          </h1>
          <p>
            智考云将课件原句溯源命题、智能蓝图组卷与服务端量化诊断收束于同一安静、高密度的教研空间。
          </p>

          <div class="pillars" aria-label="核心能力">
            <span class="pillar">
              <PhBookOpenText :size="14" weight="duotone" />
              课件原句溯源
            </span>
            <span class="pillar">
              <PhBroadcast :size="14" weight="duotone" />
              实时防切屏监考
            </span>
            <span class="pillar">
              <PhChartLineUp :size="14" weight="duotone" />
              服务端量化报告
            </span>
          </div>
        </div>

        <!-- Centerpiece: Authentic Live Operations Preview Card (eliminates empty middle void) -->
        <article class="ops-preview">
          <div class="ops-head">
            <div class="ops-title">
              <span class="ops-pulse" />
              <strong>实时教研与考务动态</strong>
            </div>
            <span class="ops-badge tabular-nums">3 项活跃任务 · 延迟 18ms</span>
          </div>

          <ul class="ops-list">
            <li v-for="item in liveActivities" :key="item.course" class="ops-row">
              <div class="ops-row-main">
                <b>{{ item.course }}</b>
                <span>{{ item.meta }}</span>
              </div>
              <span class="ops-pill" :class="`tone-${item.tone}`">{{ item.tag }}</span>
            </li>
          </ul>
        </article>

        <!-- Bottom Twin Editorial Metric Cards -->
        <div class="twin-cards">
          <article class="organic-card organic-rose">
            <div class="oc-top">
              <div class="oc-title">
                <span class="oc-ico"><PhBookOpenText :size="15" weight="duotone" /></span>
                <span>课件溯源命中率</span>
              </div>
              <span class="oc-arrow" aria-hidden="true">
                <PhArrowUpRight :size="14" />
              </span>
            </div>
            <div class="oc-body">
              <span class="oc-k">已入库人工校验题目 12,340 道</span>
              <div class="oc-val-row">
                <strong class="tabular-nums">98.6%</strong>
                <span>+12.4% 较上月</span>
              </div>
            </div>
            <div class="oc-ruler" aria-hidden="true">
              <span v-for="n in 14" :key="n" :class="{ active: n === 11 }" />
            </div>
          </article>

          <article class="organic-card organic-teal">
            <div class="oc-top">
              <div class="oc-title">
                <span class="oc-ico"><PhShieldCheck :size="15" weight="duotone" /></span>
                <span>统一 AI 网关守护</span>
              </div>
              <span class="oc-arrow" aria-hidden="true">
                <PhArrowUpRight :size="14" />
              </span>
            </div>
            <div class="oc-body">
              <span class="oc-k">四维配额与熔断器健康可用性</span>
              <div class="oc-val-row">
                <strong class="tabular-nums">99.92%</strong>
                <span>CLOSED</span>
              </div>
            </div>
            <div class="oc-ruler" aria-hidden="true">
              <span v-for="n in 14" :key="n" :class="{ active: n === 13 }" />
            </div>
          </article>
        </div>

        <footer class="showcase-foot">
          <span>
            <PhCheckCircle :size="14" weight="duotone" />
            服务端真实统计注入，杜绝模型编造分数与知识点
          </span>
          <span class="foot-ver">TLS 1.3 · 国密口令加盐存储</span>
        </footer>
      </section>

      <!-- Right: Balanced, Grounded Auth Surface -->
      <section class="signin">
        <div class="signin-inner">
          <header class="auth-head">
            <div class="auth-kicker">统一身份认证</div>
            <h2>登录工作空间</h2>
            <p class="muted">{{ currentRole.desc }}</p>
          </header>

          <!-- Interactive Role Quick-Switch Hint (pure UX guidance, unified auth endpoint) -->
          <div class="role-tabs" role="tablist" aria-label="登录身份提示">
            <button
              v-for="r in roleOptions"
              :key="r.id"
              type="button"
              role="tab"
              :aria-selected="roleHint === r.id"
              class="role-tab"
              :class="{ active: roleHint === r.id }"
              @click="roleHint = r.id"
            >
              {{ r.label }}
            </button>
          </div>

          <form class="auth-form" @submit.prevent="login">
            <div class="field-group">
              <label for="account">账号</label>
              <div class="input-box">
                <PhUser :size="17" class="ico" />
                <input
                  id="account"
                  v-model.trim="account"
                  :placeholder="currentRole.placeholder"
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
              <span>请联系本校教务管理员核验身份并重置初始密码。</span>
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

          <!-- Practical Grounded Info Card -->
          <div class="auth-notes">
            <div class="auth-note-item">
              <span class="note-ico"><PhLockKey :size="15" weight="duotone" /></span>
              <div>
                <b>教务账号统一通行</b>
                <p>首次登录建议前往个人中心修改初始密码，离开公用机房请及时退出。</p>
              </div>
            </div>
            <div class="auth-note-item">
              <span class="note-ico"><PhDesktop :size="15" weight="duotone" /></span>
              <div>
                <b>考试环境建议</b>
                <p>推荐使用最新版 Chrome / Edge 浏览器访问，以获得完整防切屏监考支持。</p>
              </div>
            </div>
          </div>
        </div>

        <footer class="signin-foot">
          <ServiceStatus />
          <span>IntelliExam · 智考云 v2.4</span>
        </footer>
      </section>
    </div>
  </main>
</template>

<style scoped>
.sign {
  position: relative;
  min-height: 100dvh;
  display: grid;
  place-items: center;
  padding: clamp(16px, 2.4vw, 32px);
  background:
    radial-gradient(circle at 14% 16%, rgba(206, 234, 219, 0.56) 0%, transparent 44%),
    radial-gradient(circle at 86% 18%, rgba(212, 228, 242, 0.48) 0%, transparent 46%),
    radial-gradient(circle at 52% 96%, rgba(224, 239, 216, 0.36) 0%, transparent 48%),
    #eff3f1;
  overflow: hidden;
}

.ambient {
  position: absolute;
  border-radius: 999px;
  filter: blur(88px);
  pointer-events: none;
  z-index: 0;
}

.ambient-a {
  width: 540px;
  height: 540px;
  top: -180px;
  left: -120px;
  background: radial-gradient(circle, rgba(184, 235, 120, 0.24) 0%, rgba(184, 235, 120, 0) 70%);
}

.ambient-b {
  width: 520px;
  height: 520px;
  bottom: -180px;
  right: -80px;
  background: radial-gradient(circle, rgba(72, 124, 152, 0.2) 0%, rgba(72, 124, 152, 0) 70%);
}

/* Centered Cohesive Split Frame — stays well-proportioned on 1440p/2K/4K screens */
.sign-frame {
  position: relative;
  z-index: 1;
  width: min(100%, 1400px);
  min-height: min(820px, calc(100dvh - 56px));
  display: grid;
  grid-template-columns: minmax(0, 1.32fr) minmax(420px, 0.88fr);
  gap: 18px;
  animation: iePopIn 0.54s var(--ease-smooth) both;
}

/* Left Showcase Surface */
.showcase {
  border-radius: 28px;
  background:
    radial-gradient(circle at 92% 8%, rgba(184, 235, 120, 0.12) 0%, transparent 38%),
    linear-gradient(155deg, rgba(255, 255, 255, 0.86) 0%, rgba(246, 249, 247, 0.78) 100%);
  backdrop-filter: blur(22px);
  -webkit-backdrop-filter: blur(22px);
  border: 1px solid rgba(255, 255, 255, 0.92);
  box-shadow:
    0 20px 54px -22px rgba(15, 23, 42, 0.1),
    inset 0 1px 0 rgba(255, 255, 255, 0.96);
  padding: clamp(28px, 3vw, 42px);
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
  flex-wrap: wrap;
}

.edition-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 6px 13px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid var(--border-hairline);
  font-size: 11.8px;
  font-weight: 560;
  color: var(--ink-secondary);
  box-shadow: var(--shadow-xs);
}

.live-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  background: #67b93e;
  box-shadow: 0 0 0 3px rgba(103, 185, 62, 0.22);
}

.hero-copy {
  max-width: 580px;
}

.hero-copy h1 {
  font-size: clamp(28px, 2.7vw, 40px);
  font-weight: 660;
  letter-spacing: -0.032em;
  line-height: 1.16;
  color: var(--ink);
  margin: 0;
}

.hero-copy p {
  margin: 12px 0 0;
  font-size: 14px;
  line-height: 1.65;
  color: var(--ink-secondary);
}

.pillars {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
}

.pillar {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid rgba(20, 32, 26, 0.08);
  font-size: 12px;
  font-weight: 550;
  color: var(--ink);
}

/* Live Operations Preview Card */
.ops-preview {
  background: rgba(255, 255, 255, 0.94);
  border: 1px solid rgba(20, 32, 26, 0.07);
  border-radius: 22px;
  padding: 18px 20px;
  box-shadow:
    0 12px 32px -16px rgba(15, 23, 42, 0.09),
    inset 0 1px 0 #ffffff;
  transition:
    transform 0.3s var(--ease-smooth),
    box-shadow 0.3s var(--ease-smooth),
    border-color 0.24s var(--ease-smooth);
}

@media (hover: hover) and (pointer: fine) {
  .ops-preview:hover {
    transform: translateY(-2px);
    box-shadow: 0 18px 38px -16px rgba(15, 23, 42, 0.13);
    border-color: rgba(20, 32, 26, 0.12);
  }
}

.ops-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding-bottom: 12px;
  border-bottom: 1px solid rgba(20, 32, 26, 0.06);
}

.ops-title {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  color: var(--ink);
}

.ops-pulse {
  width: 8px;
  height: 8px;
  border-radius: 999px;
  background: #5cb840;
  box-shadow: 0 0 0 3px rgba(92, 184, 64, 0.2);
}

.ops-badge {
  font-size: 11.5px;
  font-weight: 550;
  color: var(--muted);
}

.ops-list {
  list-style: none;
  margin: 10px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ops-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 12px;
  border-radius: 14px;
  background: #f6f9f7;
  border: 1px solid rgba(20, 32, 26, 0.045);
  transition:
    background-color 0.2s var(--ease-smooth),
    transform 0.24s var(--ease-smooth);
}

@media (hover: hover) and (pointer: fine) {
  .ops-row:hover {
    background: #eef4f0;
    transform: translateX(2px);
  }
}

.ops-row-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.ops-row-main b {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ops-row-main span {
  font-size: 11.8px;
  color: var(--muted);
}

.ops-pill {
  flex: none;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11.2px;
  font-weight: 600;
}

.tone-live {
  background: #eaf7dc;
  color: #2f6b29;
}

.tone-ok {
  background: #e9f2f7;
  color: #275c74;
}

.tone-info {
  background: #f2eef6;
  color: #5b4975;
}

/* Twin Gradient Metric Cards */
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
  gap: 12px;
  position: relative;
  overflow: hidden;
  transition:
    transform 0.3s var(--ease-smooth),
    box-shadow 0.3s var(--ease-smooth);
}

@media (hover: hover) and (pointer: fine) {
  .organic-card:hover {
    transform: translateY(-3px);
    box-shadow: 0 20px 36px -14px rgba(15, 23, 42, 0.26);
  }
}

.organic-rose {
  background:
    radial-gradient(circle at 86% 14%, rgba(235, 190, 146, 0.44) 0%, transparent 48%),
    radial-gradient(circle at 14% 12%, rgba(202, 108, 138, 0.48) 0%, transparent 50%),
    linear-gradient(150deg, #b86c86 0%, #6d7496 52%, #2f7490 100%);
  border: 1px solid rgba(255, 255, 255, 0.24);
  box-shadow: 0 16px 34px -16px rgba(47, 116, 144, 0.34);
}

.organic-teal {
  background:
    radial-gradient(circle at 88% 16%, rgba(184, 235, 120, 0.32) 0%, transparent 50%),
    linear-gradient(148deg, #254655 0%, #2d687e 55%, #3b8291 100%);
  border: 1px solid rgba(255, 255, 255, 0.22);
  box-shadow: 0 16px 34px -16px rgba(37, 70, 85, 0.34);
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
  background: rgba(20, 21, 23, 0.46);
  display: grid;
  place-items: center;
  transition:
    transform 0.26s var(--ease-smooth),
    background-color 0.2s var(--ease-smooth);
}

@media (hover: hover) and (pointer: fine) {
  .organic-card:hover .oc-arrow {
    background: var(--obsidian);
    transform: translate(1.5px, -1.5px) scale(1.06);
  }
}

.oc-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.oc-k {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.8);
}

.oc-val-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.oc-val-row strong {
  font-size: 25px;
  font-weight: 660;
  letter-spacing: -0.03em;
}

.oc-val-row span {
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.82);
}

.oc-ruler {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  height: 14px;
}

.oc-ruler span {
  width: 1.5px;
  height: 7px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.34);
  transition: height 0.26s var(--ease-smooth);
}

.oc-ruler span.active {
  height: 14px;
  width: 2.5px;
  background: #d7f598;
}

.showcase-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  font-size: 12px;
  color: var(--muted);
  padding-top: 4px;
}

.showcase-foot span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.foot-ver {
  font-size: 11.4px;
  color: var(--muted);
}

/* Right Elevated White Auth Surface */
.signin {
  border-radius: 28px;
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border: 1px solid rgba(255, 255, 255, 0.98);
  box-shadow:
    0 22px 56px -20px rgba(15, 23, 42, 0.11),
    0 1px 2px rgba(15, 23, 42, 0.04);
  padding: clamp(28px, 3.2vw, 42px);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 24px;
}

.signin-inner {
  width: min(100%, 420px);
  margin: auto;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.auth-kicker {
  display: inline-flex;
  padding: 4px 11px;
  border-radius: 999px;
  font-size: 11.4px;
  font-weight: 600;
  background: var(--accent-soft);
  color: var(--accent);
  border: 1px solid rgba(51, 107, 67, 0.14);
  margin-bottom: 10px;
}

.auth-head h2 {
  font-size: 25px;
  font-weight: 680;
  letter-spacing: -0.03em;
  color: var(--ink);
  margin: 0;
}

.auth-head .muted {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 1.55;
  color: var(--muted);
}

/* Segmented Apple-style Role Hint Tabs */
.role-tabs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 4px;
  padding: 4px;
  border-radius: 14px;
  background: #f2f5f3;
  border: 1px solid rgba(20, 32, 26, 0.055);
}

.role-tab {
  height: 34px;
  border: none;
  border-radius: 10px;
  background: transparent;
  color: var(--ink-secondary);
  font-size: 12.6px;
  font-weight: 560;
  cursor: pointer;
  transition:
    background-color 0.22s var(--ease-smooth),
    color 0.2s var(--ease-smooth),
    box-shadow 0.22s var(--ease-smooth),
    transform 0.2s var(--ease-smooth);
}

.role-tab.active {
  background: #ffffff;
  color: var(--ink);
  font-weight: 620;
  box-shadow: 0 2px 10px -3px rgba(15, 23, 42, 0.12);
}

@media (hover: hover) and (pointer: fine) {
  .role-tab:hover:not(.active) {
    background: rgba(255, 255, 255, 0.6);
    color: var(--ink);
  }
}

.auth-form {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.field-group {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.label-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

label {
  font-weight: 580;
  font-size: 12.8px;
  color: var(--ink);
}

.forgot {
  font-size: 12px;
  font-weight: 550;
  color: var(--ink-secondary);
  padding: 3px 8px;
  border: none;
  background: transparent;
  border-radius: 999px;
  cursor: pointer;
}

@media (hover: hover) and (pointer: fine) {
  .forgot:hover {
    background: var(--bg-subtle);
    color: var(--ink);
  }
}

.input-box {
  display: flex;
  align-items: center;
  height: 46px;
  border: 1px solid rgba(20, 32, 26, 0.14);
  padding: 0 6px 0 14px;
  gap: 10px;
  border-radius: 14px;
  background: #f8faf9;
  color: var(--muted);
  transition:
    border-color 0.2s var(--ease-smooth),
    box-shadow 0.22s var(--ease-smooth),
    background-color 0.2s var(--ease-smooth);
}

.input-box:hover {
  border-color: rgba(20, 32, 26, 0.24);
  background: #ffffff;
}

.input-box:focus-within {
  border-color: var(--obsidian);
  background: #ffffff;
  box-shadow: 0 0 0 3.5px rgba(27, 36, 32, 0.09);
  color: var(--ink);
}

.input-box input {
  flex: 1;
  min-width: 0;
  height: 100%;
  border: none;
  background: transparent;
  outline: none;
  font-size: 14px;
  color: var(--ink);
}

.eye-btn {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  border: none;
  background: transparent;
  color: var(--muted);
  display: grid;
  place-items: center;
  cursor: pointer;
}

@media (hover: hover) and (pointer: fine) {
  .eye-btn:hover {
    background: rgba(20, 32, 26, 0.06);
    color: var(--ink);
  }
}

.enter {
  width: 100%;
  height: 46px;
  margin-top: 4px;
  font-size: 14px;
  font-weight: 640;
  border-radius: 14px;
}

.enter-arrow {
  transition: transform 0.26s var(--ease-smooth);
}

@media (hover: hover) and (pointer: fine) {
  .enter:hover:not(:disabled) .enter-arrow:not(.ie-spin) {
    transform: translateX(3px);
  }
}

/* Practical Bottom Info Card inside Auth Surface */
.auth-notes {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px;
  border-radius: 18px;
  background: #f5f8f6;
  border: 1px solid rgba(20, 32, 26, 0.055);
}

.auth-note-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.note-ico {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  background: #ffffff;
  border: 1px solid rgba(20, 32, 26, 0.07);
  color: var(--ink-secondary);
  display: grid;
  place-items: center;
  flex: none;
  margin-top: 1px;
}

.auth-note-item b {
  display: block;
  font-size: 12.2px;
  font-weight: 600;
  color: var(--ink);
}

.auth-note-item p {
  margin: 2px 0 0;
  font-size: 11.6px;
  line-height: 1.5;
  color: var(--muted);
}

.signin-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding-top: 14px;
  border-top: 1px solid rgba(20, 32, 26, 0.06);
  font-size: 12px;
  color: var(--muted);
}

.hint,
.err {
  margin: 0;
  font-size: 12.4px;
}

@media (max-width: 1080px) {
  .sign-frame {
    grid-template-columns: 1fr;
    min-height: auto;
  }
  .twin-cards {
    grid-template-columns: 1fr;
  }
}
</style>
