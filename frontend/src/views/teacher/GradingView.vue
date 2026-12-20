<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {useRoute} from 'vue-router'
import {useAuth} from '../../stores/auth'
import {PhArrowClockwise,PhArrowLeft,PhCaretLeft,PhCaretRight,PhCheck,PhMagnifyingGlass} from '@phosphor-icons/vue'
import {ElMessage} from 'element-plus'
import {get,post,type Page} from '../../api/client'
import {useCourses} from '../../api/courses'
import {when,examStates,candidateStates} from '../../api/exams'
import {type GradeQuestion,type GradeAttempt,type GradingExam,type ReviewItem,reviewPath,selectionLabel,closed} from '../../api/grading'
import {confirmAction,useAction} from '../../api/actions'
import {kinds} from '../../api/questions'
import {priorities,rubricStatus,type RubricAccess} from '../../api/rubric'
import ScopeSlot from '../../components/ScopeSlot.vue'
import GradeEditor from '../../components/GradeEditor.vue'
import PagerNav from '../../components/PagerNav.vue'
const route=useRoute()
const auth=useAuth()
const editor=ref<InstanceType<typeof GradeEditor>>()
const {courseId,choices,loading,failure,refresh}=useCourses(String(route.query.course||''),()=>!!editor.value?.hasDraft)
const exams=ref<Page<GradingExam>>(),examId=ref(''),mode=ref<'people'|'questions'>('people')
const current=computed(()=>exams.value?.items.find(v=>v.id===examId.value))
const {run,busy,error}=useAction()
const people=ref<Page<GradeAttempt>>(),questions=ref<GradeQuestion[]>([]),work=ref<Page<ReviewItem>>()
const selected=ref(''),pending=ref(false),keyword=ref(''),index=ref(0)
const availableQuestions=computed(()=>questions.value.filter(q=>!pending.value||q.pending>0))
const item=computed(()=>work.value?.items[index.value])
const position=computed(()=>!work.value?0:(work.value.page-1)*work.value.size+index.value+1)
const routeBase=computed(()=>reviewPath(examId.value))
const canAdvise=computed(()=>auth.has('ai.teach')&&auth.has('grading.manage')&&
  !!current.value&&['ENDED','GRADING'].includes(current.value.status))
