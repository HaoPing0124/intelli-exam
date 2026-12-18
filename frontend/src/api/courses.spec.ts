import { expect, it } from 'vitest'
import { outline } from './courses'
it('按服务器同级排序构造路径和章节序号', () => {
  const items = [
    ['3', '一维', '2'],
    ['1', '绪论', null],
    ['2', '数组', null],
  ].map(([id, name, parentId]) => ({
    id: id!,
    name: name!,
    parentId,
    version: 0,
    sortNo: 1,
    courseId: '8',
  }))
  expect(outline(items).map((x) => x.index + ' ' + x.path)).toEqual([
    '1 绪论',
    '2 数组',
    '2.1 数组 / 一维',
  ])
})
