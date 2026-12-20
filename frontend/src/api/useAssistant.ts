import { computed, inject, onBeforeUnmount, ref } from 'vue'
import { describeError } from './actions'
import { normalizeError } from './client'
import {
  clearSession,
  coursePage,
  createSession,
  decide,
  findReceipt,
  readSession,
  recoverTicket,
  rememberTicket,
  sendMessage,
  stopMessage,
  withRecovery,
  type Decision,
  type Receipt,
  type Resource,
  type Session,
  type Ticket,
} from './assistant'

interface Turn {
  question: string
  result?: Receipt
  problem?: string
}

/** 对话原文只在内存中保存。刷新只带用户自己的回执引用，服务端重新核对会话和目标。 */
export function useAssistant(uid: string) {
  const page = inject(coursePage, undefined)
  const session = ref<Session>()
  const recent = ref<Resource>()
  const text = ref('')
  const turns = ref<Turn[]>([])
  const busy = ref('')
  const error = ref('')
  const stopping = ref(false)
  const needsRefresh = ref(false)
  const missingReceipt = ref(false)
  const pending = ref<Ticket | undefined>(recoverTicket(uid))
  const pageCourse = computed(() => page?.value?.current())
  const current = computed(() => pageCourse.value || recent.value)
  const last = computed(() => turns.value.at(-1))
  const canSend = computed(
    () => !!session.value && !pending.value && !busy.value && !!text.value.trim(),
  )

  let generation = 0
  let poll: ReturnType<typeof setTimeout> | undefined
  let disposed = false
  onBeforeUnmount(() => {
    disposed = true
    generation++
    clearTimeout(poll)
  })

  async function refresh() {
    const context = page?.value
    if (!context) return
    if (context.editing()) {
      needsRefresh.value = true
      return
    }
    try {
      const ok = await context.refresh()
      if (context === page?.value) needsRefresh.value = ok === false
    } catch {
      // 课程写入已由回执证实。列表刷新失败不能覆盖回执或诱导重复执行。
      needsRefresh.value = true
    }
  }

  function accept(t: Ticket, result: Receipt, attempts = 0) {
    const row = last.value
    if (!row || disposed) return
    const wasDone = row.result?.status === 'SUCCEEDED'
    missingReceipt.value = false
    row.result = result
    row.problem = undefined
    error.value = ''
    const ref = { ...t, actionId: result.actionId }
    rememberTicket(uid, ref)
    pending.value = result.status === 'PARSING' ? ref : undefined
    if (result.status === 'PARSING' && attempts < 8) {
      clearTimeout(poll)
      poll = setTimeout(() => void check(attempts + 1), Math.min(1000 + attempts * 500, 4000))
    }
    if (result.status === 'INFO' && result.resources?.length) {
      recent.value = result.resources.find((r) => r.type === 'course') || recent.value
    }
    if (result.status === 'SUCCEEDED' && !wasDone) {
      recent.value = result.resources?.find((r) => r.type === 'course') || recent.value
      void refresh()
    }
    if (result.status === 'MANUAL' && !text.value) text.value = row.question
  }

  async function check(attempts = 0) {
    const t = pending.value
    if (!t || busy.value || disposed) return
    clearTimeout(poll)
    const version = ++generation
    busy.value = '核对操作结果'
    error.value = ''
    if (!last.value) turns.value.push({ question: '' })
    try {
      const result = await findReceipt(t)
      if (version === generation) accept(t, result, attempts)
    } catch (e) {
      if (version === generation) {
        missingReceipt.value = normalizeError(e).code === 'NOT_FOUND'
        error.value = describeError(e) + '。结果待核对，请勿重复提交。'
      }
    } finally {
      if (version === generation) busy.value = ''
    }
  }

  async function connect() {
    if (busy.value || disposed) return
    if (!session.value) {
      busy.value = '正在连接'
      error.value = ''
      try {
        session.value = pending.value
          ? await readSession(pending.value.sessionId)
          : await createSession()
        recent.value = session.value.current
      } catch (e) {
        error.value = describeError(e)
        return
      } finally {
        busy.value = ''
      }
    }
    if (pending.value) await check()
  }

  async function reset() {
    if (busy.value || disposed) return
    const id = session.value?.id || pending.value?.sessionId
    busy.value = '正在清空'
    clearTimeout(poll)
    generation++
    try {
      if (id) await clearSession(id)
    } catch (e) {
      if (normalizeError(e).code !== 'NOT_FOUND') {
        error.value = describeError(e)
        return
      }
    } finally {
      busy.value = ''
    }
    if (disposed) return
    session.value = recent.value = pending.value = undefined
    rememberTicket(uid)
    missingReceipt.value = false
    needsRefresh.value = false
    turns.value = []
    text.value = ''
    error.value = ''
    await connect()
  }

  // 每个请求只发一次。停止和原请求可能同时返回，先收到的终态回执生效。
  async function run(t: Ticket, label: string, operation: () => Promise<Receipt>) {
    const version = ++generation
    const row = last.value!
    pending.value = t
    rememberTicket(uid, t)
    busy.value = label
    error.value = ''
    try {
      const result = await withRecovery(t, operation)
      if (version === generation) accept(t, result)
    } catch (e) {
      if (version !== generation) return
      const code = normalizeError(e).code
      if (
        ['INVALID_INPUT', 'FORBIDDEN', 'NOT_FOUND', 'CONFLICT', 'UNAUTHENTICATED'].includes(code)
      ) {
        pending.value = undefined
        rememberTicket(uid)
        row.problem = describeError(e)
        if (!t.actionId && !text.value) text.value = row.question
      } else {
        error.value = describeError(e) + '。结果待核对，请勿重复提交。'
      }
    } finally {
      if (version === generation) busy.value = ''
    }
  }

  async function send() {
    if (!canSend.value || !session.value) return
    const question = text.value.trim()
    const pageId = pageCourse.value?.id
    const t = { sessionId: session.value.id, clientMessageId: crypto.randomUUID() }
    text.value = ''
    turns.value.push({ question })
    await run(t, '正在解析并核对权限', () => sendMessage(t, question, pageId))
  }

  async function act(r: Receipt, decision: Decision, choice?: string) {
    if (
      busy.value ||
      pending.value ||
      !session.value ||
      r.actionId !== last.value?.result?.actionId
    )
      return
    if (decision === 'confirm' && r.status !== 'PENDING_CONFIRMATION') return
    if (decision === 'choose' && !r.choices?.some((c) => c.value === choice)) return
    const t = {
      sessionId: session.value.id,
      clientMessageId: crypto.randomUUID(),
      actionId: r.actionId,
    }
    await run(t, decision === 'cancel' ? '正在取消' : '正在执行并核对结果', () =>
      decide(r.actionId, decision, choice),
    )
  }

  async function stop() {
    const t = pending.value
    if (!t || stopping.value || (t.actionId && last.value?.result?.status !== 'PARSING')) return
    const version = generation
    stopping.value = true
    try {
      const result = t.actionId ? await decide(t.actionId, 'cancel') : await stopMessage(t)
      if (version !== generation || !pending.value) return
      generation++
      busy.value = ''
      clearTimeout(poll)
      accept(t, result)
    } catch (e) {
      if (version === generation && pending.value)
        error.value = '未能确认是否停止。' + describeError(e)
    } finally {
      stopping.value = false
    }
  }

  return {
    session,
    page,
    recent,
    current,
    pageCourse,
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
  }
}
