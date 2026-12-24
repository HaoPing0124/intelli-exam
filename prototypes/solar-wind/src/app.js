const desk=$('#desk'), workspace=$('#workspace'), view=$('#view'), sheet=$('#sheet'), body=$('#sheetBody'), railEl=$('#rail'), dockEl=$('#dock');
function trackNav(){
 const page=model.page;
 $$('#rail [data-tab], #dock [data-tab]').forEach(el=>{
  if(el.dataset.tab===page||(el.dataset.tab==='more'&&!['home','analytics','schedule','marking'].includes(page)))el.setAttribute('aria-current','page');
  else el.removeAttribute('aria-current');
 });
 const active=$('[aria-current]',railEl),selected=$('[aria-current]',dockEl);
 $('.selection').style.transform='translateY('+active.offsetTop+'px)';
 $('.dock-select').style.transform='translateX('+selected.offsetLeft+'px)';
 $('.grading-count').textContent=remaining().length;
 $('.grading-count').hidden=!remaining().length;
 document.body.classList.toggle('seen',!model.unread);
}
let enterTimer,irisTimer,navTimer,tipTimer,dialogTimer,noticeTimer;
let currentPanel='',lastTrigger=null,queuedPage=null;
const tooltip=$('#tooltip');
function hideTip(){clearTimeout(tipTimer);tooltip.classList.remove('show')}
function showTip(el){
 hideTip();
 if(!el||compact.matches||sheet.open||(model.expanded&&railEl.contains(el)))return;
 tipTimer=setTimeout(()=>{
  if(!el.isConnected||(!el.matches(':hover')&&!el.matches(':focus-visible')))return;
  tooltip.textContent=el.dataset.tip;
  const r=el.getBoundingClientRect(),isRail=railEl.contains(el);
  const left=isRail?r.right+17:r.left+r.width/2-tooltip.offsetWidth/2;
  const top=isRail?r.top+(r.height-tooltip.offsetHeight)/2:r.top-tooltip.offsetHeight-10;
  tooltip.style.left=Math.max(6,Math.min(left,innerWidth-tooltip.offsetWidth-6))+'px';
  tooltip.style.top=Math.max(8,top)+'px';
  tooltip.classList.add('show');
 },230)
}
function toast(text){
 const status=$('#status');
 clearTimeout(noticeTimer);status.textContent=text;status.classList.add('show');
 noticeTimer=setTimeout(()=>status.classList.remove('show'),2550);
}
const seenObserver=new IntersectionObserver(entries=>{
 for(const e of entries)if(e.isIntersecting){
  e.target.classList.remove('await');e.target.classList.add('played');seenObserver.unobserve(e.target)
 }
},{root:workspace,threshold:0.035,rootMargin:'0px 0px -8px 0px'});
function render({animate=true,keep=false}={}){
 const top=keep?workspace.scrollTop:0;
 clearTimeout(enterTimer);clearTimeout(navTimer);queuedPage=null;
 seenObserver.disconnect();view.className=model.page==='home'?'is-home':'';
 view.innerHTML=views[model.page]();
 workspace.scrollTop=top;
 document.title=pages[model.page][0]+' · 智考云 IntelliExam';
 trackNav();
 if(animate&&!model.reduced){
  view.classList.add('entering');
  enterTimer=setTimeout(()=>view.classList.remove('entering'),2360);
 }
 $$('.rise',view).forEach(el=>{
  if(model.reduced)return;
  el.classList.add('await');seenObserver.observe(el)
 });
}
function intro(){
 clearTimeout(irisTimer);hideTip();document.body.classList.remove('intro');
 if(!model.reduced){
  void desk.offsetWidth;document.body.classList.add('intro');
  irisTimer=setTimeout(()=>document.body.classList.remove('intro'),1450);
 }
 model.page='home';render()
}
function navigate(page){
 if(!Object.hasOwn(views,page))return;
 if(page===model.page&&!queuedPage){workspace.scrollTo({top:0,behavior:model.reduced?'instant':'smooth'});return}
 hideTip();clearTimeout(navTimer);queuedPage=page;
 const old=model.page;
 model.page=page;trackNav();model.page=old;
 const commit=()=>{model.page=page;render();workspace.focus({preventScroll:true})};
 if(model.reduced){commit();return}
 view.classList.add('leaving');
 navTimer=setTimeout(commit,198);
}
function openRail(expand){
 model.expanded=expand;hideTip();
 desk.classList.toggle('expanded',expand);$('#expand').setAttribute('aria-expanded',String(expand));$('#expand').setAttribute('aria-label',expand?'收起侧栏':'展开侧栏');
}
function chooseDay(day){
 const prev=model.selected;
 model.selected=day;
 if(model.page==='schedule'){
  const container=$('#monthView');
  const sameMonth=prev.slice(0,7)===day.slice(0,7);
  if(sameMonth){
   $$('.month-cell',container).forEach(el=>{
    const isSel=el.dataset.act==='pick:'+day;
    el.setAttribute('aria-pressed',String(isSel));
    if(isSel&&!model.reduced){el.animate([{transform:'scale(.84)'},{transform:'scale(1.06)',offset:.65},{transform:'none'}],{duration:360,easing:'cubic-bezier(.22,1,.36,1)'})}
   });
   const sched=$('.schedule-list',container);
   const titleEl=$('.cal-title',sched);
   titleEl.innerHTML=calTitle();
   if(!model.reduced)titleEl.animate([{opacity:.2,filter:'blur(6px)',transform:'translateY(8px)'},{opacity:1,filter:'none',transform:'none'}],{duration:380,easing:'cubic-bezier(.22,1,.36,1)'});
   const list=$('.events',sched);
   list.classList.remove('switching');void list.offsetWidth;list.classList.add('switching');
   list.innerHTML=eventList(day);list.scrollTop=0;
  }else{
   container.innerHTML=monthBody();
   const dir=day<prev?-16:16;
   if(!model.reduced){
    $('.month-grid',container).animate([{opacity:0,transform:'translateX('+dir+'px)'},{opacity:1,transform:'none'}],{duration:420,easing:'cubic-bezier(.22,1,.36,1)'});
    $('.month .panel-heading h2',container).animate([{opacity:.25,transform:'translateY(6px)'},{opacity:1,transform:'none'}],{duration:340,easing:'cubic-bezier(.22,1,.36,1)'});
    $('.schedule-list .cal-title',container).animate([{opacity:.2,filter:'blur(6px)',transform:'translateY(8px)'},{opacity:1,filter:'none',transform:'none'}],{duration:380,easing:'cubic-bezier(.22,1,.36,1)'});
   }
   $('.events',container).classList.add('switching');
  }
  const activeCell=$('.month-cell[aria-pressed=true]',container);
  if(activeCell)activeCell.focus({preventScroll:true});
  return
 }
 if(model.page!=='home')return;
 const cal=$('.calendar');
 $('.cal-title',cal).innerHTML=calTitle();
 if(!model.reduced)$('.cal-title',cal).animate([{opacity:.3,transform:'translateY(6px)'},{opacity:1,transform:'none'}],{duration:375,easing:'cubic-bezier(.22,1,.36,1)'});
 const dates=datesInWeek(day);
 if(!dates.includes(prev))$('.week',cal).outerHTML=weekPicker();
 else {
  $$('.day',cal).forEach((el,i)=>el.setAttribute('aria-pressed',String(day===dates[i])));
  $('.day-bg',cal).style.setProperty('--index',dates.indexOf(day));
 }
 const list=$('.events',cal);list.classList.remove('switching');void list.offsetWidth;list.classList.add('switching');list.innerHTML=eventList(day,true);list.scrollTop=0;
}
function changePeriod(index){
 model.period=index;
 $('.switch-bg').style.setProperty('--index',index);
 $$('.segments button').forEach((b,i)=>b.setAttribute('aria-pressed',String(index===i)));
 const plot=$('#plot');plot.classList.add('refresh');plot.innerHTML=trendPlot();
}
function syncGrade(){
 if(model.page!=='home'){render({animate:false,keep:true});return}
 const a=$('.arc'),old=a.getAttribute('stroke-dashoffset');
 const metric=$$('.metric')[2];
 $('.focus-card').outerHTML=hero();
 const tpl=document.createElement('template');tpl.innerHTML=cards();
 metric.replaceWith($$('.metric',tpl.content)[2]);
 trackNav();
 if(model.reduced)return;
 const arc=$('.arc');
 arc.animate([{strokeDashoffset:old},{strokeDashoffset:String(100-progress())}],{duration:740,easing:'ease-out'});
 $$('.meter,.mini-metrics>div:nth-child(n+2) .counter,.metric.coral .counter,.portrait.scored').forEach(el=>el.animate([{transform:'scale(.91)',opacity:.5},{transform:'scale(1.055)',opacity:1,offset:.61},{transform:'none',opacity:1}],{duration:560,easing:'ease-out'}));
}
function applyAppearance(){
 document.body.classList.toggle('reduce',model.reduced);
 document.body.dataset.palette=model.wall;
 document.body.dataset.wall=model.wall==='prism'?'project':model.wall;
 $('meta[name="theme-color"]').content=({prism:'#c6e2ef',project:'#f3f6f4',dawn:'#eed5c8',mist:'#d5e7fc',dusk:'#433446'})[model.wall];
 window.dispatchEvent(new Event('ie:appearance'));
 if(model.reduced){
  document.body.classList.remove('intro');view.classList.remove('entering');
  $('.room').style.transform='none';$$('.rise').forEach(el=>el.classList.remove('await'));
 }else $('.room').style.removeProperty('transform');
}
const actions={
 signout:()=>closePanel(exitDemo),
 expand:()=>openRail(!model.expanded),replay:()=>closePanel(intro),page:k=>closePanel(()=>navigate(k)),
 close:()=>closePanel(),period:i=>changePeriod(+i),activity:activitySheet,profile:profileSheet,settings:settingsSheet,
 more:moreSheet,find:findSheet,grade:gradeSheet,question:questionSheet,questionView:i=>questionView(+i),
 event:id=>eventSheet(+id),paper:id=>paperSheet(+id),class:i=>classSheet(+i),
 new:day=>newSheet(day||model.selected),newPaper:id=>newSheet(model.selected,+id),newClass:i=>newSheet(model.selected,0,+i),
 download:exportData,pick:chooseDay,locate:day=>{closePanel(()=>{if(model.page==='schedule')chooseDay(day);else{model.selected=day;navigate('schedule')}})},
 month:diff=>{const d=asDate(model.selected);d.setDate(1);d.setMonth(d.getMonth()+Number(diff));chooseDay(toKey(d))},
 wall:id=>{model.wall=id;applyAppearance();$$('.swatches button',body).forEach(btn=>btn.setAttribute('aria-pressed',String(btn.dataset.act==='wall:'+id)))},
 reduce:()=>{model.reduced=!model.reduced;applyAppearance();$('[role=switch]',body).setAttribute('aria-checked',String(model.reduced));$('[data-act=replay]',body).disabled=model.reduced}
};
document.addEventListener('click',e=>{
 const el=e.target.closest('[data-act]');
 if(model.expanded&&innerWidth<1180&&!compact.matches&&(e.target===desk||(el&&railEl.contains(el)&&el.dataset.act!=='expand')))openRail(false);
 hideTip();
 const col=e.target.closest('.plot-col');
 $$('.plot-col.on').forEach(c=>{if(c!==col)c.classList.remove('on')});
 if(col){col.classList.toggle('on');return}
 if(!el||el.disabled)return;
 const [key,arg]=el.dataset.act.split(':');
 if(queuedPage&&key!=='page'){clearTimeout(navTimer);queuedPage=null;view.classList.remove('leaving');trackNav()}
 if(Object.hasOwn(actions,key))actions[key](arg);
});
sheet.addEventListener('cancel',e=>{e.preventDefault();closePanel()});
let outside=false;
sheet.addEventListener('pointerdown',e=>{outside=e.target===sheet});
sheet.addEventListener('click',e=>{if(e.target===sheet&&outside)closePanel();outside=false});
body.addEventListener('submit',e=>{
 e.preventDefault();const form=e.target;
 if(sheet.classList.contains('closing'))return;
 if(form.id==='judge')saveGrade(form);
 if(form.id==='exam')saveExam(form);
 if(form.id==='addQuestion')saveQuestion(form);
});
document.addEventListener('input',e=>{
 const el=e.target;
 if(el.id==='finder')$('#results').innerHTML=searchRows(el.value);
 if(el.name==='score'){
  const s=students[Number($('#judge').dataset.student)];
  $('#total').textContent='总分 '+(s.base+Number(el.value))+' / 100';
 }
 if(el.closest('form')&&$('#formError'))$('#formError').textContent='';
});
document.addEventListener('change',e=>{
 const el=e.target;
 if(el.id==='courseFilter'){model.questionCourse=+el.value;const q=$('#questions');q.classList.remove('switching');void q.offsetWidth;q.classList.add('switching');q.innerHTML=bankList()}
 if(el.name==='paper'&&el.form.id==='exam'){
  const p=Number(el.value);el.form.elements.namedItem('title').value=papers[p][0];el.form.elements.group.innerHTML=groupOptions(p,-1);
 }
});
document.addEventListener('keydown',e=>{
 if(document.body.classList.contains('visiting'))return;
 if((e.metaKey||e.ctrlKey)&&e.key.toLowerCase()==='k'){
  e.preventDefault();if(!sheet.open)findSheet();else if(currentPanel==='find')closePanel();return;
 }
 if(e.key==='Escape'&&!sheet.open){
  if($('.plot-col.on'))$('.plot-col.on').classList.remove('on');
  else if(model.expanded)openRail(false);
 }
 if(currentPanel==='find'&&['ArrowDown','ArrowUp','Enter'].includes(e.key)){
  const found=$$('#results button');if(!found.length)return;
  if(e.key==='Enter'&&e.target.id==='finder'){e.preventDefault();found[0].click();return}
  if(e.key.startsWith('Arrow')){
   e.preventDefault();let i=found.indexOf(document.activeElement);
   if(e.key==='ArrowUp'&&i<1)$('#finder').focus();
   else found[(i+(e.key==='ArrowDown'?1:-1))%found.length].focus();
  }
 }
});
document.addEventListener('pointerover',e=>{if(e.pointerType==='mouse')showTip(e.target.closest('[data-tip]'))});
document.addEventListener('pointerout',e=>{if(!e.relatedTarget||e.target.closest('[data-tip]')!==e.relatedTarget.closest?.('[data-tip]'))hideTip()});
document.addEventListener('focusin',e=>{if(e.target.matches(':focus-visible'))showTip(e.target.closest('[data-tip]'))});
workspace.addEventListener('scroll',hideTip,{passive:true});
let lastPoint,queued=false;
document.addEventListener('pointermove',e=>{
 if(document.body.classList.contains('visiting')||compact.matches||e.pointerType!=='mouse'||model.reduced||sheet.open)return;
 lastPoint=[e.clientX/innerWidth-.5,e.clientY/innerHeight-.5];if(queued)return;queued=true;
 requestAnimationFrame(()=>{
  const [x,y]=lastPoint;
  const room=$('.room');room.style.setProperty('--shift-x',(-x*18).toFixed(1)+'px');room.style.setProperty('--shift-y',(-y*14).toFixed(1)+'px');
  const ring=$('.orbit');if(ring){ring.style.setProperty('--ring-x',(x*7).toFixed(1)+'px');ring.style.setProperty('--ring-y',(y*8).toFixed(1)+'px')}
  queued=false;
 })
},{passive:true});
railEl.innerHTML=rail();dockEl.innerHTML=dock();
$$('.nav-row,.profile',railEl).forEach((el,i)=>el.style.setProperty('--idx',i));
applyAppearance();
window.addEventListener('resize',()=>{hideTip();if(compact.matches)openRail(false);trackNav()},{passive:true});
new ResizeObserver(trackNav).observe($('.nav-list'));
prefReduce.addEventListener('change',e=>{model.reduced=e.matches;applyAppearance();if(currentPanel==='settings')settingsSheet()});
document.fonts.ready.then(trackNav);
