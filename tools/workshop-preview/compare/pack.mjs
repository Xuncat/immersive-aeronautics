import {mkdirSync,writeFileSync,readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {runInNewContext} from 'node:vm';
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';

const dir=new URL('.',import.meta.url);
const out=new URL('../../../run/art-preview/ia-07-layout/',dir);
const read=name=>readFileSync(new URL(name,dir),'utf8');
const code=['../render.js','../parts.js','layout.js','boards.js'].map(read).join('\n');
const {layouts,compareBoard}=runInNewContext(code+'\n;({layouts,compareBoard})');
mkdirSync(out,{recursive:true});
for(const m of layouts){
  for(const [j,model] of m.pair.entries()){
    const ext=[model.width,model.height*16,48];
    for(const f of model.faces)for(const p of f.p)
      assert(p.every((x,d)=>Number.isFinite(x)&&x>=-.05&&x<=ext[d]+.05),m.slug+' '+p);
    const occupied=new Set();
    for(const {point,dir,label} of model.ports){
      const inner=point.slice();
      if(dir==='F')inner[2]--;
      if(dir==='R')inner[0]--;
      const cell=inner.map(x=>Math.floor(x/16)).join(',');
      assert(!occupied.has(cell),m.slug+' shared block at '+cell+' '+label);
      occupied.add(cell);
    }
    for(const kind of ['control','power']){
      assert.equal(model.ports.filter(p=>p.type===kind).length,1);
      const {point,dir}=model.ports.find(p=>p.type===kind);
      const s=dir==='L'||dir==='R'?0:2;
      const inset=j&&kind==='control'&&m.slug==='spinner';
      if(j&&kind==='control'&&m.slug==='exchanger'){
        assert.equal(dir,'F');
        assert.deepEqual(Array.from(point),[88,8,48],'pump-side front foot below the copper bends');
      }
      assert.equal(point[s],dir==='B'||dir==='L'?0:inset?32:ext[s]);
      assert.equal(point[1]%16,8);assert.equal(point[2-s]%16,8);
      if(inset)for(const f of model.faces){
        // The full block in front of a recessed panel must accept a lever or wire.
        const inside=(axis,lo,hi)=>f.p.some(p=>p[axis]>lo+.001)&&f.p.some(p=>p[axis]<hi-.001);
        assert(!(inside(0,0,16)&&inside(1,point[1]-8,point[1]+8)&&inside(2,32,48)),m.slug+' blocked control '+f.mat);
      }
    }
    if(j)assert(!model.faces.some(f=>f.mat==='dial'||f.group==='gauge'||f.mat==='glass'));
  }
  const roles=model=>Array.from(model.ports,p=>[p.type||p.colour,p.dir]).filter((_,i)=>!model.ports[i].type).sort();
  assert.deepEqual(roles(m.pair[0]),roles(m.pair[1]));
  console.log(m.name,m.pair[1].faces.length,'faces');
}

const html=read('index.html').replace(/<script src="([^"]+)"><\/script>/g,(_,name)=>'<script>\n'+read(name)+'\n</script>');
assert(!html.includes('<script src='));
writeFileSync(new URL('index.html',out),html);

if(process.argv.includes('--boards')){
  const {createCanvas}=createRequire(import.meta.url)('@napi-rs/canvas');
  for(let i=0;i<4;i++){
    const page=compareBoard(createCanvas,i);
    writeFileSync(new URL(['feed','controls','power-a','power-b'][i]+'.png',out),page.toBuffer('image/png'));
  }
}
console.log(fileURLToPath(out));
