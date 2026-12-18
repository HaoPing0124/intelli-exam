<script setup lang="ts">
import {ref,onMounted,onBeforeUnmount,watch} from 'vue'
import {use,init,type ECharts} from 'echarts/core'
import {BarChart,LineChart} from 'echarts/charts'
import {GridComponent,TooltipComponent,AriaComponent} from 'echarts/components'
import {SVGRenderer} from 'echarts/renderers'
use([BarChart,LineChart,GridComponent,TooltipComponent,AriaComponent,SVGRenderer])
const props=defineProps<{labels:string[];values:number[];trend?:boolean}>()
const el=ref<HTMLDivElement>()
let chart:ECharts|undefined
let observer:ResizeObserver|undefined
function draw(){
 const line=props.trend
 const unit=line?'%':' 人'
 chart?.setOption({
  animation:false,aria:{enabled:true},grid:{top:25,left:8,right:16,bottom:5,containLabel:true},
  tooltip:{trigger:'axis',renderMode:'richText',confine:true},
  xAxis:{type:'category',data:props.labels,axisLine:{show:false},axisTick:{show:false},axisLabel:{color:'#5c7185',width:92,overflow:'truncate',margin:13}},
  yAxis:{type:'value',min:0,max:line?100:undefined,minInterval:1,splitNumber:4,axisLabel:{color:'#5c7185',formatter:'{value}'+(line?'%':'')},splitLine:{lineStyle:{color:'#e4ecf0',type:'dashed'}}},
  series:[{type:line?'line':'bar',name:line?'得分率（%）':'人数',data:props.values,symbolSize:8,barMaxWidth:52,
   lineStyle:{width:3,color:'#087c71'},itemStyle:{color:'#087c71',borderRadius:[6,6,0,0]},
   areaStyle:line?{color:'#e3f5f1',opacity:0.9}:undefined,
   label:{show:true,position:'top',color:'#194356',fontWeight:600,formatter:'{c}'+unit},
   emphasis:{itemStyle:{color:'#173f5b'}}}],
 },{notMerge:true})
}
onMounted(()=>{
 if(!el.value)return
 chart=init(el.value,undefined,{renderer:'svg'})
 observer=new ResizeObserver(()=>chart?.resize())
 observer.observe(el.value)
 draw()
})
watch(()=>[props.labels,props.values,props.trend],draw)
onBeforeUnmount(()=>{observer?.disconnect();chart?.dispose()})
</script>
<template><div ref="el" class="plot" role="img" :aria-label="labels.map((name,i)=>name+' '+values[i]+(trend?'%':' 人')).join('，')"></div></template>
<style scoped>.plot{width:100%;height:230px;min-width:0}</style>
