// Original 16 px/block fittings for formed models. Run with Node 22.2+.
// No source textures are needed. The atlas uses Minecraft's block/ directory.
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { deflateSync, crc32, inflateSync } from 'node:zlib';
import assert from 'node:assert/strict';

const dir = new URL('../src/main/resources/assets/immersive_aeronautics/textures/block/formed/', import.meta.url);
const checking = process.argv.includes('--check');
if (!checking) mkdirSync(dir, { recursive: true });
function word(n) {
  const b = Buffer.alloc(4);
  b.writeUInt32BE(n);
  return b;
}
function chunk(type, bytes) {
  const data = Buffer.concat([Buffer.from(type), bytes]);
  return Buffer.concat([word(bytes.length), data, word(crc32(data))]);
}

const ink=0x18191b, black=0x252629, low=0x343436, steel=0x535254, lip=0x706e6a, glint=0x96918a;
const rust=0x703f2c, copper=0xac673c, brass=0xd29853, ivory=0xf2ddb1;
const garnet=0x601d21, red=0xb02d29, hot=0xea5740, cyan=0x80ced2, teal=0x326674;
let width, rows;
function sheet(w=16) {
  width=w;
  rows=Array.from({length:16}, (_,y)=> Array.from({length:w}, (_,x)=>{
    const hash = ((x+11)*227+(y+3)*137+x*y*19) % 31;
    return steel+((hash%9)-4)*0x010101;
  }));
}
function rect(x,y,w,h,c) {
  assert(x>=0 && y>=0 && x+w<=width && y+h<=16);
  for(let j=y;j<y+h;j++) rows[j].fill(c,x,x+w);
}
function dot(x,y,c) { rect(x,y,1,1,c); }
function stud(x,y) {
  rect(x,y,2,2,low); dot(x,y,glint); dot(x+1,y,lip); dot(x,y+1,steel);
}
function inset(x,y,w,h) {
  rect(x,y,w,h,lip); rect(x,y,w-1,h-1,ink);
  rect(x+1,y+1,w-2,h-2,black);
}
function save(name) {
  const path=new URL(name+'.png',dir);
  const pixels=Buffer.from(rows.flatMap(row=>[0,...row.flatMap(c=>[c>>>16,c>>>8&255,c&255])]));
  const header=Buffer.concat([word(width),word(16),Buffer.of(8,2,0,0,0)]);
  const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),
    chunk('IDAT',deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]);
  if (checking) {
    const actual=readFileSync(path);
    // Compare pixel rows without depending on the platform's deflate implementation.
    assert(actual.subarray(0,33).equals(png.subarray(0,33)),name+' header');
    const data=actual.subarray(41,41+actual.readUInt32BE(33));
    assert.equal(crc32(actual.subarray(37,41+data.length)),actual.readUInt32BE(41+data.length));
    assert(inflateSync(data).equals(pixels),name+' pixels');
  } else writeFileSync(path,png);
  console.log(name,width+'x16',checking?'verified':'written');
}

// Recessed redstone receptacle with a red enamel collar and brass contact.
function socket(x,y) {
  rect(x+1,y,6,8,ink);rect(x,y+1,8,6,ink);
  rect(x+2,y+1,4,6,red);rect(x+1,y+2,6,4,red);
  rect(x+2,y+1,4,1,hot);rect(x+1,y+2,1,3,hot);
  rect(x+2,y+6,4,1,garnet);rect(x+6,y+3,1,3,garnet);
  rect(x+2,y+2,4,4,garnet);rect(x+3,y+2,2,4,ink);
  rect(x+2,y+3,4,2,ink);rect(x+3,y+3,2,2,copper);dot(x+3,y+3,brass);
}

