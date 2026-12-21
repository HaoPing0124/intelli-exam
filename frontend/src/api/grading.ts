import type {PublicItem,Criterion,Kind} from './questions'
import type {candidateStates,examStates,reasons} from './exams'

export type GradingExam={
 id:string
 title:string
 status:keyof typeof examStates
 endsAt:string
 candidateCount:number
 attempts:number
 manual:number
 graded:number
 absent:number
 fullScore:number
 passScore:number
 resultsVersion:number
 timezone:string
 answersAt:string|null
 scoresAt:string|null
 resultsAt:string|null
 selection:'HIGHEST'|'LAST'
}
export type GradeAttempt={
 id:string;displayName:string;account:string;studentNo:string|null;attemptNo:number;pending:number
 submittedAt:string;status:keyof typeof candidateStates;total:number|null
}
export type GradeQuestion={
 id:string;sortNo:number;sectionTitle:string;stem:string;kind:Kind;pending:number;graded:number;points:number
}
export type GradedItem=PublicItem&{
 itemId:string;attemptId:string;paperQuestionId:string;sortNo:number;status:'GRADED'|'PENDING'
 version:number;score:number|null;commentText:string;originalPoints:number;correct:string[]
 selected:string[];freeText:string;referenceText:string;rubric:Criterion[];explanation:string
 correctionId:string|null;partialCredit:boolean
}
export type ReviewItem=GradedItem & Pick<GradeAttempt,'displayName'|'account'|'studentNo'|'attemptNo'>
export type PersonalResult={
 id:string;examId:string;title:string;courseId:string;courseName:string;timezone:string
 total:number;fullScore:number;passScore:number;version:number;resultsVersion:number
 selection:'HIGHEST'|'LAST';answersVisible:boolean;restricted?:boolean;answersAt:string|null
 finalResult:boolean;items?:GradedItem[];endsAt:string;attemptNo:number;submittedAt:string
 startedAt:string;reason:keyof typeof reasons
}
export type GradeChange={
 version:number;oldScore:number|null;newScore:number;displayName:string;account:string;createdAt:string
 reason:string;commentText:string;correctionId:string|null
}
export type ManualImpact={previewHash:string;published:boolean;before?:number;after?:number;passChanged?:boolean}
export type KeyImpact={previewHash:string;published:boolean;attempts:number;affected:number;raised:number;lowered:number;passChanged:number}

export const reviewPath=(id:string)=>'/grading/exams/'+id
export const closed=(s:GradingExam['status'])=>['ENDED','GRADING','READY','PUBLISHED','ARCHIVED'].includes(s)
export const optionLabel=(i:number)=>String.fromCharCode(65+i)
export const selectionLabel=(s:GradingExam['selection'])=>s==='HIGHEST'?'最高分':'末次成绩'

// 原题分值与卷面分值可能不同。最大余数法将剩余的 0.01 分依次分给小数部分最大的采分点，保证合计。
export function scaledCriteria(rubric:Criterion[],originalPoints:number,points:number){
 const base=Math.round(originalPoints*100),target=Math.round(points*100)
 const rows=rubric.map((r,i)=>{
  const weighted=Math.round(r.points*100)*target
  return {...r,i,cents:Math.floor(weighted/base),rest:weighted%base}
 })
 let remain=target-rows.reduce((s,v)=>s+v.cents,0)
 for(const r of [...rows].sort((a,b)=>b.rest-a.rest||a.i-b.i)){
  if(remain--<=0)break
  r.cents++
 }
 return rows.map(r=>({...r,points:r.cents/100,
   maxDeduction:Math.min(r.cents,Math.round(Math.round((r.maxDeduction||0)*100)*target/base))/100}))
}
