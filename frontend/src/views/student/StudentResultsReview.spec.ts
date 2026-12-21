// @vitest-environment jsdom

import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, type App, type Component } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { createPinia } from 'pinia'
import { get, post, put, RequestError } from '../../api/client'
import type { Feedback, Practice, WrongDetail } from '../../api/analysis'
import type { PersonalResult } from '../../api/grading'
import ResultsView from './ResultsView.vue'
import ReviewQuestion from './ReviewQuestion.vue'
import ReviewView from './ReviewView.vue'

vi.mock('../../api/client', async (original) => ({
  ...(await original<typeof import('../../api/client')>()),
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
}))
vi.mock('element-plus', async () => {
  const { defineComponent, h } = await import('vue')
  return {
    ElDialog: defineComponent({
      props: { modelValue: Boolean, title: String },
      setup:
        (props, { slots }) =>
        () =>
          props.modelValue ? h('section', { 'aria-label': props.title }, slots.default?.()) : null,
    }),
    ElMessage: {},
    ElMessageBox: {},
  }
})
vi.mock('../../components/MetricPlot.vue', () => ({ default: { template: '<div />' } }))

let app: App | undefined
let root: HTMLElement
async function settle() {
  await new Promise((resolve) => setTimeout(resolve, 0))
  await nextTick()
}
async function mount(component: Component, path = '/', props?: Record<string, unknown>) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component }],
  })
  await router.push(path)
  app = createApp(component, props)
  app.use(router)
  app.use(createPinia())
  app.mount(root)
  await settle()
}
async function click(label: string) {
  const button = [...root.querySelectorAll('button')].find(
    (element) => element.textContent?.trim() === label,
  )
  expect(button, label).toBeTruthy()
  expect(button!.disabled, label).toBe(false)
  button!.click()
  await settle()
}
async function input(element: HTMLInputElement | HTMLTextAreaElement, value: string) {
  element.value = value
  element.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
}
async function change(element: HTMLSelectElement, value: string) {
  element.value = value
  element.dispatchEvent(new Event('change', { bubbles: true }))
  await settle()
}
const page = <T>(items: T[]) => ({ items, total: items.length, page: 1, size: 12 })

const attempt: PersonalResult = {
  id: '8',
  examId: '7',
  title: '数据库基础期中',
  courseId: '20',
  courseName: '数据库',
  timezone: 'Asia/Shanghai',
  total: 0,
  fullScore: 10,
  passScore: 6,
  version: 1,
  resultsVersion: 1,
  selection: 'HIGHEST',
  answersVisible: true,
  answersAt: '2026-12-18T10:30:00Z',
  finalResult: true,
  endsAt: '2026-12-18T10:00:00Z',
  attemptNo: 1,
  submittedAt: '2026-12-18T09:58:00Z',
  startedAt: '2026-12-18T09:15:00Z',
  reason: 'ACTIVE',
}
const question: WrongDetail = {
  id: '29',
  courseId: '20',
  courseName: '数据库',
  examId: '7',
  examTitle: '期中考试',
  endsAt: '2026-12-18T10:00:00Z',
  kind: 'SINGLE',
  difficulty: 'EASY',
  stem: '哪个选项正确？',
  score: 0,
  points: 2,
  dueAt: '2026-12-18T10:01:00Z',
  due: true,
  reviewStage: 0,
  note: '',
  version: 1,
  mastered: false,
  itemId: '304',
  resultsVersion: 1,
  tags: [{ pointId: '40', pointPath: '表设计' }],
  options: [
    { id: 'A', content: '主键' },
    { id: 'B', content: '备注' },
  ],
  fileIds: [],
  history: [],
}
const feedback: Feedback = {
  correct: ['A'],
  partialCredit: false,
  explanation: '<p>主键可以唯一标识记录。</p>',
  referenceText: '',
  rubric: [],
  originalSelected: ['B'],
  freeText: null,
  commentText: null,
  correctionId: null,
}

beforeEach(() => {
  vi.resetAllMocks()
  root = document.createElement('div')
  document.body.append(root)
})
afterEach(() => {
  app?.unmount()
  root.remove()
})

