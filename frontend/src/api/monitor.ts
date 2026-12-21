import { onMounted, onBeforeUnmount, ref } from 'vue'
import { get, post, type Page } from './client'
import type { Candidate, Exam, Receipt } from './exams'
import type { Notice } from './feed'

export type MonitorStudent = Pick<
  Candidate,
  'id' | 'account' | 'displayName' | 'studentNo' | 'status' | 'attemptsUsed'
> & {
  attemptId: string | null
  startedAt: string | null
  deadlineAt: string | null
  submittedAt: string | null
  reason: Receipt['reason'] | null
  switchCount: number | null
  answeredCount: number | null
  generation: number | null
  seenAt: string | null
  online: boolean | number
}
export type MonitorStats = Record<
  'expected' | 'entered' | 'working' | 'submitted' | 'absent' | 'flagged' | 'overdue' | 'online',
  number
>
export type MonitorQuestion = { id: string; sectionTitle: string; sortNo: number; stem: string }
export type MonitorSnapshot = Pick<
  Exam,
  | 'serverTime'
  | 'title'
  | 'timezone'
  | 'status'
  | 'policyVersion'
  | 'allowForce'
  | 'endsAt'
  | 'switchPolicy'
  | 'switchLimit'
> & {
  stats: MonitorStats
  students: Page<MonitorStudent>
  sequence: number
  questions: MonitorQuestion[]
}
export type MonitorEvent = {
  id: string
  kind: string
  reason: string
  occurredAt: string
  generation: number
}
export type MonitorNotice = Notice & { paperQuestionId: string | null }
export type Extension = {
  policyVersion: number
  newEnd?: string
  minutes?: number
  attemptIds: string[]
  reason: string
}
export type ExtensionPreview = {
  confirmation: string
  affected: number
  limited: number
  oldEnd: string
  newEnd: string
  preview: {
    attemptId: string
    oldDeadline: string
    newDeadline: string
    oldExtra: number
    newExtra: number
  }[]
}
const examPath = (id: string) => '/exams/' + encodeURIComponent(id)
export const monitorApi = {
  snapshot: (id: string, page: number, q: string) =>
    get<MonitorSnapshot>(examPath(id) + '/monitor', { page, q }),
  events: (id: string, attemptId: string, page: number) =>
    get<Page<MonitorEvent>>(
      examPath(id) + '/monitor/' + encodeURIComponent(attemptId) + '/events',
      {
        page,
      },
    ),
  notices: (id: string) =>
    get<{ sequence: number; items: MonitorNotice[] }>(examPath(id) + '/notices'),
  announce: (
    id: string,
    body: { content: string; paperQuestionId?: string; policyVersion: number },
  ) => post<void>(examPath(id) + '/notices', body),
  force: (id: string, body: { attemptId: string; reason: string; policyVersion: number }) =>
    post<Receipt>(examPath(id) + '/force', { ...body, confirmed: true }),
  preview: (id: string, body: Extension) =>
    post<ExtensionPreview>(examPath(id) + '/extension-preview', body),
  extend: (
    id: string,
    body: Extension,
    preview: Pick<ExtensionPreview, 'confirmation'>,
    acceptLimited: boolean,
  ) =>
    post<ExtensionPreview>(examPath(id) + '/extension', {
      ...body,
      confirmation: preview.confirmation,
      acceptLimited,
    }),
}

export const deliveryLabels = { DEAD: '死信', PENDING: '待投递', SENDING: '投递中', SENT: '已发送' }
export type DeliveryStatus = keyof typeof deliveryLabels
export type DeliveryEvent = {
  eventId: string
  aggregateId: string
  version: number
  topic: string
  occurredAt: string
  traceId: string
  status: DeliveryStatus
  tries: number
  nextAt: string | null
  sentAt: string | null
  lastError: string | null
  processedAt: string | null
}
export type DeliverySnapshot = {
  summary: { status: DeliveryStatus; n: number }[]
  events: Page<DeliveryEvent>
  overdue: number
  ungraded: number
}
const deliveryPath = '/operations/events'
export const deliveryApi = {
  list: (status: DeliveryStatus, page: number) =>
    get<DeliverySnapshot>(deliveryPath, { status, page }),
  replay: (eventId: string, reason: string) =>
    post<void>(deliveryPath + '/' + encodeURIComponent(eventId) + '/replay', { reason }),
}
export function canReplay(event: DeliveryEvent) {
  return (
    event.status === 'DEAD' &&
    !event.processedAt &&
    ['attempt.submitted.v1', 'grade.completed.v1'].includes(event.topic)
  )
}

