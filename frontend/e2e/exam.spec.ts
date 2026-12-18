import {test,expect,type APIRequestContext,type Page} from '@playwright/test'
import {seed,authorize} from './seed'
import {login} from './helpers'
import {localInput} from '../src/api/exams'

async function prepare(request:APIRequestContext,scheduled=false,seconds=300) {
 const {teacher,student,password}=await seed(request)
 const headers=await authorize(request,teacher,password)
 const api=async(path:string,data:unknown)=>{
  const r=await request.post('/api/v1/'+path,{headers,data})
  const result=await r.json()
  expect(r.ok(),path+' '+result.message).toBeTruthy()
  return result.data
 }
 const courseId=(await api('courses',{name:'Java 程序设计',timezone:'Asia/Shanghai'})).id
 const room=await api('classes',{courseId,name:'软件工程一班'})
 await api('classes/'+room.id+'/members',{accounts:[student]})
 const read=await request.get('/api/v1/courses/'+courseId,{headers})
 await api('courses/'+courseId+'/publish',{classIds:[room.id],version:(await read.json()).data.version})
 const bankId=(await api('question-banks',{courseId,name:'期末'})).id
 const options=['int','float','String','boolean'].map((content,i)=>({id:String.fromCharCode(65+i),content}))
 const entries=[
  {kind:'SINGLE',stem:'以下哪一种类型属于 Java 的引用类型？',options,correct:['C']},
  {kind:'MULTIPLE',stem:'选择 Java 的基本数据类型。',options,correct:['A','B','D']},
  {kind:'SHORT',stem:'请说明类和对象的关系。',options:[],correct:[],referenceText:'类是模板，对象是实例。',rubric:[{id:'key1',label:'描述实例关系',points:5,equivalents:'',deduction:'',maxDeduction:0}]},
  {kind:'TRUE_FALSE',stem:'Java 中的数组下标从零开始。',options:[{id:'T',content:'对'},{id:'F',content:'错'}],correct:['T']},
 ]
 const lines=[]
 for(const entry of entries){
  const q=await api('questions',{bankId,difficulty:'EASY',points:5,explanation:'教学解析仅供考后复习',...entry})
  await api('questions/'+q.id+'/review',{versionId:q.versionId,approve:true})
  lines.push({versionId:q.versionId,points:5})
 }
 const paper=await api('papers',{courseId,title:'基础语法随堂测验',minutes:30,total:20,sections:[{title:'一、基础知识',items:lines.slice(0,2)},{title:'二、综合应用',items:lines.slice(2)}]})
 await api('papers/'+paper.id+'/publish',{versionId:paper.versionId})
 if(!scheduled){
  const row=await api('exams',{courseId,paperVersionId:paper.versionId,title:'基础语法随堂测验',classIds:[room.id],startsAt:new Date(Date.now()+2800).toISOString(),endsAt:new Date(Date.now()+seconds*1000).toISOString(),minutes:30,passScore:12,shuffleOptions:true,switchPolicy:'WARN',instructions:'请独立完成考试，提交前认真核对。'})
  await api('exams/'+row.id+'/publish',{policyVersion:row.policyVersion})
 }
 return {teacher,student,password}
}
const click=(page:Page,name:string)=>page.getByRole('button',{name,exact:true}).click({timeout:9000})
async function start(page:Page){
 await click(page,'查看须知')
 await page.getByRole('checkbox',{name:'我已阅读并理解考试须知'}).check()
 await click(page,'进入考试')
 await expect(page.locator('.stem')).toContainText('引用类型')
 await expect(page.getByText('教学解析仅供考后复习')).toHaveCount(0)
}
test('教师创建场次后核对名单、取消并通知学生',async({page,request},info)=>{
 const {teacher,student,password}=await prepare(request,true)
 await login(page,teacher,password)
 await page.goto('/teach/exams')
 await click(page,'安排考试')
 await page.getByLabel('冻结试卷').selectOption({index:1})
 await page.getByRole('checkbox',{name:/软件工程一班/}).check()
 await page.getByLabel('开考时间').fill(localInput(new Date(Date.now()+600000).toISOString(),'Asia/Shanghai'))
 await page.getByLabel('统一结束时间').fill(localInput(new Date(Date.now()+6600000).toISOString(),'Asia/Shanghai'))
 await page.getByLabel('允许迟到').fill('10')
 await page.getByLabel('考试须知').fill('请独立作答。')
 await page.screenshot({path:info.outputPath('exam-compose.png')})
 await click(page,'保存草稿')
 await click(page,'发布考试')
 await click(page,'确认发布')
 await expect(page.getByRole('dialog').getByText('陈同学')).toBeVisible()
 await click(page,'取消考试')
 await page.locator('.el-message-box input').fill('教室调整，稍后另行安排')
 await click(page,'确定')
 await expect(page.getByRole('dialog').getByText('已取消')).toBeVisible()
 await page.keyboard.press('Escape')
 await click(page,'退出登录')
 await login(page,student,password)
 await click(page,'查看详情')
 await expect(page.getByRole('dialog')).toContainText('教室调整')
})
test('学生刷新、离线重连、双标签冲突处理、回执与移动答题卡',async({page,request,context},info)=>{
 const {student,password}=await prepare(request)
 await login(page,student,password)
 await start(page)
 await page.getByText('String',{exact:true}).click()
 await click(page,'标记本题')
 await expect(page.locator('.sync')).toContainText('本题已保存')
 await page.screenshot({path:info.outputPath('attempt.png')})
 await page.reload()
 await expect(page.locator('.option.on')).toContainText('String')
 await expect(page.getByRole('button',{name:'已标记',exact:true})).toBeVisible()
 await page.keyboard.press('ArrowRight')
 await expect(page.locator('.stem')).toContainText('基本数据')
 await context.setOffline(true)
 await expect(page.locator('.sync')).toContainText('离线')
 await page.getByText('boolean',{exact:true}).click()
 await page.getByText('float',{exact:true}).click()
 await click(page,'下一题')
 await page.getByLabel('作答内容').fill('类是实例的模板。')
 await expect(page.locator('.sync')).toContainText('2 题待同步')
 await context.setOffline(false)
 await expect(page.locator('.sync')).toContainText('本题已保存',{timeout:12000})
 await page.reload()
 await expect(page.getByLabel('作答内容')).toHaveValue('类是实例的模板。')
 const [other]=await Promise.all([page.waitForEvent('popup'),page.evaluate(()=>{window.open(location.href,'_blank')})])
 await expect(other.getByLabel('作答内容')).toHaveValue('类是实例的模板。')
 await other.getByLabel('作答内容').fill('窗口二修改。')
 await expect(other.locator('.sync')).toContainText('本题已保存')
 await page.bringToFront()
 await page.getByLabel('作答内容').fill('窗口一修订。')
 await expect(page.getByText('本题发生版本冲突')).toBeVisible()
 await expect(page.locator('.diff').last()).toContainText('窗口二修改')
 await click(page,'保留此窗口答案')
 await expect(page.locator('.sync')).toContainText('本题已保存')
 await other.close()
 await page.setViewportSize({width:375,height:812})
 await expect(page.locator('body')).toHaveJSProperty('scrollWidth',375)
 await click(page,'答题卡')
 await expect(page.locator('.card')).toBeVisible()
 await page.screenshot({path:info.outputPath('attempt-mobile.png')})
 await page.getByRole('button',{name:/第2题，已答/}).click()
 await expect(page.locator('.option.on')).toHaveCount(2)
 await click(page,'答题卡')
 await click(page,'交卷')
 await expect(page.getByRole('dialog')).toContainText('还有 1 题未作答')
 await click(page,'确认交卷')
 await expect(page.getByRole('heading',{name:'交卷成功'})).toBeVisible()
 const receipt=await page.locator('.receipt dd').last().innerText()
 expect(receipt).toMatch(/^[a-f0-9-]{36}$/)
 await page.reload()
 await expect(page.locator('.receipt')).toContainText(receipt)
 expect(await page.evaluate(()=>Object.keys(sessionStorage).some(k=>k.startsWith('ie:attempt:')))).toBe(false)
})
test('新设备二次验证接管，原设备只读，到点结算',async({page,request,browser,baseURL})=>{
 const {student,password}=await prepare(request,false,26)
 await login(page,student,password)
 await start(page)
 const device=await browser.newContext({baseURL})
 try{
  const second=await device.newPage()
  await login(second,student,password)
  await click(second,'查看须知')
  await click(second,'继续作答')
  await expect(second.locator('.sync')).toContainText('只读模式')
  await click(second,'验证并接管')
  await second.locator('.el-message-box input').fill(password)
  await click(second,'确定')
  await expect(second.locator('.sync')).toContainText('本题尚未作答')
  await second.getByText('String',{exact:true}).click()
  await expect(second.locator('.sync')).toContainText('本题已保存')
  await page.reload()
  await expect(page.locator('.sync')).toContainText('只读模式')
  await expect(second.getByText('到时收卷',{exact:true})).toBeVisible({timeout:35000})
  await expect(second.locator('.receipt dd').first()).toContainText('1 题')
 }finally{await device.close()}
})
