// Original industrial compressor cut sheet. Run with Node 22.2+ or pass --check.
import assert from 'node:assert/strict';
import { createSheet } from './industrial-sheet.mjs';

const file=new URL('../src/main/resources/assets/immersive_aeronautics/textures/block/formed/compressor_body.png',import.meta.url);
const width=128, height=144;
const {dot,noise,fill,plate,rivet,deck,save,recess,iron,rim,shadow}=createSheet(width,height);
fill(0,0,width,height,iron,3);
deck(80,48);
// Eight rows for the steel skirt. The 48 px ends use six of the ten complete bays.
fill(0,48,80,8,0x444446,3);
fill(0,49,80,1,0x515153,3);
fill(0,55,80,1,0x373739,2);
for(let x=0;x<80;x+=8) {
  fill(x+1,50,6,4,0x303032,3);
  fill(x+1,50,5,4,0x212123,2);
  fill(x+2,51,4,3,0x2c2c2e,2);
  fill(x+1,54,6,1,0x505052,3);
}
// Longitudinal receiver course and its paired hoop bands.
for(let x=0;x<48;x++)for(let y=0;y<8;y++){
  const offset=Math.min(x,47-x);
  const c=({1:shadow,2:iron,3:rim,4:iron,5:shadow,13:shadow,14:rim,15:iron,16:shadow})[offset]??0x626264;
  dot(x,56+y,c,noise(x,y,3));
}
fill(48,56,20,20,0x4c4c4e,3);
// Shallow folds and broad, slightly uneven reflections across the full sheet.
// No repeated edge, rivet row or change of grain at the 16 px block boundaries.
function jacket(x,y,w,h,gray) {
  for(let j=0;j<h;j++)for(let i=0;i<w;i++) {
    const dx=Math.min(i,w-1-i);
    const edge=[-23,-15,-10,-6,-3][dx]??0;
    const roll=[-17,-10,-5,-2][Math.min(j,h-1-j)]??0;
    const sheen=Math.round(7*Math.cos((i/w-.34)*Math.PI*2)+3*Math.sin(i*.36+j*.1));
    const mottling=noise(i,j,2)+noise(i>>1,j>>1,1);
    dot(x+i,y+j,gray,edge+roll+sheen+mottling);
  }
  fill(x,y+h-2,w,1,0x3f3f40,2);
  fill(x,y+h-1,w,1,0x323234,2);
}

// Rolled steel around the exposed receiver, with two dark retaining bands and a dished end.
for(let x=0;x<48;x++)for(let y=0;y<28;y++){
  const d=Math.min(x,47-x);
  const roll=[98,99,99,100,101,101,100,99,97,95,93,91,88,85,80,77,74,72,70,68,66,65,63,63,62,61,60,59][y];
  const band=({0:59,1:72,2:82,5:50,6:70,7:59,8:47})[d];
  const light=(band??roll)+Math.round(3*Math.cos((x-15)*.19))+noise(x,y,2);
  dot(x,112+y,light*0x010101);
}
for(let x=0;x<16;x++)for(let y=0;y<16;y++){
  const d=Math.hypot(x-7.5,y-7.5);
  dot(96+x,y,d>6.8?0x414142:d>5.8?0x646465:d>4.9?0x3b3b3c:0x535354,noise(x,y,2)-Math.round((x+y-15)*.7));
}
for(const [x,y] of [[7,1],[1,7],[13,7],[7,13]])rivet(96+x,y);
fill(102,6,4,4,0x373738); fill(103,7,2,2,0x73614c);

// Back of the aftercooler and the finned cylinder heads.
fill(48,80,48,11,0x414143,3);
for(const y of [81,84,87]){
  fill(50,y,44,2,0x252526,2);
  fill(50,y+1,44,1,0x373738,2);
  fill(50,y+2,44,1,0x666667,2);
}
for(const x of [63,79])fill(x,80,2,11,0x48484a,3);
for(let j=0;j<6;j++)fill(96,48+j,16,1,j%2?0x323233:0x5f5f61,3);
jacket(80,48,16,16,0x59595b);
for(const y of [57,60]){
  fill(84,y,8,1,0x282829,2);
  fill(84,y+1,8,1,0x656566,2);
}

