/* Local design review only. This page makes no requests and never retains form input. */
const gate=$('#gate'),frame=$('#frame'),auth=$('#auth'),access=$('#access');
const accountField=$('#accessId'),codeField=$('#accessCode'),accessError=$('#accessError');
const root=document.body;
let place='lake',busy=false,movingIn,returnTo=null,loginTimer,closeTimer;
const getMode=()=>location.hash.slice(1)||new URLSearchParams(location.search).get('view')||'lake';
const effect=makeLighting();
const scenes=$$('.scenes button');
const tabMeta={lake:'#8bb6d8',glow:'#ffffff'};
$$('[data-draw]').forEach(el=>{const n=el.dataset.draw;el.innerHTML=icon(n,20,n==='ne'||n==='arrow'?2:1.75)});
$('.welcome-icon').append($('.ie-monogram').cloneNode(true));
function motionUi(){
 const text=model.reduced?'开启动效':'暂停动效';
 const el=$('#motion');
 el.title=text;el.setAttribute('aria-label',text);
 el.setAttribute('aria-pressed',String(model.reduced));
 el.innerHTML='<span data-draw="motion">'+icon(model.reduced?'play':'pause',19,2)+'</span>';
}
function setLocation(hash){
 if(location.hash==='#'+hash)return;
 try{history.replaceState(null,'','#'+hash)}catch{}
}
function setMeta(){
 if(root.classList.contains('visiting')){
  document.title=(place==='lake'?'湖畔':'流光')+' · 登录智考云 IntelliExam';
  $('meta[name="theme-color"]').content=tabMeta[place];
 }
}
function refreshScene(mode,replay=false){
 place=mode==='glow'?'glow':'lake';
 root.dataset.gate=place;
 scenes.forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.place===place)));
 gate.classList.remove('arriving');
 if(!model.reduced){
  void frame.offsetWidth;gate.classList.add('arriving');
 }
 setMeta();motionUi();
 effect.start(place,replay);
}
function setScene(mode){
 if(place===mode||busy)return;
 setLocation(mode);refreshScene(mode);
}
function openAccess(){
 if(auth.open||busy)return;
 returnTo=document.activeElement;
 resetFields();
 root.classList.add('auth-on');
 auth.showModal();
 if(innerWidth>=760&&!matchMedia('(pointer:coarse)').matches)accountField.focus({preventScroll:true});
 else $('.auth-close').focus({preventScroll:true});
 effect.freeze(true);
}
function resetFields(){
 access.reset();accessError.textContent='';
 [accountField,codeField].forEach(el=>el.removeAttribute('aria-invalid'));
 reveal(false);
 auth.classList.remove('closing');
 $('#logIn').classList.remove('pending');
 $('#logIn').disabled=false;
 $('#logIn span').textContent='登录工作台';
 $('#logIn [data-draw]').innerHTML=icon('arrow',18,2);
}
function closeAccess(immediate=false){
 if(!auth.open)return;
 clearTimeout(loginTimer);clearTimeout(closeTimer);busy=false;
 const close=()=>{
  auth.close();resetFields();root.classList.remove('auth-on');
  if(!immediate&&returnTo?.isConnected)returnTo.focus({preventScroll:true});
  returnTo=null;effect.freeze(false)
 };
 if(model.reduced||immediate){close();return}
 auth.classList.add('closing');closeTimer=setTimeout(close,235);
}
function reveal(show){
 codeField.type=show?'text':'password';
 const peek=$('#peek');peek.innerHTML=icon(show?'eyeOff':'eye',18,1.75);
 peek.setAttribute('aria-label',show?'隐藏密码':'显示密码');peek.setAttribute('aria-pressed',String(show));
}
function showError(el,message){
 accessError.textContent=message;
 el.setAttribute('aria-invalid','true');
 el.focus({preventScroll:false});
 if(!model.reduced)el.parentElement.animate([{transform:'translateX(-5px)'},{transform:'translateX(4px)'},{transform:'translateX(-3px)'},{transform:'none'}],{duration:270});
}
function enterDemo(target='home',direct=false){
 if(!root.classList.contains('visiting'))return;
 clearTimeout(movingIn);clearTimeout(loginTimer);
 busy=false;closeAccess(true);hideTip();
 root.classList.remove('visiting','intro');gate.inert=true;desk.inert=false;
 effect.stop();applyAppearance();model.page=Object.hasOwn(views,target)?target:'home';
 openRail(false);
 if(!direct)setLocation('desk');
 if(!model.reduced&&!direct){
  gate.classList.add('depart');
  movingIn=setTimeout(()=>gate.classList.remove('depart'),680);
  render();workspace.focus({preventScroll:true});
 }else if(model.page==='home')intro();
 else render();
}
function exitDemo(mode=place){
 if(root.classList.contains('visiting'))return;
 clearTimeout(movingIn);clearTimeout(irisTimer);clearTimeout(enterTimer);clearTimeout(navTimer);clearTimeout(noticeTimer);queuedPage=null;
 hideTip();$('#status').classList.remove('show');
 gate.classList.remove('depart');root.classList.remove('intro');
 root.classList.add('visiting');gate.inert=false;desk.inert=true;
 view.replaceChildren();seenObserver.disconnect();
 setLocation(mode);refreshScene(mode,true);$('#gateBrand').focus({preventScroll:true});
}
gate.addEventListener('click',e=>{
 const button=e.target.closest('button');
 if(!button||busy)return;
 if(button.dataset.place){setScene(button.dataset.place);return}
 if(button.hasAttribute('data-open'))openAccess();
 if(button.dataset.enter)enterDemo(button.dataset.enter);
 if(button.id==='gateBrand')refreshScene(place,true);
 if(button.id==='motion'){
  model.reduced=!model.reduced;applyAppearance();
 }
});
$('.scenes').addEventListener('keydown',e=>{
 if(e.key!=='ArrowLeft'&&e.key!=='ArrowRight')return;
 e.preventDefault();setScene(place==='lake'?'glow':'lake');$('.scenes [aria-pressed="true"]').focus()
});
auth.addEventListener('cancel',e=>{e.preventDefault();closeAccess()});
let fromOutside=false;
auth.addEventListener('pointerdown',e=>fromOutside=e.target===auth);
auth.addEventListener('click',e=>{
 if((e.target===auth&&fromOutside)||e.target.closest('.auth-close')){closeAccess();return}
 if(busy)return;
 if(e.target.closest('[data-enter]'))enterDemo();
 if(e.target.closest('#peek'))reveal(codeField.type==='password');
 if(e.target.closest('#fillDemo')){
  accountField.value='lin.teacher';codeField.value='demo2026';accessError.textContent='';
  [accountField,codeField].forEach(el=>{el.removeAttribute('aria-invalid');if(!model.reduced)el.animate([{opacity:.1,transform:'translateY(5px)'},{opacity:1,transform:'none'}],{duration:350})});
  $('#logIn').focus({preventScroll:true})
 }
});
access.addEventListener('input',e=>{accessError.textContent='';e.target.removeAttribute('aria-invalid')});
access.addEventListener('submit',e=>{
 e.preventDefault();if(busy||auth.classList.contains('closing'))return;
 if(!accountField.value.trim())return showError(accountField,'请填写演示账号');
 if(!codeField.value)return showError(codeField,'请填写演示密码');
 if(accountField.value.trim()!=='lin.teacher'||codeField.value!=='demo2026')return showError(accountField,'请使用演示账号');
 busy=true;
 $('#logIn').disabled=true;$('#logIn').classList.add('pending');$('#logIn span').textContent='正在进入…';
 $('#logIn [data-draw]').replaceChildren();
 if(model.reduced)enterDemo();
 else loginTimer=setTimeout(()=>enterDemo(),540);
});
window.addEventListener('ie:appearance',()=>{
 motionUi();setMeta();effect.motion();
});
window.addEventListener('hashchange',()=>{
 const mode=getMode();
 if(mode==='desk'){enterDemo('home',true);return}
 const next=mode==='glow'?'glow':'lake';
 if(!root.classList.contains('visiting')){if(sheet.open)closePanel(()=>exitDemo(next));else exitDemo(next)}
 else {closeAccess(true);refreshScene(next)}
});
const initMode=getMode();
if(initMode==='desk'){enterDemo('home',true)}
else refreshScene(initMode,true);
