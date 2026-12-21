import { expect,test } from 'vitest'
import {scaledCriteria} from './grading'
test('卷面采分点按最大余数补齐，保留原评分表',()=>{
 const rows=[0,1,2].map(i=>({id:String(i),points:1,label:'步骤'+i,equivalents:'',deduction:'',maxDeduction:1}))
 const result=scaledCriteria(rows,3,4)
 expect(result.map(v=>v.points)).toEqual([1.34,1.33,1.33])
 expect(result.map(v=>v.maxDeduction)).toEqual([1.33,1.33,1.33])
 expect(rows.map(v=>v.points)).toEqual([1,1,1])
})
