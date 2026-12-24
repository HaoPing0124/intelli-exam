<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElDialog } from 'element-plus'
import { PhSparkle, PhPlus, PhX, PhSlidersHorizontal, PhArrowUpRight, PhPaperPlaneTilt } from '@phosphor-icons/vue'
import { get, post, normalizeError, type Page } from '../api/client'
import type { Course } from '../api/courses'
import { useAuth, type Profile } from '../stores/auth'

const props = defineProps<{
  profile: Profile
}>()

const router = useRouter()
const auth = useAuth()

const opened = ref(false)
const busy = ref(false)
const input = ref('')
const logRef = ref<HTMLElement>()
const inputRef = ref<HTMLInputElement>()

// Backend .env AI status
const backendAvailable = ref(false)
const backendModel = ref('')

// Optional browser-side custom API config (matching Demo Workspace UX)
interface CustomAiCfg {
  baseUrl: string
  apiKey: string
  model: string
}
const CFG_KEY = 'ie_solar_ai_cfg_v1'
function loadCfg(): CustomAiCfg {
  try {
    const raw = localStorage.getItem(CFG_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      return {
        baseUrl: String(parsed.baseUrl || 'https://api.deepseek.com/v1'),
        apiKey: String(parsed.apiKey || ''),
        model: String(parsed.model || 'deepseek-chat'),
      }
    }
  } catch {
    // ignore
  }
  return { baseUrl: 'https://api.deepseek.com/v1', apiKey: '', model: 'deepseek-chat' }
}
const cfg = ref<CustomAiCfg>(loadCfg())
const showCfg = ref(false)

function saveCfg() {
  try {
    localStorage.setItem(CFG_KEY, JSON.stringify(cfg.value))
  } catch {
    // ignore
  }
  showCfg.value = false
}

function clearCfg() {
  cfg.value = { baseUrl: 'https://api.deepseek.com/v1', apiKey: '', model: 'deepseek-chat' }
  try {
    localStorage.removeItem(CFG_KEY)
  } catch {
    // ignore
  }
}

interface AiMessage {
  role: 'user' | 'ai'
  text: string
  loading?: boolean
  receipt?: string
  actionLabel?: string
  actionRoute?: string
}

const messages = ref<AiMessage[]>([])

const area = computed(
  () => ({ ADMIN: '管理中心', TEACHER: '教师空间', STUDENT: '学习空间' })[props.profile.kind],
)

const statusLabel = computed(() => {
  if (cfg.value.apiKey.trim()) return `自定义 ${cfg.value.model || 'API'}`
  if (backendAvailable.value) return `已连 ${backendModel.value || 'DeepSeek'}`
  return 'API 设置'
})

const quickPrompts = computed(() => {
  if (props.profile.kind === 'TEACHER') {
    return [
      '创建一个新课程 C语言程序设计',
      '查看我当前的全部课程',
      '帮我设计一份 C 语言指针章节的测验大纲',
      '跳转到智能备课出题',
    ]
  }
  if (props.profile.kind === 'ADMIN') {
    return [
      '查看当前系统所有账号',
      '创建一个教师账号 账号名为teacher01 密码为Teacher@2026',
      '跳转到模型与用量查看 AI 状态',
    ]
  }
  return ['跳转到我的学习报告', '跳转到错题本复习', '帮我制定一份期末复习计划']
})

async function scrollToBottom() {
  await nextTick()
  requestAnimationFrame(() => {
    const el = logRef.value
    if (!el) return
    el.scrollTop = el.scrollHeight
  })
}

watch([messages, opened, busy], () => {
  void scrollToBottom()
}, { deep: true })

async function checkBackendStatus() {
  try {
    const res = await get<{ available: boolean; model: string; role: string }>('/ai/chat/status')
    backendAvailable.value = Boolean(res.available)
    backendModel.value = res.model || ''
  } catch {
    backendAvailable.value = false
    backendModel.value = ''
  }
}

async function open() {
  opened.value = true
  void checkBackendStatus()
  await scrollToBottom()
  await nextTick()
  inputRef.value?.focus()
}

