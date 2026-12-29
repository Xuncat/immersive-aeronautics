// Shared by the offline viewer and workshop templates. Units are sixteenths, front is +Z.
const studies=[
  ['compressor','工业压缩机',5,4,'卧式储气筒','把电机和双缸装在上层，留出完整的卧式罐身。'],
  ['spinner','纺丝机',5,3,'横向纺丝线','从左侧喷丝板沿丝路看向右端，经过两只导轮到达收卷轴。'],
  ['reactor-pe','PE 反应釜',4,4,'侧置传动','侧置电机通过横梁驱动搅拌轴，罐体前方留出检修盖。'],
  ['reactor-ptfe','PTFE 反应釜',4,4,'耐蚀回流管','用浅色法兰、独立回流管与密封顶盖区分耐蚀版本。'],
  ['loom','工业编织机',5,3,'保留织造机构','保留前卷、筘架和经轴，侧架换成深色铸铁，轴端局部用铜。'],
  ['exchanger','工业热交换机',7,3,'保留板翅芯体','保留九层翅片和两组弯管，集流箱改用铆接钢板。']
];
function makeModel(index,study){
  const [slug,name,width,height,focus,note]=studies[index]??(index===8
    ? ['breeder','杂交育种槽',5,3,'双亲种床','']
    : index===6
    ? ['settler','混合澄清萃取槽',5,3,'混合与澄清','']
    : ['settler-line','混合澄清萃取槽',9,4,'混合与澄清','']);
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
    const lowVat=layout?.lowVat;
    function deck(mat,x,y,z,X,Y,Z){
      if(lowVat&&x<=16&&X>=64&&z<9){
        // Leave a 16 × 9 recess for each socket through every layer of the base.
        if(Z>9)B(mat,x,y,9,X,Y,Z);
        for(const [l,h] of [[x,16],[32,48],[64,X]])B(mat,l,y,z,h,Y,Math.min(9,Z));
        return;
      }
      if(lowPump)B(mat,16,y,z,X,Y,16);
      B(mat,x,y,lowPump?16:z,X,Y,Z);
    }
    deck('dark',.25,0,.25,W-.25,6,47);
    deck('iron',0,6,.4,W,8,47);
    for(let z of [.25,46.75])for(let x=1;x<W;x+=8){
      if(!revised&&Math.abs(x+3-control)<8)continue;
      if(lowPump&&z<16&&x<16)continue;
      if(lowVat&&z<9&&((x>=16&&x<32)||(x>=48&&x<64)))continue;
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
      const cap=(mat,x,z,X,Z)=>(lowVat?deck:B)(mat,x,8,z,X,8.15,Z);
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
        if(revised)B('cast',17,17.1,8.9,31,27.9,22);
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
  function reactorBelts(){
    for(const inlet of [true,false]){
      const box=(m,x,y,z,X,Y,Z)=>B(m,inlet?x:W-X,y,z,inlet?X:W-x,Y,Z);
      box('cast',1,8.15,1.5,15,15,14.5);
      box('edging',.5,8.15,1,15.5,10,15);
      box('belt',0,15,2,12,17,14);
      faces.at(-1).group='conveyor';
      for(const z of [1.5,12])box('iron',1,17,z,14,26,z+2.5);
      // Step in the inner guides by one pixel where the lower tank ring meets the feed.
      for(const z of [4,11])box('dark',10,17,z,12,26,z+1);
      box('recess',12,15,4,14,26,12);
      box('plate',.5,26,1,14,28,15);
      box(inlet?'blue':'amber',.25,26,6,.5,27.5,10);
      // Solid throat, bearing pedestal and bolted top across the belt end.
      box('cast',14,10,1.25,23,26,15);
      box('edging',14,26,1,23.5,28,15);
      box('dark',1.5,13,1.25,14,15,1.5);
      ports.push({dir:inlet?'L':'R',item:true,colour:inlet?'blue':'amber',label:'物品',point:[inlet?0:W,19,8]});
      const pin=inlet?10:W-10;
      D('dark','z',pin,16,0.65,1.5,3.25);
      D('steel','z',pin,16,.25,.4,2.25);
      D('iron','z',pin,16,0,.25,1.25);
    }
    // Broad saddle around the lower rim, separate from the inspection hatch.
    B('iron',12.5,18.25,5,27,27,19);
    B('plate',13.5,8.15,2,24,10,8);
    B('cast',34,17.5,8.5,46,25.5,21);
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
    B('cast',45,18,6,51,29,8);
    if(!revised){
      port('L',24,24,10,'blue','共用流体');
    }else layout.reactorFeed();
    if(revised&&!layout.previousHandling)reactorBelts();
    else{
      belt(true,8,12,2);
      belt(false,8,12,2);
    }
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
  function breeder(){
    base(true);
    belt(true,24,18);
    belt(false,24,18);
    // Twin seed beds sit inside one rim. Only the specimen cups and water change during work.
    B('cast',18,8.15,9,62,16,42);
    B('plate',18,16,9,62,19,42);
    B('iron',17,19,9,63,21,43);
    B('dark',18,21,10,62,22,42);
    for(const x of [19,39,59]) B('steel',x,22,11,x+2,23,41);
    for(const z of [11,39])B('steel',21,22,z,59,23,z+2);
    for(const x of [30,50]){
      // Recessed wooden doors with central pulls and a sample rack over the water jacket.
      B('wood',x-9,9,42,x+9,18,43);
      for(const edge of [-9,7])B('iron',x+edge,9,43,x+edge+2,18,44);
      B('black',x-4,13,43,x+4,15,44);
      B('bronze',x-3,13.5,44,x+3,14.5,45);
      animate('vatWater',()=>B('liquor',x-9,22.25,13,x+9,22.4,39));
      for(const z of [19,31]){
        B('patina',x-7,22, z-4,x+7,24,z+4);
        B('loam',x-6,24,z-3,x+6,24.5,z+3);
        for(const u of [x-3,x+3])animate('seedlings',()=>{
          const h=(u+z)%3;
          B('leaf',u-.5,24.5,z-.5,u+.5,30+h,z+.5);
          R('leaf',[u,26,z],[u-2.45,28+h,z-.4],.9,2.2);
          R('bud',[u,28,z],[u+2.3,30+h,z+.65],.9,1.9);
        });
      }
    }
    // Four angle posts support two shallow lamp hoods. Keep the central sightline clear.
    for(const x of [18,60])for(const z of [9,39]){
      B('iron',x,21,z,x+2,40,z+3);
      B('steel',x+.4,38,z-.45,x+1.6,41,z+3.45);
    }
    for(const z of [9,39])B('cast',17,40,z,63,43,z+3);
    for(const x of [30,50]){
      B('door',x-8,40,12,x+8,43,39);
      B('steel',x-6,43,14,x+6,44,37);
      for(const u of [x-4,x,x+4]) B('dark',u-1,44,17,u+1,45,34);
      B('cotton',x-7,38.5,13,x+7,40,38);
      for(const z of [13,36]) B('iron',x-7,38,z,x+7,38.5,z+2);
    }
    // Inlet manifold feeds a rear riser. The spray rail clears the seedlings at full height.
    if(layout?.lowVat){
      port('B',24,8,9,'blue','补水');
      B('cast',32,8.15,1,48,16,9);
      B('edging',16,16,1,64,17,9);
      D('bronze','y',40,17,5,2.5,3.25);
      D('wornCopper','y',40,19.5,5,15.5,1.75);
    }else{
      port('B',24,24,9,'blue','补水');
      B('cast',17,16.15,8.9,31,23.9,16);
      for(const x of [16,48])B('iron',x,8.15,1,x+16,16,9);
      B('door',48,16,7,64,32,9);
      B('cast',34,12,5,46,25,9);
      D('wornCopper','x',31,24,5,9,1.6);
      D('bronze','y',40,23,5,3,2.8);
      D('wornCopper','y',40,26,5,10,1.75);
    }
    D('pipeSteel','y',40,35,5,3,2.5);
    D('wornCopper','z',40,36.5,6,32,1.4);
    for(const z of [19,31]){
      D('wornCopper','x',27,36.5,z,26,1.1);
      for(const x of [30,50])D('bronze','y',x,34,z,2.4,1.6);
    }
    // Side cabinets enclose the feeder, pump and delivery belts.
    for(const x of [2,64]){
      B('cast',x,8.15,3,x+14,13,16);
      B('door',x,13,3,x+14,28,16);
      B('louver',x+2,16,2.5,x+12,25,3);
      B('steel',x,28,3,x+14,29,16);
      B('cast',x,8.15,32,x+14,16,46);
    }
    B('iron',1,16,32,16,32,42);
    B('door',64,16,32,78,31,44);
    B('steel',64,31,32,78,32,44);
  }
  function settler(){
    base(false);
    // Three cross-bearers and a recessed sump under the open settling channel.
    for(const x of [12,36,62]){
      B('cast',x-2,8.15,7,x+9,10,42);
      B('dark',x,10,9,x+7,13,40);
      B('edging',x-1,12,8,x+8,14,41);
    }
    // The full IE control covers the upper door. Keep the vent below its mounting plane.
    B('iron',.5,8.15,32.5,15.5,10,47);
    B('cast',1,10,32,15,31,46.5);
    B('louver',.75,13,35,1,24,43);
    B('edging',.5,30.5,32.5,15.5,31.5,46.75);
    B('door',0,10,46.5,16,16,47.55);
    B('louver',2,11,47.55,14,15,47.9);
    B('dark',32,13,9,72,24,42);
    B('recess',34,24,11,70,24.2,40);
    for(const z of [9,40]){
      B('plate',33,17,z,71,29,z+2);
      B('edging',32,28,z-.5,72,30,z+2.5);
    }
    for(const x of [32,69]){
      B('iron',x,17,10,x+3,29,41);
      B('rim',x-.3,28.3,10,x+3.3,30.2,41);
    }
    // Perforated inlet diffuser, settling baffles, skimmer and a notched outlet weir.
    B('mesh',35,24,11,39,28.7,40);
    for(const x of [40,51,62]){
      B('nickel',x,24,11,x+1,28,40);
      for(const z of [12,37])B('cast',x-1,27,z,x+2,30.5,z+2);
      B('edging',x-.5,29,10,x+1.5,30,41);
    }
    for(let z=12;z<40;z+=3)B('steel',66,24,z,68,28.7,z+1.5);
    B('dark',66,24,11,68,27.5,40);
    animate('settlerBath',()=>{
      B('liquor',38,26.5,10.8,66,27.45,40.2);
      B('raffinate',68,25,11,69.1,26.9,40);
      for(const x of [42,53,63])for(const z of [15,24,33])
        B('foam',x,27.45,z+(x%3),x+1,27.58,z+3+(x%3));
    });
    // Narrow graduated sight glasses sit between bolted steel cheeks.
    for(const x of [37,53]){
      B('cast',x-1,15,42,x+14,27.5,43);
      B('recess',x,16,43,x+13,26.5,43.3);
      for(const dx of [.5,9.5]){
        B('plate',x+dx,16.5,43.3,x+dx+3,26,43.7);
        for(const y of [17,24.5])B('steel',x+dx+1,y,43.7,x+dx+2,y+1,43.9);
      }
      B('mesh',x+3.5,16.5,43.3,x+9.5,26,43.4);
      animate('settlerPhase',()=>{
        B('liquor',x+3.5,16.5,43.45,x+9.5,26,43.55);
        B('raffinate',x+3.5,22,43.55,x+9.5,26,43.65);
      });
      B('smoke',x+4,17,43.7,x+4.8,25.5,43.8);
      for(let y=18;y<=24;y+=2)B('pale',x+7.5+(y%4?1:0),y,43.7,x+9.5,y+.6,43.9);
    }
    for(const x of [33,50,67]){
      B('iron',x,13,41,x+2,29,44);
      for(const y of [14,26])B('rim',x+.4,y,44,x+1.6,y+1.2,44.6);
    }
    // Sludge draw-off header, pipe clips and accessible shut-off wheel.
    D('pipeSteel','x',29,13,45,44,1.65);
    for(const x of [30,40,62,70])D('wornCopper','x',x,13,45,1.6,2.15);
    for(const x of [32,69])D('pipeSteel','z',x,13,39,6,1.7);
    D('cast','z',51,14,42,4,2.4);
    D('dark','z',51,14,45,2.5,1.2);
    for(let i=0;i<8;i++){
      const point=a=>[51+3.6*Math.cos(a),14+3.6*Math.sin(a),47.2];
      const p=point(i*Math.PI/4);
      R('oxide',p,point((i+1)*Math.PI/4),1.1,1);
      if(i%2===0)R('oxide',[51,14,47.2],p,.85,.75);
    }
    // Agitated vessel. Retain the original shaft axis at (22,24).
    D('dark','y',22,11,24,4,13,12);
    D('tank','y',22,14,24,16,14,12);
    D('cast','y',22,14,24,2.5,15,12);
    D('dark','y',22,25,24,2,14.3,12);
    D('steel','y',22,26.5,24,1.3,14.6,12);
    D('iron','y',22,28,24,2.5,15,12);
    D('rim','y',22,30.5,24,1,14.8,12);
    D('recess','y',22,31.5,24,.25,11,12);
    for(let i=0;i<12;i++){
      let a=i*Math.PI/6;
      D('dark','y',22+13*Math.cos(a),31.5,24+13*Math.sin(a),.5,.8,6);
    }
    animate('settlerBath',()=>D('liquor','y',22,31.75,24,.18,10,12));
    animate('coupling',()=>{
      for(let i=0;i<3;i++){
        const a=Math.PI*2*i/3, p=[22+8*Math.cos(a),32.8,24+8*Math.sin(a)];
        R('steel',[22,32.8,24],p,1.5,1.2);
        R('iron',p,[p[0]-1.7*Math.sin(a),32.8,p[2]+1.7*Math.cos(a)],2,1.4);
      }
      D('cast','y',22,32,24,3,2.7,8);
    });
    D('nickel','y',22,34,24,6,1.6);
    conduit([[29,20,35],[29,20,40],[29,12,40],[29,12,45]],1.15,'pipeSteel','cast');
    // Feed riser, geared bridge, motor and its exposed belt wheel. The top layer
    // only occupies the five blocks of the existing projection.
    conduit([[5,31,24],[5,43,24],[14,43,24],[14,39,24]],1.7,'pipeSteel','dark');
    for(const y of [34,40])D('wornCopper','y',5,y,24,1.5,2.3);
    for(const x of [10,31])B('cast',x,30,21,x+3,39,27);
    B('plate',10,38,19,34,40,29);
    B('door',14,40,19,32,46,29);
    B('edging',13,45,18,33,47,30);
    B('louver',17,41,29,28,45,29.4);
    D('iron','y',22,36,24,2,4.2);
    B('hazard',14,38,29,30,40.5,29.35);
    B('cast',33,30,6,46,35,21);
    B('dark',32,33,5,47,36,22);
    D('dark','z',39,40,4,16,5.75,12);
    D('wornCopper','z',39,40,6,1,5.85,12);
    for(let z=5;z<=19;z+=3)D('iron','z',39,40,z,1,6.25,12);
    // Ventilated end bell on the back of the drive.
    D('iron','z',39,40,2.5,1.6,5.45,12);
    D('recess','z',39,40,2,.6,4.5,12);
    for(let dy=-3;dy<=3;dy+=1.5){
      const half=Math.sqrt(18-dy*dy);
      B('cast',39-half,39.65+dy,1.6,39+half,40.35+dy,2.1);
    }
    D('steel','z',39,40,1.2,1,1.6);
    D('iron','z',39,40,19,5,4);
    D('steel','z',39,40,22,6,2);
    D('iron','x',30,41,25,9,2.4);
    D('cast','z',39,40,24,3,4.5);
    D('dark','z',39,40,27,2.5,6.8,12);
    D('rim','z',39,40,29.5,.7,6.3,12);
    D('recess','z',39,40,30.2,.2,5.3,12);
    animate('settlerRotor',()=>{
      for(let a=0;a<Math.PI;a+=Math.PI/3){
        const u=Math.cos(a)*5.3,v=Math.sin(a)*5.3;
        R('steel',[39-u,40-v,30.9],[39+u,40+v,30.9],.85,1.45);
      }
    });
    D('steel','z',39,40,30.4,1.4,1.8);
    conduit([[24,31,5],[24,37,5],[24,37,14],[24,30,14]],1.35,'steel','iron');
    // Heavy-phase standpipe descends beside the right outlet.
    conduit([[56,25,8],[56,25,13],[74,25,13],[74,16,13],[74,16,21]],1.8,'pipeSteel','cast');
    D('wornCopper','x',65,25,13,2,2.4);
    B('door',70,13,32,78,25,39);
    B('louver',71,15,39,77,23,39.4);
    B('cast',69,24,33,79,26,39);
    port('L',24,24,10);
    port('R',24,24,10,'amber');
    B('cast',1.1,17.1,8.9,15,30.9,19);
    B('cast',17,17.1,8.9,31,30.9,14);
    B('cast',70.5,17.1,17.1,73.1,28.7,30.9);
    port('B',8,24,9);port('B',24,24,9);port('B',56,24,9,'amber');
  }
  // Nine bays, back to front in +Z. The old five-bay machine stays in old saves.
  function settlerLine(){
    base(false);
    // Riveted saddles support the tank, settling channel and two pump bases.
    for(const x of [8,30,46,66,86,106,119,135]){
      B('cast',x-5,8.15,6,x+5,10,42);
      B('dark',x-3,10,8,x+3,14,40);
      B('iron',x-4,13,7,x+4,15,41);
    }
    // Full-size IE redstone door above a ventilated plinth.
    B('cast',1,9,33,15,31,46.5);
    B('iron',.5,8.15,32.5,15.5,10,47);
    B('door',0,10,46.5,16,16,47.55);
    B('louver',2,11,47.55,14,15,47.9);
    B('louver',.75,15,35,1,25,43);
    B('edging',.5,30.8,32.5,15.5,31.8,46.5);

    // Raised mixing vessel. Short, flanged throat to the inlet diffuser.
    D('dark','y',23,13,24,4,16,12);
    D('tank','y',23,16,24,21,17,12);
    for(const y of [16,31,36])D('iron','y',23,y,24,2,17.6,12);
    D('rim','y',23,38,24,1,18,12);
    D('recess','y',23,39,24,.3,14,12);
    for(let i=0;i<12;i++){
      const a=i*Math.PI/6;
      D('dark','y',23+16*Math.cos(a),39,24+16*Math.sin(a),.65,1,6);
    }
    D('cast','x',38,30,25,12,5);
    for(const x of [40,44])D('steel','x',x,30,25,1.5,5.75);
    animate('settlerBath',()=>D('liquor','y',23,39.3,24,.25,13.5,12));
    animate('settlerPaddle',()=>{
      for(let i=0;i<3;i++){
        const a=i*2*Math.PI/3, p=[23+10*Math.cos(a),40,24+10*Math.sin(a)];
        R('steel',[23,40,24],p,1.5,1.2);
        R('iron',p,[p[0]-2*Math.sin(a),40,p[2]+2*Math.cos(a)],2.5,1.6);
      }
      D('cast','y',23,39.6,24,4,2.8);
    });
    D('nickel','y',23,43,24,10,1.65);
    for(const x of [6,37])B('cast',x,38,21,x+3,51,27);
    B('plate',5,49,19,42,52,29);
    B('door',12,52,19,32,61,29);
    B('edging',11,60.5,18,33,62,30);
    B('louver',16,55,29,28,59,29.4);
    B('hazard',13,50,29,31,53,29.35);
    D('dark','y',23,47,24,2,4);
    D('steel','x',31,56,23,9,2);
    // The drive and wheel share one shaft. The cast foot rests on the bridge.
    B('cast',34,43,7,46,49,23);
    B('iron',33,48,5,47,51,23);
    D('dark','z',40,56,5,16,5.5,12);
    for(let z=5;z<=19;z+=3)D('iron','z',40,56,z,1,6,12);
    D('wornCopper','z',40,56,6,1,5.75,12);
    D('iron','z',40,56,3,2,5,12);
    D('recess','z',40,56,2.7,.3,4.4,12);
    for(let y=-3;y<=3;y+=1.5){
      const half=Math.sqrt(17-y*y);
      B('cast',40-half,55.65+y,2.2,40+half,56.35+y,2.7);
    }
    D('cast','z',40,56,21,6,3.6);
    D('dark','z',40,56,26,3,6.8,12);
    D('rim','z',40,56,29,.65,6.25,12);
    D('recess','z',40,56,29.65,.2,5.25,12);
    animate('lineRotor',()=>{
      for(let a=0;a<Math.PI;a+=Math.PI/3){
        const u=Math.cos(a)*5.3,v=Math.sin(a)*5.3;
        R('steel',[40-u,56-v,30.5],[40+u,56+v,30.5],.9,1.5);
      }
    });
    D('steel','z',40,56,29.85,1.7,1.8);
    // Seat each rear socket in its own casting against the tank wall.
    B('cast',1.1,17.2,8.8,15,30.8,18);
    B('cast',33,17.2,8.8,47,30.8,20);
    B('cast',113,17.2,8.8,127,30.8,16);
    // The side discharge shares the pump housing.
    B('cast',125,17.25,17,134.25,30.75,32);
    B('cast',126,18.2,29,134.75,29.8,37);
    B('cast',35,30,8,45,45,15);
    B('louver',36,34,7.8,44,41,8);
    // Bolted feet for the three rear pipe boxes and the power cabinet.
    for(const x of [8,40,72,120]){
      B('iron',x-6,8.15,1,x+6,10,10);
      for(const dx of [-5,3])B('cast',x+dx,10,2,x+dx+2,16,8);
      B('edging',x-6,15,1,x+6,16,9);
    }

    // A continuous lined trough with three inspection bays and a comb overflow.
    B('dark',45,14,11,112,29,42);
    B('recess',47,29,13,110,29.25,40);
    for(const z of [10,40]){
      B('plate',46,18,z,111,36,z+2);
      B('edging',45,35,z-.6,112,37,z+2.6);
    }
    for(const x of [45,109]){
      B('iron',x,17,11,x+3,36,41);
      B('rim',x-.2,35.3,10,x+3.2,37.25,42);
    }
    B('mesh',48,29,12,52,35,40);
    for(const x of [54,67,80,93]){
      B('nickel',x,29,12,x+1,34,40);
      B('edging',x-.5,35,11,x+1.5,36,41);
      for(const z of [13,37])B('cast',x-1,34,z,x+2,36.5,z+2);
    }
    for(let z=12;z<40;z+=3)B('steel',102,29,z,104,35,z+1.5);
    B('dark',102,29,12,104,34,40);
    animate('settlerBath',()=>{
      B('liquor',51,32,11.9,102,33.95,40.1);
      B('raffinate',104,32,12,109,33.4,40);
      for(const x of [57,71,85,97])for(const z of [16,26,34])
        B('foam',x,33.95,z+x%3,x+1,34.08,z+2+x%3);
    });
    for(const x of [46,67,88,109]){
      B('iron',x,14,41,x+2,35,44);
      for(const y of [17,32])B('rim',x+.4,y,44,x+1.6,y+1.2,44.5);
    }
    for(const x of [49,70,91]){
      B('door',x,15,42,x+17,34,43);
      B('cast',x+4,15.5,43,x+13,27.5,43.5);
      B('mesh',x+5.5,16.5,43.5,x+11.5,26,43.6);
      animate('settlerPhase',()=>{
        B('liquor',x+5.5,16.5,43.6,x+11.5,26,43.7);
        B('raffinate',x+5.5,22,43.7,x+11.5,26,43.8);
      });
      B('smoke',x+6,17,43.85,x+6.8,25.5,43.95);
      for(let y=18;y<=24;y+=2)B('pale',x+9.5+(y%4?1:0),y,43.85,x+11.5,y+.6,44);
      B('dark',x+6,30,43,x+11,31,43.5);
    }
    // Lower-phase draw-off line, clamps and handwheel.
    D('pipeSteel','x',45,13,45,67,1.75);
    for(const x of [46,66,89,109])D('wornCopper','x',x,13,45,1.6,2.2);
    for(const x of [47,57,78,99])D('pipeSteel','z',x,13,35,10,1.6);
    D('cast','z',78,14,42,4,2.4);
    D('dark','z',78,14,45,2.5,1.2);
    for(let i=0;i<8;i++){
      const point=a=>[78+3.6*Math.cos(a),14+3.6*Math.sin(a),47.2];
      const p=point(i*Math.PI/4);
      R('oxide',p,point((i+1)*Math.PI/4),1.1,1);
      if(i%2===0)R('oxide',[78,14,47.2],p,.85,.75);
    }
    // Two closed receivers beside the weir. Upper and lower phases leave separately.
    for(const z of [16,34]){
      D('cast','y',120,13,z,4,7.5,12);
      D('tank','y',120,17,z,21,7,12);
      for(const y of [18,33,38])D('iron','y',120,y,z,1.5,7.5,12);
      D('steel','y',120,39.5,z,1,5);
      D('dark','y',120,40.5,z,1.5,2.5);
    }
    D('pipeSteel','x',109,31,34,9,2.4);
    D('iron','x',112,31,34,1.5,3);
    conduit([[112,13,45],[112,13,16],[120,13,16],[120,18,16]],1.6,'pipeSteel','iron');
    B('cast',129,14,17,143,20,45);
    B('door',130,19,31,142,31,44);
    B('louver',131,21,44,141,29,44.4);
    B('louver',142,21,34,142.3,28,42);
    B('edging',129,30,32,143,32,45);
    D('iron','x',126,25,35,6,3.5);
    D('dark','x',128,25,35,1.5,4.1);
    // Rear service gallery, mesh treads on steel stringers. Sparse uprights leave the bath visible.
    for(const x of [48,72,96,110,140]){
      B('cast',x-1,8.15,5,x+1,45,9);
      B('iron',x-2,43,2,x+2,46,15);
      R('iron',[x,34,9],[x,44,14],1.5,1.5);
    }
    B('plate',65,14,6,80,35,12);
    // Covered transfer pipe along the inside of the gallery, on saddles above the baffles.
    D('pipeSteel','x',37,42,17,83,1.6);
    for(const x of [37,120]){
      D('pipeSteel','y',x,37,17,5,1.6);
      B('iron',x-1.8,40.2,15.2,x+1.8,43.8,18.8);
    }
    for(const x of [54,80,102]){
      B('cast',x-.5,35.5,14,x+1.5,41,18);
      D('iron','x',x-.75,42,17,2.5,2.15);
    }
    for(const x of [41,107])D('wornCopper','x',x,42,17,1.5,2.05);
    for(const z of [1,13])B('edging',46,45,z,143,47,z+2);
    B('mesh',46,46,3,143,47,13);
    for(const x of [47,71,95,119,142])B('steel',x-.7,47,1,x+.7,61,2.5);
    for(const y of [53,60]){
      B('steel',46,y,.9,143,y+1.25,2.6);
      B('steel',46,y,2.6,47.5,y+1.25,15);
    }
    B('steel',46,47,13,47.5,61,15);
    for(const x of [47,71,95,119,142])B('iron',x-1,46.9,.7,x+1,49,2.8);
    // Access ladder at the discharge end, clear of both hose connections.
    for(const z of [3,13])B('iron',142,8.15,z-1,144,47,z+1);
    for(let y=11;y<47;y+=5)B('steel',142.5,y,4,143.8,y+1.4,12);
    port('L',24,24,10);
    port('R',24,24,10,'amber');
    port('B',8,24,9);port('B',40,24,9);port('B',120,24,9,'amber');
  }
  [compressor,spinner,()=>reactor(false),()=>reactor(true),loom,exchanger,settler,settlerLine,breeder][index]();
  if(layout)layout.finish();
  return {slug,name,width:W,height,focus,note,faces:surfaceFaces(faces),hulls:faces.filter(f=>f.group!=='seedlings' && f.group!=='vatWater'),marks,ports};
}
