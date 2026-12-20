// @vitest-environment jsdom

import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, ref, type App, type Component } from 'vue'
import { createPinia } from 'pinia'
import { useAuth } from '../stores/auth'
import { aiAdminApi, learningReportApi, materialApi, questionGenApi } from '../api/ai'
import { get, RequestError } from '../api/client'
import AiUsageView from './admin/AiUsageView.vue'
import StudyReportView from './student/StudyReportView.vue'
import AiPrepView from './teacher/AiPrepView.vue'

vi.mock('../api/courses', () => ({
  useCourses: () => ({
    choices: ref([{ id: '10', name: '算法设计与分析' }]),
    courseId: ref('10'),
  }),
}))

vi.mock('../api/client', async (original) => ({
  ...(await original<typeof import('../api/client')>()),
  get: vi.fn(),
}))

vi.mock('../api/ai', () => ({
  aiAdminApi: {
    overview: vi.fn(),
    calls: vi.fn(),
  },
  learningReportApi: {
    student: vi.fn(),
  },
  materialApi: {
    list: vi.fn(),
    upload: vi.fn(),
    search: vi.fn(),
    revoke: vi.fn(),
  },
  questionGenApi: {
    listDrafts: vi.fn(),
    generate: vi.fn(),
    updateDraft: vi.fn(),
    approve: vi.fn(),
    reject: vi.fn(),
  },
}))

let app: App | undefined
let root: HTMLElement

async function settle() {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}

async function mountView(component: Component, grants: string[] = []) {
  const pinia = createPinia()
  app = createApp(component)
  app.use(pinia)
  const auth = useAuth(pinia)
  auth.profile = {
    id: '1',
    account: 'tester',
    displayName: '测试用户',
    role: 'ADMIN',
    kind: 'ADMIN',
    institution: '智考云',
    grants,
    menus: [],
  }
  app.mount(root)
  await settle()
}

function clickButton(label: string) {
  const btn = [...root.querySelectorAll('button')].find((b) => b.textContent?.trim().includes(label))
  expect(btn, `找不到按钮: ${label}`).toBeTruthy()
  btn!.click()
}

beforeEach(() => {
  root = document.createElement('div')
  document.body.appendChild(root)
  vi.clearAllMocks()
})

afterEach(() => {
  app?.unmount()
  app = undefined
  root.remove()
})