// One unbroken 2-block lintel. The right socket aligns with the redstone trigger.
sheet(32);
rect(0,0,32,1,lip);rect(0,14,32,2,low);rect(0,15,32,1,ink);
rect(0,2,32,1,low);rect(0,12,32,1,lip);
inset(3,4,26,8);
for(const x of [1,29]) {stud(x,1);stud(x,12);}
for(let i=0;i<3;i++){
  rect(5+4*i,5,3,5,ink);
  rect(5+4*i,6,2,3,[teal,rust,low][i]);
  rect(5+4*i,6,2,1,[cyan,brass,lip][i]);
}
rect(16,6,8,1,rust);rect(16,7,8,1,copper);rect(16,9,8,1,garnet);
socket(20,4);
for(let i=0;i<3;i++){
  rect(10+4*i,12,2,1,rust);rect(9+4*i,13,2,1,copper);
}
save('hatch');

sheet();
rect(0,0,16,2,low);rect(0,1,16,1,lip);
rect(0,14,16,2,low);rect(0,15,16,1,ink);
inset(1,4,14,8);
rect(1,6,14,1,copper);rect(1,7,14,1,rust);rect(1,9,14,1,garnet);
socket(4,4);
for(const x of [1,13]) {stud(x,1);stud(x,12);}
save('redstone');

// Keyed attachment shoe, distinct from both fluid and electrical fittings.
sheet();
inset(2,0,12,16);
rect(4,0,8,16,low);
for(const x of [4,10]) {
  rect(x,1,2,14,steel);rect(x,1,1,14,lip);
}
for(const y of [2,10]){
  rect(3,y,10,4,ink);rect(3,y,10,1,brass);rect(3,y+1,10,1,copper);
  rect(3,y+2,10,1,rust);rect(6,y,4,3,low);rect(7,y,2,2,glint);
}
rect(6,6,4,4,ink);rect(7,7,2,2,black);
for(const x of [0,14]) {stud(x,3);stud(x,11);}
save('mount');

function fascia() {
  sheet();
  rect(0,0,16,1,lip);rect(0,15,16,1,low);
  inset(1,2,14,9);
  for(const x of [1,13]) stud(x,12);
  // Recessed steel lip. Keep the port colors off the shared, static trim.
  rect(5,12,6,1,low);
  rect(5,13,6,1,lip);
}
fascia();
// Mechanical pressure gauge, dial in an ivory arc, needle pointing up-right.
rect(3,4,6,5,ink);rect(4,3,4,1,ink);
rect(4,4,4,1,ivory);rect(3,5,6,2,ivory);
dot(3,6,copper);dot(8,6,garnet);dot(7,5,black);dot(6,6,black);dot(5,7,steel);
for(const y of [4,6,8])rect(10,y,3,1,lip);
save('compressor');
fascia();
for(let i=0;i<4;i++){
  const x=3+i*3;
  rect(x,3,2,6,ink); rect(x,4+i,1,5-i,teal);dot(x,4+i,cyan);
}
save('exchanger');
fascia();
rect(5,3,6,1,glint);rect(6,4,1,2,lip);rect(9,4,1,2,lip);
rect(4,6,8,3,0x345946);rect(5,5,6,1,lip);
rect(5,6,6,1,0x83b67d);rect(5,7,1,2,0x64966d);dot(8,7,0x9aba77);
save('reactor');
fascia();
for(const x of [3,9]){
  rect(x,3,4,1,copper);rect(x,8,4,1,brass);
  for(let y=4;y<8;y++)rect(x+1,y,2,1,y%2?cyan:ivory);
}
save('spinning_machine');
fascia();
for(let y=3;y<9;y++)for(let x=3;x<13;x++)
  dot(x,y,(x+y)%2?teal:(x%3===0?brass:cyan));
save('industrial_loom');

// Seamless weave around the moving roll. The renderer tints it by product.
sheet();
for(let y=0;y<16;y++)for(let x=0;x<16;x++)
  dot(x,y,((x>>1)+(y>>1))%2 ? (x%2?0xdddcd7:0xcacac6) : (y%2?0xe6e5df:0xcecec9));
