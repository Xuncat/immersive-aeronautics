// Orthographic software renderer. File URLs and browsers without WebGL work offline.
const V = {
  sub:(a,b)=>a.map((x,i)=>x-b[i]),
  add:(a,b)=>a.map((x,i)=>x+b[i]),
  mul:(a,s)=>a.map(x=>x*s),
  unit:a=>V.mul(a,1/Math.hypot(...a)),
  dot:(a,b)=>a[0]*b[0]+a[1]*b[1]+a[2]*b[2],
  cross:([x,y,z],[u,v,w])=>[y*w-z*v,z*u-x*w,x*v-y*u]
};
const clamp=(v,a,b)=>Math.min(b,Math.max(a,v));
const paints={
  leaf:0x68773a, bud:0x929851, loam:0x493326,
  liquor:0x536363, raffinate:0x8d836e, foam:0x757f7b, hazard:0xb39550,
  pipeSteel:0x5e5c5b, wornCopper:0x805640, oxide:0x763c32, smoke:0x888d89,
  iron:0x505054, steel:0x646467, rim:0x858386, edging:0x626266, pale:0xa09d93, dark:0x343336,
  black:0x242326, plate:0x56565a, door:0x49494c, cast:0x444447, tank:0x66666a,
  nickel:0x858585, copper:0x995431, bronze:0x9f7443, brass:0xba8a4b, patina:0x683e2d,
  rust:0x813729, belt:0x86452d, wood:0x74402b, cotton:0xd4c6a2, yarn:0xebd7a9,
  strand:0xebd7a9, web:0xd4c6a2,
  glass:0x94b1bc, louver:0x28272a, red:0x9d281f, amber:0xd9813d, blue:0x467eaf,
  mesh:0x373638, recess:0x19181a, white:0xd8d7ce
};
const swatches=new Map();
function texture(kind,w,h,seed){
  const key=[kind,w,h,seed%5].join('.');
  if(swatches.has(key))return swatches.get(key);
  if(!(kind in paints))throw Error(kind);
  const data=new Uint32Array(w*h);
  for(let j=0;j<h;j++)for(let i=0;i<w;i++){
    const x=i,y=h-1-j, edge=Math.min(x,y,w-1-x,h-1-y);
    const hash=(Math.imul(x+357*y+(seed%5)*487,0x397a0a1d)>>>8)%15-7;
    let rgb=paints[kind], s=hash*.61;
    const top=y===0,left=x===0;
    if(kind==='liquor'||kind==='raffinate'){
      // Quiet, broken reflections across the bath and a narrow meniscus in each glass.
      const wave=(Math.floor((x+(y>>1))/4)+Math.floor(y/2)*3+seed%5)%7;
      s=hash*.34+(wave===1?7:wave===4?-6:0);
      if(edge===0)s-=10;
      if(y===0 && x>0 && x<w-1)s+=22;
    }else if(kind==='pipeSteel'||kind==='wornCopper'||kind==='oxide'){
      const along=w>=h?x:y,span=Math.max(w,h);
      s=hash*.5+((along+seed%5)%13===1?5:0);
      if(span>6 && (along===0||along===span-1))s-=14;
      if(kind==='oxide' && hash===-7)rgb=0x625959;
    }else if(kind==='hazard'){
      if((x+y)%6<3)rgb=0x2c2a29;
      if(y===0)s+=16;
    }else if(kind==='wood'){
      const u=x%6;
      s=hash+.75*((x*677+y%29)%17)-8 + [ -27,14,3,-4,1,-9 ][u]+((x/6|0)%3)*3;
      if((y===2||y===h-3)&&u===3)s=-32;
    }else if(kind==='edging'){
      // Rolled steel strips. The heads sit on the centre line of each rail.
      const along=w>h?x:y,across=w>h?y:x;
      s+=across===0?-13:across===1?9:-6;
      if(across===1 && (along===2||along===Math.max(w,h)-3||along%16===8))s+=24;
    }else if(kind==='strand'||kind==='web'){
      // Repeat exactly every 16 rows so a full turn of the feed is seamless.
      const shade=[-38,-32,-19,-9,-4,0,2,4,10,18,13,6,3,0,-4,-15][j%16];
      s=kind==='strand'?shade+(x%2?4:-4):shade*.45+((x+j)%2?6:-6);
    }else if(kind==='cotton'||kind==='yarn'){
      s=hash*.47+((x+y)%2?4:-4)+(kind==='cotton'?(y%4?-1:4):(x%3?1:-7));
    }else if(kind==='louver'){
      s+=([-17,-12,35][y%3])+(x===0||x===w-1?12:0);
    }else if(kind==='mesh'){
      s+=x%2?y%2?1:9:-16;
    }else if(kind==='glass'){
      s+=x===0?33:x===1?-8:5;
    }else{
      s+=Math.sin(1.1+(x+seed%3)*.36)*2.2+Math.sin(y*.86)*2;
      if(['door','plate','cast'].includes(kind)&&w>=5&&h>=5){
        const dist=Math.min(x,w-1-x),row=Math.min(y,h-1-y);
        s+=Math.min(8,edge*2)-3;
        if(!edge)s+=top||left?-17:-26;
        else if(edge===1)s+=(y===1||x===1)?10:-6;
        if(w>=9&&h>=8&&dist===2&&row===2)s+=kind==='cast'?-16:26;
        if(w>=9&&h>=10&&dist===2&&row===3)s-=11;
        if(kind==='door'&&edge>2)s+=3*Math.cos((x-w/2)*.3);
      }else if(kind==='belt'){
        s+=x%5===0?-11:0;
      }else if(!['blue','amber','red','white','recess','tank','nickel'].includes(kind)){
        if(w>=4&&h>=3&&top)s+=13;
        if(h>=3&&y===h-1)s-=15;
        if(w>4&&x===w-1)s-=7;
        if(w>7&&left)s+=5;
      }else if((kind==='tank'||kind==='nickel')&&h>12){
        s+=Math.cos(y*.33)*4;
      }
    }
    data[j*w+i]=clamp((rgb>>16)+s,0,255)|clamp((rgb>>8&255)+s,0,255)<<8|clamp((rgb&255)+s,0,255)<<16;
  }
  const result={w,h,data};swatches.set(key,result);return result;
}