describe('AI 前端页面组件交互测试', () => {
  it('AiUsageView 在未配置模型时展示安全降级提示并支持切换统计窗口', async () => {
    vi.mocked(aiAdminApi.overview).mockResolvedValue({
      days: 7,
      configured: false,
      providers: [],
      budgets: {
        dailyBudget: 100,
        courseDailyBudget: 30,
        userDailyBudget: 10,
        rpm: 120,
        courseRpm: 60,
        userRpm: 20,
      },
      summary: {
        totalCalls: 0,
        successCalls: 0,
        failedCalls: 0,
        pendingCostCalls: 0,
        inputTokens: 0,
        outputTokens: 0,
        confirmedCost: 0,
        pendingReserved: 0,
        avgElapsedMs: 0,
      },
      byProvider: [],
      lastSevenDays: [],
      todayQuotas: [],
    })
    vi.mocked(aiAdminApi.calls).mockResolvedValue({ items: [], total: 0, page: 1, size: 20 })

    await mountView(AiUsageView, ['ai.manage'])
    expect(root.textContent).toContain('无密钥安全降级模式')
    expect(aiAdminApi.overview).toHaveBeenCalledWith(7)
    expect(root.textContent).toContain('暂无已结束的调用')
    expect(root.textContent).not.toContain('7/7 正常')
    const previous = await vi.mocked(aiAdminApi.overview).mock.results[0]!.value
    vi.mocked(aiAdminApi.overview).mockResolvedValueOnce({
      ...previous,
      days: 30,
      summary: {
        ...previous.summary, totalCalls: 3, successCalls: 1, failedCalls: 1,
        pendingCostCalls: 1, confirmedCost: '0.000510', pendingReserved: '0.014620',
      },
      lastSevenDays: [
        { usageDate: '2026-12-20', totalCalls: 2, successCalls: 1, failedCalls: 1 },
      ],
      todayQuotas: [{ scopeKey: 'system', allocated: '0.015130', requests: 0 }],
    })

    clickButton('近 30 天')
    await settle()
    expect(aiAdminApi.overview).toHaveBeenCalledWith(30)
    expect(aiAdminApi.calls).toHaveBeenLastCalledWith(expect.objectContaining({ days: 30 }))
    expect(root.querySelector('.anchor-giant')?.textContent).toBe('50%')
    expect(root.querySelector('.quad-val-amber')?.textContent).toBe('1')
    expect(root.querySelector('.vp-hero-row strong')?.textContent).toBe('¥0.01513')
    expect(root.querySelector('.quad-money')?.textContent).toBe('¥0.00051')
    expect(root.querySelector('.vp-day-cell.failed')?.getAttribute('aria-label')).toContain('失败 1 次')
  })

  it('StudyReportView 支持生成个人学情报告、展示样本不足标注与错误降级提示', async () => {
    vi.mocked(learningReportApi.student).mockResolvedValueOnce({
      cached: false,
      scope: 'STUDENT',
      insufficientSample: true,
      model: 'deepseek-chat',
      templateVersion: 'v1',
      traceId: 'tr-1',
      metrics: {
        published_exam_count: { id: 'published_exam_count', label: '已公布成绩考试数', value: '1', unit: '场' },
      },
      report: {
        headline: '算法课程个人诊断',
        overview: '当前样本量不足，结论仅供参考。',
        findings: [{ title: '基础良好', detail: '已完成 1 场考试', metricIds: ['published_exam_count'] }],
        recommendations: ['复习动态规划状态转移方程'],
      },
    })

    await mountView(StudyReportView, ['ai.study'])
    expect(root.textContent).toContain('选择课程后点击“生成/查看报告”')

    clickButton('生成/查看报告')
    await settle()
    expect(learningReportApi.student).toHaveBeenCalledWith('10', false)
    expect(root.textContent).toContain('算法课程个人诊断')
    expect(root.textContent).toContain('样本量不足（仅供参考）')
    expect(root.textContent).toContain('复习动态规划状态转移方程')

    // 模拟未配置模型返回 503 降级错误
    vi.mocked(learningReportApi.student).mockRejectedValueOnce(
      new RequestError('AI 学情报告服务暂未配置可用模型', 'AI_NOT_CONFIGURED', 'tr-2'),
    )
    clickButton('强制刷新')
    await settle()
    expect(root.textContent).toContain('AI 学情报告服务暂未配置可用模型')
  })

  it('AiPrepView 加载课件与草稿列表并支持草稿人工审核入库与驳回', async () => {
    vi.mocked(get).mockResolvedValue([{ id: '20', name: '算法主库' }])
    vi.mocked(materialApi.list).mockResolvedValue([
      { id: '30', courseId: '10', title: '动态规划讲义', fileName: 'dp.docx', fileExt: 'docx', status: 'READY', versionNo: 1, chunkCount: 4, embeddingModel: null, updatedAt: '2026-12-19T06:00:00Z' },
    ])
    vi.mocked(questionGenApi.listDrafts).mockResolvedValue([
      {
        id: '40',
        courseId: '10',
        bankId: '20',
        kind: 'SINGLE',
        difficulty: 'MEDIUM',
        status: 'DRAFT',
        duplicateWarning: false,
        payload: {
          kind: 'SINGLE',
          stem: '动态规划的两大核心性质是什么？',
          difficulty: 'MEDIUM',
          points: 5,
          options: [
            { id: 'A', content: '最优子结构与重叠子问题' },
            { id: 'B', content: '随机性与不可逆性' },
          ],
          correct: ['A'],
          referenceText: '',
          explanation: '见讲义第 3 页',
          rubric: [],
        },
        createdAt: '2026-12-19T06:00:00Z',
        citations: [{ chunkId: '101', title: '动态规划讲义', location: '第 3 页', quoteText: '最优子结构与重叠子问题', accessible: true }],
      },
    ])
    vi.mocked(questionGenApi.approve).mockResolvedValue({ draftId: '40', questionId: '501', versionId: '502' })
    vi.mocked(questionGenApi.reject).mockResolvedValue(undefined)

    await mountView(AiPrepView, ['ai.teach', 'question.manage'])
    // 手动触发刷新确保 watch/初始数据完整加载
    clickButton('刷新')
    await settle()

    expect(root.textContent).toContain('动态规划讲义')
    expect(root.textContent).toContain('动态规划的两大核心性质是什么？')
    expect(root.textContent).toContain('最优子结构与重叠子问题')

    clickButton('审核通过并入库')
    await settle()
    expect(questionGenApi.approve).toHaveBeenCalledWith('40', [])

    clickButton('驳回')
    await settle()
    expect(questionGenApi.reject).toHaveBeenCalledWith('40')
  })
})
