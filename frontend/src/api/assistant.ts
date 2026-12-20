import { get, http, post, normalizeError, type Envelope } from './client'
import { inject, onBeforeUnmount, onMounted, type InjectionKey, type Ref } from 'vue'

export interface Session {
  id: string
  available: boolean
  current?: Resource
  term?: string
}
export interface Resource {
  type: 'course' | 'chapter' | 'class' | 'bank'
  id: string
  name: string
  term?: string
  visibility?: string
}
export interface FormHint {
  action: string
  name?: string
  courseId?: string
  description?: string
}
export interface Receipt {
  actionId: string
  status:
    | 'PARSING'
    | 'CLARIFY'
    | 'PENDING_CONFIRMATION'
    | 'SUCCEEDED'
    | 'FAILED'
    | 'CANCELLED'
    | 'EXPIRED'
    | 'MANUAL'
    | 'INFO'
    | 'BLOCKED'
  message: string
  resources: Resource[]
  choices: { value: string; label: string }[]
  plan?: {
    steps: string[]
    classes: string[]
    memberCount: number
    visibility: string
    notification: string
    expiresAt: string
  }
  prefill?: FormHint
  traceId?: string
}
export interface Ticket {
  sessionId: string
  clientMessageId: string
  actionId?: string
}
export type Decision = 'confirm' | 'cancel' | 'choose'
export const statuses: Record<Receipt['status'], string> = {
  PARSING: '正在解析',
  CLARIFY: '请补充信息',
  PENDING_CONFIRMATION: '需要确认',
  SUCCEEDED: '已完成',
  FAILED: '执行失败',
  CANCELLED: '已取消',
  EXPIRED: '计划已失效',
  MANUAL: '可转手工办理',
  INFO: '操作指引',
  BLOCKED: '无法执行',
}
// 页面以自己的表单状态决定是否刷新，助手无法直接写入页面表单或替换未保存的内容。
export interface CoursePage {
  current: () => Resource | undefined
  editing: () => boolean
  refresh: () => Promise<unknown>
  prefill?: (hint: FormHint) => Promise<void>
}
export const coursePage: InjectionKey<Ref<CoursePage | undefined>> = Symbol('coursePage')

export function useAssistantPage(page: CoursePage) {
  const context = inject(coursePage, undefined)
  if (!context) return
  onMounted(() => {
    context.value = page
  })
  onBeforeUnmount(() => {
    if (context.value === page) context.value = undefined
  })
}

const base = '/assistant/sessions'
const sessionPath = (id: string) => base + '/' + encodeURIComponent(id)
const actionPath = (id: string) => '/assistant/actions/' + encodeURIComponent(id)
const messagePath = (ticket: Ticket) =>
  sessionPath(ticket.sessionId) + '/messages/' + encodeURIComponent(ticket.clientMessageId)
export const createSession = () => post<Session>(base)
export const readSession = (id: string) => get<Session>(sessionPath(id))
export const clearSession = (id: string) => http.delete(sessionPath(id))
export function findReceipt(ticket: Ticket) {
  return get<Receipt>(ticket.actionId ? actionPath(ticket.actionId) : messagePath(ticket))
}
export const stopMessage = (t: Ticket) => post<Receipt>(messagePath(t) + '/cancel')
export function decide(id: string, decision: Decision, choice?: string) {
  return post<Receipt>(
    actionPath(id) + '/' + decision,
    decision === 'choose' ? { choice } : undefined,
  )
}

export async function sendMessage(ticket: Ticket, text: string, pageCourseId?: string) {
  const response = await http.post<Envelope<Receipt>>(
    sessionPath(ticket.sessionId) + '/messages',
    { text, clientMessageId: ticket.clientMessageId, pageCourseId },
    { timeout: 65000 },
  )
  return response.data.data
}

// 超时有可能已提交。只查询同一回执，禁止自动重发或换键重建。
export async function withRecovery(ticket: Ticket, call: () => Promise<Receipt>) {
  try {
    return await call()
  } catch (e) {
    if (!['TIMEOUT', 'NETWORK'].includes(normalizeError(e).code)) throw e
    try {
      return await findReceipt(ticket)
    } catch {
      // 首次查询时可能尚未完成占位。保留原网络异常和待查引用，不能误报“未写入”。
      throw e
    }
  }
}

export function rememberTicket(uid: string, ticket?: Ticket) {
  try {
    const key = 'ie:assistant:' + uid
    if (ticket)
      sessionStorage.setItem(
        key,
        JSON.stringify({
          sessionId: ticket.sessionId,
          clientMessageId: ticket.clientMessageId,
          actionId: ticket.actionId,
        }),
      )
    else sessionStorage.removeItem(key)
  } catch {
    /* 隐私浏览中仍可在当前页面查回执，不落地对话内容。 */
  }
}
export function recoverTicket(uid: string): Ticket | undefined {
  try {
    const t = JSON.parse(sessionStorage.getItem('ie:assistant:' + uid) || 'null')
    if (
      t &&
      [t.sessionId, t.clientMessageId, ...(t.actionId === undefined ? [] : [t.actionId])].every(
        (x) => typeof x === 'string' && /^[a-zA-Z0-9_-]{1,64}$/.test(x),
      )
    )
      return t as Ticket
  } catch {
    /* 忽略损坏的本地引用。 */
  }
}
