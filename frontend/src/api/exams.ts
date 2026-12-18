import { get, post, type Page, RequestError } from './client'
import type { PublicItem } from './questions'

export const examStates = {
  DRAFT: '草稿',
  SCHEDULED: '待开始',
  ACTIVE: '考试中',
  ENDED: '已结束',
  GRADING: '阅卷中',
  READY: '待公布',
  PUBLISHED: '已公布',
  ARCHIVED: '已归档',
  CANCELLED: '已取消',
}
export const candidateStates = {
  NOT_ENTERED: '未入场',
  IN_PROGRESS: '作答中',
  ABSENT: '缺考',
  SUBMITTED: '已交卷',
  MANUAL: '待人工阅卷',
  GRADED: '已评分',
}
export const reasons = { ACTIVE: '主动交卷', TIMEOUT: '到时收卷', FORCED: '强制交卷' }

export type Policy = {
  title: string
  courseId: string
  startsAt: string
  endsAt: string
  minutes: number
  lateMinutes: number | null
  minSubmitMinutes: number
  passScore: number
  maxAttempts: number
  selection: 'HIGHEST' | 'LAST'
  shuffleQuestions: boolean
  shuffleOptions: boolean
  allowForce: boolean
  switchPolicy: 'WARN' | 'FORCE'
  switchLimit: number | null
  scoresAt: string | null
  answersAt: string | null
  instructions: string
}
export type Plan = Policy & { paperVersionId: string; classIds: string[]; policyVersion?: number }
export type Exam = Policy & {
  id: string
  timezone: string
  serverTime: string
  fullScore: number
  status: keyof typeof examStates
  policyVersion: number
  courseName: string
  cancelledReason?: string
  resultsAt?: string
  resultsVersion: number
}
export type TeacherExam = Exam & {
  paperVersionId: string
  paperRevision: number
  paperTitle: string
  candidateCount: number
  classes?: { classId: string; className: string }[]
}
export type Candidate = {
  id: string
  account: string
  displayName: string
  studentNo?: string
  enabled: boolean
  attemptsUsed: number
  version: number
  classes: string
  status: keyof typeof candidateStates
}
export type StudentExam = Exam & {
  candidateStatus: keyof typeof candidateStates
  attemptsUsed: number
}
export type Receipt = {
  attemptId: string
  receiptNo: string
  submittedAt: string
  answeredCount: number
  reason: keyof typeof reasons
}
export type Values = { selectedOptionIds: string[]; freeText: string; marked: boolean }
export type Answer = Values & { version: number; savedAt: string | null }
export type Conflict = Answer & { itemId: string }
export type Change = Values & { itemId: string; expectedVersion: number; requestId: string }
export type Item = PublicItem &
  Answer & { id: string; sortNo: number; sectionId: string; sectionTitle: string }
export type Attempt = {
  id: string
  examId: string
  title: string
  startedAt: string
  deadlineAt: string
  attemptNo: number
  maxAttempts: number
  status: 'IN_PROGRESS' | 'SUBMITTED' | 'MANUAL' | 'GRADED'
  serverTime: string
  timezone: string
  deadlineVersion: number
  policyVersion: number
  generation: number
  writable: boolean
  switchCount: number
  switchLimit: number | null
  switchPolicy: 'WARN' | 'FORCE'
  minSubmitMinutes: number
  receipt?: Receipt
  items?: Item[]
}
export type EventKind = 'HEARTBEAT' | 'HIDDEN' | 'EXIT_FULLSCREEN' | 'BLUR' | 'TAB_CONFLICT'

export async function allPages<T>(path: string, params: object = {}) {
  const rows: T[] = []
  for (let n = 1; ; n++) {
    const page = await get<Page<T>>(path, { ...params, page: n, size: 100 })
    rows.push(...page.items)
    if (!page.items.length || rows.length >= page.total) return rows
  }
}

export function deviceId() {
  const key = 'ie:device'
  // 仅保存随机设备标识，答案、令牌不会写入跨标签的 localStorage。
  const id = localStorage.getItem(key) || crypto.randomUUID()
  localStorage.setItem(key, id)
  return id
}
export const enter = (e: StudentExam, next = false) =>
  post<Attempt>('/exams/' + e.id + '/attempts', {
    next,
    expectedCount: e.attemptsUsed,
    deviceId: deviceId(),
  })

export function localInput(time: string | null | undefined, zone: string) {
  if (!time) return ''
  const fmt = new Intl.DateTimeFormat('en-CA', {
    timeZone: zone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  })
  const fields = Object.fromEntries(fmt.formatToParts(new Date(time)).map((p) => [p.type, p.value]))
  return (
    fields.year +
    '-' +
    fields.month +
    '-' +
    fields.day +
    'T' +
    fields.hour +
    ':' +
    fields.minute +
    ':' +
    fields.second
  )
}
export function atZone(time: string, zone: string) {
  // 墙上时间按课程时区解释。夏令时重复或跳过的本地时间请教师明确调整。
  const value = time.length === 16 ? time + ':00' : time
  const raw = Date.parse(value + 'Z')
  if (!Number.isFinite(raw)) throw new RequestError('请填写有效的日期和时间', 'DATETIME')
  const candidates = new Set<string>()
  for (const shift of [-36, 0, 36]) {
    const check = raw + shift * 3600000
    const offset = Date.parse(localInput(new Date(check).toISOString(), zone) + 'Z') - check
    const instant = new Date(raw - offset).toISOString()
    if (localInput(instant, zone) === value) candidates.add(instant)
  }
  if (candidates.size !== 1)
    throw new RequestError('时间处于时区切换的重复或缺失时段，请调整', 'DATETIME')
  return [...candidates][0]
}
export function when(time: string | null | undefined, zone: string) {
  return time ? localInput(time, zone).replace('T', ' ').replace(/:00$/, '') : '—'
}
export function duration(ms: number) {
  const seconds = Math.max(0, Math.ceil(ms / 1000))
  return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60]
    .map((n) => String(n).padStart(2, '0'))
    .join(':')
}
export function canJoin(e: StudentExam) {
  if (e.status !== 'ACTIVE') return false
  if (e.candidateStatus === 'IN_PROGRESS') return true
  return (
    e.attemptsUsed < e.maxAttempts &&
    (e.lateMinutes === null ||
      Date.parse(e.serverTime) < Date.parse(e.startsAt) + e.lateMinutes * 60000)
  )
}
export const filled = (q: Values) => Boolean(q.selectedOptionIds.length || q.freeText.trim())
export const values = (q: Values): Values => ({
  selectedOptionIds: [...q.selectedOptionIds],
  freeText: q.freeText,
  marked: q.marked,
})
export const sameAnswer = (a: Values, b: Values) =>
  a.marked === b.marked &&
  a.freeText === b.freeText &&
  a.selectedOptionIds.length === b.selectedOptionIds.length &&
  a.selectedOptionIds.every((v) => b.selectedOptionIds.includes(v))
