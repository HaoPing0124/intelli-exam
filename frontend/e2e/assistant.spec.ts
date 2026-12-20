import { test, expect, type Page } from '@playwright/test'
import { seed } from './seed'
import { login, logout } from './helpers'

const fixture = process.env.IE_TEST_MODEL === 'fixture'
const button = (page: Page, name: string) => page.getByRole('button', { name, exact: true })
async function send(page: Page, text: string) {
  await page.getByLabel('发给课程助手').fill(text)
  await button(page, '发送').click({ timeout: 10000 })
}
const course = '我想创建一个 c 语言课程。'

test('R14 同一回执恢复、跨页确认、原子写入与切换账号', async ({ page, request }, info) => {
  test.skip(!fixture, '仅用于隔离模型联调')
  const { teacher, student, password } = await seed(request, true)
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await login(page, teacher, password)
  await page.goto('/teach')
  await button(page, 'AI 助手').click()
  const log = page.getByRole('log', { name: '操作记录' })
  // 后端已处理，故意丢弃浏览器的首条 POST 响应。应用只能查询已有回执。
  let messages = 0
  await page.route('**/assistant/sessions/*/messages', async (route) => {
    if (++messages === 1) {
      const result = await route.fetch()
      expect(result.ok()).toBeTruthy()
      await route.abort('failed')
    } else await route.continue()
  })
  await send(page, course)
  await expect(log.locator('.saved strong')).toHaveText('C 语言')
  expect(messages).toBe(1)
  await send(page, '改成 C 语言程序设计，再加上变量、循环、函数三个章节。')
  await expect(button(page, '确认执行')).toBeEnabled()
  await expect(log.locator('.plan')).toContainText('循环')
  await page.screenshot({ path: info.outputPath('assistant-plan.png') })
  await page.keyboard.press('Escape')
  await expect(log).not.toBeVisible()
  await expect(page.getByText('C 语言', { exact: true }).first()).toBeVisible()
  await page.reload()
  await button(page, 'AI 助手').click()
  await expect(log).toContainText('上次操作回执')
  await button(page, '确认执行').click()
  await expect(log.locator('.saved strong')).toHaveText('C 语言程序设计')
  await button(page, '打开课程').click()
  await expect(page.locator('.point')).toHaveCount(3)
  await expect(page.locator('.point').nth(1)).toContainText('循环')
  await page.setViewportSize({ width: 375, height: 812 })
  await button(page, 'AI 助手').click()
  await send(page, '把第二章改成循环结构。')
  await expect(log.locator('.saved')).toHaveCount(2)
  await expect(log).toContainText('循环结构')
  await expect(page.locator('.point').nth(1)).toContainText('循环结构')
  await expect(page.locator('body')).toHaveJSProperty('scrollWidth', 375)
  await page.screenshot({ path: info.outputPath('assistant-mobile.png') })
  await send(page, '把第二章改成新章节，然后强制交卷')
  await expect(log).toContainText('整单未写入')
  await expect(log.getByRole('button', { name: '考试管理' })).toBeVisible()
  await expect(page.locator('.point').nth(1)).toContainText('循环结构')
  await button(page, '收起助手').click()
  await page.setViewportSize({ width: 1440, height: 900 })
  await logout(page)
  expect(
    await page.evaluate(() =>
      Object.keys(sessionStorage).some((k) => k.startsWith('ie:assistant:')),
    ),
  ).toBeFalsy()
  await login(page, student, password)
  await expect(button(page, 'AI 助手')).toHaveCount(0)
  expect(errors).toEqual([])
})

test('R14 停止尚未执行的操作，迟到的模型响应不能使课程落地', async ({ page, request }) => {
  test.skip(!fixture, '仅用于隔离模型联调')
  const { teacher, password } = await seed(request, true)
  await login(page, teacher, password)
  await page.goto('/teach')
  await button(page, 'AI 助手').click()
  const response = page.waitForResponse(
    (res) => res.url().endsWith('/messages') && res.request().method() === 'POST',
  )
  await send(page, '创建课程延迟样例甲')
  await button(page, '停止').click()
  await expect(page.getByRole('log')).toContainText('已取消')
  expect((await (await response).json()).data.status).toEqual('CANCELLED')
  await button(page, '收起助手').click()
  await page.reload()
  await expect(page.getByText('共 0 门课程')).toBeVisible()
})

test('R14 无模型时保留输入，预填表单由教师手工提交，管理员无入口', async ({
  page,
  request,
}, info) => {
  test.skip(fixture, '本场景要求未启用模型')
  const { teacher, password } = await seed(request, true)
  await login(page, teacher, password)
  await page.goto('/teach')
  await button(page, 'AI 助手').click()
  await expect(page.getByText(/模型未配置/).first()).toBeVisible()
  await send(page, course)
  await expect(button(page, '预填建课表单')).toBeVisible()
  await expect(page.getByLabel('发给课程助手')).toHaveValue(course)
  await page.screenshot({ path: info.outputPath('assistant-manual.png') })
  await button(page, '预填建课表单').click()
  await expect(page.getByRole('dialog').getByLabel('课程名称', { exact: true })).toHaveValue(
    'C 语言',
  )
  await expect(page.getByText('共 0 门课程')).toBeVisible()
  await button(page, '创建私有草稿').click()
  await expect(page.getByRole('heading', { name: 'C 语言', exact: true })).toBeVisible()
  await logout(page)
  await login(page)
  await expect(button(page, 'AI 助手')).toHaveCount(0)
})