export function inProgress(student: MonitorStudent, now: number) {
  return (
    student.status === 'IN_PROGRESS' &&
    !!student.attemptId &&
    !!student.deadlineAt &&
    Date.parse(student.deadlineAt) > now
  )
}

type LiveState = 'connecting' | 'live' | 'polling'
type LiveFrame = {
  examId: string
  sequence: number
  eventType: 'SUBSCRIBED' | 'PONG' | 'UPDATED'
  policyVersion: number
}
function readFrame(data: unknown): LiveFrame | undefined {
  if (typeof data !== 'string') return
  try {
    const frame: Partial<LiveFrame> | null = JSON.parse(data)
    if (
      frame &&
      typeof frame.examId === 'string' &&
      Number.isSafeInteger(frame.sequence) &&
      Number.isSafeInteger(frame.policyVersion) &&
      ['SUBSCRIBED', 'PONG', 'UPDATED'].includes(frame.eventType ?? '')
    )
      return frame as LiveFrame
  } catch {
    // 剩余状态由心跳超时和 HTTP 快照恢复。
  }
}

/** 推送只带版本，快照仍经 HTTP 鉴权。作答进度和在线人数即使连接正常也要定期查询。 */
export function startMonitorLive(
  examId: string,
  refresh: () => void,
  setState: (state: LiveState) => void,
) {
  let stopped = false
  let socket: WebSocket | undefined
  let reconnect: number | undefined
  let heartbeat: number | undefined
  let handshake: number | undefined
  let lastSeen = 0
  let attempts = 0
  let sequence = -1
  let policyVersion = -1

  function retry() {
    clearTimeout(handshake)
    clearInterval(heartbeat)
    if (stopped) return
    setState('polling')
    refresh()
    const delay = Math.min(30000, 1000 * 2 ** Math.min(attempts++, 5))
    reconnect = window.setTimeout(connect, delay + Math.random() * 450)
  }

  async function connect() {
    try {
      const ticket = await post<string>(examPath(examId) + '/live/ticket')
      if (stopped) return
      const url = new URL('/api/v1/live', window.location.href)
      url.protocol = url.protocol === 'https:' ? 'wss:' : 'ws:'
      url.searchParams.set('ticket', ticket)
      const connection = new WebSocket(url)
      let subscribed = false
      socket = connection
      handshake = window.setTimeout(() => connection.close(), 9000)
      connection.onopen = () => connection.send(JSON.stringify({ examId }))
      connection.onmessage = (message) => {
        if (stopped) return
        const frame = readFrame(message.data)
        if (frame?.examId !== examId) return
        if (!subscribed && frame.eventType !== 'SUBSCRIBED') return
        lastSeen = performance.now()
        if (!subscribed) {
          subscribed = true
          attempts = 0
          clearTimeout(handshake)
          setState('live')
          heartbeat = window.setInterval(() => {
            if (performance.now() - lastSeen > 39000) connection.close()
            else if (connection.readyState === WebSocket.OPEN) connection.send('ping')
          }, 13000)
        }
        if (
          frame.eventType === 'SUBSCRIBED' ||
          frame.sequence > sequence ||
          frame.policyVersion > policyVersion
        ) {
          sequence = Math.max(sequence, frame.sequence)
          policyVersion = Math.max(policyVersion, frame.policyVersion)
          refresh()
        }
      }
      connection.onerror = () => connection.close()
      connection.onclose = retry
    } catch {
      retry()
    }
  }

  setState('connecting')
  refresh()
  void connect()
  const poll = window.setInterval(refresh, 10000)
  return () => {
    stopped = true
    clearTimeout(reconnect)
    clearTimeout(handshake)
    clearInterval(poll)
    clearInterval(heartbeat)
    socket?.close()
  }
}

export function useMonitorLive(examId: string, refresh: () => void) {
  const connection = ref<LiveState>('connecting')
  let stop: (() => void) | undefined
  onMounted(() => {
    stop = startMonitorLive(examId, refresh, (state) => (connection.value = state))
  })
  onBeforeUnmount(() => stop?.())
  return connection
}
