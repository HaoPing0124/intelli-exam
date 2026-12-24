<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElDialog } from 'element-plus'
import {
  PhSparkle,
  PhArrowUp,
  PhPlus,
  PhArrowUpRight,
  PhBooks,
  PhSquare,
  PhX,
} from '@phosphor-icons/vue'
import { get } from '../api/client'
import { confirmAction, describeError } from '../api/actions'
import type { Course } from '../api/courses'
import type { FormHint } from '../api/assistant'
import { useAuth } from '../stores/auth'
import { useAssistant } from '../api/useAssistant'
import AssistantReceipt from './AssistantReceipt.vue'
import CourseForm from './CourseForm.vue'

const props = defineProps<{ uid: string }>()
const router = useRouter()
const auth = useAuth()
// 人工入口只使用本地路由和当前账号的权限，不解析模型返回的链接。
const destinations = computed(() =>
  [
    { grant: 'course.manage', label: '课程工作台', path: '/teach' },
    { grant: 'question.manage', label: '题库', path: '/teach/banks' },
    { grant: 'exam.manage', label: '考试管理', path: '/teach/exams' },
    { grant: 'grading.manage', label: '阅卷工作台', path: '/teach/grading' },
  ].filter((v) => auth.has(v.grant)),
)
const {
  session,
  page,
  current,
  pageCourse,
  recent,
  text,
  turns,
  last,
  canSend,
  busy,
  error,
  pending,
  stopping,
  needsRefresh,
  missingReceipt,
  connect,
  check,
  reset,
  send,
  act,
  stop,
  refresh,
} = useAssistant(props.uid)
const opened = ref(false)
defineExpose({ open })
const input = ref<HTMLTextAreaElement>()
const history = ref<HTMLElement>()
const form = ref<InstanceType<typeof CourseForm>>()
const saving = ref(false)
const conflict = computed(
  () => pageCourse.value && recent.value && pageCourse.value.id !== recent.value.id,
)
const prefix = computed(() =>
  pending.value && !busy.value
    ? '请先查询回执'
    : session.value?.available === false
      ? '描述要预填的课程操作'
      : '描述你要完成的操作…',
)
const examples = computed(() =>
  current.value
    ? [
        '把它改名为 C 语言程序设计',
        '给它添加变量、循环、函数三个章节',
        '给它建一个基础题库和两个空班，叫一班、二班',
      ]
    : ['我想创建一个 C 语言课程', '创建课程 数据结构', '怎么建课？'],
)
async function scroll() {
  await nextTick()
  requestAnimationFrame(() => {
    const el = history.value
    if (!el) return
    el.scrollTop = el.scrollHeight
  })
}
watch([turns, busy, error, opened], () => { void scroll() }, { deep: true })
async function focusInput() {
  await scroll()
  input.value?.focus()
}
async function open() {
  opened.value = true
  await connect()
  await scroll()
}
async function startOver() {
  if (busy.value || saving.value) return
  if (pending.value) {
    await check()
    if (pending.value && !missingReceipt.value) {
      error.value = '操作结果还未确认，请先查询回执或停止操作。'
      return
    }
  }
  if (
    (session.value || pending.value) &&
    !(await confirmAction(
      missingReceipt.value
        ? '服务器未找到回执，请先核对课程与大纲。清空后无法再查询该会话，已完成的操作会保留。'
        : '清空当前会话和待确认计划？已完成的课程操作和审计记录会保留。',
      '新建对话',
      '清空并新建',
    ))
  )
    return
  await reset()
  input.value?.focus()
}
function compose(value: string) {
  text.value = value
  input.value?.focus()
}
function enter(e: KeyboardEvent) {
  if (e.isComposing || e.keyCode === 229) return
  e.preventDefault()
  void send()
}
async function visit(id: string) {
  await navigate('/teach/course/' + encodeURIComponent(id))
}
async function navigate(path: string) {
  if (page?.value?.editing()) {
    needsRefresh.value = true
    return
  }
  await router.push(path)
  opened.value = false
}
async function manual(h: FormHint) {
  if (saving.value || busy.value || pending.value) return
  if (page?.value?.editing()) {
    needsRefresh.value = true
    return
  }
  saving.value = true
  try {
    if (h.action === 'course.create') {
      opened.value = false
      await form.value?.show(undefined, h.name || '', h.description || '')
    } else if (h.action === 'course.update' && h.courseId) {
      const c = await get<Course>('/courses/' + encodeURIComponent(h.courseId))
      opened.value = false
      await form.value?.show({
        ...c,
        name: h.name || c.name,
        description: h.description ?? c.description,
      })
    } else if (h.courseId) {
      await visit(h.courseId)
      await nextTick()
      await page?.value?.prefill?.(h)
    } else {
      opened.value = false
      await router.push('/teach')
    }
  } catch (e) {
    error.value = describeError(e)
  } finally {
    saving.value = false
  }
}
async function saved(c: Course) {
  text.value = ''
  if (pageCourse.value?.id === c.id) await refresh()
  else await router.push('/teach/course/' + c.id)
}
</script>