function resetChat() {
  if (busy.value) return
  messages.value = []
}

defineExpose({ open })

function go(routePath: string) {
  opened.value = false
  void router.push(routePath)
}

function buildSystemPrompt(): string {
  const role = props.profile.kind
  let extra = ''
  if (role === 'TEACHER') {
    extra = [
      '教师端可执行的操作指令（按需在回复末尾用 ```action 和 ``` 包裹输出一个 JSON）：',
      '1. 创建课程: {"action":"course.create","name":"课程名称","description":"可选简介"}',
      '2. 添加章节/知识点: {"action":"chapter.add","courseName":"所属课程名","names":["章节1","章节2"]}',
      '3. 创建教学班: {"action":"class.create","courseName":"所属课程名","name":"班级名称"}',
      '4. 创建题库: {"action":"bank.create","courseName":"所属课程名","name":"题库名称"}',
      '5. 查看课程列表: {"action":"course.list"}',
      '6. 跳转页面: {"action":"navigate","route":"/teach|/teach/banks|/teach/papers|/teach/exams|/teach/grading|/teach/results|/teach/ai"}',
    ].join('\n')
  } else if (role === 'ADMIN') {
    extra = [
      '管理员端可执行的操作指令（按需在回复末尾用 ```action 和 ``` 包裹输出一个 JSON）：',
      '1. 创建账号: {"action":"user.create","role":"TEACHER|STUDENT|ADMIN","account":"登录账号","password":"至少10位密码","displayName":"显示姓名","studentNo":"学号可选"}',
      '2. 查询账号: {"action":"user.list","q":"可选关键词"}',
      '3. 跳转页面: {"action":"navigate","route":"/admin|/admin/users|/admin/courses|/admin/operations|/admin/ai|/admin/roles|/admin/logs|/admin/settings"}',
    ].join('\n')
  } else {
    extra = [
      '学生端可执行的操作指令（按需在回复末尾用 ```action 和 ``` 包裹输出一个 JSON）：',
      '1. 加入教学班: {"action":"class.join","code":"邀请码"}',
      '2. 跳转页面: {"action":"navigate","route":"/study|/study/courses|/study/results|/study/review|/study/report"}',
    ].join('\n')
  }
  return `你是智考云（IntelliExam）平台的 AI 智能助手。当前用户角色：${role}（${props.profile.displayName}）。请用简洁专业的中文直接回答用户问题。\n${extra}\n如果不需要执行操作，直接回复内容即可。`
}

async function fetchContextSummary(): Promise<string> {
  if (props.profile.kind === 'TEACHER') {
    try {
      const page = await get<Page<Course>>('/courses', { page: 1, size: 10 })
      const names = (page.items || []).map((c) => `${c.name}(id:${c.id})`).join('、')
      return `当前教师共有 ${page.total} 门课程${names ? '：' + names : '（暂无课程）'}。`
    } catch {
      return ''
    }
  }
  return ''
}

function extractAction(raw: string): { cleanText: string; cmd: Record<string, unknown> | null } {
  const m = raw.match(/```(?:action|json)?\s*([\s\S]*?)```/i)
  if (!m) return { cleanText: raw.trim(), cmd: null }
  const cleanText = raw.replace(m[0], '').trim()
  try {
    const parsed = JSON.parse(m[1].trim())
    if (parsed && typeof parsed === 'object' && typeof parsed.action === 'string') {
      return { cleanText, cmd: parsed as Record<string, unknown> }
    }
  } catch {
    // ignore invalid json
  }
  return { cleanText: raw.trim(), cmd: null }
}

async function findCourseByName(courseName?: string): Promise<Course | null> {
  const page = await get<Page<Course>>('/courses', { page: 1, size: 50, q: courseName || '' })
  if (page.items && page.items.length > 0) {
    if (courseName) {
      const exact = page.items.find((c) => c.name.toLowerCase() === courseName.toLowerCase())
      if (exact) return exact
    }
    return page.items[0]
  }
  if (courseName) {
    const all = await get<Page<Course>>('/courses', { page: 1, size: 50 })
    const fuzzy = (all.items || []).find(
      (c) => c.name.toLowerCase().includes(courseName.toLowerCase()) || courseName.toLowerCase().includes(c.name.toLowerCase()),
    )
    if (fuzzy) return fuzzy
  }
  return null
}

