import {onMounted,onBeforeUnmount,ref} from 'vue'
import {get,post} from './client'
import {describeError} from './actions'
export type Notice={sequenceNo:number;eventType:'NOTICE'|'CORRECTION'|'EXTENSION'|'FORCED';content:string;createdAt:string;policyVersion:number}
export type NotificationFrame={examId:string;sequence:number;eventType:string;serverTime:string;policyVersion:number}
export function useExamFeed(examId:string, changed:()=>void) {
 const notices=ref<Notice[]>([]),connected=ref(false),issue=ref('')
 let ws:WebSocket|undefined,stop=false,tries=0,cursor=0,connecting=false,syncing=false
 let retry=0,poll=0,ping=0,lastSeen=0
 async function sync() {
  if(syncing||stop)return
  syncing=true
  try{
    const data=await get<{sequence:number;items:Notice[]}>('/exams/'+examId+'/notices')
    notices.value=data.items
    issue.value=''
    if(cursor!==data.sequence){cursor=data.sequence;changed()}
  }catch(e){issue.value=describeError(e)}
  finally{syncing=false}
 }
 function later(){
  connected.value=false
  clearInterval(ping)
  if(!stop)retry=window.setTimeout(connect,Math.min(30000,900*2**Math.min(tries++,6))+Math.random()*500)
 }
 async function connect(){
  if(stop||connecting)return
  connecting=true
  try{
   const token=await post<string>('/exams/'+examId+'/live/ticket')
   if(stop)return
   const url=new URL('/api/v1/live',location.href)
   url.protocol=location.protocol==='https:'?'wss:':'ws:'
   url.searchParams.set('ticket',token)
   const socket=new WebSocket(url)
   ws=socket
   socket.onopen=()=>{
    socket.send(JSON.stringify({examId}))
    lastSeen=performance.now()
    ping=window.setInterval(()=>{
     if(performance.now()-lastSeen>39000)socket.close()
     else if(socket.readyState===WebSocket.OPEN)socket.send('ping')
    },15000)
   }
   socket.onmessage=msg=>{
    const frame:NotificationFrame=JSON.parse(msg.data)
    if(frame.examId!==examId)return
    lastSeen=performance.now()
    tries=0;connected.value=true
    // 消息只用于提醒。重连或发生序号缺口都走同一个服务端授权快照。
    if(frame.sequence>cursor||frame.eventType==='SUBSCRIBED')void sync()
   }
   socket.onclose=later
   socket.onerror=()=>socket.close()
  }catch{later()}
  finally{connecting=false}
 }
 onMounted(()=>{
   void sync();void connect()
   poll=window.setInterval(()=>{if(!connected.value)void sync()},12000)
 })
 onBeforeUnmount(()=>{stop=true;clearTimeout(retry);clearInterval(poll);clearInterval(ping);ws?.close()})
 return {notices,connected,issue,sync}
}
