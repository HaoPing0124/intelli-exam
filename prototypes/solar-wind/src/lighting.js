/* A small standalone 2D drawing engine. Only one scene is ever scheduled. */
function makeLighting(){
 const sea=$('#currents'),beam=$('#spectrum');
 const water=sea.getContext('2d'),glass=beam.getContext('2d',{alpha:false});
 const panel=$('#frame'),input={x:0,y:0,targetX:0,targetY:0};
 const tau=2*Math.PI,{sin,cos,abs,max,min,pow,exp,sqrt}=Math;
 let box,view='lake',busy=false,active=false,id=0,lastTime=0,t=0,drawTime=0,batch=0,pauseTime=0;
 let w=0,h=0,dx=0,dy=0,scale=1,spread=0,lineY=0;
 let seed=73;
 const rnd=()=>{seed=(seed*1664525+1013904223)>>>0;return seed/4294967296};
 const lights=[.483,.529,.554,.581,.602,.636,.696,.733,.762,.797,.829,.881,.9,.949,.979,.994];
 const sparkles=Array.from({length:1150},(_,i)=>{
  const depth=pow(rnd(),1.6);
  return {u:i<720?lights[i%lights.length]+(rnd()-.5)*(.012+.038*depth):rnd(),v:depth,phase:rnd()*tau,len:2+rnd()*16,sp:.85+rnd()*2.4,gold:i<720};
 });
 const fog=Array.from({length:24},(_,i)=>({u:rnd()*.62-.04,v:.115+rnd()*.172,s:.032+rnd()*.094,p:rnd()*tau,j:.35+rnd()*.66}));
 const pools=[];
 const puff=document.createElement('canvas');puff.height=puff.width=172;
 const shade=puff.getContext('2d'),f=shade.createRadialGradient(86,86,0,86,86,86);
 f.addColorStop(0,'#effbffea');f.addColorStop(.6,'#d2edf857');f.addColorStop(1,'#a3e0fa00');shade.fillStyle=f;shade.fillRect(0,0,172,172);
 function layout(){
  if(!active)return;
  box=panel.getBoundingClientRect(); w=panel.clientWidth;h=panel.clientHeight;
  if(!w||!h)return;
  if(view==='lake'){
   let r=min(1.6,devicePixelRatio||1,1960/w);
   sea.width=Math.round(w*r);sea.height=Math.round(h*r);
   water.setTransform(r,0,0,r,0,0);
   scale=max(w/1672,h/941);
   const weight=(parseFloat(getComputedStyle(panel).getPropertyValue('--lake-x'))||50)/100;
   dx=(w-1672*scale)*weight;dy=(h-941*scale)/2;
   lineY=dy+620*scale;spread=941*scale*.34;
  }else{
   const bw=beam.clientWidth,bh=beam.clientHeight;
   beam.width=max(280,min(524,Math.ceil(bw*.4)));beam.height=max(152,Math.round(beam.width*bh/max(bw,1)));
   batch=glass.createImageData(beam.width,beam.height);
  }
  paint();
 }
 function lake(){
  const p=water;
  p.clearRect(0,0,w,h);
  const sw=1672*scale,sh=941*scale;
  // Different layers of mountain fog, drifting at different speeds.
  for(const a of fog){
   let x=dx+sw*(a.u+.053*sin(a.j*t*.22+a.p)+input.x*.016*a.j),y=dy+sh*(a.v+.012*cos(a.p+t*.23));
   const fw=a.s*sw*3.5,fh=fw*(.135+.04*a.j);
   p.globalAlpha=.063+.057*sin(a.p+t*.37);
   p.drawImage(puff,x-fw*.5,y-fh*.5,fw,fh);
  }
  p.globalAlpha=1;
  // A small flock follows an arc across the distant treeline.
  const flight=(t*.020+.289)%1;
  const skyX=sw*(1.16*flight-.08)+dx, skyY=sh*(.165+.046*cos(flight*5.8))+dy;
  p.strokeStyle='#112d44aa';p.lineCap='round';
  for(let i=0;i<5;i++){
   const x=skyX+(i-2)*sw*.019, y=skyY+sh*((i%2)*.014+.009*sin(t*.86+i));
   const size=scale*(5+(i%3)*1.6), flap=sin(t*4.1+i*1.24)*.37;
   p.lineWidth=max(.68,scale*1.4);
   p.beginPath();p.moveTo(x-size,y+flap*size);p.quadraticCurveTo(x-size*.46,y-size*.24,x,y+size*.18);p.quadraticCurveTo(x+size*.46,y-size*.28,x+size,y+flap*size);p.stroke();
  }
  if(lineY>=h)return;
  // Depth-projected wave crests. The lights on the opposite bank reflect in individual
  // streaks whose foreshortening, speed and specular falloff vary with distance.
  const edge=lineY;
  p.save();p.beginPath();p.rect(0,edge,w,h-edge);p.clip();
  p.fillStyle='rgba(4,42,69,.23)';p.fillRect(0,edge,w,h-edge);
  for(const a of sparkles){
   const v=a.v, z=.33+v*.97, ph=a.phase+t*a.sp*.74;
   const k=t*2.22-v*73+a.u*19.4;
   const dx1=sin(k+ph*.16)+.54*sin(t*1.33-v*166+a.u*24)+.22*sin(2*ph+v*232);
   const spec=cos(dx1*2.55+ph*.4);
   let x=dx+a.u*sw+scale*z*(dx1*9+8*sin(ph)),y=edge+spread*v+scale*z*(1.6*dx1+3*cos(ph));
   if(y>h+8||x<-36||x>w+36)continue;
   const gain=.31+.69*spec*spec;
   const width=scale*z*a.len*(1.25+.52*dx1);
   p.globalAlpha=(a.gold?.77:.34)*gain;
   p.fillStyle=spec<-.08?'#062540':a.gold?(v<.52?'#ffdf9b':'#ffa76d'):'#8fdef7';
   p.beginPath();p.ellipse(x,y,max(.5,width),max(.34,z*scale*(a.gold?1.15:.76)),.013*dx1,0,tau);p.fill();
  }
  p.globalAlpha=1;
  // Pointer disturbances are damped wave packets. Elliptical projection follows depth.
  for(let k=pools.length-1;k>=0;k--){
   const r=pools[k],age=t-r.at;
   if(age>2.45){pools.splice(k,1);continue}
   for(let n=0;n<4;n++){
    const q=age-.16*n;if(q<=0)continue;
    const radius=(22+sqrt(q)*108)*r.speed;
    p.globalAlpha=.45*max(0,1-age/2.45)*(1-.17*n)*min(1,5*q);
    p.lineWidth=max(.8,1.6-q*.6);
    p.strokeStyle=n%2?'#063c54':'#c5e9ff';
    p.beginPath();p.ellipse(r.x,r.y,radius,radius*.165,0,0,tau);p.stroke()
   }
  }
  p.restore();
 }
 function colorLight(){
  if(!batch)return;
  const b=batch.data,width=batch.width,height=batch.height;
  const a=t*.6,A=sin(a*.78),B=cos(a*.69),C=cos(a*1.27);
  const cx=.50+input.x*.105+.043*A,cy=.508+input.y*.065+.026*B;
  const th=.4*A-.12+input.x*.32,co=cos(th),si=sin(th);
  const ribs=max(22,beam.clientWidth/23);
  const drift=new Float32Array(width),shade=new Float32Array(width);
  const edge=new Float32Array(width),note=new Float32Array(width);
  for(let x=0;x<width;x++){
   const u=x/width, phase=(u*ribs)%1,arc=2*phase-1;
   const l=abs(arc);
   drift[x]=(.005*arc+.0053*arc*l*l)*min(1,abs(u-.5)*6+.16);
   shade[x]=1+sin(phase*tau)*.034-.052*l*l*l;
   edge[x]=.093*sin(8*u+a*1.12)+.034*sin(15*u-.6*a);
   note[x]=.073*cos(8*u-a*.93)+.03*sin(16*u+.75*a);
  }
  // Continuous density fields form a translucent, folding ribbon behind the glass.
  for(let y=0,i=0;y<height;y++){
   const v=y/height;
   const row=(v-cy)*.76;
   const skew=.058*sin(a+.8+v*6)+.021*sin(a*.75+v*13);
   for(let x=0;x<width;x++,i+=4){
    let u=x/width-cx+drift[x];
    let px=(u+skew)*co-row*si,py=(u+skew)*si+row*co;
    let lx=(px+.085+.038*B),ly=py-edge[x]+.018*C;
    const c1=exp(-lx*lx*21-ly*ly*15);
    let rx=px-.134-.032*A,ry=py-note[x]-.041;
    const c2=exp(-rx*rx*28-ry*ry*27);
    let sx=.72*px+.7*py-.028*B, sy=.72*py-.7*px-.036*C;
    const seam=exp(-sx*sx*155-sy*sy*23);
    let depth=exp(-((px+.078*C)**2)*51-(py+.039*B+edge[x]*.52)**2*76);
    let gold=exp(-((px-.135+.065*A)**2)*67-(py-.138+note[x])**2*105);
    const weight=min(.99,c1*.96+c2*.93+seam*.5);
    const pink=min(1,(c2*.86+seam*.65)*(1-.58*depth));
    const cyan=exp(-((px+.135)**2)*21-(py-.115+edge[x])**2*54);
    const shine=shade[x];
    let R=3+min(.99,pink*1.27)*268+gold*110;
    let G=168-108*depth+70*cyan-47*pink+91*gold;
    let H=217-67*depth+28*cyan-126*pink+17*seam+25*gold;
    b[i]=255+weight*(R*shine-255);
    b[i+1]=255+weight*(G*shine-255);
    b[i+2]=255+weight*(H*shine-255);b[i+3]=255;
   }
  }
  glass.putImageData(batch,0,0);
 }
 function paint(){
  if(!active||!w||!h)return;
  if(view==='lake')lake();else colorLight()
 }
 function run(now){
  id=0;
  if(!active||model.reduced||busy||document.hidden)return;
  const dt=now-lastTime;
  if(!lastTime||dt>=1000/(view==='glow'?30:36)-.65){
   if(lastTime)t+=min(dt,112)/1000;
   lastTime=now;
   input.x+=(input.targetX-input.x)*.077;input.y+=(input.targetY-input.y)*.077;
   paint();drawTime=now;
  }
  id=requestAnimationFrame(run);
 }
 function motion(){
  cancelAnimationFrame(id);lastTime=0;
  if(active&&!model.reduced&&!busy&&!document.hidden)id=requestAnimationFrame(run);
 }
 function stop(){
  cancelAnimationFrame(id);active=false;busy=false;pools.length=0;lastTime=0;
 }
 function start(mode,reset){
  view=mode;active=true;busy=false;
  if(reset)t=0;
  pools.length=0;
  layout();motion()
 }
 const observe=new ResizeObserver(()=>layout());
 observe.observe(panel);observe.observe(beam);
 document.addEventListener('visibilitychange',motion);
 gate.addEventListener('pointermove',e=>{
  if(!active||model.reduced||e.pointerType!=='mouse'||busy)return;
  input.targetX=e.clientX/innerWidth-.5;input.targetY=e.clientY/innerHeight-.5;
  if(view==='lake'&&t-pauseTime>.19&&!e.target.closest('button')){
   const x=e.clientX-box.left,y=e.clientY-box.top;
   if(y>lineY){pools.push({x,y,at:t,speed:.7+.48*(y-lineY)/spread});pauseTime=t}
  }
 },{passive:true});
 gate.addEventListener('pointerleave',()=>{input.targetX=input.targetY=0});
 gate.addEventListener('pointerdown',e=>{
  if(!active||model.reduced||!box||busy||e.target.closest('button'))return;
  const x=e.clientX-box.left,y=e.clientY-box.top;
  if(view==='lake'&&y>lineY)pools.push({x,y,at:t,speed:1.05});
  else if(view==='glow'){input.x=2*(x/w-.5);input.y=1.7*(y/h-.5)}
 },{passive:true});
 return {start,stop,motion,freeze(value){busy=value;motion()}};
}
