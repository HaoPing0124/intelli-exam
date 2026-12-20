<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {PhCheckCircle,PhXCircle} from '@phosphor-icons/vue'
import {optionLabel,scaledCriteria,type GradedItem} from '../api/grading'
import type {Evidence} from '../api/rubric'
import {kinds} from '../api/questions'
import SafeRich from './SafeRich.vue'
import PrivateImage from './PrivateImage.vue'
const props=defineProps<{item:GradedItem;teacher?:boolean;evidence?:Evidence}>()
const criteria=computed(()=>scaledCriteria(props.item.rubric,props.item.originalPoints,props.item.points))
const mark=ref<HTMLElement>()
const highlighted=computed(()=>{
 const {teacher,evidence:ev,item:{freeText:text}}=props
 if(!teacher||!text||!ev||ev.start===null||ev.end===null||ev.start<0||ev.end>text.length||
    ev.end<=ev.start||text.slice(ev.start,ev.end)!==ev.quote)return
 return {before:text.slice(0,ev.start),quote:ev.quote,after:text.slice(ev.end)}
})
watch(highlighted,()=>{mark.value?.scrollIntoView?.({block:'center',behavior:'instant'})},{flush:'post'})
</script>
<template>
 <article class="answer-card">
  <div class="bar">
    <div class="row">
     <b>第 {{item.sortNo}} 题</b><span class="tag neutral">{{kinds[item.kind]}}</span>
     <span v-if="item.correctionId" class="tag warn">答案已更正</span>
     <small class="muted" v-if="item.partialCredit">少选按比例计分</small>
    </div>
    <span class="points" :class="{loss:item.score!==null&&item.score<item.points}">{{item.score??'待评'}} / {{item.points}} 分</span>
  </div>
  <SafeRich class="stem" :html="item.stem"/>
  <PrivateImage v-for="id in item.fileIds" :id="id" :key="id"/>
  <div v-if="item.options.length" class="answers">
   <div class="choice" v-for="(o,i) in item.options" :key="o.id" :class="{right:item.correct.includes(o.id),wrong:item.selected.includes(o.id)&&!item.correct.includes(o.id)}">
     <b>{{optionLabel(i)}}</b><span>{{o.content}}</span>
     <small v-if="item.correct.includes(o.id)"><PhCheckCircle/>正确项</small>
     <small v-if="item.selected.includes(o.id)"><PhXCircle v-if="!item.correct.includes(o.id)"/>已选</small>
   </div>
   <small v-if="!item.selected.length" class="muted">本题未作答</small>
  </div>
  <template v-else>
   <section class="original">
    <h3>{{teacher?'学生原文':'我的作答'}}</h3>
    <p v-if="highlighted">{{highlighted.before}}<mark ref="mark">{{highlighted.quote}}</mark>{{highlighted.after}}</p>
    <p v-else>{{item.freeText||'未作答'}}</p>
   </section>
   <section class="reference">
    <h3>参考答案</h3>
    <p>{{item.kind==='FILL'?item.correct.join('\n'):item.referenceText}}</p>
   </section>
  </template>
  <div v-if="criteria.length" class="criteria">
   <div class="bar"><h3>采分点</h3>
    <small class="muted" v-if="item.originalPoints!==item.points">按原题 {{item.originalPoints}} 分折算至 {{item.points}} 分</small>
   </div>
   <div v-for="r in criteria" :key="r.id" class="criterion">
    <div>{{r.label}}<small v-if="r.equivalents">等价表述 · {{r.equivalents}}</small>
     <small v-if="r.deduction">扣分条件 · {{r.deduction}}，最多扣 {{r.maxDeduction}} 分</small></div>
    <b>{{r.points}} 分</b>
   </div>
  </div>
  <section v-if="item.explanation" class="detail"><h3>解析</h3><SafeRich :html="item.explanation"/></section>
  <section v-if="item.commentText" class="detail"><h3>教师评语</h3><p>{{item.commentText}}</p></section>
 </article>
</template>
<style scoped>
.answer-card{display:grid;gap:16px;min-width:0;overflow-wrap:anywhere}
.answer-card .bar{margin-bottom:0}.points{font-weight:750;color:#04776d;font-variant-numeric:tabular-nums}.points.loss{color:#a35415}
.answers{display:grid;gap:7px}.choice{display:flex;align-items:center;gap:12px;padding:11px 14px;background:#f4f7fa;border-radius:10px}
.choice span{flex:1;min-width:0}.choice small{display:flex;align-items:center;gap:.25rem}.right{background:#e7f6f2;color:#075c50}.wrong{background:#fff0ea;color:#9b3c28}
.answer-card h3{font-size:13px;color:#486579;margin-bottom:8px}
.answer-card p,.choice span{white-space:pre-wrap;line-height:1.85}
.original mark{background:#ffe08a;color:#49320b;border-radius:3px;box-shadow:0 0 0 2px #ffe08a}
.original,.reference{padding:16px 18px;border-radius:12px}.original{background:#f2f6fa}.reference{background:#eaf6f2}
.criterion{display:flex;align-items:start;justify-content:space-between;padding:11px 0;border-bottom:1px solid #e1e8eb;gap:16px}
.criterion b{white-space:nowrap}.criterion small{display:block;color:var(--muted);margin-top:4px}
.detail{padding-top:12px;border-top:1px dashed #d4e1e7}
@media(max-width:540px){.choice{flex-wrap:wrap;gap:6px}.choice span{flex-basis:85%}}
</style>