describe('student score visibility and review', () => {
  it('opens the final attempt from an exam link and gates every answer on score detail', async () => {
    vi.mocked(get).mockImplementation(async (url) => {
      if (url === '/scores') return page([{ ...attempt, id: '9', finalResult: false }, attempt])
      if (url === '/scores/8')
        return {
          ...attempt,
          answersVisible: false,
          restricted: true,
          items: [{ itemId: 'wrongly-included', stem: '保密题干' }],
        }
      return page([])
    })
    await mount(ResultsView, '/?exam=7')
    expect(get).toHaveBeenCalledWith('/scores', {
      examId: '7',
      courseId: undefined,
      page: 1,
      size: 20,
    })
    expect(get).toHaveBeenCalledWith('/scores/8')
    expect(root.textContent).toContain('当前有共用试题仍处于保密期')
    expect(root.textContent).not.toContain('保密题干')
    expect(root.textContent).not.toContain('作答与解析')
  })

  it('queries review filters by course, knowledge point and due state', async () => {
    vi.mocked(get).mockImplementation(async (url) =>
      url.endsWith('/filters')
        ? {
            courses: [{ courseId: '20', name: '数据库' }],
            points: [{ courseId: '20', pointId: '40', pointPath: '表设计' }],
            total: 1,
            mastered: 0,
            due: 1,
          }
        : page([question]),
    )
    await mount(ReviewView)
    const [courses, points, states] = root.querySelectorAll('select')
    await change(courses!, '20')
    await change(points!, '40')
    await change(states!, 'DUE')
    expect(get).toHaveBeenLastCalledWith('/wrong-questions', {
      courseId: '20',
      pointId: '40',
      state: 'DUE',
      page: 1,
      size: 12,
    })
    await change(courses!, '')
    expect(get).toHaveBeenLastCalledWith('/wrong-questions', {
      courseId: undefined,
      pointId: undefined,
      state: 'DUE',
      page: 1,
      size: 12,
    })
  })

  it('retains a note on conflict without overwriting a concurrent mastery change', async () => {
    vi.mocked(get)
      .mockResolvedValueOnce(question)
      .mockResolvedValueOnce({
        ...question,
        mastered: true,
        version: 2,
      })
    vi.mocked(put)
      .mockRejectedValueOnce(new RequestError('笔记已有变化', 'CONFLICT'))
      .mockResolvedValueOnce({ ...question, note: '先理解主键', mastered: true, version: 3 })
    await mount(ReviewQuestion, '/', { id: question.id })
    await input(root.querySelector('textarea')!, '先理解主键')
    await click('保存笔记与状态')
    expect(root.querySelector('textarea')!.value).toBe('先理解主键')
    expect(root.querySelector<HTMLInputElement>('input[type=checkbox]')!.checked).toBe(true)
    expect(root.textContent).toContain('保留你的修改')
    await click('保存笔记与状态')
    expect(put).toHaveBeenLastCalledWith('/wrong-questions/29', {
      version: 2,
      note: '先理解主键',
      mastered: true,
    })
  })

  it('retries an uncertain practice with the exact same answer and keeps original points', async () => {
    const result: Practice = {
      id: '500',
      practicedAt: question.endsAt,
      score: 2,
      points: 2,
      selfRated: false,
      progress: { ...question, version: 2, reviewStage: 1, due: false },
      feedback,
    }
    vi.mocked(get).mockResolvedValue(question)
    vi.mocked(post)
      .mockRejectedValueOnce(new RequestError('请求超时', 'TIMEOUT'))
      .mockResolvedValueOnce(result)
    await mount(ReviewQuestion, '/', { id: question.id })
    await click('重练此题')
    root.querySelector<HTMLInputElement>('input[type=radio]')!.click()
    await nextTick()
    await click('提交重练')
    expect(root.querySelector<HTMLInputElement>('input[type=radio]')!.matches(':disabled')).toBe(
      true,
    )
    await click('重试本次提交')
    expect(post).toHaveBeenCalledTimes(2)
    expect(vi.mocked(post).mock.calls[0]).toEqual(vi.mocked(post).mock.calls[1])
    expect(root.textContent).toContain('本次重练 2 / 2 分')
    expect(root.textContent).toContain('原考 0 / 2 分')
  })
})
