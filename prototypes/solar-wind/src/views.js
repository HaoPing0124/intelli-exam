const btn=(label,action,ico='',style='soft',after=false,extra='')=>'<button type="button" data-act="'+action+'" class="btn '+style+'" '+extra+'>'+(ico&&!after?icon(ico,17,2.1):'')+'<span>'+label+'</span>'+(ico&&after?icon(ico,17,2.1):'')+'</button>';
function rail(){
 function tabs(keys){return keys.map((k,i)=>{
   const [label,symbol]=pages[k];
   return '<button data-act="page:'+k+'" data-tab="'+k+'" class="nav-row" data-tip="'+label+'" aria-label="'+label+'">'+icon(symbol,21)+'<span class="wide">'+label+'</span>'+(k==='marking'?'<span class="badge grading-count">'+remaining().length+'</span>':'')+'</button>';
 }).join('')}
 return '<button id="expand" aria-controls="rail" aria-label="展开侧栏" data-act="expand" aria-expanded="false">'+icon('right',14,2.7)+'</button>'+
 '<div class="rail-body"><button class="rail-brand" data-act="replay" data-tip="重播开场动效" aria-label="智考云，重播开场动效">'+wordmark+'<span class="wide"><b>IntelliExam</b><small>智考云 · 教师端</small></span></button>'+
 '<button class="ask" data-act="find" data-tip="搜索与快捷操作  ⌘ K" aria-label="搜索与快捷操作">'+assistantOrb()+'<span class="wide">搜索与快捷操作</span><kbd class="wide">⌘K</kbd></button>'+
 '<nav class="nav-list" aria-label="主要页面"><div class="selection"></div><div class="separator"><span class="wide">概览</span></div>'+tabs(['home','analytics','classes','schedule'])+
 '<div class="separator"><span class="wide">教学</span></div>'+tabs(['bank','papers','marking'])+'</nav>'+
 '<div class="rail-foot"><button data-act="settings" data-tip="外观与动效" aria-label="外观与动效" class="nav-row">'+icon('settings',21)+'<span class="wide">外观与动效</span></button>'+
 '<button data-act="activity" data-tip="消息通知" aria-label="消息通知" class="nav-row">'+icon('bell',20)+'<span class="wide">消息通知</span><i class="unread"></i></button>'+
 '<button data-act="signout" class="nav-row exit-gate" aria-label="返回登录页" data-tip="返回登录页">'+icon('logoff',20)+'<span class="wide">返回登录页</span></button>'+
 '<button class="profile" data-act="profile" aria-label="林知远，教师账号" data-tip="林知远 · 教师账号"><span class="profile-pic">'+face(0)+'<i></i></span><span class="wide"><b>林知远</b><small>计算机学院</small></span><span class="wide">'+icon('more',18)+'</span></button></div></div>';
}
function dock(){
 return '<span class="dock-select"></span>'+['home','analytics','schedule','marking','more'].map((k,i)=>'<button data-tab="'+k+'" data-act="'+(k==='more'?'more':'page:'+k)+'">'+icon(k==='more'?'grid':pages[k][1],21)+'<span>'+['工作台','学情','日历','阅卷','更多'][i]+'</span></button>').join('');
}
function header(desc,actions,title=pages[model.page][0]){
 const mobileControls='<div class="mobile-tools"><button class="icon-button" data-act="find" aria-label="搜索">'+icon('search',21,2)+'</button><button class="icon-button" data-act="activity" aria-label="消息通知">'+icon('bell',19)+'<i class="unread"></i></button></div>';
 return '<header class="top"><div class="welcome"><h1>'+title+'</h1><p>'+desc+'</p></div>'+mobileControls+'<div class="actions">'+actions+'</div></header>';
}
function hero(){
 return '<article class="focus-card coral">'+filaments()+
 '<div class="focus-copy"><div class="live"><i></i>'+(remaining().length?'阅卷进行中':'已完成阅卷')+'<span></span>期中考试</div>'+
 '<div class="subject"><h2>数据结构与算法</h2><p><span class="full-name">计算机科学与技术</span><span class="short-name">计科</span>　·　2024 级 1–3 班</p></div>'+
 '<div class="mini-metrics">'+[[128,'已交卷'],[graded(),'已批阅'],[remaining().length,'待批阅']].map(([n,l],i)=>'<div>'+numberRoll(n)+'<span>'+l+'</span></div>').join('')+'</div>'+
 '<div class="focus-actions">'+btn(remaining().length?'继续阅卷':'查看结果',remaining().length?'grade:next':'page:marking','ne','white',true)+btn('查看试卷','paper:0','doc','outline')+'</div></div>'+
 '<div class="progress-area">'+orbit()+'</div></article>';
}
function calTitle(){
 const d=asDate(model.selected);
 return '<strong>'+pad(d.getDate())+'</strong><div><b>'+dayName(model.selected)+'</b><span>'+d.getFullYear()+' 年 '+(d.getMonth()+1)+' 月</span></div>';
}
function weekPicker(){
 const days=datesInWeek(model.selected);
 return '<div class="week"><i class="day-bg" style="--index:'+days.indexOf(model.selected)+'"></i>'+days.map((day,i)=>'<button class="day" data-act="pick:'+day+'" aria-pressed="'+(day===model.selected)+'" aria-label="'+dateName(day)+'，'+onDay(day).length+' 项安排"><span>'+weekdays[i]+'</span><b>'+day.slice(-2)+'</b>'+(onDay(day).length?'<i></i>':'')+'</button>').join('')+'</div>';
}
function eventList(day,small=false){
 const list=onDay(day);
 if(!list.length)return '<div class="no-event"><p>这一天还没有考试安排</p>'+btn('新建考试','new:'+day,'add','mini soft')+'</div>';
 return list.map((e,i)=>'<button data-act="event:'+e.id+'" class="event" style="--i:'+i+'"><time>'+e.time+'</time><span class="event-label"><b>'+enc(e.title)+'</b><small>'+classes[e.group][0]+' · '+papers[e.paper][2]+' 分钟</small></span>'+(i===0&&day===demoDay&&e.time>='14:05'?'<em>即将开始</em>':icon('right',15,2))+'</button>').join('');
}
function calendar(){
 return '<article class="calendar panel"><div class="cal-heading"><div class="cal-title">'+calTitle()+'</div><button data-act="page:schedule" aria-label="打开考试日历" class="icon-button" data-tip="考试日历">'+icon('date',20)+'</button></div>'+weekPicker()+'<div class="events">'+eventList(model.selected,true)+'</div></article>';
}
function cards(){
 return '<section class="metrics" aria-label="教学概览">'+stats().map((s,i)=>'<button class="metric '+(s.accent?'coral':'panel')+'" data-act="'+s.link+'" style="--n:'+i+'"><span class="metric-top"><span class="ico-bubble">'+icon(s.icon,20,2)+'</span><span class="delta" title="与上一周期相比">'+icon(s.accent?'se':'ne',13,2.5)+s.delta+'</span></span>'+
 numberRoll(s.value,'headline-number')+'<span class="metric-foot"><span><b>'+s.name+'</b><small>'+s.caption+'</small></span>'+spark(s.pts,i)+'</span></button>').join('')+'</section>';
}
const shortcuts=[
 ['新建考试','设置时间和班级','date','new'],['录入试题','加入课程题库','edit','question'],['试卷中心','查看已有试卷','tests','page:papers'],
 ['我的班级','查看教学班级','people','page:classes'],['导出成绩','下载学情数据','download','download'],['考试日历','查看本月安排','clock','page:schedule']
];
function quickRows(rows=shortcuts){
 return rows.map(([name,hint,ic,action],i)=>'<button class="shortcut" data-act="'+action+'" style="--i:'+i+'"><span class="ico-bubble">'+icon(ic,18)+'</span><span><b>'+name+'</b><small>'+hint+'</small></span>'+icon('right',15,2.1)+'</button>').join('');
}
function overview(){
 const n=onDay(demoDay).length;
 return header(dateName(demoDay)+'　'+dayName(demoDay)+'<i></i>今天有 '+n+' 场考试',btn('近期动态','activity','recent')+btn('新建考试','new','add','ink'),'下午好，林老师')+
 '<div class="above"><section class="main-pair">'+hero()+calendar()+'</section>'+cards()+'</div>'+
 '<section class="shortcuts rise" aria-label="快捷操作">'+quickRows()+'</section><section class="two-panels">'+chart()+distribution()+'</section>';
}
function analysisView(){
 return header('计算机学院<i></i>8 个教学班 · 348 名学生',btn('导出成绩','download','download','ink'))+
 cards()+chart(true)+'<section class="two-panels">'+classRanking()+distribution()+'</section>';
}
function classRanking(){
 return '<article class="panel ranking rise"><div class="panel-heading"><div><h2>班级表现</h2><p>本月平均成绩前五名</p></div>'+btn('全部班级','page:classes','right','soft mini',true)+'</div><div class="rank-list">'+[1,3,0,5,2].map((k,i)=>'<button data-act="class:'+k+'" style="--i:'+i+'"><b>'+pad(i+1)+'</b><span>'+classes[k][0]+'</span><i style="--rank:'+classScores[k]+'%"></i><strong>'+classScores[k]+'</strong></button>').join('')+'</div></article>';
}
const classScores=[89.4,91.6,86.2,90.3,83.6,88.1,81.3,82.2];
const moreIcon=()=>icon('right',16,2);
function collection(items){
 return '<section class="collection subpage">'+items.map(([title,sub,info,ic,act],i)=>'<button data-act="'+act+'" style="--i:'+i+'" class="panel item-card"><span class="item-meta"><span class="ico-bubble">'+icon(ic)+'</span>'+moreIcon()+'</span><b>'+enc(title)+'</b><small>'+enc(sub)+'</small><strong>'+enc(info)+'</strong></button>').join('')+'</section>';
}
function classesView(){
 return header('2026 秋季学期<i></i>8 个教学班 · 共 348 人',btn('学情分析','page:analytics','chart','ink'))+
 collection(classes.map(([name,num,subject],i)=>[name,subject,num+' 名学生 · 平均 '+classScores[i]+' 分','people','class:'+i]));
}
function papersView(){
 return header('本学期<i></i>'+papers.length+' 套试卷',btn('新建考试','new','add','ink'))+
 collection(papers.map(([title,c,duration,n],i)=>[title,courses[c],n+' 道题 · '+duration+' 分钟 · 100 分','doc','paper:'+i]));
}
function markingView(){
 const list=[...remaining(),...students.filter(s=>s.score!==null).reverse()];
 return header('数据结构与算法期中考试<i></i>'+remaining().length+' 份待批阅',btn('查看试卷','paper:0','doc')+(remaining().length?btn('继续阅卷','grade:next','ne','ink',true):''))+
 '<section class="grade-board subpage"><div class="mark-summary coral">'+filaments()+'<div><h2>阅卷进度</h2><p>已完成 '+graded()+' 份，共 128 份答卷</p></div><strong>'+numberRoll(progress()+'%','mark-pct')+'</strong><span><i style="--pct:'+progress()+'%"></i></span></div><div class="panel list-panel"><div class="panel-heading"><div><h2>答卷列表</h2><p>本次任务共 41 份，待阅答卷优先显示</p></div></div><div class="lined-list">'+list.map((s,i)=>'<button data-act="grade:'+s.id+'" style="--i:'+Math.min(i,14)+'">'+(s.face?face(s.face):'<span class="ico-bubble">'+icon('doc',19)+'</span>')+'<span class="row-title"><b>'+s.name+'</b><small>'+classes[s.group][0]+' · '+s.code+'</small></span><span class="tag '+(s.score!==null?'mint':'')+'">'+(s.score!==null?'已阅 · '+(s.score+s.base)+' 分':'待批阅')+'</span>'+moreIcon()+'</button>').join('')+'</div></div></section>';
}
function monthBody(){
 const day=model.selected, d=asDate(day),first=day.slice(0,8)+'01';
 const offset=(asDate(first).getDay()+6)%7, cells=Math.ceil((offset+new Date(d.getFullYear(),d.getMonth()+1,0).getDate())/7)*7;
 return '<article class="panel month"><div class="panel-heading"><h2>'+d.getFullYear()+' 年 '+(d.getMonth()+1)+' 月</h2><div class="actions"><button class="icon-button" data-act="month:-1" aria-label="上个月">'+icon('left',18)+'</button><button class="icon-button" data-act="month:1" aria-label="下个月">'+icon('right',18)+'</button></div></div><div class="month-grid">'+weekdays.map(w=>'<span>'+w+'</span>').join('')+Array.from({length:cells},(_,i)=>{
  const dt=offsetDay(first,i-offset),rows=onDay(dt);
  return '<button data-act="pick:'+dt+'" style="--i:'+Math.min(i,34)+'" class="month-cell '+(dt.slice(0,7)!==day.slice(0,7)?'out':'')+(dt===demoDay?' today':'')+'" aria-pressed="'+(dt===day)+'" aria-label="'+dateName(dt)+'，'+rows.length+' 场考试">'+Number(dt.slice(-2))+(rows.length?'<i></i>':'')+'</button>';
 }).join('')+'</div></article><article class="panel schedule-list"><div class="cal-title">'+calTitle()+'</div><div class="events">'+eventList(day)+'</div>'+btn('回到今天','pick:'+demoDay,'rotate','soft mini')+'</article>';
}
function scheduleView(){
 return header('按日期查看考试安排',btn('新建考试','new','add','ink'))+'<section class="two-panels subpage" id="monthView">'+monthBody()+'</section>';
}
function bankList(){
 return questions.map(([id,text,answer],i)=>[id,text,i]).filter(([id])=>model.questionCourse===-1||id===model.questionCourse).map(([id,text,i])=>'<button data-act="questionView:'+i+'"><span class="ico-bubble">'+icon('doc',18)+'</span><span class="row-title"><b>'+enc(text)+'</b><small>'+courses[id]+' · 简答题</small></span>'+moreIcon()+'</button>').join('');
}
function bankView(){
 return header('共 '+(1286+model.extraQuestions).toLocaleString('en-US')+' 道题目<i></i>4 门课程',btn('录入试题','question','add','ink'))+
 '<article class="panel list-panel subpage"><div class="panel-heading"><h2>近期试题</h2><select aria-label="按课程筛选" id="courseFilter" class="filter">'+['全部课程',...courses].map((c,i)=>'<option value="'+(i-1)+'" '+(i-1===model.questionCourse?'selected':'')+'>'+c+'</option>').join('')+'</select></div><div class="lined-list" id="questions">'+bankList()+'</div></article>';
}
const views={home:overview,analytics:analysisView,classes:classesView,schedule:scheduleView,bank:bankView,papers:papersView,marking:markingView};