<template>
  <button class="assistant-trigger" aria-label="AI 助手" :aria-expanded="opened" @click="open">
    <span class="solar-orb" aria-hidden="true"><PhSparkle weight="fill" :size="19" /></span
    ><span>AI 助手</span>
    <i v-if="pending || last?.result?.status === 'PENDING_CONFIRMATION'" />
  </button>
  <ElDialog
    v-model="opened"
    align-center
    width="min(640px, calc(100vw - 32px))"
    :show-close="false"
    class="assistant-shell"
    append-to-body
    @opened="focusInput"
  >
    <template #header="{ titleId }">
      <div class="assistant-header">
        <span class="spark solar-orb"><PhSparkle weight="fill" :size="20" /></span>
        <h2 :id="titleId">AI 助手</h2>
        <button class="new-chat" :disabled="!!busy || saving" @click="startOver">
          <PhPlus />新建对话
        </button>
        <button class="icon" aria-label="收起助手" @click="opened = false">
          <PhX :size="18" />
        </button>
      </div>
    </template>
    <div class="assistant-body">
      <div class="context">
        <PhBooks :size="19" />
        <div>
          <strong>{{ current?.name || '课程工作台' }}</strong>
          <small
            >{{ current?.term || session?.term || '学期待设置' }} ·
            {{ pageCourse ? '当前页面' : recent ? '最近操作' : '未选课程' }}</small
          >
          <p v-if="conflict">上次操作了《{{ recent?.name }}》，如有歧义会请你选择。</p>
        </div>
      </div>
      <div
        class="messages"
        ref="history"
        role="log"
        aria-label="操作记录"
        aria-relevant="additions text"
      >
        <div v-if="!turns.length" class="welcome">
          <img src="/solar-wind.svg" alt="Solar Wind" width="54" height="54" />
          <h3>这次想准备什么？</h3>
          <p>明确的新课程会直接存为私有草稿。涉及开放班级或多项改动时，会先请你确认。</p>
          <button v-for="s in examples" :key="s" class="example" @click="compose(s)">
            {{ s }}<PhArrowUpRight />
          </button>
        </div>
        <article v-for="(turn, index) in turns" :key="index">
          <p v-if="turn.question" class="question">{{ turn.question }}</p>
          <small v-else>上次操作回执</small>
          <AssistantReceipt
            v-if="turn.result"
            :result="turn.result"
            :latest="turn === last"
            :disabled="!!busy || !!pending || saving"
            @decision="(d, c) => act(turn.result!, d, c)"
            @visit="visit"
            @compose="compose"
            @manual="manual"
          />
          <div v-if="turn === last && turn.result?.status === 'BLOCKED'" class="manual-links">
            <button
              v-for="v in destinations"
              :key="v.path"
              class="ui-btn ui-btn-sm"
              :disabled="!!busy || saving"
              @click="navigate(v.path)"
            >
              {{ v.label }}<PhArrowUpRight />
            </button>
          </div>
          <p v-if="turn.problem" class="error" role="alert">{{ turn.problem }}</p>
        </article>
        <p v-if="busy" class="progress" role="status"><PhSparkle weight="fill" />{{ busy }}…</p>
        <p v-else-if="last?.result?.status === 'PARSING'" role="status">
          尚未取得最终回执，请稍后查询。
        </p>
      </div>
      <div class="assistant-controls">
        <p v-if="needsRefresh" class="notice">
          页面有未保存内容或暂时无法刷新。请先保留编辑，再<button class="link" @click="refresh">
            核对最新数据</button
          >。
        </p>
        <p v-if="session && !session.available" class="notice">
          模型未配置。可保留输入，改用预填表单手工确认。
        </p>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <button v-if="!session && !busy" class="link" @click="connect">重新连接</button>
        <button v-else-if="pending && !busy" class="link" @click="check()">查询回执</button>
        <form class="composer" @submit.prevent="send">
          <textarea
            ref="input"
            v-model="text"
            aria-label="发给课程助手"
            :placeholder="prefix"
            rows="3"
            maxlength="1000"
            @keydown.enter.exact="enter"
          ></textarea>
          <div class="send-row">
            <small>{{ text.length }} / 1000 · Shift + Enter 换行</small>
            <button
              v-if="pending && (!pending.actionId || last?.result?.status === 'PARSING')"
              type="button"
              class="ui-btn"
              :disabled="stopping"
              @click="stop"
            >
              <PhSquare weight="fill" />停止
            </button>
            <button v-else class="ui-btn ui-btn-primary" :disabled="!canSend || saving">
              <PhArrowUp weight="bold" />发送
            </button>
          </div>
        </form>
      </div>
    </div>
  </ElDialog>
  <CourseForm ref="form" @saved="saved" />
