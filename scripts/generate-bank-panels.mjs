// Original 16 px sheet steel and component faces. No embedded dependency sprites.
import {createSheet} from './industrial-sheet.mjs';
const root = new URL('../src/main/resources/assets/immersive_aeronautics/textures/block/',import.meta.url);
function panel(name,paint){
  const sheet=createSheet(16,16);
  paint(sheet);
  sheet.save(new URL(name+'.png',root));
}

// Continuous lead channels. Only the outside of the bank gets a rolled frame.
panel('bank_ribs',({fill})=>{
  [0x252529,0x343437,0x4b4b50,0x404045,0x3a3a3f,0x323238,0x242429,0x202024]
    .forEach((color,x)=>{for(const i of [x,x+8])fill(i,0,1,16,color,3);});
});
panel('bank_lid',({fill,rivet})=>{
  fill(0,0,16,16,0x363638,3);
  for(const x of [1,13]){
    fill(x-1,0,4,16,0x272627,2);
    fill(x,0,2,16,0x686566,4);
    fill(x,0,1,16,0x797778,4);
  }
  fill(5,0,6,16,0x231f20,2);
  fill(6,0,4,16,0x88472a,4);
  fill(6,0,1,16,0xc77a49,6);
  fill(7,0,2,16,0xab5f38,5);
  fill(4,6,8,4,0x1b1b1d);
  fill(4,6,8,3,0x595656,3);
  fill(4,6,8,1,0x817d78,3);
  rivet(7,7);
});
panel('bank_skid',({fill})=>{
  fill(0,0,16,16,0x38373a,3);
  for(const y of [2,10]){
    fill(0,y,16,4,0x232225,2);
    fill(0,y,16,2,0x504f51,3);
    fill(0,y,16,1,0x636263,2);
  }
});

// Rolled steel lips, recessed controls and unpainted fasteners.
function cabinet(name,paint){
  panel(name,s=>{
    const {fill,dot}=s;
    fill(0,0,16,16,0x373637,3);
    fill(1,1,14,14,0x545253,3);
    fill(1,1,14,1,0x696869,3);
    fill(1,2,1,12,0x605f60,2);
    fill(2,2,12,12,0x282729,3);
    fill(3,3,10,10,0x181719,2);
    fill(2,14,13,1,0x434244,2);
    for(const x of [1,14])for(const y of [1,14])dot(x,y,0x868385);
    paint(s);
  });
}
function winding({fill},x,y){
  fill(x,y,4,4,0x65321e,3);
  fill(x,y,3,3,0xb76837,5);
  fill(x,y,3,1,0xde9759,4);
  fill(x+1,y+1,1,2,0x8b4628,2);
}
cabinet('aviation_engineering',s=>{
  const {fill}=s;
  winding(s,3,3);
  fill(8,3,5,2,0x5b5a58,3);
  fill(8,3,5,1,0x908d88,4);
  fill(9,5,2,3,0x777472,3);
  fill(3,8,5,5,0x97723f,3);
  fill(3,8,4,4,0xc6a364,3);
  fill(4,9,3,3,0x67989d,4);
  fill(4,9,2,1,0xb1d4ce);
  fill(6,11,1,1,0x22474f);
  for(const y of [9,11])fill(9,y,4,1,0x777575,5);
});
cabinet('aviation_rs_engineering',({fill,dot})=>{
  for(const y of [4,10]){
    fill(3,y,10,2,0x6e1f1b,4);
    fill(3,y,10,1,0xaa2c21,6);
    dot(4,y,0xe34b2e);
    dot(11,y,0xe34b2e);
  }
  fill(6,3,4,10,0x3f3432,3);
  fill(5,5,6,6,0x6e5c54,3);
  fill(5,5,6,1,0x9b8b7d,3);
  fill(6,6,4,4,0x5c1816,3);
  fill(6,6,3,3,0xad2018,3);
  fill(6,6,2,1,0xeb5140);
  fill(3,7,2,2,0x806045);
  fill(11,7,2,2,0x806045);
});
cabinet('spacecraft_front',({fill,dot})=>{
  fill(3,3,10,6,0x434641,3);
  fill(4,4,8,4,0x242b28,2);
  fill(5,5,6,2,0x85836c,4);
  for(const x of [6,8,9])dot(x,6,0x484639);
  fill(3,10,3,3,0x653520);
  fill(3,10,2,2,0xc47a3f);
  for(const x of [7,10]){
    fill(x,10,2,3,0x575656,3);
    fill(x,10,2,1,0xb1aea2,3);
  }
});
cabinet('chemical_reactor_front',s=>{
  const {fill}=s;
  for(const x of [3,10]){
    fill(x,3,3,10,0x555355,3);
    fill(x,4,1,8,0x85807a,4);
  }
  fill(6,3,4,10,0x212627,4);
  fill(7,5,2,6,0x536459,3);
  fill(7,5,1,5,0x859487,3);
  for(const y of [3,11])fill(6,y,4,2,0x997048,4);
});
cabinet('industrial_heat_exchanger_front',({fill})=>{
  for(const y of [3,6,9,12]){
    fill(3,y,10,1,0x797678,4);
    if(y<12)fill(3,y+1,10,1,0x474347,3);
  }
  for(const x of [4,10])fill(x,3,2,10,0x925030,4);
});
cabinet('industrial_compressor_front',({fill})=>{
  for(const x of [3,10])fill(x,5,3,6,0x696664,3);
  fill(5,3,6,10,0x5d5957,3);
  fill(4,5,8,6,0x363336,3);
  fill(5,4,6,8,0x343235,3);
  fill(6,6,4,4,0x151517,2);
  fill(6,5,4,1,0x915134,3);
  fill(6,10,4,1,0xae6c45,4);
});
