<script setup lang="ts">
import { computed,ref,watch,defineAsyncComponent } from 'vue'
import { useRoute } from 'vue-router'
import { PhDownloadSimple,PhArrowClockwise,PhMagnifyingGlass } from '@phosphor-icons/vue'
import { type Page,get } from '../../api/client'
import { describeError,useAction,formatTime } from '../../api/actions'
import { useCourses } from '../../api/courses'
import { kinds,type Kind,download } from '../../api/questions'
import { type Report,type Candidate,pct,spent,bands } from '../../api/analysis'
import PagerNav from '../../components/PagerNav.vue'
import { learningReportApi, type AiLearningReportResponse } from '../../api/ai'
const MetricPlot=defineAsyncComponent(()=>import('../../components/MetricPlot.vue'))
const route=useRoute()
const {choices,courseId,course,loading,failure,refresh}=useCourses(String(route.query.course||''))
type Exam={id:string;title:string;endsAt:string}
const exams=ref<Exam[]>([]),examId=ref(''),query=ref('')
const report=ref<Report>(),roster=ref<Page<Candidate>>(),loadingReport=ref(false),loadingExams=ref(false)
const error=ref(''),listError=ref(''),aiBusy=ref(false),aiError=ref(''),aiReport=ref<AiLearningReportResponse|null>(null)
const {run,busy}=useAction()
const s=computed(()=>report.value?.summary)
const byPoint=computed(()=>report.value?.knowledge.slice().sort((a,b)=>(a.rate??0)-(b.rate??0))||[])
const tabs={questions:'试题表现',classes:'班级对比',students:'考生明细'}
const tab=ref<keyof typeof tabs>('questions')
let generation=0,studentGeneration=0
async function loadExams(){
 const n=++generation
 exams.value=[];examId.value='';report.value=undefined;error.value=''
 if(!courseId.value)return
 loadingExams.value=true
 try{
  const list:Exam[]=[]
  for(let i=1;;i++){
   const result=await get<Page<Exam>>('/statistics/exams',{courseId:courseId.value,page:i,size:100})
   if(n!==generation)return
   list.push(...result.items)
   if(list.length>=result.total||!result.items.length)break
  }
  exams.value=list
  examId.value=list.find(x=>x.id===route.query.exam)?.id||list[0]?.id||''
 }catch(e){if(n===generation)error.value=describeError(e)}
 finally{if(n===generation)loadingExams.value=false}
}
async function loadReport(){
 if(!examId.value)return
 const n=++generation
 studentGeneration++;loadingReport.value=true;report.value=undefined;roster.value=undefined
 error.value='';listError.value='';query.value='';aiReport.value=null;aiError.value=''
 try{
  const result=await get<Report>('/statistics',{examId:examId.value})
  if(n!==generation)return
  report.value=result
  if(tab.value==='students')await students()
 }catch(e){if(n===generation)error.value=describeError(e)}
 finally{if(n===generation)loadingReport.value=false}
}
async function students(page=1){
 if(!examId.value)return
 const n=++studentGeneration;listError.value=''
 try{
  const result=await get<Page<Candidate>>('/statistics/roster',{examId:examId.value,page,q:query.value})
  if(n===studentGeneration)roster.value=result
 }catch(e){if(n===studentGeneration)listError.value=describeError(e)}
}
watch(courseId,loadExams)
watch(examId,loadReport)
watch(tab,v=>{if(v==='students'&&!roster.value)students()})
async function loadAiReport(refresh=false){
 if(!examId.value)return
 aiBusy.value=true;aiError.value=''
 try{aiReport.value=await learningReportApi.teacher(examId.value,refresh)}
 catch(e){aiError.value=describeError(e)}
 finally{aiBusy.value=false}
}
function exportScores(){
 return run(()=>download('/scores/export?examId='+examId.value,'考试成绩_'+examId.value+'.xlsx'))
}
</script>
<template>
 <div class="stack analysis">
 <div class="bar"><div><h1>成绩分析</h1><p>每位考生取一次最终成绩。缺考和待结算单独列出。</p></div>
 <div class="actions">
 <button class="btn" :disabled="loadingReport||loadingExams" @click="failure?refresh():loadExams()"><PhArrowClockwise/>刷新</button>
 <button class="btn primary" :disabled="!report||busy" @click="exportScores"><PhDownloadSimple/>导出成绩</button>
 </div></div>
 <div class="row context">
  <select aria-label="课程" v-model="courseId"><option v-for="c in choices" :key="c.id" :value="c.id">{{c.name}} · {{c.term||c.code}}</option></select>
  <select aria-label="考试" v-model="examId" :disabled="!exams.length">
   <option v-if="!exams.length" value="">暂无已结束的考试</option>
   <option v-for="e in exams" :key="e.id" :value="e.id">{{e.title}} · {{formatTime(e.endsAt,course?.timezone)}}</option>
  </select>
  <template v-if="report">
   <span class="tag" :class="{warn:!report.resultsVersion}">{{report.resultsVersion?'公布版 v'+report.resultsVersion:'临时统计'}}</span>
   <small class="muted">{{report.selection==='LAST'?'末次':'最高'}}取分 · 满分 {{report.fullScore}} · 及格线 {{report.passScore}}</small>
  </template>
 </div>
 <div v-if="failure||error" class="alert error" role="alert">{{failure||error}}</div>
 <div v-else-if="loading||loadingExams||loadingReport" class="panel empty" role="status">正在核对成绩…</div>
 <div v-else-if="!report||!s" class="panel empty">{{courseId?'考试结束后会在这里显示统计结果':'当前没有可分析的课程'}}</div>
 <template v-else>
  <section class="panel overview">
   <div><small>有效参考 / 应考</small><strong>{{s.participants}} <span>/ {{s.eligible}}</span></strong><p>缺考 {{s.absent}} 人 · 待结算 {{s.pending}} 人</p></div>
   <template v-if="s.participants">
   <div><small>平均分</small><strong>{{s.mean}}</strong><p>中位数 {{s.median}} · 标准差 {{s.standardDeviation}}</p></div>
   <div><small>及格率</small><strong>{{pct(s.passRate)}}</strong><p>及格 {{s.passed}} 人 · 未及格 {{s.participants-s.passed}} 人</p></div>
   <div><small>优秀率</small><strong>{{pct(s.excellentRate)}}</strong><p>达到满分的 90% 共 {{s.excellent}} 人</p></div>
   </template>
   <div v-else class="none">暂无数据，尚无有效成绩</div>
  </section>
  <div v-if="s.participants" class="grid two charts">
   <section class="panel">
    <div class="bar"><h2>分数分布</h2><small class="muted">最高 {{s.maximum}} 分 · 最低 {{s.minimum}} 分</small></div>
    <MetricPlot :labels="bands" :values="s.distribution"/>
    <div class="bar meta"><small>按满分比例分段，边界归入较高分段</small><small>平均用时 {{spent(s.meanSeconds)}}</small></div>
   </section>
   <section class="panel stack">
    <div class="bar"><h2>得分率</h2><small class="muted">实得分 / 应得分</small></div>
    <div class="rate-list">
    <h3>知识点</h3>
    <p v-if="!byPoint.length" class="muted">该试卷没有绑定知识点</p>
    <div v-for="m in byPoint" :key="m.id" class="rate">
     <span>{{m.label}} <small>· {{m.questions}} 题</small></span><small>{{m.earned}} / {{m.possible}}</small><b>{{pct(m.rate)}}</b>
     <meter :min="0" :max="100" :value="m.rate||0" :aria-label="m.label"></meter>
    </div>
    <h3>题型</h3>
    <div v-for="m in report.kinds" :key="m.id" class="rate">
     <span>{{kinds[m.id as Kind]}} <small>· {{m.questions}} 题</small></span><small>{{m.earned}} / {{m.possible}}</small><b>{{pct(m.rate)}}</b>
     <meter :min="0" :max="100" :value="m.rate||0" :aria-label="kinds[m.id as Kind]"></meter>
    </div>
    </div>
    <small class="muted">一道题可归入多个知识点，各标签单独计算。</small>
   </section>
  </div>
  <section class="panel stack ai-report">
   <div class="bar">
    <div><h2>AI 学情分析报告</h2><small class="muted">基于上方授权统计指标生成，所有数值由后端注入；AI 不可用时图表仍正常展示。</small></div>
    <div class="actions">
     <button class="btn" :disabled="aiBusy||!examId" @click="loadAiReport(false)">{{aiBusy?'生成中…':'生成 AI 报告'}}</button>
     <button v-if="aiReport" class="btn" :disabled="aiBusy" @click="loadAiReport(true)">刷新</button>
    </div>
   </div>
   <div v-if="aiError" class="alert error" role="alert">{{aiError}}</div>
   <div v-if="aiReport" class="stack">
    <div class="bar"><strong>{{aiReport.report.headline}}</strong>
     <span class="tag" :class="{warn:aiReport.insufficientSample}">{{aiReport.insufficientSample?'样本量不足（仅供参考）':(aiReport.cached?'命中缓存':'实时生成')}} · {{aiReport.model}}</span>
    </div>
    <p>{{aiReport.report.overview}}</p>
    <div v-for="(f,i) in aiReport.report.findings" :key="i" class="ai-finding">
     <strong>{{f.title}}</strong>
     <p>{{f.detail}}</p>
    </div>
    <ol v-if="aiReport.report.recommendations?.length" class="ai-recs">
     <li v-for="(rec,i) in aiReport.report.recommendations" :key="i">{{rec}}</li>
    </ol>
   </div>
  </section>
  <section class="sheet">
   <div class="bar"><div class="segment"><button v-for="(label,k) in tabs" :key="k" :class="{chosen:tab===k}" @click="tab=k">{{label}}</button></div>
   <form v-if="tab==='students'" class="actions" @submit.prevent="students()"><input type="search" v-model.trim="query" aria-label="搜索考生" placeholder="姓名、学号或账号"><button class="btn"><PhMagnifyingGlass/>查询</button></form>
   </div>
   <template v-if="tab==='questions'">
    <p class="caption">满分率按所有有效参考人数计算，未答计零。{{ report.groupSize?'区分度取总分前后 27% 的得分率之差，各 '+report.groupSize+' 人。同分按资格编号升序，组人数向下取整且至少一人。':'样本不足或所有人同分，暂不计算区分度。'}}</p>
    <div class="scroll"><table class="data"><thead><tr><th>试题</th><th>题型</th><th>分值</th><th>满分人数</th><th>满分率</th><th>得分率</th><th>区分度</th></tr></thead>
    <tbody><tr v-for="item in report.items" :key="item.id">
     <td class="stem">{{item.stem}}<small>{{item.sectionTitle}} · 第 {{item.sortNo}} 题</small></td><td>{{kinds[item.kind]}}</td><td>{{item.points}}</td>
     <td>{{item.fullCount}}</td><td>{{pct(item.fullRate)}}</td><td>{{pct(item.rate)}}</td><td>{{item.discrimination??'—'}}</td>
    </tr></tbody></table></div>
   </template>
   <template v-else-if="tab==='classes'">
    <p class="caption">跨班考生计入各自所属班级，全场按考生去重。</p>
    <div class="scroll"><table class="data"><thead><tr><th>班级</th><th>有效参考 / 应考</th><th>缺考</th><th>待结算</th><th>平均分</th><th>及格率</th><th>优秀率</th><th>平均用时</th></tr></thead>
    <tbody><tr v-for="r in report.classrooms" :key="r.classId"><td>{{r.className}}</td><td>{{r.summary.participants}} / {{r.summary.eligible}}</td><td>{{r.summary.absent}}</td><td>{{r.summary.pending}}</td>
     <td>{{r.summary.mean??'—'}}</td><td>{{pct(r.summary.passRate)}}</td><td>{{pct(r.summary.excellentRate)}}</td><td>{{spent(r.summary.meanSeconds)}}</td></tr></tbody></table></div>
   </template>
   <template v-else>
    <div class="alert error" v-if="listError">{{listError}}</div>
    <div class="empty" v-else-if="!roster?.items.length">{{roster?'没有符合条件的考生':'正在加载名单…'}}</div>
    <div v-else class="scroll"><table class="data"><thead><tr><th>姓名</th><th>班级</th><th>选取作答</th><th>用时</th><th>最终分数</th><th>结果</th></tr></thead>
    <tbody><tr v-for="r in roster.items" :key="r.id"><td>{{r.displayName}}<small>{{r.studentNo||r.account}}</small></td><td>{{r.classes}}</td>
    <td>{{r.attemptNo?'第 '+r.attemptNo+' / '+r.attemptsUsed+' 次':'—'}}</td><td>{{spent(r.seconds)}}</td><td>{{r.total??'—'}}</td>
    <td><span class="tag" :class="{neutral:r.total==null,warn:r.total!=null&&r.total<report.passScore}">{{r.total==null?(r.status==='ABSENT'?'缺考':'待结算'):r.total>=report.passScore?'及格':'未及格'}}</span></td></tr></tbody></table></div>
    <PagerNav :page="roster" @change="students"/>
   </template>
  </section>
 </template>
 </div>