save('woven');

sheet();
for(const y of [1,4,7,10,13]){
  rect(0,y-1,16,1,lip);rect(0,y,16,2,ink);rect(0,y+1,16,1,low);
}
for(const x of [0,14]){rect(x,0,2,16,steel);stud(x,1);stud(x,13);}
save('vent');

// One blade pitch across 16 frames. Repeat the original steel, studs, rim and
// copper axle exactly. The renderer advances this strip with paid work only.
const frames=16;
sheet(16*frames);
for(let i=1;i<frames;i++)for(const row of rows)row.copyWithin(16*i,0,16);
for(let i=0;i<frames;i++){
  const offset=i*16;
  for(let y=0;y<16;y++)for(let x=0;x<16;x++){
    const dx=x-7.5,dy=y-7.5,r=dx*dx+dy*dy;
    if(r>52)continue;
    const blade=Math.sin(5*Math.atan2(dy,dx)+r*.056+i*2*Math.PI/frames);
    dot(offset+x,y,r>41?(dy<0?lip:low):r<5?copper:r<10?black:blade>0?(blade<.35?lip:steel):ink);
  }
  for(const x of [0,14]) {stud(offset+x,0);stud(offset+x,14);}
}
for(let i=1;i<frames;i++){
  let changed=0;
  for(let y=0;y<16;y++)for(let x=0;x<16;x++){
    if(rows[y][16*i+x]===rows[y][x])continue;
    const r=(x-7.5)**2+(y-7.5)**2;
    assert(r>=10 && r<=41,'Only the blades may move');
    changed++;
  }
  assert(changed>0,'Rotor frame must advance');
}
save('fan');

// Static inventory view of the wall fan. The placed rotor is a separate mesh.
for(const [mode,shadow,paint,light] of [
  ['supply',0x203d58,0x396b9e,0x75b4e2],['extract',rust,copper,brass]
]){
  sheet();
  for(let y=0;y<16;y++)for(let x=0;x<16;x++){
    const u=x-7.5,v=y-7.5,r=Math.hypot(u,v);
    if(r>7.5)continue;
    const vane=Math.sin(4*Math.atan2(v,u)-r*.22);
    dot(x,y,r>6.8?lip:r>6?rust:r<1?black:r<2?brass:vane>.14?glint:ink);
  }
  for(let x of [0,14])for(let y of [0,14]){stud(x,y);dot(x,y,brass);}
  for(let y of [5,10])rect(1,y,14,1,black);
  rect(6,0,4,1,paint);
  rect(5,14,6,1,black);for(const x of [5,7,9])dot(x,14,brass);
  save('../blower_'+mode);
  sheet();
  for(let y=0;y<16;y++)for(let x=0;x<16;x++){
    const r=Math.hypot(x-7.5,y-7.5);
    dot(x,y,r<4?ink:r<5?low:r<6?(y<4?light:y>10?shadow:paint):r<7?glint:steel);
  }
  save('../blower_'+mode+'_port');
}

sheet();
inset(3,0,10,16);rect(6,1,4,14,ink);
rect(7,4,2,10,teal);rect(7,4,2,1,cyan);
for(let i=2;i<15;i+=3)rect(4,i,2,1,glint);
rect(10,2,2,2,copper);rect(10,12,2,2,copper);
save('level');

// Flat, one-block sockets. The powered state tracks the wire, independently of polarity.
function casing() {
  sheet();
  rect(0,0,16,1,lip);rect(0,0,1,16,lip);
  rect(0,15,16,1,low);rect(15,0,1,16,low);
  for(const x of [1,13]) for(const y of [1,13]) stud(x,y);
}
for(const name of ['power','signal','signal_on']) {
  casing();
  if(name==='power'){
    inset(3,3,10,10); rect(4,4,8,8,steel);rect(5,5,6,6,lip);
    rect(6,6,4,4,low);rect(7,7,2,2,copper);
    dot(7,7,0xf0b373);dot(7,8,0xe39757);
  }else{
    rect(3,3,10,10,low);rect(4,4,8,8,steel);
    inset(6,6,4,4);
    rect(7,7,2,2,name==='signal'?0x480507:hot);
    dot(7,7,name==='signal'?0x771515:0xffb687);
    dot(8,8,name==='signal'?0x310407:red);
  }
  save(name);
}

