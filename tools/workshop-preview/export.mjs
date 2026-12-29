// Bake the same convex parts as the offline viewer. No JavaScript runtime in the mod.
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
import {deflateSync,crc32,gzipSync,gunzipSync} from 'node:zlib';
import assert from 'node:assert/strict';
import {workshopLayouts} from './layouts.mjs';

const here=new URL('.',import.meta.url);
const read=name=>readFileSync(new URL(name,here),'utf8');
const code=['render.js','parts.js','compare/layout.js'].map(read).join('\n');
const models=runInNewContext(code+`
  [false,true].flatMap(current=>studies.map((_,i)=>({
    ...makeModel(i,current?fittings(true,true):undefined),current
  }))).concat([6,7,8].map(i=>({...makeModel(i,fittings(true,true)),current:true})))`);
const output=new URL('../../src/main/resources/',here);
const check=process.argv.includes('--check');
function emit(name,bytes,compressed=false){
  const file=new URL(name,output);
  if(check){
    const saved=readFileSync(file);
    assert((compressed?gunzipSync(saved):saved).equals(bytes),name+' is stale');
  }else{
    mkdirSync(new URL('.',file),{recursive:true});
    writeFileSync(file,compressed?gzipSync(bytes,{level:9}):bytes);
  }
}

// Sample texel centres against all outward planes of each solid, including beveled
// end caps and inclined rods. Merge adjacent filled voxels within each block cell.
function collision(model){
  const W=model.width,H=model.height*16;
  const cells=new Uint8Array(W*H*48);
  const at=(x,y,z)=>x+W*(z+48*y);
  for(const faces of Map.groupBy(model.hulls,f=>f.solid).values()){
    const pts=faces.flatMap(f=>f.p);
    const lo=[0,1,2].map(k=>Math.floor(Math.min(...pts.map(p=>p[k]))+1e-6));
    const hi=[0,1,2].map(k=>Math.ceil(Math.max(...pts.map(p=>p[k]))-1e-6));
    assert(lo.every(x=>x>=0)&&hi.every((x,k)=>x<=[W,H,48][k]),model.slug+' '+lo+' to '+hi);
    const planes=faces.map(({n:[a,b,c],p:[[x,y,z]]})=>[a,b,c,a*(x-.5)+b*(y-.5)+c*(z-.5)+1e-6]);
    for(let y=lo[1];y<hi[1];y++)for(let z=lo[2];z<hi[2];z++)for(let x=lo[0];x<hi[0];x++)
      if(planes.every(([a,b,c,d])=>x*a+y*b+z*c<=d))cells[at(x,y,z)]=1;
  }
  const boxes=[],layers=[];
  for(let Y=0;Y<H;Y+=16){
    const rows=[];
    for(let Z=0;Z<48;Z+=16){
      let row='';
      for(let X=0;X<W;X+=16){
        const count=boxes.length;
        for(let y=Y;y<Y+16;y++)for(let z=Z;z<Z+16;z++)for(let x=X;x<X+16;x++){
          if(!cells[at(x,y,z)])continue;
          let u=x+1,v=y+1,w=z+1;
          while(u<X+16&&cells[at(u,y,z)])u++;
          depth:while(w<Z+16){
            for(let i=x;i<u;i++)if(!cells[at(i,y,w)])break depth;
            w++;
          }
          height:while(v<Y+16){
            for(let k=z;k<w;k++)for(let i=x;i<u;i++)if(!cells[at(i,v,k)])break height;
            v++;
          }
          boxes.push([x,y,z,u,v,w]);
          for(let j=y;j<v;j++)for(let k=z;k<w;k++)cells.fill(0,at(x,j,k),at(u,j,k));
        }
        row+=boxes.length===count?'.':'#';
      }
      rows.push(row);
    }
    layers.push(rows);
  }
  console.log(model.slug,boxes.length,'boxes',layers.map(r=>r.join(' ')).join(' / '));
  return {boxes,layers};
}

