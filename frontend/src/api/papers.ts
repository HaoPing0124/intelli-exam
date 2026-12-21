import type { Draft, Kind, Level, QuestionRow } from './questions'
import { get } from './client'

export type Basis = 'SCORE' | 'COUNT'
export type Band = { kind: Kind; count: number; points: number; minimum: number[] }
export type Quota = { pointId: string; basis: Basis; minimum: number }
export type Rule = {
  total: number
  bands: Band[]
  basis: Basis
  ratios: number[]
  quotas: Quota[]
  include: string[]
  exclude: string[]
  recentDays: number
  bankIds: string[]
}
export type Optimization = {
  algorithm: 'RULE' | 'GENETIC' | 'RANDOM'
  difficulty: number[]
  targets: { pointId: string; share: number }[]
  weights: number[]
  avoidLast: boolean
  population: number
  generations: number
  patience: number
}
export type QualityMetric = {
  name: string
  actual: number[]
  target: number[]
  loss: number
  weight: number
  excluded?: string
}
export const stopLabels = {
  RULE: '规则求解完成',
  RANDOM: '随机抽样通过验卷',
  FIXED: '全部指标已固定或不适用，返回规则卷',
  NO_DIVERSITY: '未找到不同组合，返回规则卷',
  STAGNATION: '连续多代未改善',
  GENERATIONS: '达到代数上限',
  TIMEOUT: '搜索超时，保留已验卷的最佳结果',
}
export function defaultOptimization(): Optimization {
  return {
    algorithm: 'RULE',
    difficulty: [],
    targets: [],
    weights: [45, 25, 15, 10, 5],
    avoidLast: false,
    population: 24,
    generations: 40,
    patience: 8,
  }
}
export type Summary = {
  count: number
  breakdown: Partial<Record<Kind, Partial<Record<Level, number>>>>
  tags: Record<string, number>
  averageExposure: number
}
export type Head = {
  id: string
  courseId: string
  versionId: string
  title: string
  minutes: number
  questionCount: number
  total: number
  version: number
  state: 'DRAFT' | 'PUBLISHED'
  createdAt: string
  publishedAt?: string
  latestVersion: number
}
export type PaperItem = Pick<
  QuestionRow,
  'stem' | 'versionId' | 'points' | 'kind' | 'version' | 'difficulty'
> & { questionId: string }
export type PaperSection = { title: string; items: PaperItem[] }
export type PaperDraft = {
  courseId: string
  title: string
  minutes: number
  sections: PaperSection[]
  sourceVersionId?: string
  expectedVersion?: number
}
export type Generated = { id: string; versionId: string; version: number; alternate?: Generated }
export type PaperDetail = Head & {
  sections: {
    title: string
    items: (PaperItem & Draft & { originalPoints: number; archived: boolean })[]
  }[]
  history: { id: string; version: number; state: Head['state'] }[]
  generation?: {
    algorithm: string
    seed: string
    candidates: number
    rule: Rule
    report: {
      millis: number
      nodes: number
      optimization?: Optimization
      quality?: { loss: number; metrics: QualityMetric[] }
      stop?: keyof typeof stopLabels
      generations?: number
      reference?: string[]
      comparison?: { overlap: number; common: string[] }
      verification: {
        valid: boolean
        difficultyCounts: number[]
        difficultyCents: number[]
        credits: Record<string, number>
      }
    }
  }
}
export type RuleDraft = {
  title: string
  minutes: number
  rule: Rule
  seed?: string
  optimization?: Optimization
}
export const paper = (id: string, version?: number) =>
  get<PaperDetail>('/papers/' + id, { version })
export const sum = (parts: number[]) => parts.reduce((a, b) => a + Math.round(b * 100), 0) / 100
export const toList = (s: string) => s.split(/[，,、\s]+/).filter(Boolean)
export function defaultRules(): RuleDraft {
  return {
    title: '',
    minutes: 90,
    rule: {
      total: 100,
      bands: (
        [
          ['SINGLE', 20, 2],
          ['MULTIPLE', 10, 3],
          ['TRUE_FALSE', 10, 1],
          ['SHORT', 2, 10],
          ['FILL', 0, 1],
        ] as [Kind, number, number][]
      ).map(([kind, count, points]) => ({ kind, count, points, minimum: [0, 0, 0] })),
      basis: 'COUNT',
      ratios: [30, 50, 20],
      quotas: [],
      include: [],
      exclude: [],
      recentDays: 0,
      bankIds: [],
    },
  }
}
export function toManual(d: PaperDraft) {
  return {
    ...d,
    total: sum(d.sections.flatMap((s) => s.items.map((q) => q.points))),
    sections: d.sections.map((s) => ({
      title: s.title,
      items: s.items.map(({ versionId, points }) => ({ versionId, points })),
    })),
  }
}
export function targets(ratios: number[], total: number) {
  const values = ratios.map((r) => Math.floor((r * total) / 100))
  const order = ratios.map((r, i) => ({ i, r: (r * total) % 100 })).sort((a, b) => b.r - a.r)
  for (const { i } of order.slice(0, Math.max(0, total - values.reduce((a, b) => a + b, 0))))
    values[i]++
  return values
}
