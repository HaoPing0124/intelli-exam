function showPanel(key,title,content,caption='',kind=''){
 const already=sheet.open;
 clearTimeout(dialogTimer);hideTip();currentPanel=key;
 if(!already)lastTrigger=document.activeElement;
 sheet.className=kind;
 body.innerHTML='<div class="sheet-title"><div><h2 id="sheetTitle">'+title+'</h2>'+(caption?'<p>'+caption+'</p>':'')+'</div><button class="icon-button close-sheet" aria-label="关闭" data-act="close">'+icon('close',19,2.2)+'</button></div>'+content;
 if(!already)sheet.showModal();
 else if(!model.reduced)body.animate([{transform:'translateY(7px)',opacity:.25},{transform:'none',opacity:1}],{duration:330,easing:'cubic-bezier(.22,1,.36,1)'});
 sheet.scrollTop=0;document.body.classList.add('modal-open');
 const target=$('[autofocus]',body)||$('.close-sheet',body);
 target.focus({preventScroll:true});
}
function closePanel(after){
 if(!sheet.open){after?.();return}
 if(sheet.classList.contains('closing'))return;
 const done=()=>{
  sheet.close();sheet.className='';document.body.classList.remove('modal-open');
  if(lastTrigger?.isConnected)lastTrigger.focus({preventScroll:true});
  currentPanel='';lastTrigger=null;body.replaceChildren();after?.()
 };
 if(model.reduced){done();return}
 sheet.classList.add('closing');dialogTimer=setTimeout(done,200);
}
function infoRows(rows){
 return '<dl class="facts">'+rows.map(([k,v])=>'<div><dt>'+k+'</dt><dd>'+enc(v)+'</dd></div>').join('')+'</dl>'
}
function rowButton(label,note,action,ic){
 return '<button data-act="'+action+'"><span class="ico-bubble">'+icon(ic,19)+'</span><span class="row-title"><b>'+enc(label)+'</b>'+(note?'<small>'+enc(note)+'</small>':'')+'</span>'+moreIcon()+'</button>';
}
function bottom(content){return '<div class="sheet-actions">'+content+'</div>'}
function submitBtn(text,ico='check'){
 return '<button type="submit" class="btn ink">'+icon(ico,17,2.2)+text+'</button>'
}
function settingsSheet(){
 showPanel('settings','外观与动效','<div class="swatches">'+[['prism','棱光'],['project','智考云'],['dawn','暖阳'],['mist','晴空'],['dusk','暮色']].map(([id,n])=>'<button data-act="wall:'+id+'" aria-pressed="'+(model.wall===id)+'"><span class="swatch '+id+'"><i></i></span><b>'+n+'</b></button>').join('')+'</div>'+
 '<div class="motion-set"><span><b>减少动态效果</b><small>停用数字滚动、视差与过渡动画</small></span><button aria-label="减少动态效果" role="switch" aria-checked="'+model.reduced+'" data-act="reduce"><i></i></button></div>'+
 bottom(btn('重播开场','replay','rotate','ink',false,model.reduced?'disabled':'')),'切换工作台配色，调整动画偏好');
}
function profileSheet(){
 showPanel('profile','教师账号','<div class="profile-sheet">'+face(0)+'<div><h3>林知远</h3><p>计算机学院 · 任课教师</p></div></div>'+infoRows([['教学班级','8 个'],['授课人数','348 人'],['当前学期','2026 年秋季学期']])+
 '<p class="disclosure">这是智考云独立交互原型。人物和教学记录均为演示数据，刷新后恢复初始状态。</p>'+bottom(btn('返回登录页','signout','left','soft')+btn('外观与动效','settings','settings','ink')));
}
function moreSheet(){
 showPanel('more','更多','<div class="more-grid">'+quickRows([['新建考试','安排考试','add','new'],['我的班级','8 个教学班','people','page:classes'],['题库管理','管理试题','book','page:bank'],['试卷中心','查看试卷','tests','page:papers'],['外观与动效','偏好设置','settings','settings'],['教师账号','林知远','team','profile'],['返回登录页','湖畔与流光','left','signout']])+'</div>');
}
function activitySheet(){
 model.unread=false;trackNav();
 showPanel('activity','近期动态','<div class="lined-list">'+recent.slice(0,10).map(([t,text,desc,ic,act])=>rowButton(text,t+'　'+desc,act,ic)).join('')+'</div>',dateName(demoDay,true)+'　'+dayName(demoDay));
}
function classSheet(i){
 const [name,n,c]=classes[i];
 showPanel('class',name,infoRows([['授课课程',c],['班级人数',n+' 人'],['平均成绩',classScores[i]+' 分']])+
 '<h3 class="section-title">考试安排</h3><div class="lined-list">'+(events.filter(e=>e.group===i&&e.day>=demoDay).sort((a,b)=>(a.day+a.time).localeCompare(b.day+b.time)).slice(0,4).map(e=>rowButton(e.title,dateName(e.day)+' '+e.time,'event:'+e.id,'date')).join('')||'<p>暂无后续考试安排</p>')+'</div>'+bottom(btn('新建考试','newClass:'+i,'add','ink')),'2026 年秋季学期');
}
function eventSheet(id){
 const e=events.find(row=>row.id===id);
 if(!e)return;
 const [,c,duration,n]=papers[e.paper];
 showPanel('event','考试安排','<div class="paper-intro"><b>'+enc(e.title)+'</b><span>'+dateName(e.day,true)+'　'+dayName(e.day)+'　'+e.time+'</span></div>'+
 infoRows([['课程',courses[c]],['考试班级',classes[e.group][0]],['考试时长',duration+' 分钟'],['试题数量',n+' 道']])+
 bottom(btn('查看试卷','paper:'+e.paper,'doc','soft')+btn('定位到日历','locate:'+e.day,'date','ink')));
}
function paperSheet(i){
 const [title,c,duration,n]=papers[i];
 showPanel('paper','试卷预览','<div class="paper-intro"><b>'+enc(title)+'</b><span>'+n+' 道题 · '+duration+' 分钟 · 100 分</span></div><h3 class="section-title">试题节选</h3><div class="samples">'+questions.filter(row=>row[0]===c).slice(-3).map(([,q,a],j)=>'<details><summary><span>'+pad(j+1)+'</span><b>'+enc(q)+'</b>'+icon('down',16)+'</summary><p>'+enc(a)+'</p></details>').join('')+'</div>'+
 bottom((i===0&&remaining().length?btn('继续阅卷','grade:next','edit','soft'):'')+btn('用此卷考试','newPaper:'+i,'add','ink')),courses[c]+' · 展开题目查看参考答案');
}
function gradeSheet(arg){
 const s=arg==='next'?remaining()[0]:students[Number(arg)];
 if(!s){navigate('marking');return}
 const marked=s.score!==null;
 const caption='数据结构与算法 · 第 32 题 / 共 32 题';
 let content='<div class="student">'+(s.face?face(s.face):'<span class="ico-bubble">'+icon('doc')+'</span>')+'<div><b>'+s.name+'</b><small>'+classes[s.group][0]+' · '+s.code+'</small></div><span class="tag '+(marked?'mint':'')+'">'+(marked?'已批阅':'待批阅')+'</span></div>'+
 '<section class="answer"><b>简答题 · 10 分</b><h3>'+questions.find(x=>x[1].startsWith('简述栈'))[1]+'</h3><p>'+s.answer+'</p></section>'+
 '<details class="rubric"><summary>评分标准'+icon('down',16)+'</summary><p>栈和队列的存取顺序各 3 分，两个对应的应用场景各 2 分。</p></details>';
 if(!marked)content+='<form id="judge" data-student="'+s.id+'"><fieldset class="marks"><legend>本题得分</legend>'+Array.from({length:11},(_,i)=>'<label><input type="radio" name="score" value="'+i+'" required><span>'+i+'</span></label>').join('')+'</fieldset>'+
 '<div class="grade-result">其余题目共 '+s.base+' 分<span id="total"></span></div>'+bottom(btn('稍后批阅','close','','soft')+submitBtn('确认评分'))+'</form>';
 else content+=infoRows([['本题得分',s.score+' / 10 分'],['试卷总分',s.score+s.base+' / 100 分']])+bottom(btn('返回','close','','soft')+(remaining().length?btn('下一份','grade:next','arrow','ink',true):''));
 showPanel('grade',marked?'答卷详情':'批阅答卷',content,caption,'review');
}
function options(arr,selected){return arr.map((label,i)=>'<option value="'+i+'"'+(i===selected?' selected':'')+'>'+enc(label)+'</option>').join('')}
function groupOptions(p,group){
 return classes.map(([name,n,c],i)=>c===courses[papers[p][1]]?'<option value="'+i+'"'+(i===group?' selected':'')+'>'+name+'</option>':'').join('');
}
function chooseTime(day,group){
 const groupId=Number(group);
 const used=onDay(day).filter(e=>e.group===groupId);
 return ['15:00','16:30','18:30','20:00'].find(t=>!used.some(e=>Math.abs(minutes(e.time)-minutes(t))<90))||'15:00';
}
function newSheet(day=model.selected,p=0,g=-1){
 if(day<demoDay)day=demoDay;
 if(g>=0)p=papers.findIndex(paper=>courses[paper[1]]===classes[g][2]);
 else g=classes.findIndex(row=>row[2]===courses[papers[p][1]]);
 showPanel('new','新建考试','<form id="exam" class="stack"><label>考试名称<input required autocomplete="off" name="title" maxlength="32" placeholder="填写考试名称" value="'+enc(papers[p][0])+'"></label>'+
 '<label>选择试卷<select name="paper">'+options(papers.map(p=>p[0]),p)+'</select></label><label>考试班级<select name="group">'+groupOptions(p,g)+'</select></label>'+
 '<div class="pair"><label>考试日期<input required name="day" type="date" min="'+demoDay+'" max="2036-12-31" value="'+day+'"></label><label>开始时间<input required name="time" type="time" value="'+chooseTime(day,g)+'"></label></div>'+
 '<p id="formError" role="alert"></p>'+bottom(btn('取消','close','','soft')+submitBtn('加入日历','date'))+'</form>','仅在演示日历中创建，不会通知真实班级');
}
function questionSheet(){
 const c=Math.max(0,model.questionCourse);
 showPanel('question','录入试题','<form id="addQuestion" class="stack"><label>课程<select name="course">'+options(courses,c)+'</select></label>'+
 '<label>简答题<textarea name="question" rows="3" required maxlength="320" placeholder="填写题目内容"></textarea></label>'+
 '<label>参考答案<textarea name="answer" rows="3" required maxlength="500" placeholder="填写参考答案"></textarea></label><p id="formError" role="alert"></p>'+
 bottom(btn('取消','close','','soft')+submitBtn('加入题库'))+'</form>','试题只保留在本次预览中');
}
function questionView(i){
 let [c,q,a]=questions[i];
 showPanel('questionView','试题详情','<div class="answer"><b>简答题</b><h3>'+enc(q)+'</h3><p>参考答案<br>'+enc(a)+'</p></div>'+bottom(btn('查看题库','page:bank','shelf','ink')),courses[c]);
}
function searchRows(v){
 const q=v.trim().toLowerCase();
 let pool=[...shortcuts.slice(0,2),...Object.entries(pages).map(([k,[label,ic]])=>[label,'前往页面',ic,'page:'+k]),['重播开场','返回工作台','rotate','replay'],['外观与动效','设置','settings','settings'],...papers.map(([t],i)=>[t,'试卷','doc','paper:'+i]),...classes.map(([n,,c],i)=>[n,c,'people','class:'+i]),...events.map(e=>[e.title,dateName(e.day)+' '+e.time,'date','event:'+e.id])];
 return pool.filter(([name,sub])=>(name+' '+sub).toLowerCase().includes(q)).slice(0,q?12:7).map(([label,note,ic,act])=>rowButton(label,note,act,ic)).join('')||'<p class="empty">没有匹配的班级、试卷或操作</p>';
}
function findSheet(){
 showPanel('find','搜索与快捷操作','<div class="find-box">'+assistantOrb()+'<input id="finder" autofocus type="search" placeholder="搜索页面、考试或班级" autocomplete="off" aria-label="搜索页面、考试或班级"></div><div class="lined-list" id="results">'+searchRows('')+'</div>','','search');
}
function exportData(){
 let table=[['教学班级','授课课程','学生人数','平均成绩'],...classes.map(([c,n,subject],i)=>[c,subject,n,classScores[i]])];
 let blob=new Blob(['\ufeff'+table.map(row=>row.join(',')).join('\r\n')],{type:'text/csv;charset=utf-8;'});
 let href=URL.createObjectURL(blob),el=document.createElement('a');
 el.href=href;el.download='智考云-班级平均成绩-演示.csv';document.body.appendChild(el);el.click();el.remove();
 setTimeout(()=>URL.revokeObjectURL(href),3000);toast('已导出 8 个班级的平均成绩');
}
function minutes(time){return +time.slice(0,2)*60+Number(time.slice(3,5))}
function saveExam(form){
 const data=Object.fromEntries(new FormData(form)),msg=$('#formError');
 const e={id:events.length,day:data.day,time:data.time,title:data.title.trim(),paper:+data.paper,group:+data.group};
 const duration=papers[e.paper][2],start=minutes(e.time);
 if(!e.title){msg.textContent='请填写考试名称';return}
 if(e.day===demoDay&&start<845){msg.textContent='请选择今天 14:05 之后的时间';return}
 if(start+duration>1440){msg.textContent='考试需要在当天结束，请调整时间';return}
 if(onDay(e.day).some(other=>e.group===other.group&&minutes(other.time)<start+duration&&start<minutes(other.time)+papers[other.paper][2])){
  msg.textContent='这个班级在该时段已有考试，请换个时间';return
 }
 events.push(e);model.selected=e.day;model.unread=true;
 recent.unshift(['刚刚','已安排'+e.title,dateName(e.day)+' '+e.time,'date','event:'+e.id]);
 closePanel(()=>{if(['home','schedule'].includes(model.page)){render({animate:false,keep:false});if(compact.matches&&model.page==='home')$('.calendar').scrollIntoView({behavior:model.reduced?'instant':'smooth',block:'center'})}else navigate('schedule');toast('已加入 '+dateName(e.day)+' 的考试日历')});
}
function saveQuestion(form){
 const d=Object.fromEntries(new FormData(form));
 if(!d.question.trim()||!d.answer.trim()){$('#formError').textContent='请完整填写题目和答案';return}
 questions.unshift([+d.course,d.question.trim(),d.answer.trim()]);model.extraQuestions++;model.questionCourse=+d.course;
 closePanel(()=>{if(model.page==='bank')render({animate:false});else navigate('bank');toast('试题已加入'+courses[+d.course]+'题库')});
}
function saveGrade(form){
 const s=students[Number(form.dataset.student)],data=new FormData(form);
 if(s.score!==null||!data.has('score'))return;
 s.score=Number(data.get('score'));
 recent.unshift(['刚刚','已批阅'+s.name+'的答卷','本题 '+s.score+' 分 · 总分 '+(s.score+s.base)+' 分','checked','grade:'+s.id]);
 closePanel(()=>{syncGrade();toast('已批阅 '+s.name+' 的答卷，进度 '+progress()+'%')});
}