// One shared nearest-filtered atlas with one pixel of edge bleed around each swatch.
const width=1024;
const textures=[...new Set(models.flatMap(m=>m.faces.filter(f=>f.group!=='native'&&f.group!=='conveyor')
  .map(f=>f.tex)))].sort((a,b)=>b.h-a.h);
let left=0,top=0,bottom=0;
for(const t of textures){
  if(left+t.w+2>width){top=bottom;left=0;}
  t.x=left+1;t.y=top+1;
  left+=t.w+2;bottom=Math.max(bottom,top+t.h+2);
}
const height=2**Math.ceil(Math.log2(bottom));
const pixels=Buffer.alloc(height*(4*width+1));
for(const t of textures)for(let y=-1;y<=t.h;y++)for(let x=-1;x<=t.w;x++){
  const color=t.data[Math.max(0,Math.min(t.h-1,y))*t.w+Math.max(0,Math.min(t.w-1,x))];
  pixels.writeUInt32LE((color|0xff000000)>>>0,1+(t.y+y)*(4*width+1)+4*(t.x+x));
}
function int(n){const b=Buffer.alloc(4);b.writeUInt32BE(n);return b;}
function chunk(name,data){
  const payload=Buffer.concat([Buffer.from(name),data]);
  return Buffer.concat([int(data.length),payload,int(crc32(payload))]);
}
const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
  chunk('IHDR',Buffer.concat([int(width),int(height),Buffer.from([8,6,0,0,0])])),
  chunk('IDAT',deflateSync(pixels,{level:9})),chunk('IEND',Buffer.alloc(0))]);
console.log('atlas',width,height,png.length,'bytes');

