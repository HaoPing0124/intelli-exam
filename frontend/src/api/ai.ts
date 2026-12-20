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
  lastSevenDays: (Pick<AiUsageSummary, 'totalCalls' | 'successCalls' | 'failedCalls'> & {
    usageDate: string
  })[]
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
  title: string
  fileName: string
  fileExt?: string
  status?: string
  activeVersionId?: string | null
  versionNo?: number | null
  chunkCount?: number | null
  embeddingModel?: string | null
  vectorDim?: number | null
  updatedAt: string
}

export interface MaterialChunkHit {
  chunkId: number | string
  materialId: number | string
  versionId: number | string
  title?: string
  location: string
  score: number
  content: string
  accessible?: boolean
  reason?: string
}

export interface MaterialSearchResult {
  mode: string
  embeddingModel?: string
  chunks: MaterialChunkHit[]
}

export interface CitationEvidence {
  id?: string
  chunkId: string | number
  materialId?: string | number
  materialVersionId?: string | number
  title?: string
  location: string
  quoteText?: string
  quote?: string
  accessible?: boolean
}

export interface DraftPayload {
  kind: 'SINGLE' | 'MULTIPLE' | 'TRUE_FALSE' | 'SHORT'
  stem: string
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  points: number
  options: { id: string; content: string }[]
  correct: string[]
  referenceText?: string | null
  explanation?: string | null
  partialCredit?: boolean | null
  rubric?: {
    id: string
    label: string
    points: number
    equivalents?: string
    deduction?: string
    maxDeduction?: number
  }[]
}

export interface GeneratedDraftRow {
  id: string
  courseId: string
  bankId: string
  kind: 'SINGLE' | 'MULTIPLE' | 'TRUE_FALSE' | 'SHORT'
  difficulty: 'EASY' | 'MEDIUM' | 'HARD'
  status: 'DRAFT' | 'APPROVED' | 'REJECTED'
  duplicateWarning?: boolean
  payload?: DraftPayload | null
  payloadJson?: string
  citations: CitationEvidence[]
  model?: string
  traceId?: string
  questionId?: string | null
  questionVersionId?: string | null
  createdAt: string
}

export interface GenerateDraftResult {
  draftId: string
  valid: boolean
  duplicateWarning: boolean
  errors: string[]
  payload: DraftPayload
  citations: CitationEvidence[]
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
    days?: number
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
    pointId?: string
    topic: string
    kind: 'SINGLE' | 'MULTIPLE' | 'TRUE_FALSE' | 'SHORT'
    difficulty?: 'EASY' | 'MEDIUM' | 'HARD'
    topK?: number
    requireEvidence?: boolean
  }) => {
    const res = await http.post<Envelope<GenerateDraftResult>>(
      '/ai/questions/generate',
      {
        courseId: Number(body.courseId),
        bankId: Number(body.bankId),
        ...(body.pointId ? { pointId: Number(body.pointId) } : {}),
        topic: body.topic,
        kind: body.kind,
        difficulty: body.difficulty,
        topK: body.topK,
        requireEvidence: body.requireEvidence ?? true,
      },
      { timeout: 60000 },
    )
    return res.data.data
  },
  listDrafts: (courseId: string, status?: string) =>
    get<GeneratedDraftRow[]>('/ai/questions/drafts', { courseId, status }),
  updateDraft: (id: string, payload: DraftPayload) =>
    put<{ draftId: string; duplicateWarning: boolean }>(`/ai/questions/drafts/${id}`, { payload }),
  approve: (id: string, pointIds: string[] = []) =>
    post<{ draftId: string; questionId: string; versionId: string }>(
      `/ai/questions/drafts/${id}/approve`,
      { pointIds: pointIds.map((p) => Number(p)) },
    ),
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
