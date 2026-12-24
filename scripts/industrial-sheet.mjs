import { readFileSync, writeFileSync } from 'node:fs';
import { crc32, deflateSync, inflateSync } from 'node:zlib';
import assert from 'node:assert/strict';

// Shared primitives for the two machines' original 16 px/block cut sheets.
export function createSheet(width,height) {
  const data=Buffer.alloc(height*(1+width*3));

  function dot(x,y,c,shade=0) {
    assert(x>=0 && y>=0 && x<width && y<height);
    const p=(1+width*3)*y+1+3*x;
    for(let i=0;i<3;i++) data[p+i]=Math.max(0,Math.min(255,(c>>(16-i*8)&255)+shade));
  }
  function noise(x,y,scale=4) {
    const key=Math.imul((x+12)*3959 ^ (y+47)*8123,0x45d9f3b);
    return ((key^(key>>>15))>>>0)%(scale*2+1)-scale;
  }
  function fill(x,y,w,h,c,grain=0) {
    for(let j=y;j<y+h;j++)for(let i=x;i<x+w;i++)dot(i,j,c,noise(i,j,grain));
  }
  const recess=0x1e1e20, iron=0x39393b, rim=0x676768, steel=0x565657, shadow=0x2c2b2d;
  function rivet(x,y) {
    fill(x,y,2,2,shadow);
    dot(x,y,0x868686);dot(x+1,y,0x5f6060);dot(x,y+1,0x49494a);
  }
  function plate(x,y,w,h,base) {
    for(let i=0;i<w;i++)for(let j=0;j<h;j++){
      const dist=Math.min(i,j,w-i-1,h-j-1);
      const edge=dist===0 ? -24 : dist===1 ? -9 : dist===2 ? -4 : 0;
      dot(x+i,y+j,base,edge+noise(i,j,3)+((i+j)<w-2?3:0));
    }
    fill(x+1,y+1,w-2,1,base,3);
    for(const dx of [1,w-3])for(const dy of [1,h-3])rivet(x+dx,y+dy);
  }

  function deck(w,h) {
    // Recessed oiled planks run fore and aft inside the 2 px steel perimeter.
    fill(0,0,w,h,steel,4);
    for(let x=2;x<w-2;x++)for(let y=2;y<h-2;y++){
      const board=Math.floor((x-2)/4), seam=(x-2)%4;
      const end=10+(board*13)%27;
      const base=[0x633724,0x58301e,0x5c3322,0x673b26,0x562f20][board%5];
      const shade=noise(x,Math.floor((y+board)/4),5)+noise(x,y,3)-4;
      const contact=Math.min(x-2,y-2,w-3-x,h-3-y);
      dot(x,y,seam===0||y===end?0x3c2116:base,shade+(seam===1?5:0)-(contact<1?12:0));
      if(seam===2 && (y===end-1||y===end+1||y===4||y===h-5))dot(x,y,0x402619);
    }
    for(const x of [0,w-2])for(let y=3;y<h;y+=8)rivet(x,y);
    for(const y of [0,h-2])for(let x=3;x<w;x+=8)rivet(x,y);
  }

  function save(file) {
    function word(n) { const b=Buffer.alloc(4); b.writeUInt32BE(n); return b; }
    function chunk(type,bytes){
      const payload=Buffer.concat([Buffer.from(type),bytes]);
      return Buffer.concat([word(bytes.length),payload,word(crc32(payload))]);
    }
    const header=Buffer.concat([word(width),word(height),Buffer.of(8,2,0,0,0)]);
    const prefix=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header)]);
    if(process.argv.includes('--check')){
      const actual=readFileSync(file);
      assert(actual.subarray(0,33).equals(prefix));
      const end=41+actual.readUInt32BE(33);
      assert.equal(crc32(actual.subarray(37,end)),actual.readUInt32BE(end));
      assert(inflateSync(actual.subarray(41,end)).equals(data));
      console.log('Verified',file.pathname.split('/').pop(),width,height);
    }else{
      writeFileSync(file,Buffer.concat([prefix,chunk('IDAT',deflateSync(data)),chunk('IEND',Buffer.alloc(0))]));
    }
  }
  return {dot,noise,fill,plate,rivet,deck,save,recess,iron,rim,steel,shadow};
}
