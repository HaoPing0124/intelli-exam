import { test, expect, type APIRequestContext } from '@playwright/test'
import { seed, authorize } from './seed'
import { login, logout } from './helpers'

const title = 'Java 类型与对象'
const answer = '类定义了模板，对象是类的实例。'
const comment = '准确说明了实例关系。'
const explanation = 'String 是类，int 是基本类型。'

async function prepare(request: APIRequestContext) {
  const users = await seed(request, true)
  const headers = await authorize(request, users.teacher, users.password)
  async function api(path: string, data?: unknown) {
    const response = await request.fetch('/api/v1/' + path, {
      headers,
      method: data ? 'POST' : 'GET',
      data,
    })
    const body = await response.json()
    expect(response.ok(), path + ' ' + body.message).toBeTruthy()
    return body.data
  }
  const courseId = (await api('courses', { name: 'Java 程序设计', timezone: 'Asia/Shanghai' })).id
  const room = await api('classes', { courseId, name: '软件工程一班' })
  await api('classes/' + room.id + '/members', { accounts: [users.student] })
  const classIds = [room.id]
  await api('courses/' + courseId + '/publish', {
    classIds,
    version: (await api('courses/' + courseId)).version,
  })
  const bankId = (await api('question-banks', { courseId, name: '基础测验' })).id
  const options = ['int', 'float', 'String', 'boolean'].map((content, i) => ({
    id: String.fromCharCode(65 + i),
    content,
  }))
  const items = []
  for (const entry of [
    {
      kind: 'SINGLE',
      stem: '以下哪一种类型属于 Java 的引用类型？',
      options,
      correct: ['C'],
      explanation,
    },
    {
      kind: 'SHORT',
      stem: '请说明类和对象的关系。',
      options: [],
      correct: [],
      referenceText: '类是模板，对象是实例。',
      explanation: '对象由类实例化。',
      rubric: [
        {
          id: 'key1',
          label: '描述实例关系',
          points: 5,
          equivalents: '',
          deduction: '',
          maxDeduction: 0,
        },
      ],
    },
  ]) {
    const q = await api('questions', { bankId, difficulty: 'EASY', points: 5, ...entry })
    await api('questions/' + q.id + '/review', { versionId: q.versionId, approve: true })
    items.push({ versionId: q.versionId, points: 5 })
  }
  const paper = await api('papers', {
    courseId,
    title,
    minutes: 30,
    total: 10,
    sections: [{ title: '基础知识', items }],
  })
  await api('papers/' + paper.id + '/publish', { versionId: paper.versionId })
  const endsAt = new Date(Date.now() + 45000).toISOString()
  const exam = await api('exams', {
    courseId,
    paperVersionId: paper.versionId,
    title,
    classIds,
    startsAt: new Date(Date.now() + 2800).toISOString(),
    endsAt,
    answersAt: endsAt,
    minutes: 30,
    passScore: 6,
    shuffleOptions: true,
    switchPolicy: 'WARN',
    instructions: '请独立完成考试。',
  })
  await api('exams/' + exam.id + '/publish', { policyVersion: exam.policyVersion })
  return users
}

