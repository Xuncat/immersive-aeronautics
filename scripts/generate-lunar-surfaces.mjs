// Original tileable 16x16 lunar surfaces. Run with Node 22.2+.
import { crc32, deflateSync } from 'node:zlib';
import { readFileSync, writeFileSync } from 'node:fs';
import assert from 'node:assert/strict';

const assets = new URL('../src/main/resources/assets/immersive_aeronautics/', import.meta.url);
const checking = process.argv.includes('--check');
function word(n) {const b=Buffer.alloc(4); b.writeUInt32BE(n); return b;}
function chunk(name,data) {
  const payload=Buffer.concat([Buffer.from(name),data]);
  return Buffer.concat([word(data.length),payload,word(crc32(payload))]);
}
function png(grid) {
  const h=grid.length, w=grid[0].length;
  const data=Buffer.concat(grid.map(row=>Buffer.concat([Buffer.of(0),...row.map(word)])));
  return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
    chunk('IHDR',Buffer.concat([word(w),word(h),Buffer.of(8,6,0,0,0)])),
    chunk('IDAT',deflateSync(data)),chunk('IEND',Buffer.alloc(0))]);
}
function emit(path,bytes) {
  const url=new URL(path,assets);
  if(checking)assert(readFileSync(url).equals(bytes),path);
  else writeFileSync(url,bytes);
}

const grids=[];
let seed=190216;
function roll(n){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return (seed>>>12)%n;}
function tile(name,colors,draw){
  const palette=colors.split(' ').map(c=>parseInt(c+'ff',16));
  const grid=Array.from({length:16},()=>Array.from({length:16},()=>2+roll(3)));
  function point(x,y,value){grid[y&15][x&15]=value;}
  draw(point,grid);
  const pixels=grid.map(row=>row.map(v=>palette[v]));
  grids.push(pixels);
  emit('textures/block/'+name+'.png',png(pixels));
  emit('models/block/'+name+'.json',Buffer.from(JSON.stringify({
    parent:'minecraft:block/cube_all',textures:{all:'immersive_aeronautics:block/'+name}
  },null,2)+'\n'));
}
// Broken impact rims above a bed of warm, unsorted fines.
tile('regolith','534e51 625d60 726d6d 797471 847d79 98908a ada49a',p=>{
 for(let i=0;i<15;i++){let x=roll(16),y=roll(16);p(x,y,1);p(x+1,y,2);p(x,y+1,5);}
 for(const [x,y] of [[3,5],[11,11],[14,1]]){
   for(let i=-1;i<=1;i++){p(x+i,y-1,1);p(x+i,y,2);p(x+i,y+1,5);}
   p(x-2,y,1);p(x+2,y,5);p(x,y-1,0);p(x+1,y+1,6);
 }
});
// Dark fractured plates with tiny metallic inclusions.
tile('mare_basalt','20202b 292936 323441 393a47 404250 505366 7b8190',p=>{
 for(let j=0;j<3;j++){
   let y=j*5+1;
   for(let x=0;x<16;x++){
     let d=(x+3*j)&15, k=y+(d<3||d>=13?0:d<7||d>=10?1:2);
     p(x,k,roll(2));p(x,k+1,roll(3)?4:5);
   }
   for(let i=0;i<5;i++)p((j*6+2)+(i>>1),y+i,1);
 }
 for(let i=0;i<5;i++)p(roll(16),roll(16),6);
});
// Slender pale feldspar laths on cool grey stone.
tile('anorthosite','797d8a 898e9d 9ca1b0 a9aeba b6bbc6 c9cdd3 e2e3e0',p=>{
 for(let i=0;i<26;i++){
   let x=roll(16),y=roll(16),s=roll(4)?1:-1,n=2+roll(4);
   for(let j=0;j<n;j++){let b=y+(j>>1)*s;p(x+j,b+1,roll(2));p(x+j,b,j===0?4:5+roll(2));}
 }
});
// Soft windless ripples with sparse glass beads. Periodic edges on both axes.
tile('lunar_dust','777581 8f8b95 9c98a0 a09da4 a6a2a9 b4afb5 c6c1c4',p=>{
 for(let x=0;x<16;x++)for(let j=0;j<4;j++){
   let k=j*4+Math.round(Math.sin((x+j)*Math.PI/8));
   if(roll(5))p(x,k,2);if(roll(3))p(x,k+1,5);
 }
 for(let i=0;i<10;i++){let x=roll(16),y=roll(16);p(x,y,roll(2));p(x,y+1,6);}
});
if(process.argv.includes('--preview')){
 const preview=Array.from({length:192},(_,y)=>Array.from({length:768},(_,x)=>
   grids[Math.floor(x/192)][Math.floor(y/6)%16][Math.floor(x/6)%16]));
 writeFileSync(new URL('../build/moon19.png',import.meta.url),png(preview));
}