</template>

<style scoped>
.manual-links {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}
.assistant-trigger {
  position: fixed;
  z-index: 21;
  right: clamp(16px, 2vw, 34px);
  bottom: max(20px, env(safe-area-inset-bottom));
  display: flex;
  align-items: center;
  gap: 8px;
  border-radius: 999px;
  padding: 13px 19px;
  background: var(--obsidian);
  color: white;
  box-shadow: 0 6px 22px #1c393234;
  font-size: 14px;
  font-weight: 600;
  transition: transform 0.2s var(--ease-spring);
}
.assistant-trigger svg {
  color: var(--accent-vivid);
}
.assistant-trigger:hover {
  transform: translateY(-3px);
}
.assistant-trigger i {
  position: absolute;
  right: 2px;
  top: 0;
  border: 2px solid white;
  background: #e29e38;
  width: 12px;
  height: 12px;
  border-radius: 50%;
}
:global(.assistant-shell.el-dialog) {
  border-radius: 28px !important;
  background: linear-gradient(155deg, rgba(244, 251, 255, 0.96), rgba(255, 255, 255, 0.97)) !important;
  border: 1px solid rgba(255, 255, 255, 0.9) !important;
  box-shadow: 0 28px 72px -18px rgba(10, 42, 74, 0.45) !important;
  overflow: hidden;
  padding: 0 !important;
}
:global(.assistant-shell .el-dialog__header) {
  padding: 18px 22px 12px !important;
  margin-right: 0 !important;
  border-bottom: 1px solid #e5eff6;
}
:global(.assistant-shell .el-dialog__body) {
  padding: 14px 22px 20px !important;
  overflow: hidden;
  min-height: 0;
}
.assistant-header,
.new-chat,
.context,
.example,
.send-row,
.progress,
.spark {
  display: flex;
  align-items: center;
  gap: 8px;
}
.assistant-header {
  width: 100%;
}
.assistant-header h2 {
  font-weight: 640;
  font-size: 18px;
  color: var(--ink);
}
.new-chat {
  margin-left: auto;
  font-size: 13px;
  color: var(--ink-secondary);
  min-height: 36px;
}
.new-chat:hover {
  color: var(--accent);
}
.spark {
  width: 34px;
  height: 34px;
  border-radius: 13px;
  justify-content: center;
  color: var(--obsidian);
  background: var(--accent-vivid);
}
.assistant-body {
  height: min(560px, 74dvh);
  display: grid;
  grid-template-rows: auto minmax(0, 1fr) auto;
  grid-template-columns: minmax(0, 1fr);
  overflow-wrap: anywhere;
  color: var(--ink);
  gap: 10px;
  font-size: 14px;
}
.context {
  background: var(--bg-subtle);
  border-radius: 16px;
  padding: 12px 14px;
  gap: 11px;
}
.context strong {
  display: -webkit-box;
  overflow: hidden;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
small,
.welcome p,
.context p {
  display: block;
  color: var(--ink-secondary);
  line-height: 1.6;
}
.context p {
  font-size: 12px;
  margin-top: 4px;
}
.messages {
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-width: thin;
  padding: 2px;
}
.welcome {
  padding-top: 20px;
}
.welcome h3 {
  font-size: 20px;
  letter-spacing: -0.5px;
  margin: 0 0 10px;
}
.welcome p {
  margin-bottom: 20px;
}
.example {
  width: 100%;
  padding: 13px 14px;
  border-radius: 16px;
  justify-content: space-between;
  text-align: left;
  background: white;
  box-shadow: var(--shadow-xs);
  border: 1px solid var(--line);
  margin-bottom: 9px;
}
.example:hover {
  border-color: var(--accent);
}
article {
  padding: 10px 0;
}
.question {
  margin: 0 0 12px auto;
  max-width: 90%;
  width: fit-content;
  white-space: pre-wrap;
  padding: 11px 15px;
  line-height: 1.6;
  background: var(--tint);
  border-radius: 18px 18px 3px;
}
.progress {
  font-size: 13px;
  color: var(--accent);
}
.assistant-controls {
  display: grid;
  gap: 9px;
}
.notice,
.error {
  font-size: 13px;
  line-height: 1.6;
}
.notice {
  color: #815411;
  background: var(--warn-soft);
  padding: 10px 12px;
  border-radius: 12px;
}
.composer {
  padding: 12px;
  border-radius: 19px;
  border: 1px solid var(--border-strong);
  box-shadow: var(--shadow-card);
  background: white;
}
.composer:focus-within {
  border-color: var(--accent);
}
.composer textarea {
  resize: none;
  font-size: 14px;
  width: 100%;
  outline: none;
  padding: 0;
  line-height: 1.55;
  border: 0;
  background: transparent;
}
.send-row {
  justify-content: space-between;
}
@media (max-width: 640px) {
  .assistant-trigger {
    padding: 13px;
  }
  .assistant-trigger span:not(.solar-orb) {
    display: none;
  }
  .composer textarea {
    font-size: 16px;
  }
  .send-row small {
    font-size: 11px;
  }
}
@media (max-height: 540px) {
  .context {
    display: none;
  }
  .assistant-body {
    grid-template-rows: minmax(0, 1fr) auto;
  }
  .composer textarea {
    height: 36px;
  }
  .welcome {
    padding-top: 4px;
  }
}


.assistant-trigger {
  background: #0b2744;
  border: 1px solid #ffffffcd;
  padding: 7px 17px 7px 7px;
  box-shadow: 0 9px 23px -6px #00244873;
}
.assistant-trigger .solar-orb,
.spark.solar-orb {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background:
    radial-gradient(circle at 68% 24%, #ffe8bd, transparent 32%),
    conic-gradient(from 30deg, #ff9385, #ea6191, #246ad0, #0fbbe3, #ff9385);
  box-shadow:
    inset 0 1px 6px #ffffffca,
    0 2px 10px #0c699944;
}
.solar-orb svg {
  color: white;
  filter: drop-shadow(0 1px 3px #1c487888);
}
.assistant-body .context {
  background: linear-gradient(95deg, #002341af, #0939576e), var(--prism);
  border-radius: 18px;
  color: white;
  padding: 15px 17px;
}
.context small,
.context p {
  color: #fff;
}
.welcome {
  padding: clamp(12px, 4vh, 45px) 5px 0;
}
.welcome h3 {
  font-size: 25px;
  font-weight: 600;
}
.welcome .example,
.assistant-body .composer {
  border-radius: 20px;
  border: 1px solid white;
  background: #ffffffdf;
  box-shadow: var(--shadow-card);
}
.welcome .example {
  transition:
    transform 0.3s,
    background 0.3s;
}
.welcome .example:hover {
  transform: translateY(-2px);
  background: #e1f6ff;
}
.messages .question {
  background: #0e304e;
  color: white;
  border-radius: 20px 20px 6px 20px;
}
.assistant-body .composer:focus-within {
  border-color: #3aa4cd;
  box-shadow: 0 0 0 4px #34b5d826;
}
@media (max-width: 640px) {
  .assistant-trigger {
    padding: 5px;
  }
  :global(.assistant-shell.el-dialog) {
    border-radius: 20px !important;
  }
}
@media (max-height: 700px) {
  .welcome img {
    display: none;
  }
  .welcome {
    padding-top: 4px;
  }
}
@media (prefers-reduced-motion: no-preference) {
  .solar-orb svg {
    animation: star-shine 4s ease-in-out infinite;
  }
  @keyframes star-shine {
    50% {
      transform: scale(0.76) rotate(22deg);
    }
  }
}
</style>
