// node tools/workshop-preview/compare/handling.mjs [--boards]
import {readFileSync,writeFileSync,mkdirSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';

const read=path=>readFileSync(new URL(path,import.meta.url),'utf8');
const out=new URL('../../../run/art-preview/ia-handling/',import.meta.url);
const source=['../render.js','../parts.js','layout.js','handling.js'].map(read).join('\n');
const {render,handlingPair}=runInNewContext(source+'\n;({render,handlingPair})');
mkdirSync(out,{recursive:true});
const save=(name,data)=>writeFileSync(new URL(name,out),data);


if(process.argv.includes('--boards')){
  const {createCanvas}=createRequire(import.meta.url)('@napi-rs/canvas');
  const ink='#212b30',accent='#a84921',muted='#506166',paper='#f3f3ee';
  function board(i,id,title,caption,views){
    const pair=handlingPair(i);
    const width=1440,h=views.length===2?488:554;
    const c=createCanvas(width,h*views.length+166),g=c.getContext('2d');
    const text=(s,x,y,size,color=ink,weight=400)=>{
      g.fillStyle=color;
      g.font=weight+' '+size+'px "Microsoft YaHei", sans-serif';
      g.fillText(s,x,y);
    };
    g.fillStyle=paper;g.fillRect(0,0,width,c.height);
    g.fillStyle=accent;g.fillRect(32,25,7,62);
    text(title,56,54,33,ink,700);
    text(caption,56,87,21,muted);
    text('改前',32,132,22,muted,700);
    text('改后',736,132,22,accent,700);
    for(const [r,[yaw,pitch,focus,label]] of views.entries()){
      const y=146+r*h;
      const framing=focus?{faces:[{p:focus}]}:{faces:pair.flatMap(m=>m.faces)};
      pair.forEach((m,j)=>{
        const x=32+704*j,layer=createCanvas(672,h-18);
        g.fillStyle='#e0e4e2';g.fillRect(x,y,672,h-18);
        render(layer,m,yaw,pitch,1,false,false,[0,0],focus?1:.903,framing);
        g.drawImage(layer,x,y);
        g.fillStyle='rgba(250,250,247,.94)';g.fillRect(x+12,y+12,108,36);
        text(label,x+23,y+38,20,ink,600);
      });
    }
    save(id+'.png',c.toBuffer('image/png'));
  }
  board(2,'reactor','反应釜  /  进出料机构','带面高度保持不变。进料端接入釜底，出料端并入驱动柜。',[
    [-132,16,[[0,2,0],[30,35,21]],'进料端'],
    [132,16,[[33,2,0],[64,35,21]],'出料端']]);
  board(8,'breeder','杂交育种槽  /  后侧双接口','补水口与电力口一同下移一格，嵌入底座。保留原有种床和灯架高度。',[
    [-151,19,null,'后侧斜视'],[180,0,null,'背面平视']]);
  board(3,'assembly','反应釜  /  整机对照','两种内衬采用相同的进出料机构。图示为 PTFE 反应釜。',[
    [-143,17,null,'后侧斜视'],[155,6,null,'出料一侧']]);
}

const html=read('handling.html').replace(/<script src="([^"]+)"><\/script>/g,
  (_,name)=>'<script>\n'+read(name)+'\n</script>');
assert(!html.includes('<script src='));
save('index.html',html);