// Each quad is four xyz/uv/normal vertices. Pair fan triangles for even-sided caps.
function meshData(model){
  const groups={};
  for(const {p,n,coords,tex,group:name,scroll=0} of model.faces){
    if(name==='native')continue;
    const entry=groups[name]??={name,vertices:[],scroll:scroll/height};
    assert.equal(entry.scroll,scroll/height,'mixed texture motion in '+name);
    const data=entry.vertices;
    assert(p.length>=3);
    const vertex=p.map(([x,y,z],i)=>{
      // The renderer splits this rectangle at the moving texture seam.
      if(name==='conveyor'){
        assert(n[1]>.99&&p[1][0]>p[0][0]&&p[2][2]>p[0][2]);
        assert.equal(36000%((p[1][0]-p[0][0])*4),0,'belt must loop across drive reset');
        return [x/16,y/16,z/16,(z-p[0][2]+2)/16,(x-p[0][0])/(p[1][0]-p[0][0]),...n];
      }
      const [u,v]=coords[i];
      assert(u>=0&&u<=tex.w&&v>=0&&v+scroll<=tex.h,model.slug+' UV overflow in '+name);
      return [x/16,y/16,z/16,(tex.x+u)/width,(tex.y+v)/height,...n];
    });
    // A clipped polygon can end with a single triangle in the quad buffer.
    for(let i=1;i<p.length-1;i+=2)data.push(...vertex[0],...vertex[i],...vertex[i+1],...(vertex[i+2]??vertex[i+1]));
  }
  if(model.slug==='spinner'){
    for(const name of ['filament','winding'])assert(groups[name]?.scroll>0,'static '+name);
    for(const name of ['tensionBar','traverse'])assert(groups[name]?.vertices.length,'missing '+name);
  }
  if(model.slug==='loom')for(const name of ['evenWarp','oddWarp','web'])
    assert(groups[name]?.scroll>0,'static '+name);
  return Object.values(groups).map(({name,vertices,scroll})=>({name,vertices:vertices.map(x=>+x.toFixed(7)),scroll}));
}
// Use the same faces for rendering, hammer triggers and automation. Only the two
// rear service pipes carry coolant/return; item belts sit below the cell centre.
function fittingsData(model,plan){
  const used=new Set();
  const ports=model.ports.map(({dir,point,type,item,colour})=>{
    const face={L:'WEST',R:'EAST',F:'SOUTH',B:'NORTH'}[dir];
    const axis=dir==='L'||dir==='R'?0:2;
    assert.equal(point[axis]%16,0);
    assert.equal(point[2-axis]%16,8);
    assert.equal(point[1]%16,item?3:8);
    const [x,y,z]=point.map((v,k)=>Math.floor((v-(k===axis&&(dir==='R'||dir==='F')?1:0))/16));
    const kind=type==='control'?'REDSTONE':type==='power'?'ENERGY':item?'ITEM':'FLUID';
    const symbol={REDSTONE:'R',ENERGY:'L',ITEM:'T',FLUID:'P'}[kind];
    assert.equal(plan.layers[y][z][x],symbol,plan.name+' '+face+' '+[x,y,z]);
    assert(!used.has([x,y,z].join()),'Overlapping ports in '+plan.name);
    used.add([x,y,z].join());
    const outside=plan.layers[y][z+(dir==='F')-(dir==='B')]?.[x+(dir==='R')-(dir==='L')];
    assert(!outside||outside==='.',plan.name+' blocked '+face);
    const role=model.slug.startsWith('settler') && dir==='B' && x===0 ? 'water'
        :model.slug==='breeder' && kind==='FLUID' ? 'input'
        :type?kind.toLowerCase():dir==='B'?(colour==='blue'?'coolant':'return'):(colour==='blue'?'input':'output');
    return {x,y,z,kind,role,face};
  });
  for(const kind of ['REDSTONE','ENERGY'])assert.equal(ports.filter(p=>p.kind===kind).length,1);
  return ports;
}
// The socket sits IN a machine wall. Check the whole block face, not just
// the footprint of IE's two open-backed fittings. One texel of relief.
function checkSockets(model){
  const shell=model.faces.filter(f=>f.group!=='native');
  for(const {dir,point,item,type} of model.ports){
    if(item||type)continue;
    const axis=dir==='B'?2:0,side=2-axis,sign=dir==='R'?-1:1;
    const name=model.slug+' '+dir+' '+point;
    const wall=shell.find(({p,n})=>n[axis]*sign<-.999 && p.length===4 &&
      p.every(q=>Math.abs(q[1]-point[1])===8 && Math.abs(q[side]-point[side])===8 &&
        sign*(q[axis]-point[axis])===1));
    assert(wall,name+' requires one full 16x16 wall');
    assert(shell.some(f=>f.solid===wall.solid&&f.p.every(q=>sign*(q[axis]-point[axis])>=6)),
      name+' requires a housing behind the wall');
    const overlaps=(p,k)=>p.some(q=>q[k]>point[k]-7+1e-5)&&p.some(q=>q[k]<point[k]+7-1e-5);
    for(const {p,mat} of shell){
      if(!overlaps(p,side)||!overlaps(p,1))continue;
      assert(p.every(q=>sign*(q[axis]-point[axis])>=1-1e-5),name+' covered by '+mat);
    }
  }
}
// Separating axes of both convex polygons. Shared edges and the two
// opposite faces of a closed joint are allowed. Check across groups too.
function checkSurfaces(model){
  const dot=([x,y,z],p)=>x*p[0]+y*p[1]+z*p[2];
  function separates(a,b){
    return a.p.some(([x,y,z],i)=>{
      const [u,v,w]=a.p[(i+1)%a.p.length], [l,m,n]=a.n;
      const axis=[m*(w-z)-n*(v-y),n*(u-x)-l*(w-z),l*(v-y)-m*(u-x)];
      const len=Math.hypot(...axis);
      if(len<1e-8)return false;
      const A=a.p.map(p=>dot(axis,p)),B=b.p.map(p=>dot(axis,p));
      return Math.min(...A)>=Math.max(...B)-1e-5*len || Math.min(...B)>=Math.max(...A)-1e-5*len;
    });
  }
  const planes=new Map();
  for(const f of model.faces){
    if(f.group==='native')continue;
    const key=[...f.n,dot(f.n,f.p[0])].map(v=>Math.round(v*1e5)).join();
    if(!planes.has(key))planes.set(key,[]);
    for(const g of planes.get(key))
      assert(separates(f,g)||separates(g,f),model.slug+' coplanar '+f.mat+' '+f.p[0]+' and '+g.mat+' '+g.p[0]);
    planes.get(key).push(f);
  }
  if(['compressor','spinner','loom'].includes(model.slug)){
    const top=model.faces.filter(f=>f.n[1]>.99 && (f.mat==='wood'||f.mat==='edging'));
    const pump=model.current&&model.slug==='spinner';
    for(let x=.5;x<model.width;x++)for(let z=.5;z<47;z++){
      if(pump&&x<16&&z<16)continue;
      const edge=x<3||x>model.width-3||z<3||z>44||(pump&&x<19&&z<19);
      const tile=top.find(f=>f.p.some(p=>p[0]<x)&&f.p.some(p=>p[0]>x)&&
        f.p.some(p=>p[2]<z)&&f.p.some(p=>p[2]>z));
      assert(tile?.mat===(edge?'edging':'wood') && tile.p.every(p=>p[1]===8.15),
        model.slug+' missing flush deck at '+[x,z]);
    }
  }
}
const bodies={},meshes={},ports={};
for(const model of models){
  const id=(model.current?'workshop_layout_':'workshop_')+model.slug.replaceAll('-','_');
  // Applies to saved formations and preview meshes too. Keep round dials off machine housings.
  assert(!model.faces.some(f=>f.mat==='dial'||/(dial|needle)$/i.test(f.group)),id+' external dial');
  checkSockets(model);
  checkSurfaces(model);
  const {boxes,layers}=collision(model);
  const plan=workshopLayouts.find(layout=>layout.name===id);
  assert.deepEqual(layers,plan.layers.map(rows=>rows.map(row=>row.replace(/[^.]/g,'#'))),id+' occupied cells');
  for(const [row,line] of plan.layers[1].entries())for(const [col,part] of [...line].entries()){
    if(part!=='T')continue;
    const X=col*16,Z=row*16;
    assert(!boxes.some(([x,y,z,u,v,w])=>x<X+10&&u>X+6&&y<25&&v>18&&z<Z+10&&w>Z+6),
      id+' conveyor blocked at '+[col,1,row]);
    if(model.slug.startsWith('reactor-')){
      const lip=col===0?0:model.width-10;
      assert(!boxes.some(([x,y,z,u,v,w])=>x<lip+10&&u>lip&&y<26&&v>17&&z<Z+12&&w>Z+4),
        id+' flange enters the conveyor opening at '+[col,1,row]);
    }
  }
  if(model.current&&model.slug.startsWith('reactor-')){
    const occupied=(x,y,z)=>boxes.some(([a,b,c,A,B,C])=>a<=x&&x<A&&b<=y&&y<B&&c<=z&&z<C);
    for(let x=0;x<12;x++)for(let y=17;y<26;y++){
      const inset=x>=10?1:0;
      for(let z=4+inset;z<12-inset;z++)
        assert(!occupied(x,y,z)&&!occupied(63-x,y,z),'blocked belt '+[x,y,z]);
    }
    for(let y=19;y<=24;y++){
      // Follow each rectangular passage to the round bottom rim.
      for(let x=13;x<=22;x++)assert(occupied(x,y,13),'feed '+[x,y]);
      for(let x=35;x<=50;x++)assert(occupied(x,y,13),'discharge '+[x,y]);
      for(let z=13;z<=20;z++)assert(occupied(35,y,z),'return '+[y,z]);
    }
  }
  if(model.current)ports[id]=fittingsData(model,plan);
  bodies[id]=boxes;
  meshes[id]=meshData(model);
}
emit('assets/immersive_aeronautics/textures/block/formed/workshop_preview.png',png);
emit('ia_workshop/ports.json.gz',Buffer.from(JSON.stringify(ports)),true);
emit('ia_workshop/bodies.json.gz',Buffer.from(JSON.stringify(bodies)),true);
emit('ia_workshop/meshes.json.gz',Buffer.from(JSON.stringify(meshes)),true);
