import {test,expect} from '@playwright/test'
import {randomUUID} from 'node:crypto'
import {login,logout} from './helpers'
import {authorize,seed} from './seed'
test('管理员真实建号、核对日志和学生权限',async({page,request},info)=>{
 if(process.env.IE_TEST_MODEL === 'fixture'){
  const {teacher,password}=await seed(request,true)
  const headers=await authorize(request,teacher,password)
  const session=await request.post('/api/v1/assistant/sessions',{headers})
  const messages='/api/v1/assistant/sessions/'+(await session.json()).data.id+'/messages'
  const draft=await request.post(messages,{headers,data:{text:'创建一个 C 语言课程',clientMessageId:'audit'}})
  expect((await draft.json()).data.status).toBe('SUCCEEDED')
 }
 await login(page)
 const account='student'+Date.now(),password=randomUUID()
 await expect(page.getByText('登录趋势')).toBeVisible()
 await page.screenshot({path:info.outputPath('overview.png')})
 await page.getByRole('navigation',{name:'主导航'}).getByRole('link',{name:'账号管理',exact:true}).click()
 await page.locator('#ie-scope-slot').getByRole('button',{name:'新建账号'}).click()
 await page.getByLabel('账号',{exact:true}).fill(account)
 await page.getByLabel('姓名',{exact:true}).fill('验收学生')
 await page.getByLabel('初始密码',{exact:true}).fill(password)
 await page.getByRole('button',{name:'保存账号'}).click()
 await expect(page.getByText(account)).toBeVisible()
 await page.reload()
 await expect(page.getByText(account)).toBeVisible()
 await page.getByRole('navigation',{name:'主导航'}).getByRole('link',{name:'审计日志'}).click()
 await expect(page.getByText('USER_CREATE',{exact:false}).first()).toBeVisible()
 await page.goto('/admin/ai')
 await expect(page.getByRole('heading',{name:'调用审计记录'})).toBeVisible()
 await expect(page.locator('.vp-day-cell')).toHaveCount(7)
 if (process.env.IE_TEST_MODEL === 'fixture') {
  await expect(page.locator('.chart-canvas canvas').first()).toBeVisible()
  await expect(page.locator('.audit-well')).toContainText('exam-fixture-v1')
  await expect(page.locator('.route-skeleton')).toHaveCount(0)
  await page.screenshot({path:info.outputPath('ai-audit.png'),animations:'disabled'})
 }
 await page.locator('#ie-scope-slot').getByRole('button',{name:'刷新数据'}).click()
 await expect(page.locator('.vp-day-cell')).toHaveCount(7)
 await logout(page)
 await login(page,account,password)
 await page.goto('/admin/users')
 await expect(page.getByText('当前账号无权访问')).toBeVisible()
 await expect(page.getByRole('link',{name:'账号管理'})).toHaveCount(0)
})