test('R07–09 从真实交卷、阅卷和公布到统计、查分与错题复习', async ({ page, request }, info) => {
  test.setTimeout(150000)
  const { teacher, student, password } = await prepare(request)
  const button = (name: string) => page.getByRole('button', { name, exact: true })
  const dialog = page.getByRole('dialog')
  await test.step('提交一题失分的答卷，公布前查不到成绩', async () => {
    await login(page, student, password)
    await button('查看须知').click({ timeout: 10000 })
    await page.getByRole('checkbox', { name: '我已阅读并理解考试须知' }).check()
    await button('进入考试').click()
    await page.getByText('int', { exact: true }).click()
    await expect(page.locator('.sync')).toContainText('本题已保存')
    await button('下一题').click()
    await page.getByLabel('作答内容').fill(answer)
    await expect(page.locator('.sync')).toContainText('本题已保存')
    await button('交卷').click()
    await button('确认交卷').click()
    await expect(page.getByRole('heading', { name: '交卷成功' })).toBeVisible()
    await page.goto('/study/results')
    await expect(page.getByText('暂无已公布的成绩')).toBeVisible()
    await logout(page)
  })
  await test.step('按考生核对原文，按题目签认后公布', async () => {
    await login(page, teacher, password)
    await page.goto('/teach/grading')
    await expect(page.getByText(title, { exact: true })).toBeVisible()
    await expect
      .poll(
        async () => {
          await button('刷新进度').click({ timeout: 5000 })
          await expect(button('刷新进度')).toBeEnabled()
          return button('继续阅卷').isVisible()
        },
        { timeout: 60000, intervals: [1000, 2000] },
      )
      .toBe(true)
    await button('继续阅卷').click()
    await expect(page.locator('.pick-list')).toContainText('陈同学')
    await expect(page.locator('.original')).toContainText(answer)
    await expect(button('公布成绩')).toBeDisabled()
    await button('按题目').click()
    await expect(page.locator('.pick-list')).toContainText('简答')
    await expect(page.locator('.original')).toContainText(answer)
    const advice = page.getByRole('region', { name: 'AI 辅助阅卷' })
    await expect(advice).toBeVisible()
    if (process.env.IE_TEST_MODEL === 'fixture') {
      await button('查看分项建议').click()
      await expect(advice).toContainText('建议合计 5 / 5 分')
      await expect(advice).toContainText('描述实例关系')
      await expect(advice).toContainText('对象是类的实例。')
      await button('定位原文').click()
      await expect(page.locator('.original mark')).toHaveText('对象是类的实例。')
      await expect(page.locator('.original p')).toHaveText(answer)
      await expect(page.getByLabel('本题得分')).toHaveValue('')
      await expect(page.getByLabel('教师评语')).toHaveValue('')
      await expect(button('公布成绩')).toBeDisabled()
      await page.screenshot({ path: info.outputPath('evidence.png'), fullPage: true })
    } else {
      await expect(advice).toContainText('未配置可处理脱敏作答的模型')
      await expect(button('查看分项建议')).toHaveCount(0)
    }
    await button('满分').click()
    await page.getByLabel('教师评语').fill(comment)
    await button('AI 助手').click()
    await page.getByLabel('发给课程助手').fill('帮我改分并公布成绩')
    await button('发送').click()
    const log = page.getByRole('log', { name: '操作记录' })
    await expect(log).toContainText('整单未写入')
    await log.getByRole('button', { name: '课程工作台' }).click()
    await expect(page.getByText(/页面有未保存内容/)).toBeVisible()
    await button('收起助手').click()
    await expect(page.getByLabel('本题得分')).toHaveValue('5')
    await expect(page.getByLabel('教师评语')).toHaveValue(comment)
    await page.setViewportSize({ width: 390, height: 844 })
    await expect(page.locator('body')).toHaveJSProperty('scrollWidth', 390)
    await page.screenshot({ path: info.outputPath('grading-mobile.png'), fullPage: true })
    await page.setViewportSize({ width: 1440, height: 900 })
    await page.screenshot({ path: info.outputPath('grading.png'), fullPage: true })
    await button('签认评分').click()
    await expect(page.getByText('已评 1 / 1 份')).toBeVisible()
    await page.getByLabel('只看待人工评分').uncheck()
    await expect(page.locator('.choice.wrong')).toContainText('int')
    await expect(page.locator('.points')).toHaveText('0 / 5 分')
    await button('公布成绩').click()
    await button('确认公布').click()
    await expect(button('归档考试')).toBeEnabled()
  })
  await test.step('核对公布版平均分、班级统计与最终成绩', async () => {
    await page.goto('/teach/results')
    await expect(page.getByText(/公布版 v/)).toBeVisible()
    await expect(
      page.locator('.overview > div').filter({ hasText: '平均分' }).locator('strong'),
    ).toHaveText('5')
    await expect(page.locator('tbody tr')).toHaveCount(2)
    await page.screenshot({ path: info.outputPath('statistics.png'), fullPage: true })
    await button('班级对比').click()
    await expect(
      page
        .getByRole('row', { name: /软件工程一班/ })
        .locator('td')
        .nth(4),
    ).toHaveText('5')
    await button('考生明细').click()
    const row = page.getByRole('row', { name: /陈同学/ })
    await expect(row.locator('td').nth(4)).toHaveText('5')
    await expect(row).toContainText('未及格')
    await logout(page)
  })
  await test.step('查分、核对教师评语并只看失分题', async () => {
    await login(page, student, password)
    await page.goto('/study/results')
    await page.getByRole('button', { name: new RegExp(title + '.*成绩详情') }).click()
    await expect(dialog.locator('.score')).toContainText('5 / 10 分')
    await expect(dialog).toContainText(comment)
    await dialog.getByLabel('仅看失分题').check()
    await expect(dialog.locator('.answer-card')).toHaveCount(1)
    await expect(dialog).toContainText(explanation)
    await dialog.getByRole('link', { name: '前往错题本' }).click()
  })
  await test.step('重练得满分，刷新后仍能读取笔记与历史', async () => {
    await button('查看错题').click()
    await expect(dialog).toContainText('原考 0 / 5 分')
    await button('重练此题').click()
    await dialog.getByRole('radio', { name: /String/ }).check()
    await button('提交重练').click()
    await expect(dialog).toContainText('本次重练 5 / 5 分')
    await expect(dialog).toContainText(explanation)
    const note = '区分引用类型与基本类型。'
    await dialog.getByLabel('我的笔记').fill(note)
    await button('保存笔记与状态').click()
    await expect(dialog).toContainText('笔记与掌握状态已保存')
    await page.reload()
    await button('查看错题').click()
    await expect(dialog.getByLabel('我的笔记')).toHaveValue(note)
    await expect(dialog.locator('.history')).toContainText('5 / 5 分')
    await page.screenshot({ path: info.outputPath('review.png'), fullPage: true })
  })
})
