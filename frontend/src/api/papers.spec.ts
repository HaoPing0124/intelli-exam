import { describe, it, expect } from 'vitest'
import { defaultRules, sum, targets, toList } from './papers'
describe('组卷预检', () => {
  it('用最大余数法预览 42 题的难度分布', () => {
    const bp = defaultRules().rule
    expect(targets(bp.ratios, 42)).toEqual([13, 21, 8])
    expect(targets([50, 50, 0], 1)).toEqual([1, 0, 0])
  })
  it('分值按百分之一计算并保留大整数编号', () => {
    expect(sum([0.1, 0.2])).toBe(0.3)
    expect(toList('1，2、3 9007199254740999')).toEqual(['1', '2', '3', '9007199254740999'])
  })
})
