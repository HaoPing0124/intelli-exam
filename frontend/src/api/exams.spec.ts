import {describe,it,expect} from 'vitest'
import {atZone,localInput,when,duration,sameAnswer,filled,canJoin,type StudentExam} from './exams'

describe('课程时区与考场显示',()=>{
 it('跨日 UTC 和课程时钟可双向转换',()=>{
  expect(atZone('2026-12-18T00:20','Asia/Shanghai')).toBe('2026-12-17T16:20:00.000Z')
  expect(localInput('2026-12-17T16:20:00Z','Asia/Shanghai')).toBe('2026-12-18T00:20:00')
  expect(when('2026-12-17T16:20:01Z','Asia/Shanghai')).toBe('2026-12-18 00:20:01')
 })
 it('拒绝不存在和重复的夏令时时刻',()=>{
  expect(()=>atZone('2026-03-08T02:10','America/New_York')).toThrow()
  expect(()=>atZone('2026-11-01T01:10','America/New_York')).toThrow()
  expect(()=>atZone('','Asia/Shanghai')).toThrow()
 })
 it('计时向上取整至秒，过期不显示负数',()=>{
  expect(duration(61*60*1000+1)).toBe('01:01:01')
  expect(duration(-80)).toBe('00:00:00')
 })
 it('首次入场检查迟到，已入场不影响继续作答',()=>{
  const row={status:'ACTIVE',startsAt:'2026-12-18T01:00:00Z',serverTime:'2026-12-18T01:10:00Z',lateMinutes:10,attemptsUsed:0,maxAttempts:1,candidateStatus:'NOT_ENTERED'} as StudentExam
  expect(canJoin(row)).toBe(false)
  expect(canJoin({...row,candidateStatus:'IN_PROGRESS',attemptsUsed:1})).toBe(true)
  expect(canJoin({...row,lateMinutes:null})).toBe(true)
  expect(canJoin({...row,lateMinutes:null,status:'CANCELLED'})).toBe(false)
 })
})
describe('答案差异',()=>{
 const a={freeText:'',selectedOptionIds:['opt_1','opt_2'],marked:true}
 it('不因多选顺序制造冲突，但保留标记差异',()=>{
  expect(sameAnswer(a,{...a,selectedOptionIds:['opt_2','opt_1']})).toBe(true)
  expect(sameAnswer(a,{...a,marked:false})).toBe(false)
 })
 it('仅标记、仅空白文字不算已作答',()=>{
  expect(filled(a)).toBe(true)
  expect(filled({freeText:'   ',selectedOptionIds:[],marked:true})).toBe(false)
 })
})
