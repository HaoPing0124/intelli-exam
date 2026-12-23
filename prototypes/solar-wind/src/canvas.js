// Each wheel has its own travel and delay. Its resting value is also exposed as a single readable number.
function numberRoll(n,kind=''){
 let value=String(n);
 return '<span class="counter '+kind+'" aria-label="'+value+'">'+[...value].map((char,i)=>{
   if(!/\d/.test(char))return '<span aria-hidden="true" class="punct '+(char==='%'?'unit':'')+'">'+char+'</span>';
   const steps=Number(char)+(i%2===0||Number(char)<3?10:0);
   return '<span class="digit" aria-hidden="true"><span class="belt" style="--step:'+steps+';--wait:'+(i*48)+'ms">'+Array.from({length:steps+1},(_,k)=>'<span>'+k%10+'</span>').join('')+'</span></span>';
 }).join('')+'</span>';
}
function orbit(){
 const rate=progress();
 const angles=[-68,-12,43,108,166,226];
 const r=83;
 const a=(rate*3.6-90)*Math.PI/180;
 return '<div class="orbit" style="--pct:'+rate+'">'+
 '<svg class="gauge" viewBox="0 0 200 200" aria-hidden="true"><defs><linearGradient id="arcInk" x2="0" y2="1"><stop stop-color="#fff"/><stop offset="1" stop-color="#fffbef"/></linearGradient></defs>'+
 '<circle class="track" cx="100" cy="100" r="83"/>'+
 '<circle class="arc" transform="rotate(-90 100 100)" cx="100" cy="100" r="83" pathLength="100" stroke-dasharray="100" stroke-dashoffset="'+(100-rate)+'" stroke="url(#arcInk)"/>'+
 '<circle class="tip" cx="'+(100+Math.cos(a)*r)+'" cy="'+(100+Math.sin(a)*r)+'" r="3.1"/></svg>'+
 '<button class="meter" data-act="page:marking" aria-label="查看阅卷详情，已完成 '+rate+'%">'+numberRoll(rate+'%','percentage')+'<span>阅卷进度</span></button>'+
 angles.map((angle,i)=>{
   const t=angle*Math.PI/180;
   const s=students[i];
   return '<span class="satellite" style="--x:'+(50+Math.cos(t)*54.5)+'%;--y:'+(50+Math.sin(t)*54.5)+'%;--idx:'+i+';--size:'+([22,21,21.5,22,21,21.5][i])+'%"><button class="portrait'+(s.score!==null?' scored':'')+'" data-act="grade:'+i+'" data-tip="'+s.name+' · '+(s.score===null?'查看答卷':'已批阅')+'" aria-label="查看'+s.name+'的答卷"><span class="portrait-image">'+face(s.face)+'</span></button></span>'
 }).join('')+'</div>';
}
function spark(pts,idx){
 const d=pts.map((n,i)=>(i?'L':'M')+(2+i*8)+' '+(34-n)).join(' ');
 return '<svg viewBox="0 0 96 40" class="spark" aria-hidden="true"><defs><linearGradient id="spark'+idx+'" x2="0" y2="1"><stop stop-color="currentColor" stop-opacity=".34"/><stop offset="1" stop-color="currentColor" stop-opacity="0"/></linearGradient></defs>'+
 '<path class="sparkfill" fill="url(#spark'+idx+')" d="'+d+' L90 40H2Z"/><path class="trace" d="'+d+'" fill="none" stroke="currentColor" stroke-width="2.1" pathLength="1" stroke-linecap="round" stroke-linejoin="round"/><circle class="sparkpoint" cx="90" cy="'+(34-pts.at(-1))+'" r="3.2" fill="currentColor" stroke="white" stroke-width="1.7"/></svg>';
}
// Fine translucent filaments move as one composited layer under the glass.
function filaments(){
 const curves=Array.from({length:24},(_,i)=>'<path d="M'+(180-i*6)+' 470 C'+(415-i*4)+' '+(344-i*6)+' '+(555+i*9)+' '+(584-i*18)+' 893 '+(106-i*9)+'"/>').join('');
 return '<svg class="waves" viewBox="0 0 860 400" preserveAspectRatio="none" aria-hidden="true"><defs><linearGradient id="glint"><stop stop-color="white" stop-opacity="0"/><stop offset=".48" stop-color="white" stop-opacity=".16"/><stop offset="1" stop-color="white" stop-opacity=".48"/></linearGradient></defs><g fill="none" stroke="url(#glint)" stroke-width=".88">'+curves+'</g></svg>';
}
const buckets=[['90–100 分',86,'var(--grade-top,#f55b43)'],['80–89 分',138,'var(--grade-high,#ff9a69)'],['60–79 分',108,'var(--grade-pass,#f8cb89)'],['60 分以下',16,'var(--grade-low,#846e69)']];
function distribution(){
 let offset=0;
 return '<article class="panel breakdown rise"><div class="panel-heading"><div><h2>成绩分布</h2><p>最近 30 天 · 按学生均分统计</p></div></div><div class="pie-layout"><div class="donut"><svg viewBox="0 0 200 200" aria-hidden="true">'+
 buckets.map(([label,n,c])=>{const length=n/348*100;const out='<circle class="wedge" cx="100" cy="100" transform="rotate(-90 100 100)" r="82" pathLength="100" style="stroke:'+c+'" stroke-width="21" stroke-dasharray="'+(length-0.65)+' 100" stroke-dashoffset="'+(-offset)+'" fill="none"/>';offset+=length;return out}).join('')+
 '</svg><span><strong>348</strong>学生人数</span></div><div class="key-list">'+buckets.map(([label,n,c])=>'<div><i style="--ink:'+c+'" ></i>'+label+'<strong>'+n+' 人</strong></div>').join('')+'</div></div></article>';
}
function smooth(pts){
 let d='M'+pts[0].join(' ');
 for(let i=1;i<pts.length;i++){
   const prev=pts[i-1],cur=pts[i],gap=(cur[0]-prev[0])*.4;
   d+=' C'+(prev[0]+gap)+','+prev[1]+' '+(cur[0]-gap)+','+cur[1]+' '+cur.join(',');
 }
 return d;
}
function trendPlot(){
 const series=trendData[model.period],labels=series.labels;
 const px=i=>i*100,py=n=>(100-n)*4;
 const paths=series.sets.map(set=>smooth(set.map((v,i)=>[px(i),py(v)])));
 return '<div class="graph-body"><div class="graph"><div class="ylabels">'+[100,90,80,70,60].map((v,i)=>'<div style="top:'+25*i+'%"><span>'+v+'</span></div>').join('')+'</div>'+
 '<svg class="series" viewBox="0 0 600 160" preserveAspectRatio="none" aria-hidden="true">'+
 '<defs><linearGradient id="fadeCurve" x2="0" y2="1"><stop stop-color="#ff8564" stop-opacity=".33"/><stop offset="1" stop-color="#ff8564" stop-opacity=".01"/></linearGradient></defs>'+
 '<path fill="url(#fadeCurve)" class="trendarea" d="'+paths[0]+'L600 160H0Z"/>'+
 paths.reverse().map((d,i)=>'<path class="trendline" vector-effect="non-scaling-stroke" fill="none" pathLength="1" style="stroke:'+(i?'var(--series-current,#f3583f)':'var(--series-previous,#9d8077)')+'" stroke-width="'+(i?'3.2':'2.3')+'" stroke-linecap="round" d="'+d+'"/>').join('')+'</svg>'+
 labels.map((l,i)=>'<button type="button" class="plot-col" style="left:'+i/6*100+'%;--point:'+py(series.sets[0][i])/1.6+'%" aria-label="'+l+' 平均成绩 '+series.sets[0][i]+' 分，对比期 '+series.sets[1][i]+' 分"><span class="plot-mark"></span><span class="date-tick">'+l+'</span><span class="plot-tip"><b>'+l+'</b>平均 '+series.sets[0][i]+' 分<br>对比 '+series.sets[1][i]+' 分</span></button>').join('')+'</div></div>';
}
function chart(full=false){
 return '<article class="panel trend rise '+(full?'full':'')+'"><div class="panel-heading"><div><h2>成绩趋势</h2><p>8 个教学班的平均成绩</p></div><div class="segments" role="group" aria-label="统计周期"><span class="switch-bg" style="--index:'+model.period+'"></span>'+trendData.map((t,i)=>'<button data-act="period:'+i+'" aria-pressed="'+(i===model.period)+'">'+t.period+'</button>').join('')+'</div></div><div class="legend"><span><i></i>本期成绩</span><span><i></i>上期成绩</span></div><div id="plot">'+trendPlot()+'</div></article>';
}