// A single 5-block band around the lower air manifold.
jacket(0,96,80,16,0x59595a);
fill(0,96,80,1,0x424244,2);
fill(0,97,80,1,0x616162,2);
fill(48,112,48,31,0x424244,3);

plate(80,16,16,16,0x5e5d5f);
fill(96,16,16,16,0x3b3b3e,4);
fill(96,16,16,1,0x525253,2);
fill(96,16,1,16,0x484848,2);
for(let x=0;x<16;x++)for(let y=0;y<16;y++){
  dot(112+x,16+y,[0x412215,0x683c27,0x5a3220,0x532e1d][x%4],noise(x,y>>2,4)+noise(x,y,2));
}
for(const x of [1,7])rivet(112+x,19);

// Copper elbows, a long straight run and short brass collars.
for(let i=0;i<16;i++)for(let j=0;j<16;j++){
  const shade=noise(i,j,3);
  dot(80+i,32+j,0x9d5432,shade+(i===0?-25:i===1?13:i===5?-15:0)+(j===0?6:0));
  dot(96+i,32+j,0x9d5432,shade+(j===0?10:j===1?3:j===4?-22:0));
  dot(112+i,32+j,0xac7939,shade+(i===0?-26:i===1?21:i===6?-20:0)+(j===0?9:-6));
}

// Stepped brass rim, cool enamel under glass, scale, red limit. The needle is a rotating mesh.
const gauge=[
  '  HHHHHH  ',
  ' HsstssdH ',
  'HdtdhddtdB',
  'HdhhddddrB',
  'HthdddddrB',
  'BdddpdddtB',
  'BdddddddsB',
  'BstdssdtsB',
  ' BssssssB ',
  '  BBBBBB  '
];
const enamel={H:0xce9650,B:0x926237,s:0x98b3be,d:0xbcd4da,h:0xe1ecec,
  t:0x424851,r:0xab4326,n:recess,p:0x654127};
assert(gauge.length===10 && gauge.every(row=>row.length===10));
for(let j=0;j<10;j++)for(let i=0;i<10;i++){
  const ch=gauge[j][i];
  if(ch!==' ')dot(80+i,j,enamel[ch],noise(i,j,3));
}

// Rolled steel fan flange and dark pocket. Only the outer two rows/columns form the flange.
plate(112,0,16,16,0x626164);
fill(113,1,14,1,0x818183,2);
fill(113,14,14,1,0x444448,2);
for(const x of [112,126])for(const y of [0,14])rivet(x,y);
fill(112,64,16,16,0x131416,2);
for(let y=0;y<16;y++)for(let x=0;x<16;x++) {
  const r=Math.hypot(x-7.5,y-7.5);
  if(r>5.7)dot(112+x,64+y,r>6.6?0x363537:0x242427,noise(x,y,2));
}
// Cast bearing and a small machined brass centre. Blade front, folded lip, underside.
fill(112,80,4,4,0x353537,2);
fill(113,81,2,2,0xad7339,4);
dot(113,81,0xd8a256);dot(114,82,0x804823);
for(let i=0;i<4;i++)fill(116+i,80,1,5,[0x777779,0x656568,0x57575a,0x464649][i],3);
fill(120,80,1,5,0x939291,2);
fill(121,80,4,5,0x363638,2);

// The pipe bore stays on the recessed casing. Socket rim and marker have their own side walls.
plate(96,64,16,16,0x575759);
fill(99,67,10,10,0x383739,2);
fill(100,68,8,8,0x151518,2);
fill(101,69,6,6,0x0e0e10,1);
fill(96,80,8,8,0x4b4b4e,3);
fill(96,80,8,1,0x858587,2);
fill(96,81,1,6,0x707072,2);
fill(96,87,8,1,0x5a595b,2);
for(const [x,accent,light] of [[104,0x316496,0x5288aa],[108,0xaa602a,0xc57b39]]) {
  fill(x,80,4,4,0x3c3b3d,2);
  fill(x,80,4,1,0x666668,2);
  // The attached pipe flange covers the lower two rows of the plate.
  fill(x+1,80,2,2,accent,1);
  dot(x+1,80,light);
}

save(file);
