// Run with Node from any working directory. The packaged HTML needs no local server.
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {runInNewContext} from 'node:vm';
const here=new URL('.',import.meta.url);
const read=path=>readFileSync(new URL(path,here),'utf8');
const out=new URL('../../run/art-preview/ia-06-concept/',here);
const modelCode=read('render.js')+'\n'+read('parts.js');
const models=runInNewContext(modelCode+'\nstudies.map((_,i)=>makeModel(i))');
const images={};
for(const [i,m] of models.entries()){
  if(m.ports.length!==[3,2,4,4,2,4][i])throw Error(m.name+' ports');
  for(const f of m.faces){
    for(const p of f.p){
      if(!p.every((x,j)=>Number.isFinite(x)&&x>=-1.2&&x<=[m.width,m.height*16,48][j]+1.2))
        throw Error(m.name+' bounds '+p);
    }
    if(!f.n.every(Number.isFinite)||!f.coords.flat().every(Number.isFinite))throw Error('Invalid mesh');
  }
  const png=readFileSync(new URL('../../docs/验证/evidence/workshop-'+m.slug+'-front.png',here));
  if(png.readUInt32BE(16)!==864||png.readUInt32BE(20)!==560)throw Error(m.slug+' reference');
  images[m.slug]='data:image/png;base64,'+png.toString('base64');
  console.log(m.name,m.faces.length,'faces',m.ports.length,'material ports');
}
const html=read('index.html')
  .replace('<link rel="stylesheet" href="screen.css">',()=>'<style>\n'+read('screen.css')+'\n</style>')
  .replace(/<script src="render\.js">[\s\S]*?<\/script>\s*<\/body>/,()=>
    '<script>\nwindow.originals='+JSON.stringify(images)+';\n'+modelCode+'\n'+read('viewer.js')+'\n</script>\n</body>');
if(/<(script|link) [^>]*(src|href)=/.test(html)||!html.includes('window.originals='))throw Error('External assets');
mkdirSync(out,{recursive:true});
const dest=new URL('index.html',out);
writeFileSync(dest,html);
console.log(fileURLToPath(dest));