const access=ref<RubricAccess>('checking')
const pendingIds=computed(()=>work.value?.items.filter(i=>i.kind==='SHORT'&&i.status==='PENDING').map(i=>i.itemId)??[])
const sorting=ref(false)
const recheck=ref(0)
watch([examId,canAdvise,recheck],async ([exam,allowed],_,onCleanup)=>{
 let active=true
 onCleanup(()=>{active=false})
 access.value='checking'
 if(!exam||!allowed)return
 try{
  const status=await rubricStatus(exam)
  if(active)access.value=status.available?'available':'offline'
 }catch{
  if(active)access.value='error'
 }
})
async function prioritize(){
 const page=work.value
 if(!page||sorting.value||!item.value)return
 sorting.value=true
 try{
  const ranked=await priorities(examId.value,pendingIds.value)
  if(work.value!==page||!item.value)return
  if(!ranked.length){ElMessage.info('本页暂无已请求建议的待评题');return}
  const active=item.value.itemId
  const order=new Map(ranked.map((id,i)=>[id,i]))
  page.items.sort((a,b)=>(order.get(a.itemId)??ranked.length)-(order.get(b.itemId)??ranked.length))
  index.value=page.items.findIndex(i=>i.itemId===active)
  ElMessage.success('已将需复核的题目排在本页前面，保留当前作答')
 }catch{
  if(work.value===page)ElMessage.warning('未能获取复核优先级，已保留原顺序')
 }finally{sorting.value=false}
}
async function list(page=1){
 if(!courseId.value)return
 exams.value=await get('/grading',{courseId:courseId.value,page})
}
// 考试列表的阅卷链接可能指向较早的场次。仅在当前教师可见的课程页中定位。
let requested=typeof route.query.exam==='string'&&/^\d{1,19}$/.test(route.query.exam)?route.query.exam:''
watch(courseId,()=>{
 examId.value='';exams.value=undefined
 void run(async()=>{
  const target=requested
  requested=''
  await list()
  if(!target||!exams.value)return
  const count=Math.ceil(exams.value.total/exams.value.size)
  for(let page=1;page<=count;page++){
   if(page>1)await list(page)
   const found=exams.value.items.find(e=>e.id===target)
   if(found){
    if(closed(found.status))await enterDesk(found)
    return
   }
  }
  if(count>1)await list()
 })
})
async function loadAnswers(page=1,idx=0){
 const id=selected.value
 work.value=undefined
 if(!id)return
 const filter=mode.value==='people'?{attemptId:id}:{paperQuestionId:id}
 const data=await get<Page<ReviewItem>>(routeBase.value+'/items',{...filter,onlyPending:pending.value,page,size:12})
 if(!data.items.length&&data.total&&page>1)return loadAnswers(Math.ceil(data.total/data.size),0)
 work.value=data;index.value=Math.max(0,Math.min(idx,data.items.length-1))
}
async function queue(page=1,preserve=false){
 let next:string
 if(mode.value==='people'){
  const data=await get<Page<GradeAttempt>>(routeBase.value+'/attempts',{onlyPending:pending.value,q:keyword.value,page})
  if(!data.items.length&&data.total&&page>1)return queue(Math.ceil(data.total/data.size),preserve)
  people.value=data
  next=(preserve&&data.items.find(a=>a.id===selected.value)?.id)||data.items[0]?.id||''
 }else{
  questions.value=await get<GradeQuestion[]>(routeBase.value+'/questions')
  const list=availableQuestions.value
  next=(preserve&&list.find(q=>q.id===selected.value)?.id)||list[0]?.id||''
 }
 const keep=next===selected.value&&preserve
 selected.value=next
 await loadAnswers(keep?work.value?.page:1,keep?index.value:0)
}
async function enterDesk(e:GradingExam){
  examId.value=e.id;pending.value=e.manual>0;mode.value='people';keyword.value='';selected.value='';work.value=undefined
  await queue()
}
function open(e:GradingExam){return run(()=>enterDesk(e))}
function changeMode(m:'people'|'questions'){
 return run(async()=>{
  mode.value=m;selected.value='';work.value=undefined;keyword.value=''
  await queue()
 })
}
function choose(id:string){return run(async()=>{selected.value=id;await loadAnswers()})}
function move(delta:number){
 if(!work.value)return
 const next=index.value+delta
 if(next<0)return run(()=>loadAnswers(work.value!.page-1,work.value!.size-1))
 if(next>=work.value.items.length)return run(()=>loadAnswers(work.value!.page+1))
 index.value=next
}
async function refreshDesk(){
 recheck.value++
 await list(exams.value?.page)
 if(current.value)await queue(mode.value==='people'?people.value?.page:1,true)
}
function saved(){
 ElMessage.success('已记录本次评分并核对总分')
 return run(refreshDesk)
}
async function release(){
 const e=current.value!
 const text='将向本场 '+e.candidateCount+' 名考生发送通知。成绩'+(e.scoresAt?'最早在 '+when(e.scoresAt,e.timezone)+' 可见':'公布后立即可见')+'，'+(e.answersAt?'答案最早在 '+when(e.answersAt,e.timezone)+' 开放。':'不开放答案。')
 if(!await confirmAction(text,'公布「'+e.title+'」成绩','确认公布'))return
 await run(async()=>{await post('/exams/'+e.id+'/publish-scores',{resultsVersion:e.resultsVersion});await refreshDesk()},'成绩已公布')
}
async function archive(){
 const e=current.value!
 if(!await confirmAction('归档后保留成绩和历史，停止改分与更正。','归档「'+e.title+'」','确认归档'))return
 await run(async()=>{await post('/exams/'+e.id+'/archive',{resultsVersion:e.resultsVersion});await refreshDesk()},'已归档')
}
</script>
<template>
 <div class="stack">
  <div v-if="error||failure" role="alert" class="alert error">{{error||failure}} <button class="link" @click="failure?refresh():run(refreshDesk)">重试</button></div>
  <template v-if="!current">
   <div class="heading">
    <div><h1>阅卷工作台</h1><p>收卷后核对自动评分，逐份签认简答题。</p></div>
    <ScopeSlot><div class="ie-scope-bar">
     <select v-model="courseId" :disabled="busy" aria-label="选择课程">
      <option v-for="c in choices" :key="c.id" :value="c.id">{{c.name}} · {{c.term||c.code}}</option>
     </select>
     <button class="btn" :disabled="busy" @click="run(()=>list(exams?.page))"><PhArrowClockwise/>刷新进度</button>
    </div></ScopeSlot>
   </div>
   <section class="sheet">
    <div v-if="!exams?.total" class="empty">{{busy||loading?'正在加载场次…':courseId?'这门课程暂无已发布考试':'请先创建课程'}}</div>
    <div v-else class="scroll"><table class="data">
     <thead><tr><th>考试名称</th><th>场次状态</th><th>阅卷进度</th><th>待人工</th><th>缺考</th><th>操作</th></tr></thead>
     <tbody>
      <tr v-for="e in exams.items" :key="e.id">
       <td><strong>{{e.title}}</strong><small>{{when(e.endsAt,e.timezone)}} 结束</small></td>
       <td><span class="tag" :class="{neutral:!closed(e.status),warn:e.status==='GRADING'}">{{examStates[e.status]}}</span></td>
       <td><strong>{{e.graded}} / {{e.attempts}} 份</strong><progress :max="e.attempts||1" :value="e.graded"/></td>
       <td>{{e.manual}} 份</td><td>{{closed(e.status)?e.absent+' 人':'—'}}</td>
       <td><button v-if="closed(e.status)" class="link" :disabled="busy" @click="open(e)">{{e.manual?'继续阅卷':e.status==='READY'?'核对与公布':'查看试卷'}}</button><small v-else>等待收卷</small></td>
      </tr>
     </tbody>
    </table></div>
    <PagerNav :page="exams" @change="p=>run(()=>list(p))"/>
   </section>
  </template>
  <template v-else>
   <ScopeSlot><div class="ie-scope-bar">
    <button class="link" :disabled="busy" @click="examId=''"><PhArrowLeft/> 返回阅卷工作台</button>
    <div class="actions">
     <button class="btn" @click="run(refreshDesk)" :disabled="busy"><PhArrowClockwise/>刷新进度</button>
     <RouterLink v-if="auth.has('score.analyze')" class="btn" :to="{path:'/teach/results',query:{exam:current.id,course:courseId}}">成绩分析</RouterLink>
     <button v-if="current.status==='PUBLISHED'" class="btn" @click="archive" :disabled="busy">归档考试</button>
     <button v-if="!['PUBLISHED','ARCHIVED'].includes(current.status)" class="btn primary" :disabled="busy||current.graded!==current.attempts" @click="release"><PhCheck/>公布成绩</button>
    </div>
   </div></ScopeSlot>
   <section class="panel cover">
    <div><div class="row"><h1>{{current.title}}</h1><span class="tag">{{examStates[current.status]}}</span></div>
    <p>满分 {{current.fullScore}} 分 · 及格线 {{current.passScore}} 分 · 取{{selectionLabel(current.selection)}} · 缺考 {{current.absent}} 人</p></div>
    <div class="compact"><strong>已评 {{current.graded}} / {{current.attempts}} 份</strong><progress :max="current.attempts||1" :value="current.graded"/></div>
   </section>
   <div v-if="current.graded+current.manual<current.attempts" class="alert warn">系统仍在计算客观题得分，稍后请刷新进度。</div>
   <div class="review-layout">
    <aside class="panel stack">
     <div class="segment"><button :class="{chosen:mode==='people'}" @click="changeMode('people')" :disabled="busy">按考生</button>
      <button :class="{chosen:mode==='questions'}" @click="changeMode('questions')" :disabled="busy">按题目</button></div>
     <form v-if="mode==='people'" class="searchbox" @submit.prevent="run(()=>queue())">
      <input type="search" v-model.trim="keyword" aria-label="搜索考生" placeholder="姓名、学号或账号">
      <button class="icon" aria-label="搜索" :disabled="busy"><PhMagnifyingGlass/></button>
     </form>
     <label class="check"><input type="checkbox" v-model="pending" :disabled="busy" @change="run(()=>queue())">只看待人工评分</label>
     <div class="pick-list" v-if="mode==='people'">
      <button v-for="p in people?.items" :key="p.id" :disabled="busy" :class="{picked:selected===p.id}" @click="choose(p.id)">
       <span><strong>{{p.displayName}} · 第 {{p.attemptNo}} 次</strong><small>{{p.studentNo||p.account}}</small></span>
       <span class="tag" :class="{warn:p.pending>0}">{{p.pending?'待评 '+p.pending:p.total!==null?p.total+' 分':candidateStates[p.status]}}</span>
      </button>
     </div>
     <div v-else class="pick-list">
      <button v-for="q in availableQuestions" :key="q.id" :disabled="busy" :class="{picked:selected===q.id}" @click="choose(q.id)">
       <span><strong>{{q.sectionTitle}} · {{q.sortNo}}</strong><small>{{kinds[q.kind]}} · {{q.points}} 分</small></span>
       <span class="tag" :class="{warn:q.pending>0}">{{q.pending?'待评 '+q.pending:'已评 '+q.graded}}</span>
      </button>
     </div>
     <PagerNav v-if="mode==='people'" :page="people" @change="p=>run(()=>queue(p))"/>
    </aside>
    <main class="stack">
     <div v-if="!item" class="panel empty">{{busy?'正在调取答卷…':pending?'当前没有待人工评分的题目。取消筛选可查看全部答卷。':'暂无可查阅作答'}}</div>
     <template v-else>
      <div class="bar switch">
       <button class="btn" :disabled="busy||position<=1" @click="move(-1)"><PhCaretLeft/>{{mode==='people'?'上一题':'上一份'}}</button>
       <span>{{mode==='people'?'当前考生':'当前卷题'}} · {{position}} / {{work?.total}}</span>
       <button class="btn" :disabled="busy||position>=(work?.total||0)" @click="move(1)">{{mode==='people'?'下一题':'下一份'}}<PhCaretRight/></button>
      </div>
      <div v-if="canAdvise&&access==='available'&&pendingIds.length>1" class="actions">
       <button class="link" :disabled="busy||sorting" @click="prioritize">本页按复核优先级排序</button>
      </div>
      <GradeEditor ref="editor" :rubric-access="canAdvise?access:undefined" :key="item.itemId+':'+item.version" :exam="current" :item="item" @saved="saved"/>
     </template>
    </main>
   </div>
  </template>
 </div>
