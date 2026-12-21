import {randomUUID} from 'node:crypto'
import {expect,type APIRequestContext} from '@playwright/test'
export async function authorize(request:APIRequestContext, account:string,password:string) {
 const login=await request.post('/api/v1/auth/login',{data:{account,password}})
 expect(login.ok()).toBeTruthy()
 return {Authorization:'Bearer '+(await login.json()).data.accessToken}
}
export async function seed(request:APIRequestContext, checkModel = false){
 const headers=await authorize(request,'admin',process.env.BOOTSTRAP_PASSWORD!)
 if(checkModel){
  const response=await request.get('/api/v1/ai/admin/overview',{headers})
  expect(response.ok()).toBeTruthy()
  const providers=(await response.json()).data.providers
  expect(providers, '仅允许无模型或专用本机夹具').toEqual(
   process.env.IE_TEST_MODEL === 'fixture'
    ? [expect.objectContaining({id:'local-fixture',model:'exam-fixture-v1',policy:'isolated-regression'})]
    : [],
  )
 }
 const key=randomUUID().slice(0,8),teacher='tea'+key,student='stu'+key,password=randomUUID()
 const created=await request.post('/api/v1/users/import',{headers,data:{users:[
  {account:teacher,displayName:'林老师',role:'TEACHER',password},
  {account:student,displayName:'陈同学',role:'STUDENT',password}
 ]}})
 expect(created.ok()).toBeTruthy()
 await request.post('/api/v1/auth/logout',{headers})
 return {teacher,student,password}
}
