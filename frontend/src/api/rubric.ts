import { get, post } from './client'
import { reviewPath } from './grading'

export type Evidence = {
  id: string
  hit: boolean
  start: number | null
  end: number | null
  quote: string
  score: number
  deduction: number
  reason: string
  suggestion: string
  review: boolean
}
export const signals = {
  IN_PROGRESS: '另一位教师正在核对本题，稍后可再查看，或直接人工评分。',
  NOT_CONFIGURED: '未配置可处理脱敏作答的模型，请人工评分。',
  UNAVAILABLE: '辅助阅卷暂不可用，请人工评分。',
  UNSAFE_INPUT: '作答或评分材料不适合发送给模型，请人工评分。',
  EMPTY: '学生未作答，请人工核对。',
  INVALID_RUBRIC: '评分表无法折算至本题满分，请人工核对。',
  INVALID_OUTPUT: '模型建议未通过分值或证据校验，已转人工评分。',
  NEAR_PASS: '可能影响是否及格，请优先核对。',
  EVIDENCE: '存在未命中或存疑项，请优先核对。',
  NORMAL: '',
}
export type Advice = {
  status: 'REVIEW' | 'MANUAL'
  questionVersionId: string
  rubricVersion: string
  signal: keyof typeof signals
  total: number | null
  items: Evidence[]
}

export type RubricAccess = 'checking' | 'available' | 'offline' | 'error'

export const rubricStatus = (examId: string) =>
  get<{ available: boolean }>(reviewPath(examId) + '/rubric-status')

export const advise = (examId: string, itemId: string, version: number) =>
  post<Advice>(reviewPath(examId) + '/items/' + itemId + '/rubric-advice', { version })

export const priorities = (examId: string, itemIds: string[]) =>
  get<string[]>(reviewPath(examId) + '/rubric-priorities', { itemIds: itemIds.join(',') })
