import { describe, expect, it } from 'vitest'
import { normalizeError, RequestError } from './client'

describe('请求错误', () => {
  it('保留冲突的恢复数据和追踪号', () => {
    const conflict = new RequestError('版本不符', 'CONFLICT', 't', { version: 3 })
    expect(normalizeError(conflict)).toBe(conflict)
  })
  it('不把内部异常原文显示给考生', () => {
    expect(normalizeError(new Error('private details')).message).not.toContain('private')
  })
  it('超时提示核实操作结果', () => {
    expect(normalizeError({ isAxiosError: true, code: 'ECONNABORTED' }).code).toBe('TIMEOUT')
  })
})
