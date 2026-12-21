<script setup lang="ts">
import {computed, ref} from 'vue'
import {PhClockCounterClockwise,PhPencilLine,PhCheck} from '@phosphor-icons/vue'
import {ElDialog} from 'element-plus'
import {get,post} from '../api/client'
import {useAction,confirmAction} from '../api/actions'
import {when} from '../api/exams'
import {type ReviewItem,type GradingExam,type GradeChange,type ManualImpact,type KeyImpact,reviewPath,optionLabel} from '../api/grading'
import RubricAdvice from './RubricAdvice.vue'
import type {RubricAccess,Evidence} from '../api/rubric'
import GradedAnswer from './GradedAnswer.vue'
const props=defineProps<{exam:GradingExam;item:ReviewItem;rubricAccess?:RubricAccess}>()
const emit=defineEmits<{saved:[]}>()
const {run,busy,error}=useAction()
const evidence=ref<Evidence>()
const score=ref<number|''>(props.item.score??'')
const note=ref(props.item.commentText||''),reason=ref('')
const changed=ref(false),editing=ref(props.item.status==='PENDING'),showHistory=ref(false),history=ref<GradeChange[]>([])
const correction=ref(false)
const picks=ref([...props.item.correct]),partial=ref(props.item.partialCredit),explanation=ref('')
const hasDraft=computed(()=>busy.value||correction.value||editing.value&&(
 score.value!==(props.item.score??'')||note.value!==(props.item.commentText||'')||!!reason.value
))
defineExpose({hasDraft})
const grading='/grading/'+props.item.itemId
const base=reviewPath(props.exam.id)
const keyUrl=base+'/corrections/'+props.item.paperQuestionId
function sign(){
 const revision=props.item.status==='GRADED'
 if(score.value==='')return
 return run(async()=>{
  const body={version:props.item.version,score:score.value,commentText:note.value,reason:reason.value}
  let previewHash:string|undefined
  if(revision){
    const preview=await post<ManualImpact>(grading+'/preview',body)
    const total=preview.before===undefined?'该份作答还有待阅题目。':'该份作答总分将由 '+preview.before+' 分变为 '+preview.after+' 分。'
    const impact=total+(preview.passChanged?'本次作答的及格状态将变化。':'')+(preview.published?'修改会更新已公布成绩，并通知考生。':'')
    if(!await confirmAction(impact,'核对改分影响','确认改分'))return
    previewHash=preview.previewHash
  }
  await post(grading,{...body,previewHash})
  changed.value=true
  emit('saved')
 })
}
function correct(){
 return run(async()=>{
  const body={correct:picks.value,partialCredit:partial.value,reason:explanation.value}
  const p=await post<KeyImpact>(keyUrl+'/preview',body)
  const impact='本场共 '+p.attempts+' 份作答，'+p.raised+' 份分数升高，'+p.lowered+' 份降低，其中 '+p.passChanged+' 份跨过及格线。'+(p.published?'本次更正将同步更新已公布的成绩并通知考生。':'')
  if(!await confirmAction(impact,'统一重评影响预览','确认统一重评'))return
  await post(keyUrl,{...body,previewHash:p.previewHash})
  correction.value=false
  emit('saved')
 })
}
function openHistory(){
 return run(async()=>{
   history.value=await get<GradeChange[]>(base+'/history/'+props.item.itemId)
   showHistory.value=true
 })
}
</script>
<template>
 <div class="stack">
 <div class="panel stack">
   <div class="bar identity-row">
    <div><strong>{{item.displayName}}</strong><small class="muted"> · {{item.studentNo||item.account}} · 第 {{item.attemptNo}} 次</small></div>
    <button type="button" class="link" @click="openHistory" :disabled="busy"><PhClockCounterClockwise/> 评分历史</button>
   </div>
   <GradedAnswer :item="item" :evidence="rubricAccess==='available'?evidence:undefined" teacher/>
 </div>
 <RubricAdvice v-if="rubricAccess&&item.kind==='SHORT'&&item.status==='PENDING'"
    :access="rubricAccess" :exam-id="exam.id" :item="item" @locate="evidence=$event"/>
 <div v-if="error" role="alert" class="alert error">{{error}}</div>
 <section v-if="exam.status!=='ARCHIVED'&&item.kind==='SHORT'" class="panel">
  <div v-if="!editing" class="bar">
   <p>已完成人工签认</p><button type="button" class="btn" @click="editing=true"><PhPencilLine/>重新评分</button>
  </div>
  <form v-else class="form" @submit.prevent="sign">
   <div class="bar"><h2>教师评分</h2><small>评分范围 0 至 {{item.points}} 分</small></div>
   <div class="row">
    <input type="number" aria-label="本题得分" :max="item.points" min="0" step="0.01" placeholder="得分" required v-model.number="score">
    <button type="button" class="btn" @click="score=0">零分</button>
    <button type="button" class="btn" @click="score=item.points">满分</button>
   </div>
   <label>教师评语<textarea v-model.trim="note" maxlength="1000" placeholder="可选，答案开放后学生可见"></textarea></label>
   <label v-if="item.status==='GRADED'">修改原因<input maxlength="500" required v-model.trim="reason"></label>
   <div class="actions"><button class="btn primary" :disabled="changed||busy"><PhCheck/>{{item.status==='PENDING'?'签认评分':'预览改分影响'}}</button>
    <button type="button" class="btn" v-if="item.status==='GRADED'" @click="editing=false">取消</button>
   </div>
  </form>
 </section>
 <div v-else-if="item.kind!=='SHORT'&&['READY','PUBLISHED'].includes(exam.status)" class="bar panel">
   <small class="muted">客观题更正适用于本场全部作答，原始题库保持不变。</small>
   <button type="button" class="link" @click="correction=true">更正标准答案</button>
 </div>
 <ElDialog v-model="showHistory" title="人工签认与更正记录" width="min(620px,94%)">
   <div class="stack">
     <p v-if="!history.length" class="empty">尚无人工评分或更正记录</p>
     <article class="panel" v-for="h in history" :key="h.version">
       <div class="bar"><strong>{{h.oldScore??'待评'}} → {{h.newScore}} 分</strong><span class="tag">v{{h.version}}</span></div>
       <p>{{h.reason}}</p>
       <p v-if="h.commentText">{{h.commentText}}</p>
       <small class="muted">{{h.displayName}} · {{h.account}} · {{when(h.createdAt,exam.timezone)}}</small>
     </article>
   </div>
 </ElDialog>
 <ElDialog v-model="correction" title="更正本场考试的标准答案" width="min(600px,94%)">
  <form class="form" @submit.prevent="correct">
    <template v-if="item.kind==='FILL'"><label v-for="(_,i) in picks" :key="i">第 {{i+1}} 空<input v-model.trim="picks[i]" maxlength="300" required></label></template>
    <template v-else>
     <label v-for="(o,i) in item.options" :key="o.id" class="check">
      <input v-if="item.kind==='MULTIPLE'" type="checkbox" v-model="picks" :value="o.id">
      <input v-else type="radio" name="key" :checked="picks.includes(o.id)" @change="picks=[o.id]">
      {{optionLabel(i)}}. {{o.content}}
     </label>
     <label class="check" v-if="item.kind==='MULTIPLE'"><input type="checkbox" v-model="partial">少选按比例给分</label>
    </template>
    <label>更正原因<textarea v-model.trim="explanation" required maxlength="500"></textarea></label>
    <div class="alert warn">核对影响后统一重评，更正后的答卷将隐去原题解析。</div>
    <div class="alert error" v-if="error">{{error}}</div>
    <div class="actions"><button class="btn primary" :disabled="busy">预览重评影响</button><button type="button" class="btn" @click="correction=false">取消</button></div>
  </form>
 </ElDialog>
 </div>
</template>
<style scoped>
.identity-row{margin:0;padding-bottom:12px;border-bottom:1px solid var(--line)}.identity-row strong{font-size:17px}
.form .bar{margin:0}.form .row input{width:clamp(108px,30vw,132px);max-width:100%}
</style>
