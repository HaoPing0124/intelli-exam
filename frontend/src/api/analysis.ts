import type { Kind, Level, Option, Criterion } from './questions'
export const bands=['低于 60%','60–70%','70–80%','80–90%','90–100%']
export function pct(v?:number|null){return v==null?'暂无数据':v+'%'}
export function spent(seconds?:number|null){
 if(seconds==null)return '—'
 const hours=Math.floor(seconds/3600)
 const minute=Math.floor(seconds/60)%60
 return (hours?hours+' 时 ':'')+(minute?minute+' 分 ':'')+seconds%60+' 秒'
}
export type Summary={
 eligible:number;participants:number;absent:number;pending:number;passed:number;excellent:number
 minimum:number|null;maximum:number|null;mean:number|null;median:number|null;standardDeviation:number|null
 passRate:number|null;excellentRate:number|null;meanSeconds:number|null;distribution:number[]
}
export type Rate={id:string;label:string;earned:number;possible:number;rate:number|null;questions:number}
export type Report={
 examId:string;title:string;courseId:string;resultsVersion:number;generatedAt:string;fullScore:number;passScore:number;selection:string
 summary:Summary;groupSize:number;classrooms:{classId:string;className:string;summary:Summary}[]
 items:{id:string;kind:Kind;points:number;sectionTitle:string;sortNo:number;stem:string;fullCount:number;fullRate:number|null;earned:number;rate:number|null;discrimination:number|null}[]
 kinds:Rate[];knowledge:Rate[]
}
export type Personal={id:string;courseId:string;courseName:string;title:string;endsAt:string;fullScore:number;passScore:number;total:number;rate:number;resultsVersion:number}
export type Candidate={id:string;account:string;studentNo?:string;displayName:string;classes:string;attemptNo:number|null;attemptsUsed:number;total:number|null;seconds:number|null;status:string}
export type Wrong={id:string;courseId:string;courseName:string;examId:string;examTitle:string;endsAt:string;kind:Kind;difficulty:Level;stem:string;
 score:number;points:number;dueAt:string|null;due:boolean|null;reviewStage:number;note:string;version:number;mastered:boolean;occurrences?:number;itemId:string;resultsVersion:number}
export type Filters={courses:{courseId:string;name:string}[];points:{courseId:string;pointId:string;pointPath:string}[];total:number;mastered:number;due:number}
export type RecordInfo={id:string;practicedAt:string;score:number|null;points:number;selfRated:boolean}
export type WrongDetail=Wrong & {tags:{pointId:string;pointPath:string}[];options:Option[];fileIds:string[];history:RecordInfo[]}
export type Feedback={correct:string[];partialCredit:boolean;explanation:string;referenceText:string;rubric:Criterion[];originalSelected:string[];freeText:string|null;commentText:string|null;correctionId:string|null}
export type Practice=RecordInfo & {feedback:Feedback;progress:Wrong}
export function selectedLabels(options:Option[],ids:string[]){
 return options.flatMap((o,i)=>ids.includes(o.id)?[String.fromCharCode(65+i)+'. '+o.content]:[]).join('、')
}

export const reviewStates = {
 ALL: '全部错题',
 ACTIVE: '未掌握',
 DUE: '到期复习',
 MASTERED: '已掌握',
}
export type ReviewState = keyof typeof reviewStates
export const wrongPath = '/wrong-questions'
export type PracticeAnswer = {
 itemId: string
 resultsVersion: number
 requestKey: string
 selectedOptionIds: string[]
 freeText: string
}
