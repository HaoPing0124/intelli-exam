// @vitest-environment jsdom
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createApp, shallowRef, type App } from 'vue'
import { get, http, post, RequestError } from './client'
import { coursePage, recoverTicket, rememberTicket, type CoursePage } from './assistant'
import { useAssistant } from './useAssistant'

vi.mock('./client', async (original) => ({
  ...(await original<typeof import('./client')>()),
  get: vi.fn(),
  post: vi.fn(),
  http: { post: vi.fn(), delete: vi.fn() },
}))

let app: App
let assistant: ReturnType<typeof useAssistant>
const course = { type: 'course' as const, name: '课程草稿', id: '123' }
const receipt = {
  actionId: 'x',
  status: 'SUCCEEDED',
  message: '已完成',
  resources: [course],
  choices: [],
}
const response = { data: { data: receipt } }
const session = { id: 'demo', available: true }
const page: CoursePage = {
  current: () => course,
  editing: vi.fn(() => false),
  refresh: vi.fn(async () => true),
}
function mount() {
  app = createApp({
    setup() {
      assistant = useAssistant('teacher')
      return () => null
    },
  })
  app.provide(coursePage, shallowRef(page))
  app.mount(document.createElement('div'))
}
beforeEach(() => {
  vi.resetAllMocks()
  sessionStorage.clear()
  vi.mocked(post).mockResolvedValue(session)
})
afterEach(() => {
  app.unmount()
  sessionStorage.clear()
})

it('已提交的回执保留真实结果，存在草稿时推迟刷新且不能覆盖原内容', async () => {
  mount()
  await assistant.connect()
  vi.mocked(page.editing).mockReturnValueOnce(true)
  vi.mocked(http.post).mockResolvedValue(response)
  assistant.text.value = '创建课程草稿'
  await assistant.send()
  expect(assistant.last.value?.result).toEqual(receipt)
  expect(assistant.needsRefresh.value).toBe(true)
  expect(page.refresh).not.toHaveBeenCalled()
  await assistant.refresh()
  expect(page.refresh).toHaveBeenCalledOnce()
  expect(assistant.needsRefresh.value).toBe(false)
  expect(recoverTicket('teacher')).toMatchObject({ actionId: 'x', sessionId: 'demo' })
  expect(recoverTicket('student')).toBeUndefined()
})

it('请求和查询都断开时不重复发送，恢复后查询原消息', async () => {
  mount()
  await assistant.connect()
  assistant.text.value = '创建课程草稿'
  const disconnected = new RequestError('断线', 'NETWORK')
  vi.mocked(http.post).mockRejectedValue(disconnected)
  vi.mocked(get).mockRejectedValueOnce(disconnected)
  await assistant.send()
  const original = recoverTicket('teacher')!
  expect(assistant.pending.value).toEqual(original)
  expect(assistant.last.value?.result).toBeUndefined()
  assistant.text.value = '重复请求'
  await assistant.send()
  expect(http.post).toHaveBeenCalledOnce()
  vi.mocked(get).mockResolvedValue(receipt)
  await assistant.check()
  expect(get).toHaveBeenLastCalledWith(
    '/assistant/sessions/demo/messages/' + original.clientMessageId,
  )
  expect(assistant.last.value?.result).toEqual(receipt)
  expect(assistant.pending.value).toBeUndefined()
})

it('已确认停止时忽略迟到回调，不把取消动作误报为成功', async () => {
  mount()
  await assistant.connect()
  const cancelled = { ...receipt, resources: [], status: 'CANCELLED', message: '已取消' }
  let release!: () => void
  vi.mocked(http.post).mockReturnValue(
    new Promise((resolve) => {
      release = () => resolve(response)
    }),
  )
  assistant.text.value = '创建课程草稿'
  const sending = assistant.send()
  vi.mocked(post).mockResolvedValue(cancelled)
  await assistant.stop()
  release()
  await sending
  expect(assistant.last.value?.result).toEqual(cancelled)
  expect(page.refresh).not.toHaveBeenCalled()
  expect(assistant.busy.value).toBe('')
})

it('刷新恢复只读取会话与回执，已存在的课程可继续对话', async () => {
  rememberTicket('teacher', { sessionId: session.id, clientMessageId: 'A', actionId: 'x' })
  mount()
  vi.mocked(get)
    .mockResolvedValueOnce(session)
    .mockResolvedValueOnce({
      ...receipt,
      status: 'INFO',
      message: '已定位已有对象，未写入。',
    })
  await assistant.connect()
  expect(get).toHaveBeenNthCalledWith(1, '/assistant/sessions/demo')
  expect(get).toHaveBeenNthCalledWith(2, '/assistant/actions/x')
  expect(assistant.recent.value).toEqual(course)
  expect(post).not.toHaveBeenCalled()
  expect(http.post).not.toHaveBeenCalled()
})
