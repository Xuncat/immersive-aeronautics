const $=s=>document.querySelector(s);
const original=window.originals||{};
const models=studies.map((_,i)=>makeModel(i));
const number=i=>String(i+1).padStart(2,'0');
const dimensions=m=>[m.width/16,3,m.height].join(' × ');
const pressed=(b,v)=>b.setAttribute('aria-pressed',v?'true':'false');
const canvas=$('#hero');
const cameras=[[25,17],[0,0],[-90,0],[90,0],[180,0],[0,90]];
const schemes=[
  ['4 → 3 个物料口','进气与低温出气分开。背面的制冷剂口兼作停机回收口，同一槽切换操作。'],
  ['2 个物料口','左侧流体进料，右侧送出成品。不同纺丝液按批次切换，用完并清空原液后再换料。'],
  ['6 → 4 个物料口','三处流体入口合为一处。物品从独立传送带送入，催化剂优先进入专槽。流体与物品各有一个出口。'],
  ['6 → 4 个物料口','三种原液可先后经过同一入口，各存一槽。物品单独进出。多种流体产物轮流送出，下游另接分配器。'],
  ['2 个物料口','三种织料共用左侧传送带，按种类分槽。成品从右侧送出。'],
  ['4 个物料口','两端负责工艺流体。背面冷媒和回流各走一路，避免相同流体处在不同工序时误投。多种产物共用右侧出口。']
];
let index=0,mode='',clay=false,overview=false,yaw,pitch,zoom,pan,view;
let frame,settle;
function size(c,fast){
  const ratio=Math.min(devicePixelRatio||1,1.7,Math.sqrt((fast?285000:1900000)/Math.max(1,c.clientWidth*c.clientHeight)));
  c.width=Math.max(1,Math.round(c.clientWidth*ratio));
  c.height=Math.max(1,Math.round(c.clientHeight*ratio));
}
function draw(fast=false){
  if(overview||!canvas.clientWidth)return;
  size(canvas,fast);
  const model=models[index],project=render(canvas,model,yaw,pitch,zoom,clay,fast,pan,.88);
  const pts=mode==='flows'?model.ports:mode==='parts'?model.marks:[];
  $('#points').innerHTML=pts.map(({point,colour,dir},i)=>{
    // Opposite belt mouths have the same projection in a side elevation.
    // Hide back-facing pins rather than placing one on top of the other.
    if(dir){
      const angle=yaw*Math.PI/180;
      const towards={L:-Math.sin(angle),R:Math.sin(angle),B:-Math.cos(angle)};
      if(towards[dir]*Math.cos(pitch*Math.PI/180)<.08)return '';
    }
    const [u,v]=project(point);
    return '<span class="pin '+(colour||'')+'" style="left:'+u/canvas.width*100+'%;top:'+v/canvas.height*100+'%">'+(i+1)+'</span>';
  }).join('');
  $('#reset').textContent=Math.round(zoom*100)+'%';
  document.querySelectorAll('[data-cam]').forEach(b=>pressed(b,view===+b.dataset.cam));
}
function redraw(){
  if(!frame)frame=requestAnimationFrame(()=>{frame=0;draw(true)});
  clearTimeout(settle);settle=setTimeout(()=>draw(),135);
}
function setCam(id){
  view=id;[yaw,pitch]=cameras[id];
  if(!id&&mode==='flows')yaw=-52;
  zoom=1;pan=[0,0];draw();
}
function samples(target){
  // An illustration, not a machine tick or a transport network simulation.
  const [items,capacity,unit]=({
    2:[[['氨',500],['氩',100]],16000,'mB'],
    3:[[['混合芳烃',600],['氨',200],['硫酸',200]],16000,'mB'],
    4:[[['长丝卷',2],['合金细丝',1],['玻璃纤维',1]],64,'件']
  })[index];
  const slots=[null,null,null];
  target.innerHTML='<strong>共用入口试投</strong><p>任选来料，同种补入原槽，异种分开存放。</p>'
    +items.map(([n,a],i)=>'<button data-feed="'+i+'">'+n+' +'+a+'</button>').join('')
    +'<button id="clear">清空</button><div class="slots" aria-live="polite"></div><p class="result"></p>';
  function update(s=-1,msg='分槽示意，不消耗原料。'){
    $('.slots').innerHTML=slots.map((v,i)=>'<div class="'+(s===i?'active':'')+'"><b>槽 '+(i+1)+'</b>'+(v?v.name+'<br>'+v.value+' '+unit:'空')+'</div>').join('');
    $('.result').textContent=msg;
  }
  target.querySelectorAll('[data-feed]').forEach(b=>b.onclick=()=>{
    const [name,value]=items[b.dataset.feed];
    let slot=slots.findIndex(t=>t&&t.name===name&&t.value+value<=capacity);
    if(slot<0)slot=slots.indexOf(null);
    if(slot<0){update(-1,'没有可用槽位，本次退回。');return;}
    slots[slot]={name,value:(slots[slot]?.value||0)+value};
    update(slot,name+' → 槽 '+(slot+1));
  });
  $('#clear').onclick=()=>{slots.fill(null);update()};update();
}
function panel(){
  const model=models[index],pane=$('#panel');
  for(const k of ['compare','parts','flows'])pressed($('#'+k),k===mode);
  pressed($('#clay'),clay);
  $('#finish').textContent=clay?'素模':'材质预览';
  $('#old').hidden=mode!=='compare';
  if(mode==='compare')$('#old img').src=original[model.slug]||'../../docs/验证/evidence/workshop-'+model.slug+'-front.png';
  pane.hidden=!['parts','flows'].includes(mode);
  if(pane.hidden)return;
  const ports=mode==='flows';
  const [title,desc]=ports?schemes[index]:[model.focus,model.note];
  pane.innerHTML='<h2>'+title+'</h2><p>'+desc+'</p>';
  const list=ports?model.ports:model.marks;
  list.forEach(({dir,colour,label,point},i)=>{
    const row=document.createElement('button');row.className='row';
    const at={L:'左侧',R:'右侧',B:'背面'}[dir];
    const role=colour==='amber'?'输出':label==='制冷剂维护'?'装填 / 回收':'输入';
    row.innerHTML='<span class="pin '+(colour||'')+'">'+(i+1)+'</span>'+label+'<small>'+(ports?at+' · '+role:'定位')+' ↗</small>';
    row.onclick=()=>{
      if(ports){
        setCam({L:2,R:3,B:4}[dir]);
        if(innerWidth<=760)$('#model').scrollIntoView({block:'nearest'});
      }
      else{
        setCam(0);
        const fn=render(canvas,model,yaw,pitch,1,clay,true,pan,.88);
        const [x,y]=fn(point);zoom=1.65;
        pan=[(.5-x/canvas.width)*zoom,(.495-y/canvas.height)*zoom];draw();
      }
    };
    pane.appendChild(row);
  });
  if(ports&&[2,3,4].includes(index)){
    const example=document.createElement('div');example.className='example';pane.appendChild(example);
    samples(example);
  }
  pane.insertAdjacentHTML('beforeend','<p>'+(ports?'点选接口可转到对应面。只标朝向镜头的物料口。':'点选名称可放大查看，双击模型复位。')+'</p>');
}
function select(i){
  index=(i+models.length)%models.length;
  const m=models[index];
  $('#no').textContent=number(index);$('h1').textContent=m.name;
  $('#size').textContent=dimensions(m);$('#focus').textContent=m.focus;
  $('#note').textContent=m.note;
  Array.from($('#tray').children).forEach((b,j)=>pressed(b,j===index));
  panel();setCam(0);
}
function thumbs(){
  const area=overview?'#gallery':'#tray';
  document.querySelectorAll(area+' canvas').forEach((c,i)=>{
    size(c,false);render(c,models[i],24,17,1,clay,false,[0,0],overview?.87:.91);
  });
}
function page(all){
  overview=all;$('#detail').hidden=all;$('#gallery').hidden=!all;
  pressed($('#solo'),!all);pressed($('#all'),all);
  thumbs();if(!all)select(index);
}
models.forEach((m,i)=>{
  const b=document.createElement('button');
  b.innerHTML='<i>'+number(i)+'</i><canvas aria-hidden="true"></canvas>'+m.name;
  b.onclick=()=>{select(i);if(innerWidth<=760)window.scrollTo(0,0)};$('#tray').appendChild(b);
  const item=document.createElement('article');
  item.innerHTML='<div class="heading"><i>'+number(i)+'</i><h2>'+m.name+'</h2><code>'+dimensions(m)+'</code></div><canvas aria-hidden="true"></canvas><p>'+m.focus+'</p><button aria-label="查看'+m.name+'"></button>';
  item.querySelector('button').onclick=()=>{index=i;page(false);window.scrollTo(0,0)};
  $('#gallery').appendChild(item);
});
$('#all').onclick=()=>page(true);$('#solo').onclick=()=>page(false);
$('#clay').onclick=()=>{clay=!clay;panel();draw();thumbs()};
for(let k of ['compare','parts','flows'])$('#'+k).onclick=()=>{
  mode=mode===k?'':k;panel();setCam(0);
};
for(const b of document.querySelectorAll('[data-cam]'))b.onclick=()=>setCam(+b.dataset.cam);
function enlarge(factor){zoom=clamp(zoom*factor,.5,3);redraw()}
$('#in').onclick=()=>enlarge(1.18);$('#out').onclick=()=>enlarge(1/1.18);
canvas.ondblclick=$('#reset').onclick=()=>setCam(0);
canvas.onwheel=e=>{e.preventDefault();enlarge(Math.exp(-Math.sign(e.deltaY)*.12))};
canvas.oncontextmenu=e=>e.preventDefault();
let drag=null;
canvas.onpointerdown=e=>{
  canvas.setPointerCapture(e.pointerId);drag=[e.clientX,e.clientY,e.button===2||e.shiftKey,e.pointerId];
};
canvas.onpointermove=e=>{
  if(!drag||drag[3]!==e.pointerId)return;
  const dx=e.clientX-drag[0],dy=e.clientY-drag[1];
  drag[0]=e.clientX;drag[1]=e.clientY;
  if(drag[2]){pan[0]+=dx/canvas.clientWidth;pan[1]+=dy/canvas.clientHeight}
  else{yaw-=dx*.42;pitch=clamp(pitch+dy*.42,-75,90);view=-1}
  redraw();
};
canvas.onlostpointercapture=()=>{drag=null;draw()};
window.onkeydown=e=>{
  if(overview)return;
  if(e.key==='ArrowLeft'||e.key==='ArrowRight'){e.preventDefault();select(index+(e.key==='ArrowLeft'?-1:1))}
  if(e.key==='Escape'){mode='';panel();setCam(0)}
};
let resize;
window.onresize=()=>{clearTimeout(resize);resize=setTimeout(()=>{thumbs();draw()},100)};
page(location.hash==='#all');
