const $=(sel,root=document)=>root.querySelector(sel);
const $$=(sel,root=document)=>[...root.querySelectorAll(sel)];
const enc=v=>String(v).replace(/[&<>"']/g,k=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[k]));
const pad=n=>String(n).padStart(2,'0');
const pages={
 home:['工作台','home'], analytics:['学情分析','pie'], classes:['我的班级','team'], schedule:['考试日历','agenda'],
 bank:['题库管理','shelf'], papers:['试卷中心','files'], marking:['阅卷中心','pen']
};
const weekdays=['一','二','三','四','五','六','日'];
const demoDay='2026-11-09';
const asDate=day=>new Date(day+'T12:00:00');
const toKey=d=>[d.getFullYear(),pad(d.getMonth()+1),pad(d.getDate())].join('-');
function offsetDay(day,n){let d=asDate(day);d.setDate(d.getDate()+n);return toKey(d)}
function datesInWeek(day){return Array.from({length:7},(_,i)=>offsetDay(day,i-((asDate(day).getDay()+6)%7)))}
function dateName(day,includeYear=false){
 const d=asDate(day);return (includeYear?d.getFullYear()+' 年 ':'')+(d.getMonth()+1)+' 月 '+d.getDate()+' 日';
}
function dayName(day){return '星期'+weekdays[(asDate(day).getDay()+6)%7]}
function shortDate(day){return day.slice(5,7)+'/'+day.slice(-2)}
const classes=[['计科 2401 班',42,'数据结构与算法'],['计科 2402 班',44,'数据结构与算法'],['计科 2403 班',42,'数据结构与算法'],['软件 2401 班',43,'数据库原理'],['软件 2402 班',41,'数据库原理'],['计科 2501 班',46,'高等数学'],['计科 2502 班',44,'高等数学'],['软件 2501 班',46,'程序设计基础']];
const courses=['数据结构与算法','数据库原理','高等数学','程序设计基础'];
const papers=[
 ['数据结构与算法期中考试',0,90,32],['高等数学随堂测验',2,45,15],['数据库原理单元测试',1,60,24],['数据结构周测',0,45,16],['程序设计基础期中考试',3,90,30],['数据库原理月考',1,90,26],['线性表与链表专项练习',0,45,18],['高等数学期中考试',2,90,28]
];
let events=[
 [4,'09:00',3,0],[6,'10:00',2,4],[9,'14:30',1,5],[9,'16:00',2,3],[10,'09:00',3,1],[10,'13:30',4,7],[11,'10:30',6,2],[12,'15:00',5,4],[13,'09:00',7,6],[13,'14:30',3,2],[15,'10:00',3,0],[17,'14:30',1,6],[19,'09:30',2,4],[23,'13:30',4,7],[24,'08:30',5,3],[27,'10:30',6,0]
].map(([d,time,p,c],id)=>({id,day:'2026-11-'+pad(d),time,paper:p,group:c,title:papers[p][0]}));
function onDay(d){return events.filter(e=>e.day===d).sort((a,b)=>a.time.localeCompare(b.time))}
const recent=[
 ['14:05','新试卷已加入试卷中心','高等数学随堂测验','tests','paper:1'],
 ['13:45','数据结构与算法已完成 87 份批阅','计科 2401–2403 班','edit','page:marking'],
 ['11:30','数据库原理新增 12 道试题','本周新增 68 道试题','doc','page:bank'],
 ['09:20','11 月的学情分析已更新','8 个教学班 · 最近 30 天','chart','page:analytics']
];
const questions=[
 [0,'简述栈和队列的主要区别，并分别给出一个应用场景。','栈遵循后进先出，可用于函数调用。队列遵循先进先出，可用于任务调度。'],
 [0,'在有序数组中使用二分查找，时间复杂度是多少？','每次查找将范围缩小一半，时间复杂度是 O(log n)。'],
 [0,'单链表反转需要保存哪些节点引用？','可以使用前驱、当前和后继三个引用，依次改变指针方向。'],
 [1,'数据库事务的原子性意味着什么？','一个事务中的全部操作要么都完成，要么都不完成。'],
 [1,'为什么学号适合作为学生表的主键？','在给定学籍范围内，学号唯一、稳定且非空。'],
 [1,'说明联合索引中字段顺序的作用。','字段顺序影响可利用的索引前缀，应结合常见查询条件来确定。'],
 [2,'函数 f(x) = x² 在 x = 3 处的导数是多少？','由 f′(x) = 2x 可知，f′(3) = 6。'],
 [2,'函数的极限存在时，函数一定连续吗？','不一定，函数在该点还需有定义且函数值等于相应极限。'],
 [2,'解释定积分的几何含义。','在积分区间上，曲线与横轴围成的有向面积。'],
 [3,'写出递归函数必须具备的两个条件。','递归必须有终止条件，且每一步都应向终止条件靠近。'],
 [3,'数组和链表在访问元素时有何差异？','数组可按下标直接访问，链表一般要沿指针逐节点查找。'],
 [3,'比较局部变量和全局变量的作用域。','局部变量通常仅在相应代码块内可用，全局变量的作用域更广。']
];
const answers=[
 '栈是后进先出，例如浏览器的后退记录。队列是先进先出，例如打印机按照提交顺序处理打印任务。',
 '栈的出入都在同一端，最后放入的元素先取出。队列是先到先处理，可以用在任务调度中。',
 '栈先处理最后加入的数据，如函数调用。队列先处理最早到达的元素，比如排队买票。',
 '栈的数据后进先出，队列的数据先进先出。',
 '撤销编辑用栈，最后一次编辑最先被撤销。消息排队用队列，最先来的消息先处理。',
 '栈是一种后进先出的结构，常用于递归。队列是一种先进先出的结构，可用于广度优先搜索。'
];
const students=Array.from({length:41},(_,i)=>({name:['陈雨桐','李明远','周若晴','许嘉树','沈佳宁','顾子航'][i]||'考生 '+(i+88),id:i,face:i<6?i+1:0,group:i%3,code:'2024'+pad(i%3+1)+pad(Math.floor(i/3)+19),answer:answers[i%6],base:66+i*7%23,score:null}));
const remaining=()=>students.filter(s=>s.score===null);
const graded=()=>128-remaining().length;
const progress=()=>Math.round(graded()/128*100);
const prefReduce=window.matchMedia('(prefers-reduced-motion: reduce)');
const compact=window.matchMedia('(max-width: 780px)');
const model={page:'home',expanded:false,selected:demoDay,period:1,metric:0,questionCourse:-1,unread:true,reduced:prefReduce.matches,wall:'prism',extraPapers:0,extraQuestions:0};
const mediaSoundless=()=>model.reduced;
const trendData=[
 {period:'近 7 天',labels:['11/03','11/04','11/05','11/06','11/07','11/08','11/09'],sets:[[77,83,79,88,84,87,86.5],[72,76,74,83,80,84,83]]},
 {period:'近 30 天',labels:['10/11','10/16','10/21','10/26','10/31','11/05','11/09'],sets:[[74,82,78,85,81,89,86.5],[68,71,76,74,79,80,78]]},
 {period:'本学期',labels:['09/01','09/12','09/24','10/06','10/18','10/30','11/09'],sets:[[68,76,78,73,83,81,86.5],[68,72,71,76,74,78,80]]}
];
function stats(){let left=remaining().length;return [
 {icon:'people',value:'348',name:'授课学生',caption:'共 8 个教学班',delta:'3.6%',link:'page:classes',pts:[4,9,6,10,9,15,13,18,17,23,20,26]},
 {icon:'tests',value:(1286+model.extraQuestions).toLocaleString('en-US'),name:'题库总量',caption:'本周新增 '+(68+model.extraQuestions)+' 题',delta:'5.6%',link:'page:bank',pts:[5,8,6,12,10,17,16,21,18,27,24,30]},
 {icon:'edit',value:String(left),name:'待阅试卷',caption:left?'1 场考试正在阅卷':'所有试卷已批阅',delta:Math.round(100-left*2)+'%',link:'page:marking',pts:[28,22,24,17,19,14,17,13,8,10,5,4],accent:true},
 {icon:'chart',value:'86.5',name:'平均成绩',caption:'最近 30 天 · 百分制',delta:'4.2%',link:'page:analytics',pts:[6,15,17,13,12,22,24,20,26,24,27,28]}
]}
