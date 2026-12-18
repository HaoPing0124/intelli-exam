import { get, http, post } from './client'
export const kinds = {
  SINGLE: '单选题',
  MULTIPLE: '多选题',
  TRUE_FALSE: '判断题',
  SHORT: '简答题',
  FILL: '填空题',
}
export const levels = { EASY: '简单', MEDIUM: '中等', HARD: '困难' }
export const reviews = { PENDING: '待审核', APPROVED: '已审核', REJECTED: '已退回' }
export type Kind = keyof typeof kinds
export type Level = keyof typeof levels
export interface Option {
  id: string
  content: string
}
export interface Criterion {
  id: string
  label: string
  points: number
  equivalents: string
  deduction: string
  maxDeduction: number
}
export interface PublicItem {
  kind: Kind
  stem: string
  points: number
  options: Option[]
  fileIds: string[]
}
export interface Draft extends PublicItem {
  bankId: string
  difficulty: Level
  correct: string[]
  referenceText: string
  explanation: string
  externalNo?: string | null
  partialCredit: boolean
  source: string
  rubric: Criterion[]
  pointIds: string[]
  expectedVersion?: number
}
export interface QuestionRow {
  id: string
  versionId: string
  version: number
  kind: Kind
  stem: string
  difficulty: Level
  points: number
  reviewStatus: keyof typeof reviews
  exposure: number
  externalNo?: string | null
}
export type Question = Draft &
  QuestionRow & { tags: { pointPath: string; pointId: string }[]; reviewNote?: string }
export const newCriterion = (points = 1): Criterion => ({
  id: crypto.randomUUID(),
  label: '',
  points,
  equivalents: '',
  deduction: '',
  maxDeduction: 0,
})
export const blankQuestion = (bankId: string): Draft => ({
  bankId,
  kind: 'SINGLE',
  difficulty: 'MEDIUM',
  stem: '',
  points: 2,
  options: ['A', 'B', 'C', 'D'].map((id) => ({ id, content: '' })),
  correct: [],
  referenceText: '',
  explanation: '',
  source: '',
  rubric: [],
  partialCredit: false,
  pointIds: [],
  fileIds: [],
})
export function asDraft(q: Question): Draft {
  const {
    bankId,
    kind,
    difficulty,
    stem,
    points,
    options,
    correct,
    referenceText,
    explanation,
    externalNo,
    source,
    rubric,
    partialCredit,
    pointIds,
    fileIds,
    version,
  } = q
  return JSON.parse(
    JSON.stringify({
      bankId,
      kind,
      difficulty,
      stem,
      points,
      options,
      correct,
      referenceText,
      explanation,
      externalNo,
      source,
      rubric,
      partialCredit,
      pointIds,
      fileIds,
      expectedVersion: version,
    }),
  )
}
export async function upload<T>(url: string, file: File) {
  const form = new FormData()
  form.set('file', file)
  return (await http.post<{ data: T }>(url, form, { timeout: 90000 })).data.data
}
export async function download(url: string, filename: string) {
  const { data } = await http.get<Blob>(url, { responseType: 'blob', timeout: 90000 })
  const a = document.createElement('a')
  const src = URL.createObjectURL(data)
  a.href = src
  a.download = filename
  a.click()
  window.setTimeout(() => URL.revokeObjectURL(src), 30000)
}
export async function privateImage(id: string) {
  const token = await post<string>('/files/' + id + '/ticket')
  const { data } = await http.get<Blob>('/files/' + id, {
    headers: { 'X-File-Ticket': token },
    responseType: 'blob',
  })
  return URL.createObjectURL(data)
}
export const findQuestion = (id: string, version?: number) =>
  get<Question>('/questions/' + id, { version })
