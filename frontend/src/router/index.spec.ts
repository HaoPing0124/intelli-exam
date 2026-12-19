// @vitest-environment jsdom

import { describe, expect, it } from 'vitest'
import type { Profile } from '../stores/auth'
import { available, canOpen, homeOf } from './index'

function profileWith(grants: string[], routes: string[] = []): Profile {
  return {
    id: '1',
    account: 'tester',
    displayName: '测试用户',
    role: 'TEACHER',
    kind: 'TEACHER',
    institution: '智考云',
    grants,
    menus: routes.map((route, idx) => ({ code: `m_${idx}`, name: `菜单${idx}`, route })),
  }
}

describe('router 权限守卫与 AI 页面路由', () => {
  it('正确识别已注册的核心页面与 AI 页面路由', () => {
    expect(available('/admin/ai')).toBe(true)
    expect(available('/teach/ai')).toBe(true)
    expect(available('/study/report')).toBe(true)
    expect(available('/profile')).toBe(true)
    expect(available('/non-existent-route')).toBe(false)
  })

  it('homeOf 选择首个可用菜单路由并在无可用路由时回退到 /profile', () => {
    expect(homeOf(profileWith(['ai.teach'], ['/unknown', '/teach/ai', '/teach']))).toBe('/teach/ai')
    expect(homeOf(profileWith([], ['/unknown']))).toBe('/profile')
    expect(homeOf(profileWith([], []))).toBe('/profile')
  })

  it('canOpen 严格校验角色权限，阻断跨角色访问 AI 管理/教学/学生页面', () => {
    const admin = profileWith(['system.overview', 'ai.manage'])
    const teacher = profileWith(['course.manage', 'ai.teach', 'paper.manage'])
    const student = profileWith(['exam.take', 'ai.study'])

    expect(canOpen(admin, '/admin/ai')).toBe(true)
    expect(canOpen(admin, '/teach/ai')).toBe(false)

    expect(canOpen(teacher, '/teach/ai')).toBe(true)
    expect(canOpen(teacher, '/admin/ai')).toBe(false)
    expect(canOpen(teacher, '/study/report')).toBe(false)

    expect(canOpen(student, '/study/report')).toBe(true)
    expect(canOpen(student, '/admin/ai')).toBe(false)
    expect(canOpen(student, '/teach/ai')).toBe(false)

    // 个人中心无需额外权限即可访问
    expect(canOpen(student, '/profile')).toBe(true)
    expect(canOpen(teacher, '/profile')).toBe(true)
  })
})
