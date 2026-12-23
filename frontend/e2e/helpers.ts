import {expect,type Page} from '@playwright/test'
export async function login(page:Page,account='admin',password=process.env.BOOTSTRAP_PASSWORD){
 if(!password)throw new Error('需要本地隔离环境的测试密码')
 await page.goto('/')
 await page.getByRole("button",{name:"账号登录",exact:true}).click()
 await page.getByLabel('账号',{exact:true}).fill(account)
 await page.getByLabel('密码',{exact:true}).fill(password)
 await page.getByRole('button',{name:'进入工作台',exact:true}).click()
 await expect(page.getByRole('button',{name:'退出登录'})).toBeVisible()
}
export async function logout(page:Page){
 await page.getByRole('button',{name:'退出登录'}).click()
 await expect(page.getByRole('button',{name:'账号登录',exact:true})).toBeVisible()
}