async function executeAction(cmd: Record<string, unknown>): Promise<{
  receipt?: string
  extraText?: string
  actionLabel?: string
  actionRoute?: string
}> {
  const action = String(cmd.action || '')

  if (action === 'course.create') {
    if (!auth.has('course.manage')) {
      return { receipt: '当前账号无建课权限，请使用教师账号登录操作。', actionLabel: '前往账号管理', actionRoute: '/admin/users' }
    }
    const name = String(cmd.name || '').trim()
    if (!name) return { receipt: '未识别到课程名称，请补充课程名称。' }
    const defaults = await get<{ term: string; timezone: string }>('/courses/defaults').catch(() => ({
      term: '2026-2027-1',
      timezone: 'Asia/Shanghai',
    }))
    const created = await post<{ id: string; name: string }>('/courses', {
      name,
      term: defaults.term || '2026-2027-1',
      timezone: defaults.timezone || 'Asia/Shanghai',
      description: String(cmd.description || '').trim(),
    })
    // Trigger course list refresh if currently on /teach
    if (router.currentRoute.value.path === '/teach') {
      void router.replace({ path: '/teach', query: { refresh: String(Date.now()) } })
    }
    return {
      receipt: `已为你创建课程《${created.name || name}》`,
      actionLabel: '打开新课程',
      actionRoute: `/teach/course/${created.id}`,
    }
  }

  if (action === 'course.list') {
    const page = await get<Page<Course>>('/courses', { page: 1, size: 20 })
    const listText = (page.items || [])
      .map((c, i) => `${i + 1}. 《${c.name}》（${c.term || '未设学期'} · ${c.classCount ?? 0} 班 · ${c.bankCount ?? 0} 题库）`)
      .join('\n')
    return {
      receipt: `共查到 ${page.total} 门课程`,
      extraText: listText || '当前还没有课程，你可以直接让我「创建一个新课程 C语言」。',
      actionLabel: '查看课程列表',
      actionRoute: '/teach',
    }
  }

  if (action === 'chapter.add') {
    if (!auth.has('course.manage')) return { receipt: '当前账号无课程编辑权限。' }
    const course = await findCourseByName(String(cmd.courseName || ''))
    if (!course) return { receipt: `未找到课程「${cmd.courseName || ''}」，请先创建该课程。` }
    const names = Array.isArray(cmd.names)
      ? cmd.names.map((x) => String(x).trim()).filter(Boolean)
      : cmd.name
        ? [String(cmd.name).trim()]
        : []
    if (!names.length) return { receipt: '未提供要添加的章节名称。' }
    for (const n of names) {
      await post('/knowledge-points', { courseId: Number(course.id), name: n })
    }
    return {
      receipt: `已为《${course.name}》添加 ${names.length} 个章节：${names.join('、')}`,
      actionLabel: '进入课程查看',
      actionRoute: `/teach/course/${course.id}`,
    }
  }

  if (action === 'class.create') {
    if (!auth.has('course.manage')) return { receipt: '当前账号无建班权限。' }
    const course = await findCourseByName(String(cmd.courseName || ''))
    if (!course) return { receipt: `未找到课程「${cmd.courseName || ''}」，请先创建该课程。` }
    const name = String(cmd.name || '').trim()
    if (!name) return { receipt: '请提供要创建的班级名称。' }
    await post('/classes', { courseId: Number(course.id), name })
    return {
      receipt: `已在《${course.name}》下创建教学班「${name}」`,
      actionLabel: '进入课程查看',
      actionRoute: `/teach/course/${course.id}`,
    }
  }

  if (action === 'bank.create') {
    if (!auth.has('question.manage')) return { receipt: '当前账号无题库管理权限。' }
    const course = await findCourseByName(String(cmd.courseName || ''))
    if (!course) return { receipt: `未找到课程「${cmd.courseName || ''}」，请先创建该课程。` }
    const name = String(cmd.name || '').trim() || `${course.name}题库`
    await post('/question-banks', { courseId: Number(course.id), name })
    return {
      receipt: `已在《${course.name}》下创建题库「${name}」`,
      actionLabel: '前往题库管理',
      actionRoute: '/teach/banks',
    }
  }

  if (action === 'user.create') {
    if (!auth.has('user.manage')) return { receipt: '当前账号无创建用户权限。' }
    const role = String(cmd.role || 'TEACHER').toUpperCase()
    const account = String(cmd.account || '').trim()
    const password = String(cmd.password || '').trim()
    const displayName = String(cmd.displayName || account).trim()
    const studentNo = String(cmd.studentNo || (role === 'STUDENT' ? account : '')).trim()
    if (!account || !password) return { receipt: '请提供登录账号与至少 10 位密码。' }
    if (password.length < 10) return { receipt: `密码「${password}」不足 10 位，请提供至少 10 位密码。` }
    await post('/users', { account, displayName, studentNo, password, role })
    return {
      receipt: `已成功创建账号：${account}（${role}）`,
      actionLabel: '前往账号管理',
      actionRoute: '/admin/users',
    }
  }

  if (action === 'user.list') {
    if (!auth.has('user.manage')) return { receipt: '当前账号无查看用户列表权限。' }
    const page = await get<Page<{ account: string; displayName: string; kind: string; status: string }>>('/users', {
      page: 1,
      size: 20,
      q: String(cmd.q || ''),
    })
    const rows = (page.items || [])
      .map((u) => `• ${u.displayName}（${u.account}｜${u.kind}｜${u.status}）`)
      .join('\n')
    return {
      receipt: `共查询到 ${page.total} 个账号`,
      extraText: rows || '暂无匹配账号。',
      actionLabel: '打开账号管理',
      actionRoute: '/admin/users',
    }
  }

  if (action === 'class.join') {
    const code = String(cmd.code || '').trim()
    if (!code) return { receipt: '请提供教师发放的班级邀请码。' }
    await post('/classes/join', { code })
    return { receipt: `已使用邀请码 ${code} 加入教学班`, actionLabel: '查看我的课程', actionRoute: '/study/courses' }
  }

  if (action === 'navigate') {
    const route = String(cmd.route || '').trim()
    if (route.startsWith('/')) {
      return { receipt: '已为你准备好快捷入口', actionLabel: '立即前往', actionRoute: route }
    }
  }

  return {}
}

