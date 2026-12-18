<script setup lang="ts">
import {useExamFeed} from '../api/feed'
const props=defineProps<{examId:string;attemptId:string}>()
const emit=defineEmits<{refresh:[]}>()
const {notices,connected,issue,sync}=useExamFeed(props.examId,()=>emit('refresh'))
const names={NOTICE:'考场公告',CORRECTION:'试题勘误',EXTENSION:'考试延时',FORCED:'收卷通知'}
</script>
<template>
<aside class="exam-messages" v-if="issue||notices.length||!connected" aria-live="polite">
 <small v-if="issue">{{issue}} <button class="link" @click="sync">刷新公告</button></small>
 <small v-else-if="!connected">实时通知正在连接，暂用定时查询</small>
 <details v-if="notices.length" :key="notices[0].sequenceNo">
  <summary><b>{{names[notices[0].eventType]}}</b> {{notices[0].content}} <small>共 {{notices.length}} 条</small></summary>
  <p v-for="n in notices.slice(1)" :key="n.sequenceNo">{{names[n.eventType]}} · {{n.content}}</p>
 </details>
</aside>
</template>
<style scoped>
.exam-messages{max-height:130px;overflow:auto;padding:9px 18px;background:#fff7df;color:#704715;font-size:14px;line-height:1.6;overflow-wrap:anywhere}
summary{cursor:pointer}summary b{margin-right:8px}
</style>
