// Shared by the offline viewer and workshop templates. Units are sixteenths, front is +Z.
const studies=[
  ['compressor','工业压缩机',5,4,'卧式储气筒','把电机和双缸装在上层，留出整段罐身与压力表。'],
  ['spinner','纺丝机',5,3,'横向纺丝线','从左侧喷丝板沿丝路看向右端，经过两只导轮到达收卷轴。'],
  ['reactor-pe','PE 反应釜',4,4,'侧置传动','侧置电机通过横梁驱动搅拌轴，罐体前方留出检修盖。'],
  ['reactor-ptfe','PTFE 反应釜',4,4,'耐蚀回流管','用浅色法兰、独立回流管与密封顶盖区分耐蚀版本。'],
  ['loom','工业编织机',5,3,'保留织造机构','保留前卷、筘架和经轴，侧架换成深色铸铁，轴端局部用铜。'],
  ['exchanger','工业热交换机',7,3,'保留板翅芯体','保留九层翅片和两组弯管，集流箱改用铆接钢板。']
];
function makeModel(index,study){
  const [slug,name,width,height,focus,note]=studies[index];
  const {block:B,rod:R,drum:D,faces,animate}=mesh();
  const W=width*16;
  const marks=[],ports=[];
  const mark=(label,x,y,z)=>marks.push({label,point:[x,y,z]});
  // The original template has no layout override.
  const layout=study?.({slug,W,B,D,port,ports,faces});
  const revised=layout?.revised;
  // These shapes remain in the offline study and collision export. In the game
  // the client supplies the actual faces from the installed IE model.
  function panel(front,c){
    const z=front?48:0;
    const first=faces.length;
    B('cast',c-8,0,front?42:0,c+8,16,front?48:6);
    for(const face of faces.slice(first))if(face.p.every(p=>p[2]===z))face.group='native';
    animate('native',()=>{
      const cap=(m,r,d)=>B(m,c-r,8-r,front?48-d:0,c+r,8+r,front?48:d);
      cap('iron',7,.15);
      cap('dark',front?2:3,.1);
      cap(front?'red':'copper',front?1.5:1,.05);
    });
  }
  function base(wood,control=Math.floor(width/2)*16+8){
    // Cut a seat out of the plinth for the low pump, including its trim.
    const lowPump=revised&&slug==='spinner';
    function deck(mat,x,y,z,X,Y,Z){
      if(lowPump)B(mat,16,y,z,X,Y,16);
      B(mat,x,y,lowPump?16:z,X,Y,Z);
    }
    deck('dark',.25,0,.25,W-.25,6,47);
    deck('iron',0,6,.4,W,8,47);
    for(let z of [.25,46.75])for(let x=1;x<W;x+=8){
      if(!revised&&Math.abs(x+3-control)<8)continue;
      if(lowPump&&z<16&&x<16)continue;
      if(z>40&&layout?.frontFoot!=null&&Math.abs(x+3-layout.frontFoot)<8)continue;
      B('black',x,1,z-.12,x+6,5,z+1.12);
      B('cast',x+1,1,z-.2,x+5,4,z+1.2);
    }
    for(let x of [.25,W-1.25])for(let z=1;z<48;z+=8){
      if(lowPump&&x<4&&z<16)continue;
      B('black',x-.12,1,z,x+1.12,5,z+6);
      B('cast',x-.2,1,z+1,x+1.2,4,z+5);
    }
    if(wood){
      // Fit the planks inside a continuous steel perimeter, including the
      // return around the spinner's pump. No overlay on the wooden surface.
      const cap=(mat,x,z,X,Z)=>B(mat,x,8,z,X,8.15,Z);
      cap('edging',0,44,W,47);
      cap('edging',lowPump?16:0,.4,W,3);
      cap('edging',0,lowPump?16:3,3,44);
      cap('edging',W-3,3,W,44);
      if(lowPump){
        cap('edging',16,3,19,19);
        cap('edging',3,16,16,19);
        cap('wood',19,3,W-3,19);
      }
      cap('wood',3,lowPump?19:3,W-3,44);
    }else for(let x=2;x<W-2;x+=16)B('plate',x,8,1,Math.min(W-2,x+16),8.15,47);
    if(!layout){
      panel(true,control);
      panel(false,control);
    }
  }
  // Use the actual end of the pump, cabinet or header as the socket wall.
  // Depth runs from the connection plane into the machine.
  function port(dir,horizontal,y,depth,colour='blue',label='流体'){
    const x=dir==='B'?horizontal:dir==='L'?0:W;
    const z=dir==='B'?0:horizontal;
    ports.push({dir,colour,label,point:[x,y,z]});
    const at=(m,d,u,v,w,h,t)=>{
      if(dir==='L'||dir==='R'){
        const X=dir==='L'?d:W-d-t;
        B(m,X,y+v,z+u,X+t,y+v+h,z+u+w);
      }else{
        B(m,x+u,y+v,d,x+u+w,y+v+h,d+t);
      }
    };
    at('door',1,-8,-8,16,16,depth-1);
    at('iron',0,-8,-8,16,1,1);
    for(const edge of [-8,7])at('iron',0,edge,-7,1,14,1);
    // Let IE's tab into the top rail so the pipe flange leaves it readable.
    for(const edge of [-8,3])at('iron',0,edge,7,5,1,1);
    animate('native',()=>{
      at('rim',.03,-4,-4,8,8,.97);
      at('dark',.01,-3,4.5,6,3.5,.99);
      at('recess',.02,-3,-3,6,6,.01);
      at('iron',.01,-2,-2,4,4,.01);
      at('black',0,-1,-1,2,2,.01);
      at(colour,0,-1.5,5.375,3,1.75,.01);
    });
  }
  // One short belt per role, below the fluid line. Only material connections are labelled.
  function belt(left,z,reach,rail=1){
    const from=left?0:W-reach, to=from+reach, color=left?'blue':'amber';
    B('dark',from+1,8,z-6,to-1,15,z+6);
    B('belt',from,15,z-6,to,17,z+6);
    faces.at(-1).group='conveyor';
    B('black',left?to-2:from,17,z-5,left?to:from+2,26,z+5);
    for(let e of [z-6,z+6-rail])B('iron',from+1,17,e,to-1,26,e+rail);
    B('plate',from+1,26,z-6,to-1,28,z+6);
    B(color,left?.85:to-1,26,z-2,left?1:to-.85,27.5,z+2);
    ports.push({dir:left?'L':'R',item:true,colour:color,label:'物品',point:[left?0:W,19,z]});
  }
  function conduit(points,r=1.5,metal='copper',collar='patina'){
    for(let i=1;i<points.length;i++){
      let a=points[i-1],b=points[i];
      if(a.filter((x,k)=>x!==b[k]).length!==1)throw Error('Pipe must follow one axis');
      B(metal,...a.map((x,k)=>Math.min(x,b[k])-r),...a.map((x,k)=>Math.max(x,b[k])+r));
    }
    for(let p of [points[0],points.at(-1)]){
      B(collar,...p.map(x=>x-r-.6),...p.map(x=>x+r+.6));
    }
  }
  function flywheel(x,y,z,r){
    D('black','z',x,y,z,2,r,12);
    D('iron','z',x,y,z+2,.9,r-.8,12);
    D('recess','z',x,y,z+2.9,.1,r-2,12);
    animate('flywheel',()=>{for(let a=0;a<Math.PI;a+=Math.PI/3){
      let u=Math.cos(a)*(r-1.7),v=Math.sin(a)*(r-1.7);
      R('steel',[x-u,y-v,z+3.2],[x+u,y+v,z+3.2],1,1.45);
    }});
    D('cast','z',x,y,z+3,1.8,2.7);
    D('bronze','z',x,y,z+4.8,.8,1.4);
  }
  function dial(x,y,z,r,needle){
    D('dark','z',x,y,z,1.5,r+.75);
    D('bronze','z',x,y,z+1.5,1,r,8,'dial');
    animate(needle,()=>R('black',[x,y,z+2.65],[x-r*.7,y+r*.38,z+2.65],.55,.25));
    D('black','z',x,y,z+2.5,.4,.7);
  }
  function motor(x,y,z,w){
    B('cast',x-1,y,z-1,x+w+1,y+2,z+15);
    B('door',x,y+2,z,x+w,y+14,z+14);
    B('louver',x+2,y+4,z+14,x+w-2,y+11,z+14.35);
    B('iron',x,y+14,z,x+w,y+15,z+14);
    for(let u=x+2;u<x+w-1;u+=3)B('dark',u,y+15,z+2,u+1,y+16,z+12);
    B('louver',x-.2,y+4,z+2,x,y+11,z+12);
    B('cast',x+2,y+4,z-.65,x+w-2,y+12,z);
  }
  function compressor(){
    base(true);
    for(let x of [16,56]){
      B('plate',x-2,8,14,x+10,10,44);
      B('cast',x,10,18,x+8,18,39);
      B('iron',x,22,11,x+8,31,27);
    }
    // Cylindrical reservoir and its two mounting straps.
    D('tank','x',11,21,30,58,10.5,12);
    for(let x of [8,69])D('steel','x',x,21,30,3,9,12);
    for(let x of [6,72])D('iron','x',x,21,30,2,6.5);
    for(let x of [17,59]){
      D('dark','x',x,21,30,4,11,12);
      D('iron','x',x+1,21,30,2,11.25,12);
      B('cast',x-.5,19,41,x+4.5,23,42);
      B('rim',x+1,20,42,x+3,22,42.5);
    }
    for(let x of [9,55]){
      B('plate',x,8,4,x+16,13,17);
      B('door',x+2,13,5,x+14,31,16);
      if(x<20){
        B('cast',16,12,1,32,16,10);
        port('B',24,24,9,'blue','制冷剂维护');
      }
      else B('louver',x+4,16,4.5,x+12,27,5);
    }
    // The two end housings wrap the tank shoulders and carry the motor deck.
    for(const left of [true,false]){
      const x=left?0:W-10;
      B('plate',x,8,13,x+10,11,34);
      B('cast',x+1,11,16,x+9,16,32);
      B('louver',left?.75:W-1,12,18,left?1:W-.75,15,30);
      B('plate',left?0:W-8,32,16,left?8:W,34,32);
      port(left?'L':'R',24,24,9,left?'blue':'amber',left?'气体':'低温气体');
    }
    B('plate',8,31,5,72,34,32);
    motor(10,34,14,16);
    D('dark','x',26,41,21,10,3.2);
    D('bronze','x',28,41,21,2,3.8);
    B('door',34,34,11,65,41,29);
    B('cast',35,35,29,64,40,30);
    for(let x of [40,56]){
      B('dark',x-5,41,13,x+5,51,25);
      for(let y=42;y<51;y+=2)B('steel',x-6,y,12,x+6,y+1,26);
      B('plate',x-6,51,12,x+6,54,26);
      B('patina',x-3,54,16,x+3,55,22);
    }
    conduit([[40,55,19],[40,58,19],[66,58,19],[66,37,19],[66,37,29],[66,30,29]]);
    conduit([[56,55,19],[56,58,19]],1.4);
    D('iron','z',39,41,27,5,3);
    flywheel(39,41,32,8);
    D('iron','z',17,41,28,5,2.5);
    animate('driver',()=>{
      D('steel','z',17,41,33,1.5,3.7);
      D('bronze','z',17,41,34.5,1,1.5);
      D('dark','z',17,43.5,34.5,.45,.7);
    });
    for(let s of [-1,1]){
      R('black',[16,41+3.4*s,33.6],[37,41+7.8*s,33.6],1.3,1.2);
      animate(s>0?'topSeam':'bottomSeam',()=>{
        R('rim',[16.5,41+3.5*s,34.25],[17.5,41+3.72*s,34.25],1.25,.2);
      });
    }
    if(!revised){
      B('bronze',48,21,39,51,28,43);
      dial(49.5,27,42,4.5,'airDial');
    }
    mark('传动皮带',24,46,34);mark('双缸机头',55,48,26);mark('储气筒',34,21,40);
  }
  // Unroll each continuous run along its length, including bends. Two texels
  // per model pixel, plus one spare repeat for scrolling inside the atlas.
  function feed(points,w,offset=0,web=false){
    const tex=texture(web?'web':'strand',web?48:2,80,0);
    for(let k=1;k<points.length;k++){
      const a=points[k-1],b=points[k],len=Math.hypot(...V.sub(b,a));
      const start=faces.length,lo=offset%16,hi=lo+2*len;
      R(web?'cotton':'yarn',a,b,w,web?47:w);
      for(const [i,f] of faces.slice(start).entries()){
        f.tex=tex;
        f.scroll=16;
        // rod() emits the two caps, then four sides ordered start,start,end,end.
        const u=tex.w;
        if(i<2){
          const v=i?hi:lo;
          f.coords=[[0,v],[u,v],[u,v+1],[0,v+1]];
        }else f.coords=[[0,lo],[u,lo],[u,hi],[0,hi]];
      }
      offset+=2*len;
    }
    return offset;
  }
  function spinner(){
    base(true,40);
    if(!revised){
      B('door',4,8,9,18,36,33);
      B('louver',6,17,33,16,29,34);
      B('plate',3,34,7,19,37,34);
      B('door',5,36,12,17,44,28);
      port('L',24,24,7);
    }else layout.spinnerFeed();
    belt(false,8,12);
    if(!revised){
      B('cast',37,8,37,43,19,42);
      B('plate',35,14,41,45,21,43);
      B('cast',6,23,8,16,33,9);
      conduit([[11,39,28],[11,39,33],[24,39,33],[24,39,29]],1.45);
    }
    // Die and drawing rolls. Keep daylight between them and the winding stand.
    for(let x of [20,31]){
      B('iron',x,8,10,x+3,43,14);
      B('cast',x-1,8,8,x+4,11,16);
      B('iron',x,41,13,x+3,44,29);
    }
    B('plate',17,41,10,36,46,30);
    B('cast',19,37,18,34,41,29);
    B('bronze',20,36,22,33,38,29);
    for(let x=21;x<=32;x+=1.5){
      B('patina',x-.5,35,27,x+.5,36,29);
      // Keep all eight filaments continuous over the draw roll and out in
      // front of the right bearing. Stagger the twists between neighbours.
      animate('filament',()=>feed([[x,35.1,28],[x,23.9,29.4],[x,21.5,30.4],
        [39,16.4+(x-26)*.09,30]],.42,(x-21)*2));
    }
    for(let x of [17,33]){
      B('cast',x,8,18,x+3,27,28);
      B('plate',x-1,8,17,x+4,11,31);
      B('iron',x,20,28,x+3,25,29);
      B('dark',x+.65,19.5,29,x+2.35,24,30);
    }
    // Both ends of the tension bar slide in the bearing cheeks. The yarn
    // turns over the lip before the eight ends enter the collecting eye.
    animate('tensionBar',()=>{
      B('steel',18,21,29.6,35,22,30.25);
      for(let x of [18.5,34.5])B('bronze',x-.75,20.7,29.5,x+.75,22.3,30.55);
    });
    animate('drawingRoll',()=>{
      D('nickel','x',19,23,26,15,3.2,12);
      for(let x of [20,32.3])D('dark','x',x,23,26,.7,3.4);
    });
    animate('idler',()=>D('iron','x',19,17,26,15,2.7));
    // Two guide pulleys on the same rear spar.
    B('cast',34,15,14,54,18,22);
    for(let [x,y] of [[42,19],[49,30]]){
      B('plate',x-2,9,18,x+2,y+3,23);
      D('iron','z',x,y,22,6,2);
      animate(y===19?'lowerGuide':'upperGuide',()=>{
        D('bronze','z',x,y,28,3.5,3);
        for(let s of [-1,1])D('dark','z',x+s*2.25,y,31.5,.25,.52);
      });
      D('cast','z',x,y,31.5,1,1.5);
    }
    D('iron','z',39,16.4,21,9,1);
    B('bronze',38.4,15.3,29.1,39.6,17.5,30.8);
    // Wrap under the first pulley and over the second on their common
    // internal tangent. The last run follows the traversing winding eye.
    animate('winding',()=>feed([[39,16.4,30],[41,15.75,30],[43.4,15.75,30],
      [45.25,17.6,30],[45.75,31.4,30],[47.6,33.25,30],[49,33.25,30],
      [64,31.4,30],[64,29,30]],.78));
    for(let x of [52,72]){
      B('door',x,8,16,x+4,24,37);
      B('cast',x-1,8,15,x+5,11,39);
      B('steel',x-1,20,24,x+5,25,35);
    }
    D('steel','x',51,22,29,26,2.5);
    animate('bobbin',()=>D('yarn','x',57,22,29,14,7.4,12));
    for(let x of [55,71])D('patina','x',x,22,29,2,8.5,12);
    D('bronze','x',76,22,29,2,3);
    for(let x of [54,74])B('cast',x-1,25,24,x+1,32,27);
    D('steel','x',54,31,25.5,20,.65);
    animate('traverse',()=>{
      B('patina',62.8,30,24.5,65.2,32,27);
      B('iron',63.4,30.9,27,64.6,31.9,30);
      B('bronze',63,30.7,29.5,65,32,30.7);
    });
    motor(53,8,1.5,14);
    B('cast',55,11,15,67,18,18);
    B('plate',55,13,37,75,14,42);
    B('iron',55,12,37,75,13,42);
    for(let x of [56,71])B('dark',x,8,38,x+3,12,41);
    mark('喷丝板',27,37,30);mark('牵引轮',42,19,32);mark('收卷轴',64,23,36);
  }
  function reactor(ptfe){
    base(false);
    const M=ptfe?'nickel':'tank',edge=ptfe?'pale':'iron';
    // The vessel bears on a four-post stand. The arm leads to the drive cabinet.
    // Set the rear rail and post inboard of the conveyor mouth.
    for(let z of [9,33])for(let x of [z===9?14:8,31]){
      B('plate',x-1,8,z-1,x+7,10,z+7);
      B('cast',x,10,z,x+6,16,z+6);
    }
    for(let z of [9,33])B('dark',z===9?13:7,16,z,38,19,z+6);
    D('iron','y',22,17,24,4,14,12);
    D('dark','y',22,20,24,2,16.25,12);
    D(M,'y',22,22,24,23,16,12);
    D('cast','y',22,44,24,2,17.3,12);
    D(edge,'y',22,46,24,1.5,17.4,12);
    D(M,'y',22,47.5,24,1.5,15,12);
    D('iron','y',22,49,24,1,12,12);
    for(let j=0;j<12;j++){
      const a=j*Math.PI/6;
      D('dark','y',22+16.25*Math.cos(a),47.5,24+16.25*Math.sin(a),1,1,4);
    }
    // Hinged inspection cover, sight tube and two fasteners.
    D('iron','z',21,32,38,2.5,7.25,12);
    D('dark','z',21,32,40.5,1.25,6.7,12);
    D('steel','z',21,32,41.75,1,5.5,12);
    for(let y of [28,35]) B('rim',13,y,40,17,y+1.5,43.5);
    B('cast',24,31,42.75,30,33,44);
    B('bronze',27,30,43.8,28,34,44.8);
    if(!revised){
      B('cast',30,24,35,34,42,39);
      B('glass',31,26,39,33,40,40);
      for(let y of [25,39])B(edge,30,y,38,34,y+2,41);
      for(let y of [28,31,34,37])B('iron',32,y,40,34,y+1,40.2);
    }
    // Side drive, a short exposed spindle and a horizontal gearbox.
    B('plate',42,8,7,60,12,40);
    B('door',44,12,14,59,33,35);
    B('door',44,12,8,51,33,14);
    B('door',51,28,8,59,33,14);
    if(!revised)B('louver',46,21,35,57,30,35.4);
    B('cast',47,33,11,56,51,21);
    B('cast',46,33,30,57,50,33);
    B('plate',43,46,10,59,48,34);
    motor(43,46,13,15);
    D('cast','y',22,50,24,2,5);
    animate('coupling',()=>{
      D('rim','y',22,52,24,5,2);
      D('bronze','y',22,53,24,2.5,4);
      for(let z of [19,27])B('dark',21,52.6,z,23,56,z+2);
    });
    B('door',16,57,18,47,62,30);
    B('iron',17,62,19,44,63,29);
    B('dark',24,58.5,30,40,60,30.3);
    if(!revised)dial(51.5,17,35,3,'reactorDial');
    B('cast',45,18,6,51,29,8);
    if(!revised){
      port('L',24,24,10,'blue','共用流体');
    }else layout.reactorFeed(ptfe);
    // The near corner of the lower flange must stay behind the inner belt wall.
    belt(true,8,12,2);
    belt(false,8,12,2);
    B('cast',59,12,15,63,16,33);
    B('plate',59,32,15,64,33,33);
    port('R',24,24,6,'amber','流体产物');
    conduit([[36,26,24],[44,26,24]],2.3,'iron','dark');
    conduit([[12,47,23],[12,54,23],[12,54,11],[40,54,11],[40,34,11],[44,34,11]],1.35,
      ptfe?'steel':'copper','patina');
    if(ptfe){
      D('cast','y',22,22,24,1.5,16.25,12);
      D('white','y',22,45,24,1,17.5,12);
      D('iron','y',52,34,36,18,3.5);
      for(let y of [34,38,42,46,50])D('nickel','y',52,y,36,1,4);
      conduit([[52,51,36],[52,55,36],[32,55,36],[32,47,36]],1.55,'pale','dark');
      conduit([[51,35,36],[41,35,36],[41,35,30],[37,35,30]],1.55,'pale','dark');
    }else{
      conduit([[49,33,34],[49,38,34],[35,38,34]],1.5,'copper');
      D('cast','y',49,38,34,3,1.2);
      D('rust','y',49,41,34,1,3.5);
    }
    mark('搅拌轴',22,54,27);mark('检修盖',21,32,43);
    if(ptfe)mark('回流管',52,44,40);else mark('驱动箱',52,54,27);
  }
  function loom(){
    base(true);
    belt(true,24,18);belt(false,24,18);
    for(let x of [3,65]){
      B('plate',x,8,2,x+12,10,46);
      for(let z of [4,34]){
        B('iron',x+2,10,z,x+10,15,z+10);
        B('dark',x+1,15,z,x+11,16,z+10);
      }
      B('door',revised&&x===3?4:x,16,32,x+12,32,44);
      B('iron',x+1,32,33,x+11,35,43);
      D('dark','z',x+6,23,44,1,4.5);
      D('bronze','z',x+6,23,45,1,3);
      D('steel','z',x+6,23,46,1,1.6);
      B('plate',x+2,16,4,x+10,43,15);
      B('cast',x+3,33,12,x+9,37,41);
      B('patina',x+4,37,17,x+8,42,21);
      B('iron',x+2,41,10,x+10,44,20);
    }
    B('dark',14,12,5,66,17,13);
    B('plate',6,42,13,74,46,18);
    B('copper',11,40,16,69,42,19);
    B('cast',13,26,18,67,29,31);
    B('dark',14,38,32,66,40,34);
    for(let x of [10,66])B('bronze',x,37,31,x+4,40,35);
    for(let x of [14,60])B('plate',x,16,20,x+6,26,29);
    const rear=revised?3:1;
    B('door',32,10,rear,48,45,13);
    B('cast',30,8,1,50,11,15);
    B('louver',35,19,rear-.5,45,37,rear);
    animate('beam',()=>{for(let x of [13,48])D('yarn','x',x,32,9,19,6.5,12);});
    D('steel','x',11,23,40,58,2);
    animate('roll',()=>D('cotton','x',16,23,40,48,5.7,12));
    for(let x of [14,64])D('bronze','x',x,23,40,2,6.3,12);
    D('dark','x',77,23,40,2,6.7,12);
    D('steel','x',79,23,40,.5,5.6,12);
    D('bronze','x',79.5,23,40,.5,2);
    animate('reed',()=>{
      B('cast',15,30,32,65,32,35);
      B('patina',16,30,35,64,31.5,36);
      for(let x=16;x<65;x+=2)R('steel',[x+1,31,34],[x+1,39,33],.75);
    });
    for(let x of [12,65]){
      B('cast',x,42,18,x+3,44,28);
      B('steel',x+.5,37,23,x+2.5,43,27);
    }
    for(let row=0;row<2;row++){
      const z=24+row*2;
      animate(row?'backHeddles':'frontHeddles',()=>{
        B('iron',14,41,z-.5,66,42,z+.5);
        for(let x=16+row*2;x<65;x+=4)B('steel',x-.25,36.2,z-.25,x+.25,41,z+.25);
      });
      animate(row?'oddWarp':'evenWarp',()=>{
        for(let x=16+row*2;x<65;x+=4){
          feed([[x,36,12],[x,37,z],[x,30,35]],.68,x*1.5);
        }
      });
    }
    animate('web',()=>feed([[40,31,34],[40,28,41]],.85,0,true));
    animate('shuttle',()=>B('bronze',13,33.5,28,22,35,30));
    mark('经轴',21,37,10);mark('筘架',41,36,34);mark('布卷',53,23,46);
  }
  function exchanger(){
    base(false);
    B('black',20,13,10,92,41,38);
    for(let y=15;y<=39;y+=3)B('nickel',21,y,9,91,y+1.5,39);
    for(let y of [12,41])B('plate',16,y,8,96,y+(y===41?4:2),40);
    for(let x of [2,96]){
      const edge=x===2?0:96;
      const top=revised&&x===2?46:42;
      // The fluid wall forms the lower half of each collector.
      B('door',edge,32,16,edge+16,top,32);
      B('plate',edge,top,16,edge+16,top+2,32);
      B('iron',x+2,13,18,x+12,16,30);
      B('dark',x===2?10:94,12,18,x===2?18:102,15,30);
      for(let y of [19,37]){
        B('cast',x+1,y,32,x+13,y+2,32.5);
        for(let j of [2,10])B('rim',x+j,y,32.5,x+j+2,y+2,33);
      }
    }
    for(let x of [16,92])B('cast',x,16,16,x+5,41,31);
    port('L',24,24,16,'blue','工艺流体');port('R',24,24,16,'amber','产物');
    for(let x of [22,90]){
      B('plate',x-6,8,2,x+6,12,revised&&x===90?42:46);
      B('dark',x-3,45,7,x+3,47,41);
      for(let z of [6,38]){
        B('cast',x-3,12,z,x+3,45,z+4);
        B('plate',x-5,12,z-1,x+5,17,z+5);
        B('steel',x-1,37,z-.25,x+1,39,z+4.25);
      }
    }
    for(let x of [40,72]){
      B('plate',x-8,32,0,x+8,42,10);
      port('B',x,24,10,x===40?'blue':'amber',x===40?'冷媒':'冷媒回流');
      let d=x===40?29:83;
      conduit([[x,41,6],[x,46,6],[d,46,6],[d,46,17],[d,44,17]],1.45);
    }
    for(let x of [28,84])for(let y of [17,25,33]){
      conduit([[x,y,38],[x,y,43],[x,y+5,43],[x,y+5,38]],1,'copper');
    }
    if(!revised){
      B('door',48,13,38,64,39,46);
      B('cast',52,19,46,60,35,47);
      B('bronze',53,20,47,59,34,47.5);
      B('glass',54,21,47.5,58,33,47.75);
      animate('gauge',()=>B('rust',55,21,47.75,56,23,47.95));
      for(let y of [22,25,28,31])B('dark',56,y,47.75,58,y+1,48);
    }
    mark('集流箱',9,29,32);mark('板翅芯体',44,30,39);mark('铜弯管',84,28,44);
  }
  [compressor,spinner,()=>reactor(false),()=>reactor(true),loom,exchanger][index]();
  if(layout)layout.finish();
  return {slug,name,width:W,height,focus,note,faces:surfaceFaces(faces),hulls:faces,marks,ports};
}
