// @vitest-environment jsdom
import { createApp, nextTick, type App } from 'vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { post } from '../api/client'
import type { ReviewItem } from '../api/grading'
import RubricAdvice from './RubricAdvice.vue'

vi.mock('../api/client', async (original) => ({
  ...(await original<typeof import('../api/client')>()),
  post: vi.fn(),
}))

const item = {
  itemId: '8',
  version: 3,
  points: 2,
  originalPoints: 2,
  rubric: [{ id: 'k1', label: '准确', points: 2, maxDeduction: 0 }],
  freeText: '参考原文',
} as ReviewItem
let app: App
const root = document.createElement('div')
async function mount(
  answer = item,
  access: 'available' | 'offline' = 'available',
  onLocate = vi.fn(),
) {
  app = createApp(RubricAdvice, { examId: '7', item: answer, access, onLocate })
  app.mount(root)
  await nextTick()
}
async function show() {
  root.querySelector('button')!.click()
  await new Promise((resolve) => setTimeout(resolve, 0))
}
afterEach(() => {
  app.unmount()
  vi.resetAllMocks()
})

describe('辅助阅卷', () => {
  it('仅在教师查看时请求建议，逐项展示纯文本证据，不写入成绩', async () => {
    vi.mocked(post).mockResolvedValue({
      status: 'REVIEW',
      signal: 'NEAR_PASS',
      questionVersionId: '12',
      rubricVersion: 'abcd1234',
      total: 2,
      items: [
        {
          id: 'k1',
          hit: true,
          quote: '原文',
          start: 2,
          end: 4,
          score: 2,
          deduction: 0,
          reason: '符合要求',
          suggestion: '<img src=x>',
          review: true,
        },
      ],
    })
    const locate = vi.fn()
    await mount(item, 'available', locate)
    expect(post).not.toHaveBeenCalled()
    await show()
    expect(post).toHaveBeenCalledExactlyOnceWith('/grading/exams/7/items/8/rubric-advice', {
      version: 3,
    })
    expect(root.textContent).toContain('原文位置 3 至 4')
    expect(root.textContent).toContain('建议合计 2 / 2 分')
    expect(root.textContent).toContain('可能影响是否及格')
    expect(root.querySelector('img, input, form')).toBeNull()
    root.querySelector('blockquote button')?.dispatchEvent(new MouseEvent('click'))
    expect(locate).toHaveBeenLastCalledWith(
      expect.objectContaining({ quote: '原文', start: 2, end: 4 }),
    )
    root.querySelector('blockquote button')?.dispatchEvent(new MouseEvent('click'))
    expect(locate).toHaveBeenLastCalledWith(undefined)
    expect(post).toHaveBeenCalledTimes(1)
  })
  it('未配置时保留人工评分提示', async () => {
    vi.mocked(post).mockResolvedValue({ status: 'MANUAL', signal: 'NOT_CONFIGURED' })
    await mount()
    await show()
    expect(root.textContent).toContain('未配置可处理脱敏作答的模型')
    expect(root.textContent).not.toContain('建议合计')
  })
  it('模型策略未授权时不展示提交入口', async () => {
    await mount(item, 'offline')
    expect(root.textContent).toContain('未配置可处理脱敏作答的模型')
    expect(root.querySelector('button')).toBeNull()
    expect(post).not.toHaveBeenCalled()
  })
  it('未作答不发送请求', async () => {
    await mount({ ...item, freeText: '' })
    expect(root.textContent).toContain('学生未作答')
    expect(root.querySelector('button')).toBeNull()
    expect(post).not.toHaveBeenCalled()
  })
})