// Local deterministic fallback ONLY when neither backend LLM nor browser custom API is reachable
function detectLocalFallbackAction(q: string): Record<string, unknown> | null {
  if (props.profile.kind === 'TEACHER') {
    const mCourse = q.match(/(?:创建|新建|建立|开设|建|新增)(?:一个|一门|个|门)?(?:新的?)?(?:课程|课)\s*(?:叫|叫做|名为|为|：|:)?\s*([^\s，,。;；]+)/)
    if (mCourse?.[1]) {
      return { action: 'course.create', name: mCourse[1].replace(/[《》“”"']/g, '').trim() }
    }
    const mCoursePre = q.match(/(?:创建|新建|建立|开设|建|新增)(?:一个|一门|个|门)?(?:新的?)?\s*([^\s，,。;；]+?)\s*(?:的)?(?:课程|课)$/)
    if (mCoursePre?.[1] && !/^(新|一个|一门)$/.test(mCoursePre[1])) {
      return { action: 'course.create', name: mCoursePre[1].replace(/[《》“”"']/g, '').trim() }
    }
    if (/(查看|列出|看看).*(课程)/.test(q)) {
      return { action: 'course.list' }
    }
  }
  if (props.profile.kind === 'ADMIN') {
    if (/(创建|新建|添加|新增).*(账号|用户|教师|老师|学生|管理员)/.test(q)) {
      const role = /(管理员|教务)/.test(q) ? 'ADMIN' : /(教师|老师)/.test(q) ? 'TEACHER' : 'STUDENT'
      const acc = q.match(/(?:账号名?|用户名|工号|叫|为)\s*(?:为|是|:|：)?\s*([A-Za-z0-9_.-]{2,40})/)?.[1]
      const pwd = q.match(/(?:密码|口令)\s*(?:为|是|:|：)?\s*([^\s，,。;；]{4,64})/)?.[1]
      if (acc && pwd) return { action: 'user.create', role, account: acc, password: pwd, displayName: acc }
    }
    if (/(查看|查询|列出).*(账号|用户)/.test(q)) {
      return { action: 'user.list', q: '' }
    }
  }
  return null
}

async function send(preset?: string) {
  const q = (preset ?? input.value).trim()
  if (!q || busy.value) return
  input.value = ''
  messages.value.push({ role: 'user', text: q })
  const loadingIdx = messages.value.push({ role: 'ai', text: '', loading: true }) - 1
  busy.value = true

  try {
    const context = await fetchContextSummary()
    let rawReply = ''

    // Priority 1: User-configured custom API in modal
    if (cfg.value.apiKey.trim()) {
      const endpoint = cfg.value.baseUrl.replace(/\/+$/, '') + '/chat/completions'
      const historyMsgs = messages.value
        .filter((m) => !m.loading && m.text)
        .slice(-7, -1)
        .map((m) => ({ role: m.role === 'user' ? 'user' : 'assistant', content: m.text }))
      const res = await fetch(endpoint, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${cfg.value.apiKey.trim()}`,
        },
        body: JSON.stringify({
          model: cfg.value.model.trim() || 'deepseek-chat',
          messages: [
            { role: 'system', content: buildSystemPrompt() + (context ? `\n【实时上下文】${context}` : '') },
            ...historyMsgs,
            { role: 'user', content: q },
          ],
          temperature: 0.5,
        }),
      })
      if (!res.ok) {
        const errBody = await res.text().catch(() => '')
        throw new Error(`自定义 API 返回 ${res.status}${errBody ? '：' + errBody.slice(0, 120) : ''}`)
      }
      const data = await res.json()
      rawReply = String(data?.choices?.[0]?.message?.content || '').trim()
    } else {
      // Priority 2: Backend ModelGateway (/api/v1/ai/chat using .env DEEPSEEK_API_KEY / AI_API_KEY)
      const history = messages.value
        .filter((m) => !m.loading && m.text)
        .slice(-7, -1)
        .map((m) => ({ role: m.role === 'user' ? 'user' : 'assistant', content: m.text }))
      try {
        const res = await post<{ reply: string; model: string }>('/ai/chat', {
          message: q,
          history,
          context,
        })
        rawReply = (res.reply || '').trim()
        backendAvailable.value = true
        if (res.model) backendModel.value = res.model
      } catch (backendErr) {
        // If backend LLM is unavailable, try local direct execution for explicit CRUD commands before reporting error
        const fallbackCmd = detectLocalFallbackAction(q)
        if (fallbackCmd) {
          const exec = await executeAction(fallbackCmd)
          messages.value[loadingIdx] = {
            role: 'ai',
            text: exec.extraText || '已直接为你执行该基础操作（提示：后端大模型当前未连通，如需自由对话请检查 .env 中的 API Key 或点击右上角「API 设置」）。',
            receipt: exec.receipt,
            actionLabel: exec.actionLabel,
            actionRoute: exec.actionRoute,
          }
          return
        }
        throw backendErr
      }
    }

    const { cleanText, cmd } = extractAction(rawReply)
    let receipt: string | undefined
    let extraText: string | undefined
    let actionLabel: string | undefined
    let actionRoute: string | undefined

    if (cmd) {
      try {
        const exec = await executeAction(cmd)
        receipt = exec.receipt
        extraText = exec.extraText
        actionLabel = exec.actionLabel
        actionRoute = exec.actionRoute
      } catch (actErr) {
        receipt = `操作执行失败：${normalizeError(actErr).message}`
      }
    }

    const finalText = [cleanText, extraText].filter(Boolean).join('\n\n') || '已处理完成。'
    messages.value[loadingIdx] = {
      role: 'ai',
      text: finalText,
      receipt,
      actionLabel,
      actionRoute,
    }
  } catch (e) {
    const msg = e instanceof Error && !('code' in e) ? e.message : normalizeError(e).message
    messages.value[loadingIdx] = {
      role: 'ai',
      text: `调用 AI 失败：${msg}\n\n你可以点击右上角「API 设置」直接填写可用的 API Key / Base URL / 模型名，或检查项目根目录 .env 中的 DEEPSEEK_API_KEY。`,
    }
  } finally {
    busy.value = false
    await scrollToBottom()
  }
}
</script>

<template>
  <ElDialog
    v-model="opened"
    align-center
    width="min(680px, calc(100vw - 32px))"
    :show-close="false"
    class="unified-ai-dialog"
    append-to-body
  >
    <template #header>
      <div class="uai-header">
        <span class="solar-orb" aria-hidden="true"><i></i><PhSparkle :size="16" weight="fill" /></span>
        <div class="uai-title">
          <h3>智考云 AI 助手 · {{ area }}</h3>
          <small>支持自然语言对话，并可直接帮你建课、加章节、建班、建题库与管理账号</small>
        </div>
        <div class="uai-tools">
          <button
            type="button"
            class="uai-pill"
            :class="{ ok: backendAvailable || !!cfg.apiKey.trim() }"
            @click="showCfg = !showCfg"
          >
            <PhSlidersHorizontal :size="14" />
            <span>{{ statusLabel }}</span>
          </button>
          <button type="button" class="uai-icon" title="新建对话" aria-label="新建对话" @click="resetChat">
            <PhPlus :size="16" />
          </button>
          <button type="button" class="uai-icon" title="关闭" aria-label="关闭" @click="opened = false">
            <PhX :size="16" />
          </button>
        </div>
      </div>
    </template>

    <div class="uai-body">
      <div v-if="showCfg" class="uai-cfg">
        <div class="uai-cfg-grid">
          <label>
            <span>API Base URL</span>
            <input v-model="cfg.baseUrl" type="url" placeholder="https://api.deepseek.com/v1" />
          </label>
          <label>
            <span>模型名称</span>
            <input v-model="cfg.model" type="text" placeholder="deepseek-chat" />
          </label>
        </div>
        <label class="uai-cfg-full">
          <span>API Key（留空则自动使用后端 .env 配置的 Key）</span>
          <input v-model="cfg.apiKey" type="password" placeholder="sk-..." />
        </label>
        <div class="uai-cfg-actions">
          <button type="button" class="uai-btn soft" @click="clearCfg">清空并使用后端 .env</button>
          <button type="button" class="uai-btn primary" @click="saveCfg">保存配置</button>
        </div>
      </div>

      <div ref="logRef" class="uai-log">
        <div v-if="!messages.length" class="uai-welcome">
          <span class="solar-orb uai-orb-lg" aria-hidden="true"><i></i><PhSparkle :size="24" weight="fill" /></span>
          <h4>有什么我可以帮你的？</h4>
          <p>
            {{
              cfg.apiKey.trim()
                ? `当前已接入自定义模型（${cfg.model || 'deepseek-chat'}），可直接对话或下达操作指令。`
                : backendAvailable
                  ? `已自动连接后端大模型（${backendModel || 'deepseek-chat'}），可直接提问或让我帮你创建课程、章节、题库与账号。`
                  : '未检测到后端模型配置，基础建课/建账号指令仍可直接执行；如需完整 AI 对话，请检查 .env 或点右上角「API 设置」。'
            }}
          </p>
          <div class="uai-prompts">
            <button
              v-for="p in quickPrompts"
              :key="p"
              type="button"
              class="uai-prompt"
              @click="send(p)"
            >
              <span>{{ p }}</span>
              <PhArrowUpRight :size="14" />
            </button>
          </div>
        </div>

        <div v-for="(m, idx) in messages" :key="idx" class="uai-row" :class="m.role">
          <div v-if="m.loading" class="uai-bubble thinking">
            <span class="uai-dots"><i></i><i></i><i></i></span>
            <span>AI 正在思考并检查可执行操作…</span>
          </div>
          <div v-else class="uai-bubble">
            <p class="uai-text">{{ m.text }}</p>
            <div v-if="m.receipt" class="uai-receipt">✓ {{ m.receipt }}</div>
            <div v-if="m.actionRoute" class="uai-act">
              <button type="button" class="uai-go" @click="go(m.actionRoute!)">
                {{ m.actionLabel || '立即前往' }} →
              </button>
            </div>
          </div>
        </div>
      </div>

      <form class="uai-form" @submit.prevent="send()">
        <input
          ref="inputRef"
          v-model="input"
          type="text"
          :disabled="busy"
          placeholder="输入任何问题或指令，例如：创建一个新课程 C语言、给 C语言添加指针和结构体章节…"
        />
        <button type="submit" :disabled="busy || !input.trim()">
          <PhPaperPlaneTilt :size="16" weight="fill" />
          <span>{{ busy ? '处理中' : '发送' }}</span>
        </button>
      </form>
    </div>
  </ElDialog>
</template>

<style scoped>
:global(.unified-ai-dialog.el-dialog) {
  border-radius: 28px !important;
  background: linear-gradient(155deg, rgba(244, 251, 255, 0.97), rgba(255, 255, 255, 0.98)) !important;
  border: 1px solid rgba(255, 255, 255, 0.92) !important;
  box-shadow: 0 28px 72px -18px rgba(10, 42, 74, 0.45) !important;
  overflow: hidden;
  padding: 0 !important;
}
:global(.unified-ai-dialog .el-dialog__header) {
  padding: 16px 20px 12px !important;
  margin-right: 0 !important;
  border-bottom: 1px solid #e5eff6;
}
:global(.unified-ai-dialog .el-dialog__body) {
  padding: 14px 20px 18px !important;
}
.uai-header {
  display: flex;
  align-items: center;
  gap: 12px;
}
.uai-title {
  min-width: 0;
  flex: 1;
}
.uai-title h3 {
  margin: 0;
  font-size: 15.5px;
  font-weight: 680;
  color: #0b2942;
}
.uai-title small {
  display: block;
  font-size: 12px;
  color: #567289;
  margin-top: 2px;
}
.uai-tools {
  display: flex;
  align-items: center;
  gap: 6px;
}
.uai-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 11px;
  border-radius: 999px;
  border: 1px solid #d4e6f2;
  background: #f2f8fc;
  color: #154364;
  font-size: 12px;
  font-weight: 560;
  cursor: pointer;
}
.uai-pill.ok {
  border-color: #b7e4d2;
  background: #eaf9f2;
  color: #0f6848;
}
.uai-icon {
  width: 32px;
  height: 32px;
  border-radius: 999px;
  border: 1px solid #dceaf4;
  background: #fff;
  color: #214968;
  display: grid;
  place-items: center;
  cursor: pointer;
}
.uai-icon:hover {
  background: #eef6fc;
}
.uai-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: min(520px, 68dvh);
}
.uai-cfg {
  padding: 12px 14px;
  border-radius: 16px;
  background: #f2f8fc;
  border: 1px solid #d9eaf5;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.uai-cfg-grid {
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 8px;
}
.uai-cfg label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: #3c5b74;
}
.uai-cfg input {
  border: 1px solid #cde0ee;
  border-radius: 10px;
  padding: 7px 10px;
  font-size: 13px;
  background: #fff;
  outline: none;
}
.uai-cfg-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 2px;
}
.uai-btn {
  padding: 6px 12px;
  border-radius: 999px;
  border: 0;
  font-size: 12.5px;
  font-weight: 560;
  cursor: pointer;
}
.uai-btn.soft {
  background: #e4eff7;
  color: #16405f;
}
.uai-btn.primary {
  background: #0b2942;
  color: #fff;
}
.uai-log {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 4px 2px;
  scroll-behavior: smooth;
}
.uai-welcome {
  margin: auto 0;
  text-align: center;
  padding: 12px 8px;
}
.uai-orb-lg {
  width: 48px !important;
  height: 48px !important;
  margin: 0 auto 10px;
}
.uai-welcome h4 {
  margin: 0 0 6px;
  font-size: 18px;
  font-weight: 660;
  color: #0b2942;
}
.uai-welcome p {
  margin: 0 auto 16px;
  max-width: 480px;
  font-size: 13px;
  line-height: 1.6;
  color: #567289;
}
.uai-prompts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  text-align: left;
}
.uai-prompt {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 14px;
  border: 1px solid #d9eaf5;
  background: #ffffff;
  color: #153e5d;
  font-size: 12.5px;
  cursor: pointer;
  transition: transform 0.16s ease, border-color 0.16s ease, background 0.16s ease;
}
.uai-prompt:hover {
  transform: translateY(-1px);
  border-color: #6bc4e4;
  background: #f0faff;
}
.uai-row {
  display: flex;
}
.uai-row.user {
  justify-content: flex-end;
}
.uai-row.ai {
  justify-content: flex-start;
}
.uai-bubble {
  max-width: 86%;
  padding: 11px 14px;
  border-radius: 16px;
  font-size: 13.5px;
  line-height: 1.6;
  word-break: break-word;
}
.uai-row.user .uai-bubble {
  background: #0b2942;
  color: #fff;
  border-bottom-right-radius: 5px;
}
.uai-row.ai .uai-bubble {
  background: #f2f8fc;
  color: #102d46;
  border: 1px solid #dcebf5;
  border-bottom-left-radius: 5px;
}
.uai-text {
  margin: 0;
  white-space: pre-wrap;
}
.uai-receipt {
  margin-top: 8px;
  padding: 7px 10px;
  border-radius: 10px;
  background: #e8f8f0;
  border: 1px solid #bce8d2;
  color: #0e6645;
  font-size: 12.5px;
  font-weight: 560;
}
.uai-act {
  margin-top: 8px;
}
.uai-go {
  padding: 6px 12px;
  border-radius: 999px;
  border: 0;
  background: linear-gradient(135deg, #06789f, #0b2942);
  color: #fff;
  font-size: 12px;
  font-weight: 560;
  cursor: pointer;
}
.uai-bubble.thinking {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #46667f;
}
.uai-dots {
  display: inline-flex;
  gap: 4px;
}
.uai-dots i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #1b8eb9;
  animation: uai-bounce 1s infinite ease-in-out;
}
.uai-dots i:nth-child(2) { animation-delay: 0.15s; }
.uai-dots i:nth-child(3) { animation-delay: 0.3s; }
@keyframes uai-bounce {
  0%, 80%, 100% { opacity: 0.35; transform: scale(0.8); }
  40% { opacity: 1; transform: scale(1.1); }
}
.uai-form {
  display: flex;
  gap: 8px;
  padding-top: 8px;
  border-top: 1px solid #e5eff6;
}
.uai-form input {
  flex: 1;
  border: 1px solid #cde0ee;
  border-radius: 14px;
  padding: 10px 14px;
  font-size: 13.5px;
  background: #fff;
  outline: none;
}
.uai-form input:focus {
  border-color: #36a8d0;
  box-shadow: 0 0 0 3px rgba(54, 168, 208, 0.14);
}
.uai-form button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 16px;
  border-radius: 14px;
  border: 0;
  background: #0b2942;
  color: #fff;
  font-size: 13.5px;
  font-weight: 560;
  cursor: pointer;
}
.uai-form button:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
@media (max-width: 600px) {
  .uai-prompts {
    grid-template-columns: 1fr;
  }
  .uai-cfg-grid {
    grid-template-columns: 1fr;
  }
}
</style>
