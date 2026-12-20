import {test,expect} from '@playwright/test'

test('登录后可刷新，注销后返回登录页',async({page},info)=>{
 const password=process.env.BOOTSTRAP_PASSWORD
 if(!password) throw new Error('请提供隔离库管理员初始密码')
 const errors:string[]=[]
 page.on('pageerror',e=>errors.push(e.message))
 await page.goto('/')
 await expect(page.getByRole('heading',{name:'登录工作空间'})).toBeVisible()
 const health=await page.request.get('/api/v1/health')
 expect(health.ok()).toBeTruthy()
 expect((await health.json()).code).toBe('OK')
 await page.evaluate(()=>document.fonts.ready)
 await page.screenshot({path:info.outputPath('login.png')})
 await page.setViewportSize({width:375,height:812})
 await expect(page.locator('body')).toHaveJSProperty('scrollWidth',375)
 await page.screenshot({path:info.outputPath('login-mobile.png')})
 await page.setViewportSize({width:1440,height:900})
 await page.getByLabel('账号',{exact:true}).fill('admin')
 await page.getByLabel('密码',{exact:true}).fill(password)
 await page.getByRole('button',{name:'进入工作台',exact:true}).click()
 await expect(page.locator('.top-user').getByText('系统管理员',{exact:true}).last()).toBeVisible()
 await page.reload()
 await page.getByRole('button',{name:'退出登录'}).click()
 await expect(page.getByRole('heading',{name:'登录工作空间'})).toBeVisible()
 expect(errors).toEqual([])
})