</template>
<style scoped>
.analysis{font-variant-numeric:tabular-nums}.analysis>.bar,.charts .bar{margin:0}.context select{max-width:min(100%,345px)!important}.overview{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));padding:24px 0}
.overview>div{padding:0 clamp(14px,2vw,35px)}.overview>div+div{border-left:1px solid var(--line)}
.overview strong{display:block;font-size:clamp(24px,2.3vw,34px);margin:4px 0}.overview strong span{font-size:18px;color:var(--muted);font-weight:500}
.overview p,.overview small,.caption,.meta,.rate small{font-size:13px;color:var(--muted)}.none{grid-column:span 3;align-self:center}
.meta{border-top:1px solid var(--line);padding-top:14px}.charts>section:first-child{display:flex;flex-direction:column;justify-content:space-between;gap:18px}
.rate-list{max-height:235px;overflow:auto;padding-right:6px}.rate-list h3{font-size:13px;color:var(--muted)}
.rate{display:grid;grid-template-columns:minmax(0,1fr) auto 74px;gap:4px 12px;align-items:baseline;font-size:14px;margin:9px 0 16px}
.rate span{overflow-wrap:anywhere}.rate b{text-align:right}meter{width:100%;height:10px;grid-column:1/-1;border:0}meter::-webkit-meter-bar{background:#e6eef2;border:0}meter::-webkit-meter-optimum-value{background:var(--accent);border-radius:4px}meter::-moz-meter-bar{background:var(--accent)}
.caption{padding:0 22px 16px}.data .stem{min-width:230px;max-width:460px}
@media(max-width:1120px){.charts{grid-template-columns:1fr}.overview{grid-template-columns:1fr 1fr;gap:20px 0}.overview>div:nth-child(3){border:0}.none{grid-column:span 1}}
.ai-report p{margin:0;line-height:1.6}.ai-finding{padding:10px 14px;border-left:3px solid var(--accent);background:#f8fafc;border-radius:6px}.ai-recs{margin:0;padding-left:20px;line-height:1.6}
</style>
