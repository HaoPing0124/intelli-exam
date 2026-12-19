// @vitest-environment jsdom
import { afterEach, expect, test, vi } from 'vitest'
import {
  canReplay,
  inProgress,
  startMonitorLive,
  type DeliveryEvent,
  type MonitorStudent,
} from './monitor'
import { post } from './client'

vi.mock('./client', () => ({ get: vi.fn(), post: vi.fn() }))

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.resetAllMocks()
})

test('仅未处理的评分和统计死信可重放', () => {
  const dead = { status: 'DEAD', processedAt: null, topic: 'attempt.submitted.v1' } as DeliveryEvent
  expect(canReplay(dead)).toBe(true)
  expect(canReplay({ ...dead, topic: 'grade.completed.v1' })).toBe(true)
  expect(canReplay({ ...dead, status: 'PENDING' })).toBe(false)
  expect(canReplay({ ...dead, processedAt: '2026-12-18T09:00:00Z' })).toBe(false)
  expect(canReplay({ ...dead, topic: 'rubric.requested.v1' })).toBe(false)
})

test('到期或已提交的答卷不提供人工收卷入口', () => {
  const row = {
    attemptId: '99',
    deadlineAt: '2026-12-18T09:00:00Z',
    status: 'IN_PROGRESS',
  } as MonitorStudent
  const deadline = Date.parse(row.deadlineAt!)
  expect(inProgress(row, deadline - 1)).toBe(true)
  expect(inProgress(row, deadline)).toBe(false)
  expect(inProgress({ ...row, status: 'SUBMITTED' }, deadline - 1)).toBe(false)
})

test('只接受已订阅场次的通知，跳号补拉，断线换票，卸载终止重连', async () => {
  vi.useFakeTimers()
  vi.mocked(post).mockResolvedValueOnce('one').mockResolvedValueOnce('two')
  const sockets: Socket[] = []
  class Socket {
    send = vi.fn()
    close = vi.fn()
    onopen!: () => void
    onclose!: () => void
    onmessage!: (msg: { data: string }) => void
    url: URL
    constructor(url: URL) {
      this.url = url
      sockets.push(this)
    }
    push(eventType: string, sequence: number, examId = '23') {
      this.onmessage({ data: JSON.stringify({ examId, sequence, eventType, policyVersion: 1 }) })
    }
  }
  vi.stubGlobal('WebSocket', Socket)
  const refresh = vi.fn()
  const state = vi.fn()
  const stop = startMonitorLive('23', refresh, state)
  await vi.advanceTimersByTimeAsync(0)
  const first = sockets[0]!
  first.onopen()
  expect(first.send).toHaveBeenCalledWith('{"examId":"23"}')
  first.push('UPDATED', 2)
  first.push('SUBSCRIBED', 1)
  first.push('UPDATED', 4, '89')
  first.push('UPDATED', 5)
  first.push('UPDATED', 5)
  first.push('UPDATED', 2)
  expect(refresh).toHaveBeenCalledTimes(3)
  first.onclose()
  expect(state).toHaveBeenLastCalledWith('polling')
  await vi.advanceTimersByTimeAsync(1500)
  expect(sockets[1]?.url.searchParams.get('ticket')).toBe('two')
  stop()
  sockets[1]!.onclose()
  await vi.advanceTimersByTimeAsync(40000)
  expect(post).toHaveBeenCalledTimes(2)
  expect(vi.getTimerCount()).toBe(0)
})