// Surfaces carry local coordinates, in model pixels, for nearest-neighbour sampling.
function mesh(){
  const faces=[];
  let group='body', solid=0;
  function animate(name,draw){
    const old=group;
    group=name;
    draw();
    group=old;
  }
  function face(p,mat,center){
    let axis=V.sub(p[1],p[0]),up=V.sub(p.at(-1),p[0]);
    let n=V.unit(V.cross(axis,up));
    if(V.dot(n,V.sub(p[0],center))<0)n=V.mul(n,-1);
    let u=V.unit(axis),v=V.cross(n,u);
    if(V.dot(v,up)<0)v=V.mul(v,-1);
    if(p.length>4){
      u=Math.abs(n[0])>.99?[0,0,1]:[1,0,0];
      v=Math.abs(n[1])>.99?[0,0,1]:[0,1,0];
    }
    if(Math.abs(v[1])<Math.abs(u[1])) [u,v]=[v,u];
    if(v[1]<0)v=V.mul(v,-1);
    const uv=p.map(a=>[V.dot(a,u),V.dot(a,v)]);
    const span=k=>{let a=uv.map(q=>q[k]),low=Math.min(...a);return [low,Math.max(...a)-low]};
    const [x,w]=span(0),[y,h]=span(1);
    if(!(w*h>0))throw Error('Degenerate face '+p);
    const tex=texture(mat,Math.max(1,Math.round(w)),Math.max(1,Math.round(h)),faces.length);
    const coords=uv.map(([a,b])=>[(a-x)/w*tex.w,(b-y)/h*tex.h]);
    const light=.8+.24*n[1]+.14*Math.max(0,V.dot(n,[-.46,.64,.61]))+.073*n[2]-.048*n[0];
    faces.push({p,n,coords,tex,light,mat,group,solid});
  }
  function block(mat,x,y,z,X,Y,Z){
    ++solid;
    if(!(X>x&&Y>y&&Z>z))throw Error('Block '+[mat,x,y,z,X,Y,Z]);
    const c=[(x+X)/2,(y+Y)/2,(z+Z)/2];
    for(const d of [z,Z])face([[x,y,d],[X,y,d],[X,Y,d],[x,Y,d]],mat,c);
    for(const d of [x,X])face([[d,y,z],[d,y,Z],[d,Y,Z],[d,Y,z]],mat,c);
    for(const d of [y,Y])face([[x,d,z],[X,d,z],[X,d,Z],[x,d,Z]],mat,c);
  }
  // Radius is measured to the flats, so a pipe rests exactly on its saddles.
  function drum(mat,dir,x,y,z,length,r,N=8,cap=mat){
    ++solid;
    const center=[x,y,z],k='xyz'.indexOf(dir);
    const loops=[0,length].map(s=>Array.from({length:N},(_,i)=>{
      let a=(2*i+1)*Math.PI/N,q=[x,y,z],R=r/Math.cos(Math.PI/N);
      q[k]+=s;q[(k+1)%3]+=R*Math.cos(a);q[(k+2)%3]+=R*Math.sin(a);return q;
    }));
    center[k]+=length/2;
    for(const loop of loops)face(loop,cap,center);
    for(let i=0;i<N;i++){
      const j=(i+1)%N;
      face([loops[0][i],loops[0][j],loops[1][j],loops[1][i]],mat,center);
    }
  }
  function rod(mat,a,b,w,d=w){
    ++solid;
    const dir=V.unit(V.sub(b,a));
    const u=V.unit(V.cross(dir,Math.abs(dir[0])<.9?[1,0,0]:[0,1,0]));
    const v=V.cross(dir,u),center=V.mul(V.add(a,b),.5);
    const ends=[a,b].map(p=>[[-1,-1],[1,-1],[1,1],[-1,1]].map(([i,j])=>
      V.add(V.add(p,V.mul(u,i*w/2)),V.mul(v,j*d/2))));
    for(const loop of ends)face(loop,mat,center);
    for(let i=0;i<4;i++){
      const j=(i+1)%4;
      face([ends[0][i],ends[0][j],ends[1][j],ends[1][i]],mat,center);
    }
  }
  return {block,drum,rod,faces,animate};
}
// Later details own their patch of a plane. Trim only faces that move
// together. Keep closed solids for collision and interpolate the original UVs.
function surfaceFaces(faces){
  const planes=new Map(),result=[];
  for(let i=faces.length-1;i>=0;i--){
    const f=faces[i];
    if(f.group==='native'){result.push(f);continue;}
    const key=f.group+':'+[...f.n,V.dot(f.n,f.p[0])].map(v=>Math.round(v*1e6)).join();
    if(!planes.has(key))planes.set(key,[]);
    const covers=planes.get(key);
    let pieces=[f];
    for(const cover of covers)pieces=pieces.flatMap(piece=>subtractFace(piece,cover));
    covers.push(f);
    result.push(...pieces);
  }
  return result.reverse();
}
// Convex faces only. At each edge, save the outside strip and pass the
// inside to the next cut. If there is no intersection, keep the original.
function subtractFace(face,cover){
  const outside=[];
  let polygon=face.p.map((p,i)=>p.concat(face.coords[i]));
  for(let i=0;i<cover.p.length;i++){
    const a=cover.p[i],b=cover.p[(i+1)%cover.p.length],c=cover.p[(i+2)%cover.p.length];
    const axis=V.unit(V.cross(cover.n,V.sub(b,a)));
    const sign=Math.sign(V.dot(axis,V.sub(c,a)));
    const distances=polygon.map(p=>{
      const d=sign*V.dot(axis,V.sub(p.slice(0,3),a));
      return Math.abs(d)<1e-7?0:d;
    });
    if(Math.max(...distances)<=0)return [face];
    if(Math.min(...distances)>=0)continue;
    const inner=[],outer=[];
    for(let j=0;j<polygon.length;j++){
      const next=(j+1)%polygon.length, p=polygon[j], q=polygon[next];
      const d=distances[j],e=distances[next];
      if(d>=0)inner.push(p);
      if(d<=0)outer.push(p);
      if(d*e<0){
        const t=d/(d-e),point=p.map((v,k)=>v+(q[k]-v)*t);
        inner.push(point);outer.push(point);
      }
    }
    outside.push({...face,p:outer.map(v=>v.slice(0,3)),coords:outer.map(v=>v.slice(3))});
    polygon=inner;
  }
  return outside;
}
// Depth buffer with affine UVs. Render only on input; use a reduced buffer while dragging.
function render(canvas,model,yaw,pitch,zoom=1,clay=false,quick=false,pan=[0,0],fit=.89,framing=model){
  const W=canvas.width,H=canvas.height,ctx=canvas.getContext('2d');
  const a=yaw*Math.PI/180,b=pitch*Math.PI/180;
  const right=[Math.cos(a),0,-Math.sin(a)];
  const eye=[Math.sin(a)*Math.cos(b),Math.sin(b),Math.cos(a)*Math.cos(b)];
  const up=V.cross(eye,right);
  const project=p=>[V.dot(p,right),-V.dot(p,up),V.dot(p,eye)];
  const pts=framing.faces.flatMap(f=>f.p.map(project));
  const range=k=>{let lo=Infinity,hi=-Infinity;for(const p of pts){lo=Math.min(lo,p[k]);hi=Math.max(hi,p[k])}return [(hi+lo)/2,hi-lo]};
  const [cx,mw]=range(0),[cy,mh]=range(1);
  const k=fit*Math.min(W/mw,H/mh)*zoom;
  function screen(p){
    const [u,v,z]=project(p);
    return [(u-cx)*k+W*(.5+pan[0]),(v-cy)*k+H*(.495+pan[1]),z];
  }
  ctx.clearRect(0,0,W,H);
  if(pitch>0){
    const corners=[[0,0,0],[model.width,0,0],[model.width,0,48],[0,0,48]].map(screen);
    ctx.save();
    ctx.beginPath();for(const [x,y] of corners)ctx.lineTo(x,y);ctx.closePath();
    ctx.shadowColor='rgba(44,37,27,.42)';ctx.shadowBlur=k*2.5;
    ctx.shadowOffsetX=1.1*k;ctx.shadowOffsetY=.75*k;
    ctx.fillStyle='rgba(46,39,32,.72)';ctx.fill();ctx.restore();
  }
  const frame=ctx.getImageData(0,0,W,H),buf=new Uint32Array(frame.data.buffer);
  const depth=new Float32Array(W*H).fill(-10000);
  const labels=new Uint16Array(W*H);
  const lights=[0];
  let id=0;
  function triangle(A,B,C,T){
    let dx=B[0]-A[0],dy=B[1]-A[1],ex=C[0]-A[0],ey=C[1]-A[1];
    const det=dx*ey-dy*ex;if(Math.abs(det)<.00001)return;
    const x0=Math.max(0,Math.floor(Math.min(A[0],B[0],C[0]))),x1=Math.min(W,Math.ceil(Math.max(A[0],B[0],C[0])));
    const y0=Math.max(0,Math.floor(Math.min(A[1],B[1],C[1]))),y1=Math.min(H,Math.ceil(Math.max(A[1],B[1],C[1])));
    const za=A[2],zb=B[2]-za,zc=C[2]-za;
    const ua=A[3],ub=B[3]-ua,uc=C[3]-ua,va=A[4],vb=B[4]-va,vc=C[4]-va;
    const sx=ey/det,sy=-dy/det;
    for(let y=y0;y<y1;y++){
      let p=(x0+.5-A[0])*sx-(y+.5-A[1])*ex/det;
      let q=(x0+.5-A[0])*sy+(y+.5-A[1])*dx/det;
      for(let x=x0,i=y*W+x;x<x1;x++,i++,p+=sx,q+=sy){
        if(p<-.000001||q<-.000001||p+q>1.000001)continue;
        const z=za+p*zb+q*zc;if(z<depth[i]-.00001)continue;
        depth[i]=z;labels[i]=id;
        buf[i]=clay?0xafb5b7:T.data[Math.min(T.h-1,(va+p*vb+q*vc)|0)*T.w+Math.min(T.w-1,(ua+p*ub+q*uc)|0)];
      }
    }
  }
  for(const f of model.faces){
    if(V.dot(f.n,eye)<=.00001)continue;
    id++;lights.push(f.light);
    const p=f.p.map((v,i)=>screen(v).concat(f.coords[i]));
    for(let j=1;j+1<p.length;j++)triangle(p[0],p[j],p[j+1],f.tex);
  }
  const samples=[];
  if(!quick){
    for(let n=0;n<14;n++){
      const r=Math.max(1,k*(n%2?1.75:.72));
      samples.push(Math.round(r*Math.cos(n*2.4))+W*Math.round(r*Math.sin(n*2.4)));
    }
  }
  for(let i=0;i<buf.length;i++){
    let j=labels[i];if(!j)continue;
    let shade=lights[j],rgb=buf[i];
    if(!quick){
      let occ=0;
      for(let s=0;s<samples.length;s++){
        let t=i+samples[s];
        if(labels[t]===j)continue;
        const dz=depth[t]-depth[i];
        if(dz>.24&&dz<11)occ+=(1-dz/11);
      }
      shade*=1-occ*.043;
    }
    buf[i]=Math.min(255,(rgb&255)*shade)|Math.min(255,(rgb>>8&255)*shade)<<8
      |Math.min(255,(rgb>>16&255)*shade)<<16|0xff000000;
  }
  ctx.putImageData(frame,0,0);
  return screen;
}
