<script setup lang="ts">
import {ref,watch,computed,defineAsyncComponent} from 'vue'
import {get,type Page} from '../api/client'
import {describeError,formatTime} from '../api/actions'
import type {Personal} from '../api/analysis'
import PagerNav from './PagerNav.vue'
const MetricPlot=defineAsyncComponent(()=>import('./MetricPlot.vue'))
const props=defineProps<{courseId?:string}>()
const series=ref<Page<Personal>>(),error=ref(''),loading=ref(false)
const ordered=computed(()=>series.value?.items.slice().reverse()||[])
let generation=0
async function load(page=1){
 const n=++generation
 error.value='';loading.value=true
 try{
  const response=await get<Page<Personal>>('/statistics/mine',{courseId:props.courseId||undefined,page,size:12})
  if(n===generation)series.value=response
 }catch(e){if(n===generation)error.value=describeError(e)}
 finally{if(n===generation)loading.value=false}
}
watch(()=>props.courseId,()=>{series.value=undefined;load()},{immediate:true})
</script>
<template>
 <section v-if="error" class="alert error">{{error}} <button class="link" @click="load()">重试</button></section>
 <section class="panel" v-else-if="series?.total">
  <div class="bar"><div><h2>个人成绩趋势</h2><p>按考试结束时间从早到晚排列，每场只取最终成绩。得分率为个人得分除以满分。</p></div>
  <span class="tag neutral">{{series.total}} 场有效成绩</span></div>
  <MetricPlot v-if="ordered.length>1" trend :labels="ordered.map(r=>r.title)" :values="ordered.map(r=>r.rate)"/>
  <p class="muted" v-else>本页只有一场有效成绩，暂不比较趋势。</p>
  <details><summary>查看本页分数明细</summary>
   <div class="scroll"><table class="data"><thead><tr><th>结束时间</th><th>课程</th><th>考试</th><th>最终分数</th><th>得分率</th></tr></thead><tbody>
    <tr v-for="r in ordered" :key="r.id"><td>{{formatTime(r.endsAt)}}</td><td>{{r.courseName}}</td><td>{{r.title}}</td><td>{{r.total}} / {{r.fullScore}}</td><td>{{r.rate}}%</td></tr>
   </tbody></table></div>
  </details>
  <PagerNav :page="series" @change="load"/>
 </section>
 <div v-else-if="loading" class="muted" role="status">正在读取历史成绩…</div>
</template>
<style scoped>
details{margin-top:16px}summary{cursor:pointer;color:var(--accent);font-weight:600;font-size:14px}
</style>
