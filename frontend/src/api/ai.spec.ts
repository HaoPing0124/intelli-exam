import { describe, expect, it, vi, beforeEach } from 'vitest'
import { http } from './client'
import { aiAdminApi, nlPaperApi, materialApi, questionGenApi, learningReportApi } from './ai'

describe('AI API contracts (R20/R11/R18/R10/R12)', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('calls R20 admin overview and calls endpoints', async () => {
    const getSpy = vi
      .spyOn(http, 'get')
      .mockResolvedValue({ data: { code: 'OK', data: { days: 7, configured: false } } })
    const res = await aiAdminApi.overview(7)
    expect(res.days).toBe(7)
    expect(getSpy).toHaveBeenCalledWith('/ai/admin/overview', { params: { days: 7 } })
  })

  it('calls R11 natural language paper blueprint endpoint', async () => {
    const postSpy = vi
      .spyOn(http, 'post')
      .mockResolvedValue({ data: { code: 'OK', data: { title: '期中测验' } } })
    const res = await nlPaperApi.blueprint('101', '总分100分，20道单选', true)
    expect(res.title).toBe('期中测验')
    expect(postSpy).toHaveBeenCalledWith(
      '/ai/papers/blueprint',
      { courseId: '101', description: '总分100分，20道单选', preferGenetic: true },
      expect.objectContaining({ timeout: 12000 }),
    )
  })

  it('calls R18 material search and revoke endpoints', async () => {
    const postSpy = vi
      .spyOn(http, 'post')
      .mockResolvedValue({ data: { code: 'OK', data: { mode: 'LEXICAL_FALLBACK', chunks: [] } } })
    const delSpy = vi
      .spyOn(http, 'delete')
      .mockResolvedValue({ data: { code: 'OK', data: null } })

    const res = await materialApi.search('101', '死锁', 5)
    expect(res.mode).toBe('LEXICAL_FALLBACK')
    expect(postSpy).toHaveBeenCalledWith(
      '/ai/materials/search',
      { courseId: '101', query: '死锁', topK: 5 },
      expect.anything(),
    )

    await materialApi.revoke('999')
    expect(delSpy).toHaveBeenCalledWith('/ai/materials/999')
  })

  it('calls R10 question draft approval and R12 learning report endpoints', async () => {
    const postSpy = vi
      .spyOn(http, 'post')
      .mockResolvedValue({ data: { code: 'OK', data: { cached: false } } })
    await questionGenApi.approve('55', ['10'])
    expect(postSpy).toHaveBeenCalledWith(
      '/ai/questions/drafts/55/approve',
      { pointIds: [10] },
      expect.anything(),
    )

    await learningReportApi.teacher('77', true)
    expect(postSpy).toHaveBeenCalledWith(
      '/ai/reports/teacher',
      { examId: 77, refresh: true },
      expect.objectContaining({ timeout: 60000 }),
    )

    await learningReportApi.student('101', false)
    expect(postSpy).toHaveBeenCalledWith(
      '/ai/reports/student',
      { courseId: 101, refresh: false },
      expect.objectContaining({ timeout: 60000 }),
    )
  })
})
