// @vitest-environment jsdom
import { beforeEach, expect, test, vi } from 'vitest'
import { get, http, post, RequestError } from './client'
import { decide, rememberTicket, recoverTicket, sendMessage, withRecovery } from './assistant'
vi.mock('./client', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./client')>()),
  get: vi.fn(),
  post: vi.fn(),
  http: { post: vi.fn() },
}))
const ticket = { sessionId: '2', clientMessageId: 'ui-123' }
const receipt = { status: 'SUCCEEDED', actionId: '40' }
beforeEach(() => {
  vi.resetAllMocks()
  sessionStorage.clear()
})
test('提交超时只按原会话与消息号核对，绝不重复建课', async () => {
  vi.mocked(http.post).mockRejectedValue(new RequestError('超时', 'TIMEOUT'))
  vi.mocked(get).mockResolvedValue(receipt)
  expect(await withRecovery(ticket, () => sendMessage(ticket, '创建课程', '37'))).toEqual(receipt)
  expect(http.post).toHaveBeenCalledExactlyOnceWith(
    '/assistant/sessions/2/messages',
    { text: '创建课程', pageCourseId: '37', clientMessageId: 'ui-123' },
    { timeout: 65000 },
  )
  expect(get).toHaveBeenCalledExactlyOnceWith('/assistant/sessions/2/messages/ui-123')
})
test('确认断流只读动作状态，不把文本作为确认', async () => {
  vi.mocked(post).mockRejectedValue(new RequestError('断流', 'NETWORK'))
  vi.mocked(get).mockResolvedValue(receipt)
  await withRecovery({ ...ticket, actionId: '40' }, () => decide('40', 'confirm'))
  expect(post).toHaveBeenCalledExactlyOnceWith('/assistant/actions/40/confirm', undefined)
  expect(get).toHaveBeenCalledExactlyOnceWith('/assistant/actions/40')
})
test('业务拒绝原样显示，不按网络失败处理', async () => {
  const denied = new RequestError('无权限', 'FORBIDDEN')
  await expect(
    withRecovery(ticket, async () => {
      throw denied
    }),
  ).rejects.toBe(denied)
  expect(get).not.toHaveBeenCalled()
})
test('本地仅保存本人未确认回执引用，忽略损坏引用', () => {
  rememberTicket('31', ticket)
  expect(recoverTicket('31')).toEqual(ticket)
  expect(recoverTicket('33')).toBeUndefined()
  rememberTicket('31')
  expect(recoverTicket('31')).toBeUndefined()
  sessionStorage.setItem('ie:assistant:31', JSON.stringify({ ...ticket, sessionId: '../' }))
  expect(recoverTicket('31')).toBeUndefined()
})
