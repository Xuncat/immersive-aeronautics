const el=id=>document.getElementById(id);
const sheets=[...document.querySelectorAll('canvas')];
const nav=document.querySelector('nav');
let index=0,view=0,yaw,pitch,zoom,pan,drag,frame,timer;

function annotate(canvas,project,model,ratio){
  if(!el('mark').checked)return;
  const g=canvas.getContext('2d');
  const angle=yaw*Math.PI/180;
  const toward={L:-Math.sin(angle),R:Math.sin(angle),F:Math.cos(angle),B:-Math.cos(angle)};
  for(const p of model.ports){
    const feed=p.colour==='blue'&&p.label!=='物品';
    if(!feed&&!p.type)continue;
    if(view===1&&p.type!=='power'||view===2&&p.type!=='control')continue;
    if(toward[p.dir]*Math.cos(pitch*Math.PI/180)<.12)continue;
    const [x,y]=project(p.point);
    g.beginPath();g.arc(x,y,ratio*clamp(canvas.clientWidth/45*zoom,9,40),0,2*Math.PI);
    g.lineWidth=4*ratio;g.strokeStyle='#292323';g.stroke();
    g.lineWidth=2*ratio;g.strokeStyle=feed?'#53c6fc':p.type==='power'?'#ffbe60':'#ff827b';g.stroke();
  }
}

function draw(fast=false){
  const model=layouts[index];
  for(const [i,c] of sheets.entries()){
    const ratio=Math.min(devicePixelRatio||1,2,Math.sqrt((fast?175000:1300000)/(c.clientWidth*c.clientHeight)));
    c.width=Math.max(1,Math.round(c.clientWidth*ratio));
    c.height=Math.max(1,Math.round(c.clientHeight*ratio));
    const project=render(c,model.pair[i],yaw,pitch,zoom,false,fast,pan,.89,model.framing);
    annotate(c,project,model.pair[i],ratio);
  }
  el('angle').textContent=Math.round(yaw)+'°  /  '+Math.round(pitch)+'°   ·   '+Math.round(zoom*100)+'%';
}
function refresh(quick=false){
  cancelAnimationFrame(frame);
  clearTimeout(timer);
  frame=requestAnimationFrame(()=>draw(quick));
  if(quick)timer=setTimeout(()=>refresh(),130);
}
function selectView(v){
  view=v;
  [...el('views').children].forEach((b,j)=>b.setAttribute('aria-pressed',String(view===j)));
}
function camera(v){
  const m=layouts[index],side=m.pair[1].ports.find(p=>p.type==='control').dir==='L';
  [yaw,pitch]=[[m.yaw,m.pitch],[m.rear,18],[side?-55:-12,9],[-90,0],[90,0],[180,0],[0,90]][v];
  zoom=1;pan=[0,0];selectView(v);refresh();
}
function choose(i){
  index=(i+layouts.length)%layouts.length;
  const model=layouts[index];
  [...nav.children].forEach((b,j)=>b.setAttribute('aria-pressed',String(index===j)));
  el('machine').textContent=model.name;
  for(const id of ['note','power','control'])el(id).textContent=model[id];
  camera(Math.max(0,view));
}
function magnify(factor){
  zoom=clamp(zoom*factor,.6,3.5);
  refresh(true);
}
layouts.forEach((m,i)=>{
  const b=document.createElement('button');
  b.textContent=m.name;
  b.onclick=()=>choose(i);
  nav.appendChild(b);
});
[...el('views').children].forEach((b,i)=>b.onclick=()=>camera(i));
[...el('save').children].forEach((b,i)=>b.onclick=()=>{
  const sheet=compareBoard((w,h)=>{
    const canvas=document.createElement('canvas');
    canvas.width=w;canvas.height=h;
    return canvas;
  },i);
  sheet.toBlob(blob=>{
    const link=document.createElement('a');
    link.download='沉浸航空-'+b.textContent+'.png';
    link.href=URL.createObjectURL(blob);
    link.click();
    setTimeout(()=>URL.revokeObjectURL(link.href),20000);
  });
});
el('mark').onchange=()=>refresh();
el('reset').onclick=()=>camera(0);
el('minus').onclick=()=>magnify(1/1.2);
el('plus').onclick=()=>magnify(1.2);
for(const c of sheets){
  c.onpointerdown=e=>{
    c.setPointerCapture(e.pointerId);
    drag={x:e.clientX,y:e.clientY,yaw,pitch,pan,shift:e.shiftKey};
  };
  c.onpointermove=e=>{
    if(!drag||!c.hasPointerCapture(e.pointerId))return;
    const dx=e.clientX-drag.x,dy=e.clientY-drag.y;
    if(drag.shift)pan=[drag.pan[0]+dx/c.clientWidth,drag.pan[1]+dy/c.clientHeight];
    else {selectView(-1);yaw=drag.yaw-dx*.42;pitch=clamp(drag.pitch+dy*.38,-45,90);}
    refresh(true);
  };
  c.onlostpointercapture=()=>{drag=null;refresh();};
  c.onwheel=e=>{e.preventDefault();magnify(Math.exp(-e.deltaY*.0012));};
  c.ondblclick=()=>camera(0);
}
window.addEventListener('resize',()=>refresh(true));
window.addEventListener('keydown',e=>{
  if(e.key==='ArrowRight'||e.key==='ArrowLeft'){e.preventDefault();choose(index+(e.key==='ArrowRight'?1:-1));}
});
choose(0);