// End faces for individual construction blocks. No control sockets on blank service covers.
for(const [name,base] of Object.entries({engineering_plastic:214,ptfe:232,cabin_wall:112,sheetmetal_aerospace_alloy:96,
    engine_block:69,gas_nozzle:62})) {
  let upper;
  for(const face of ['top','bottom']) {
    const top=face==='top', polymer=base>200, v=base-(top || base===112 || base===96 ? 0 : polymer?7:10);
    sheet();
    const shade=d=>(v+d)*0x010101;
    for(let y=0;y<16;y++)for(let x=0;x<16;x++) {
      const edge=x===15||y===15?-1:x===0||y===0?1:0;
      dot(x,y,shade(edge*(polymer?13:19)+((x*5+y*7+x*y)%7-3)));
    }
    if(polymer) {
      rect(2,2,12,1,shade(10));rect(2,3,1,11,shade(7));
      rect(3,13,11,1,shade(-9));rect(13,3,1,10,shade(-7));
      if(name==='ptfe' && top) {rect(4,4,5,1,shade(14));rect(4,5,2,1,shade(10));}
    } else {
      for(const x of [1,13])for(const y of [1,13])stud(x,y);
      if(name==='gas_nozzle'||name==='engine_block'){
        const radius=(name==='gas_nozzle')!==top?6:4;
        for(let y=1;y<15;y++)for(let x=1;x<15;x++){
          const r=Math.hypot(x-7.5,y-7.5);
          if(r<radius+.6)dot(x,y,r>radius-.4?(x+y<15?glint:low):
              r>radius-1.5?(top?copper:rust):r>radius-2.4?black:ink);
        }
      } else {
        // Make the two end caps identical and exactly invariant under a half-turn, including grain and studs.
        if (name==='cabin_wall') {
          rect(2,4,12,8,shade(-30));rect(3,5,10,6,shade(12));
          rect(4,6,8,4,shade(-8));rect(6,7,4,2,shade(-18));
          rect(4,7,1,2,shade(14));rect(11,7,1,2,shade(14));
        } else {
          rect(1,7,14,1,shade(-27));
          rect(1,6,14,1,shade(15));
          rect(5,3,6,1,shade(7));
          for(const x of [2,12])stud(x,4);
        }
        for(let y=0;y<8;y++)for(let x=0;x<16;x++)rows[15-y][15-x]=rows[y][x];
        if(top) upper=rows.flat();
        else assert.deepEqual(upper,rows.flat());
      }
    }
    save('../'+name+'_'+face);
  }
  const file=new URL('../../../models/block/'+name+'.json',dir);
  const path='immersive_aeronautics:block/'+name;
  const model={parent:'minecraft:block/cube_bottom_top',textures:{side:path,top:path+'_top',bottom:path+'_bottom'}};
  if(checking) assert.deepEqual(JSON.parse(readFileSync(file,'utf8')),model);
  else writeFileSync(file,JSON.stringify(model,null,2)+'\n');
}

// Engineering blocks retain the original side pattern on all six faces.
for (const name of ['aviation_engineering','aviation_rs_engineering']) {
  const file=new URL('../../../models/block/'+name+'.json',dir);
  const model={parent:'minecraft:block/cube_all',textures:{all:'immersive_aeronautics:block/'+name}};
  if(checking) assert.deepEqual(JSON.parse(readFileSync(file,'utf8')),model);
  else writeFileSync(file,JSON.stringify(model,null,2)+'\n');
}
