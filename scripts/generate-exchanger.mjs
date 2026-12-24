// Plate-fin cold box, unwrapped in sixteenths of a block.
import { createSheet } from './industrial-sheet.mjs';

const file=new URL('../src/main/resources/assets/immersive_aeronautics/textures/block/formed/exchanger_body.png',import.meta.url);
const {dot,noise,fill,rivet,save,iron}=createSheet(128,144);
fill(0,0,128,144,iron,2);
for(let x=0;x<112;x++)for(let y=0;y<48;y++){
  const d=Math.min(x,y,111-x,47-y);
  const edge=[0,2,8,39,45,47].includes(y)||[2,15,47,64,96,109].includes(x);
  dot(x,y,d===0?0x636366:edge?0x353537:0x505053,noise(x,y,3));
}
for(const x of [4,43,67,106])for(const y of [4,42])rivet(x,y);
for(let x=0;x<64;x++)for(let y=0;y<3;y++)
  dot(x,56+y,[0xbababb,0x929294,0x69696c][y],noise(x,y,3)-Math.round(11*Math.cos(x*.16)));
fill(0,60,64,2,0x777779,2);
for(let x=0;x<80;x++)for(let y=0;y<44;y++){
  if(y<36)dot(x,64+y,0x59595d,noise(x,y,3)+(x===0||y===0?-19:x===1||y===1?8:0));
  dot(x,100+y,0x38383b,noise(x,y,2)+(x===0||y===0?-14:0));
}
const meter=[
  'HHHHHB',
  'Hssssd',
  'Hwrttd',
  'Hwsswd',
  'HwstdB',
  'HwwwwB',
  'HwwstB',
  'HwwwwB',
  'HwwstB',
  'HbsssB',
  'HsbbsB',
  'BBBBBB'
];
const inks={H:0xc38d48,B:0x85562f,w:0xc9d5d5,s:0x96a6a8,d:0x76502e,t:0x383c42,
            r:0xb14b30,b:0x2c505b,c:0x39738a};
for(let y=0;y<12;y++)for(let x=0;x<6;x++)dot(88+x,104+y,inks[meter[y][x]]);

save(file);
