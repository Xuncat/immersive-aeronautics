const layouts=[
  ['spinner',-47,19, 148,'熔体从左后方泵体进入，沿铜管送到喷丝头。','供料泵前侧','收卷传动箱背面'],
  ['reactor-pe',-38,23, 137,'流体口抬到釜肩，铜管弯向顶盖。下方留给物品带。','驱动柜正面','搅拌电机右端'],
  ['reactor-ptfe',-38,23, 137,'浅色进料管接入左侧釜盖，与右侧回流管分开。','驱动柜正面','搅拌电机右端'],
  ['compressor',-40,18, -141,'去掉圆表和表座，储气筒只保留两道抱箍。','电机支座外侧','电机背面'],
  ['loom',-40,16, -148,'布卷下方让出通道，红石控制移到左立柱。','左立柱外侧','后部传动箱'],
  ['exchanger',20,17, 148,'红石控制移到右侧铜管下方，前方可直接接线。','右前支脚正面','右后循环泵组']
].map(([slug,yaw,pitch,rear,note,control,power])=>{
  const index=studies.findIndex(s=>s[0]===slug);
  const pair=[false,true].map(flag=>makeModel(index,fittings(flag)));
  const framing={faces:pair.flatMap(m=>m.faces)};
  return {slug,name:pair[0].name,pair,framing,yaw,pitch,rear,note,control,power};
});

// Use one orthographic frame for each pair, including the shadow and the crop.
function compareBoard(create,number){
  const rear=number>=2,second=number%2;
  const W=1600,H=1950,c=create(W,H),g=c.getContext('2d');
  const ink='#232c30',dim='#5c6668',orange='#a84a21',faint='#c5c8c2',paper='#f6f6f1';
  function text(s,x,y,sz,color=ink,bold=false,mono=false,right=false){
    g.font=(bold?'bold ':'')+sz+'px '+(mono?'Consolas':'"Microsoft YaHei", sans-serif');
    g.fillStyle=color;g.textAlign=right?'right':'left';g.fillText(s,x,y);
  }
  function fill(x,y,w,h,col){g.fillStyle=col;g.fillRect(x,y,w,h);}
  fill(0,0,W,H,paper);
  fill(48,38,9,80,orange);
  text('沉浸航空    /    工业多方块',80,61,23,dim,true);
  text(['进料路径','控制与传动','供电位置  ·  纺丝与反应','供电位置  ·  压缩、织造与换热'][number],78,119,46,ink,true);
  text('IA   /   WORKSHOP     +     0'+(number+1)+'  /  04',1552,61,22,dim,true,true,true);
  text(rear?'金圈标出电力输入':'蓝标表示进料    ·    红点表示红石控制',1552,113,23,dim,false,false,true);
  for(const i of [0,1]){
    const x=48+i*769;
    fill(x,153,737,60,i?orange:ink);
    text(i?'B    改良样图':'A    现版',x+22,194,29,'#ffffff',true);
    text(i?'按机构安排接口':'底座中部接电与控制',x+716,193,21,'#ffffff',false,false,true);
  }
  for(const [r,m] of layouts.slice(second*3,second*3+3).entries()){
    const y=214+r*557;
    fill(48,y+556,1504,1,faint);
    fill(800,y+1,1,555,'#dbddd7');
    text(m.name,65,y+55,32,ink,true);
    text(rear?'电力输入移至'+m.power+'。':m.note,833,y+51,24,ink,true);
    if(!rear)text('红石控制   /   '+m.control,833,y+87,21,dim);
    for(let j=0;j<2;j++){
      const x=48+j*769;
      const a=create(1474,916);
      const angle=rear?m.rear:m.yaw;
      const project=render(a,m.pair[j],angle,rear?18:m.pitch,1,false,false,[0,0],.924,m.framing);
      const top=y+88;
      for(let dy=16;dy<441;dy+=28)for(let dx=12;dx<734;dx+=28)
        fill(x+dx,top+dy,1.5,1.5,'#d5d9d2');
      g.imageSmoothingEnabled=true;g.imageSmoothingQuality='high';
      g.drawImage(a,x,top,737,458);
      if(rear){
        const pt=m.pair[j].ports.find(p=>p.type==='power');
        const [u,v]=project(pt.point);
        const X=x+u/2,Y=top+v/2;
        g.beginPath();g.arc(X,Y,17,0,Math.PI*2);
        g.lineWidth=5;g.strokeStyle='#1e1e1b';g.stroke();
        g.lineWidth=3;g.strokeStyle='#ffbc59';g.stroke();
      }
    }
  }
  text('离线模型对照    /    每组采用相同机位、比例与光照',48,1927,21,dim);
  text('接口为示意，实际材质沿用沉浸工程',1552,1927,21,dim,false,false,true);
  return c;
}
