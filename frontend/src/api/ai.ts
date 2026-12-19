import { get, post, type Page } from './client'
import type { Optimization, Rule, Summary } from './papers'

export interface AiProviderStatus {
  id: string
  model: string
  capabilities: string[]
  allowedData: string[]
  policy: string
  priceVersion: string
  dailyBudget: number | string
  timeoutMs: number
  concurrency: number
  maxTokens: number
  circuitState: string
}

export interface AiBudgets {
  dailyBudget: number | string
  courseDailyBudget: number | string
  userDailyBudget: number | string
  rpm: number
  courseRpm: number
  userRpm: number
}

export interface AiUsageSummary {
  totalCalls: number
  successCalls: number
  failedCalls: number
  pendingCostCalls: number
  inputTokens: number
  outputTokens: number
  confirmedCost: number | string
  pendingReserved: number | string
  avgElapsedMs: number
}

export interface AiProviderUsage {
  provider: string
  model: string
  totalCalls: number
  successCalls: number
  pendingCostCalls: number
  inputTokens: number
  outputTokens: number
  confirmedCost: number | string
  avgElapsedMs: number
}

export interface AiQuotaRow {
  scopeKey: string
  allocated: number | string
  requests: number
}

export interface AiAdminOverview {
  days: number
  configured: boolean
  providers: AiProviderStatus[]
  budgets: AiBudgets
  summary: AiUsageSummary
  byProvider: AiProviderUsage[]
  todayQuotas: AiQuotaRow[]
}

export interface AiCallLog {
  id: string
  traceId: string
  actorId: string
  courseId?: string
  task: string
  templateVersion: string
  dataType: string
  capability: string
  provider: string
  model: string
  priceVersion: string
  reserved: number | string
  cost?: number | string | null
  inputTokens?: number | null
  outputTokens?: number | null
  elapsedMs?: number | null
  failure?: string | null
  createdAt: string
  finishedAt?: string | null
}

export interface AiRouteStatus {
  available: boolean
  model: string
  configDigest: string
}

export interface NlPaperProposal {
  title: string
  minutes: number
  rule: Rule
  optimization: Optimization
  ambiguities: string[]
  assumptions: string[]
  inventoryWarnings: string[]
  inventory: Summary
  model: string
  traceId: string
}

export const aiAdminApi = {
  overview: (days = 7) => get<AiAdminOverview>('/ai/admin/overview', { days }),
  calls: (params: {
    page?: number
    size?: number
    provider?: string
    task?: string
    pendingCostOnly?: boolean
  }) => get<Page<AiCallLog>>('/ai/admin/calls', params),
}

export const nlPaperApi = {
  status: () => get<AiRouteStatus>('/ai/papers/status'),
  blueprint: (courseId: string, description: string, preferGenetic = false) =>
    post<NlPaperProposal>('/ai/papers/blueprint', { courseId, description, preferGenetic }),
}
