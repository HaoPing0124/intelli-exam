import { get, http, post, put, type Envelope, type Page } from './client'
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

export interface MaterialItem {
  id: string
  courseId: string
  pointId?: string | null
  title: string
  fileName: string
  mime: string
  activeVersionId?: string | null
  versionNo?: number | null
  chunkCount?: number | null
  indexMode?: string | null
  updatedAt: string
}

export interface MaterialChunkHit {
  chunkId: string
  materialId: string
  versionId: string
  title: string
  locator: string
  score: number
  content: string
}

export interface MaterialSearchResult {
  mode: string
  hits: MaterialChunkHit[]
}

export interface CitationEvidence {
  chunkId: string
  materialId?: string
  title?: string
  locator?: string
  quote: string
}

export interface GeneratedDraftRow {
  id: string
  courseId: string
  bankId: string
  kind: 'SINGLE' | 'MULTIPLE' | 'TRUE_FALSE' | 'SHORT'
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  status: 'DRAFT' | 'APPROVED' | 'REJECTED'
  stem: string
  points: number
  options: { id: string; content: string }[]
  correct: string[]
  referenceText: string
  explanation: string
  rubric: {
    id: string
    label: string
    points: number
    equivalents?: string
    deduction?: string
    maxDeduction?: number
  }[]
  citations: CitationEvidence[]
  duplicateWarning?: string | null
  model?: string
  traceId?: string
  approvedQuestionId?: string | null
  createdAt: string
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

export const materialApi = {
  list: (courseId: string) => get<MaterialItem[]>('/ai/materials', { courseId }),
  upload: async (courseId: string, file: File, opts?: { title?: string; pointId?: string }) => {
    const form = new FormData()
    form.append('courseId', courseId)
    form.append('file', file)
    if (opts?.title) form.append('title', opts.title)
    if (opts?.pointId) form.append('pointId', opts.pointId)
    const res = await http.post<Envelope<MaterialItem>>('/ai/materials', form, {
      timeout: 90000,
    })
    return res.data.data
  },
  search: (courseId: string, query: string, topK = 5) =>
    post<MaterialSearchResult>('/ai/materials/search', { courseId, query, topK }),
  revoke: async (id: string) => {
    await http.delete<Envelope<void>>(`/ai/materials/${id}`)
  },
  readChunk: (chunkId: string) => get<MaterialChunkHit>(`/ai/materials/chunks/${chunkId}`),
}

export const questionGenApi = {
  generate: async (body: {
    courseId: string
    bankId: string
    query: string
    kind: 'SINGLE' | 'MULTIPLE' | 'TRUE_FALSE' | 'SHORT'
    difficulty?: 'EASY' | 'MEDIUM' | 'HARD'
    points?: number
    count?: number
    topK?: number
  }) => {
    const res = await http.post<
      Envelope<{
        drafts: GeneratedDraftRow[]
        searchMode: string
        model: string
        traceId: string
        warnings?: string[]
      }>
    >('/ai/questions/generate', body, { timeout: 60000 })
    return res.data.data
  },
  listDrafts: (courseId: string, status?: string) =>
    get<GeneratedDraftRow[]>('/ai/questions/drafts', { courseId, status }),
  updateDraft: (
    id: string,
    body: {
      stem: string
      difficulty: 'EASY' | 'MEDIUM' | 'HARD'
      points: number
      options: { id: string; content: string }[]
      correct: string[]
      referenceText: string
      explanation: string
    },
  ) => put<GeneratedDraftRow>(`/ai/questions/drafts/${id}`, body),
  approve: (id: string, pointIds: string[] = []) =>
    post<{ questionId: string; versionId: string }>(`/ai/questions/drafts/${id}/approve`, {
      pointIds,
    }),
  reject: (id: string) => post<void>(`/ai/questions/drafts/${id}/reject`, {}),
}

export interface ReportMetric {
  id: string
  label: string
  value: string
  unit: string
}

export interface ReportFinding {
  title: string
  detail: string
  metricIds: string[]
}

export interface RenderedAiReport {
  headline: string
  overview: string
  findings: ReportFinding[]
  recommendations: string[]
  strippedMetricIds?: string[]
}

export interface AiLearningReportResponse {
  cached: boolean
  scope: 'TEACHER' | 'STUDENT'
  insufficientSample: boolean
  model: string
  templateVersion: string
  traceId: string
  createdAt?: string
  metrics: Record<string, ReportMetric>
  report: RenderedAiReport
}

export const learningReportApi = {
  status: () => get<AiRouteStatus>('/ai/reports/status'),
  teacher: async (examId: string, refresh = false) => {
    const res = await http.post<Envelope<AiLearningReportResponse>>(
      '/ai/reports/teacher',
      { examId: Number(examId), refresh },
      { timeout: 60000 },
    )
    return res.data.data
  },
  student: async (courseId: string, refresh = false) => {
    const res = await http.post<Envelope<AiLearningReportResponse>>(
      '/ai/reports/student',
      { courseId: Number(courseId), refresh },
      { timeout: 60000 },
    )
    return res.data.data
  },
}
