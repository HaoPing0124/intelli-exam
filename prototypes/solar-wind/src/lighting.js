/* Standalone 2D glow renderer (autonomous flow, unaffected by pointer movement). */
function makeLighting(){
 const beam=$('#spectrum');
 const glass=beam?beam.getContext('2d',{alpha:false}):null;
 const panel=$('#frame');
 const tau=2*Math.PI,{sin,cos,abs,max,min,exp}=Math;
 let busy=false,active=false,id=0,lastTime=0,t=0,batch=0;
 let w=0,h=0;
 function layout(){
  if(!active||!beam||!glass)return;
  w=panel.clientWidth;h=panel.clientHeight;
  if(!w||!h)return;
  const bw=beam.clientWidth,bh=beam.clientHeight;
  beam.width=max(280,min(524,Math.ceil(bw*.4)));
  beam.height=max(152,Math.round(beam.width*bh/max(bw,1)));
  batch=glass.createImageData(beam.width,beam.height);
  paint();
 }
 function colorLight(){
  if(!batch||!glass)return;
  const b=batch.data,width=batch.width,height=batch.height;
  const a=t*.6,A=sin(a*.78),B=cos(a*.69),C=cos(a*1.27);
  const cx=.50+.043*A,cy=.508+.026*B;
  const th=.4*A-.12,co=cos(th),si=sin(th);
  const ribs=max(22,beam.clientWidth/23);
  const drift=new Float32Array(width),shade=new Float32Array(width);
  const edge=new Float32Array(width),note=new Float32Array(width);
  for(let x=0;x<width;x++){
   const u=x/width,phase=(u*ribs)%1,arc=2*phase-1;
   const l=abs(arc);
   drift[x]=(.005*arc+.0053*arc*l*l)*min(1,abs(u-.5)*6+.16);
   shade[x]=1+sin(phase*tau)*.034-.052*l*l*l;
   edge[x]=.093*sin(8*u+a*1.12)+.034*sin(15*u-.6*a);
   note[x]=.073*cos(8*u-a*.93)+.03*sin(16*u+.75*a);
  }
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
    let sx=.72*px+.7*py-.028*B,sy=.72*py-.7*px-.036*C;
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
  colorLight();
 }
 function run(now){
  id=0;
  if(!active||model.reduced||busy||document.hidden)return;
  const dt=now-lastTime;
  if(!lastTime||dt>=1000/30-.65){
   if(lastTime)t+=min(dt,112)/1000;
   lastTime=now;
   paint();
  }
  id=requestAnimationFrame(run);
 }
 function motion(){
  cancelAnimationFrame(id);lastTime=0;
  if(active&&!model.reduced&&!busy&&!document.hidden)id=requestAnimationFrame(run);
 }
 function stop(){
  cancelAnimationFrame(id);active=false;busy=false;lastTime=0;
 }
 function start(mode,reset){
  active=true;busy=false;
  if(reset)t=0;
  layout();motion();
 }
 const observe=new ResizeObserver(()=>layout());
 observe.observe(panel);if(beam)observe.observe(beam);
 document.addEventListener('visibilitychange',motion);
 return {start,stop,motion,freeze(value){busy=value;motion()}};
}