</template>
<style scoped>
.cover{display:flex;align-items:center;gap:18px;flex-wrap:wrap;justify-content:space-between;background:#113553;color:white}
.cover .tag{background:#ccf3e8;color:#125343}.cover p{margin-top:8px;font-size:14px;color:#cce0ef}
.cover h1{font-size:23px;overflow-wrap:anywhere}.compact{width:min(220px,100%)}
progress{display:block;width:100%;height:7px;border:none;accent-color:#059686;margin-top:8px}
.cover progress{accent-color:#7cdac8}
.review-layout{display:grid;grid-template-columns:minmax(270px,0.43fr) minmax(0,1fr);gap:22px;align-items:start}
aside{padding:16px;position:sticky;top:88px;gap:10px}
.segment button{flex:1}.searchbox{display:grid;grid-template-columns:minmax(0,1fr) auto;align-items:center;gap:6px}
.pick-list{max-height:50vh;overflow:auto;display:grid;gap:3px}
.pick-list button{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:12px 10px;text-align:left;font-size:14px;border-radius:10px}
.pick-list small{display:block;color:var(--muted);font-size:12px}
.pick-list button:hover{background:#f2f6f8}.pick-list button.picked{background:#e4f4f0;color:#075b54}
.switch{margin:0;font-size:14px}.switch span{color:var(--muted)}
@media(max-width:960px){.review-layout{grid-template-columns:1fr}aside{position:static}.pick-list{max-height:180px}}
</style>
