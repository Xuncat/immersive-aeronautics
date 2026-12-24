// Stock cut sheet. Each 128 x 64 swatch is sampled in world sixteenths (see IndustrialGeometry).
import {createSheet} from './industrial-sheet.mjs';
const {dot,save}=createSheet(256,512);
const swatches=[
  0x464549, 0xa19e92, 0x47736e, 0xe0cf9d, // iron, rolled steel, green enamel, porcelain
  0xb76638, 0xd19a49, 0x262329, 0xb8d5df, // copper, brass, belt rubber, glazed lining
  0x474747, 0xd4cfc1, 0xeee0bd, 0x2c3236, // louvres, cloth, yarn, blackened steel
  0x963f2d, 0x577c9a, 0xd38537, 0x747878  // oxide paint, belt markings, machined steel
];
for(const [index,base] of swatches.entries()) {
  for(let y=0;y<64;y++)for(let x=0;x<128;x++) {
    const hash=((x+71)*263+(y+9)*89+x*y*37)%41;
    let shade=hash%7-3;
    if(index===8) shade+=[20,4,-32,-24][y%4];
    else if(index===9) shade+=((x+y)%2?6:-6)+(y%4===0?-8:0);
    else if(index===10) shade+=(x%3?3:-7)+(y%2?3:-3);
    else if(index===6) shade+=y%4===0?10:0;
    else {
      const round=index===4||index===5;
      shade+=Math.round(5*Math.cos(x*.151)+3*Math.sin(y*.41));
      if(round) shade+=[-18,20,6,-8][y%4];
      else shade+=[-24,13,3,0][Math.min(3,y)]+(x===0?-14:0);
      if(index===1 || index===15)shade+=Math.round(7*Math.sin(x*.2+y*.4));
    }
    dot(index%2*128+x,Math.floor(index/2)*64+y,base,shade);
  }
}
save(new URL('../src/main/resources/assets/immersive_aeronautics/textures/block/formed/workshop.png',import.meta.url));
