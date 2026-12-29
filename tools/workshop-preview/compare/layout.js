// Shared assembly. Coordinates match parts.js, measured from the back left corner.
// The original and proposal share the same offline stand-ins for IE's runtime fixtures.
function fittings(revised,inGame=false,previousHandling=false){
  return function({slug,W,B,D,port,ports,faces}){
    const lowVat=revised&&slug==='breeder'&&!previousHandling;
    const frontFoot=revised&&slug==='exchanger'?88:null;
    // All control and power faces sit on block boundaries. Depth grows inward.
    function panel(dir,h,y,depth,type,frontPlane=48){
      const front=dir==='F',left=dir==='L',side=left||dir==='R',power=type==='power';
      const block=(mat,half,lo,hi)=>{
        const s=left||dir==='B'?lo:(side?W:frontPlane)-hi;
        const t=s+hi-lo;
        if(side)B(mat,s,y-half,h-half,t,y+half,h+half);
        else B(mat,h-half,y-half,s,h+half,y+half,t);
      };
      const point=side?[left?0:W,y,h]:[h,y,front?frontPlane:0];
      ports.push({dir,label:power?'电力输入':'红石控制',type,point});
      if(inGame){
        const first=faces.length,axis=side?0:2;
        block('cast',8,0,depth);
        for(const f of faces.slice(first))
          if(f.p.every(p=>p[axis]===point[axis]))f.group='native';
        return;
      }
      block('cast',8,.46,depth);
      block('dark',7.95,.38,.46);
      block('iron',7,.29,.38);
      block('steel',6,.23,.29);
      block('iron',5,.18,.23);
      if(power){
        block('dark',4,.13,.18);
        block('iron',3,.09,.13);
        block('black',1.6,.04,.09);
        block('amber',1.12,0,.04);
      }else{
        block('dark',2,.08,.18);
        block('red',1.3,0,.08);
      }
    }
    function pipe(points,metal,r){
      for(let i=1;i<points.length;i++){
        const a=points[i-1],b=points[i];
        const axis=a.findIndex((x,k)=>x!==b[k]);
        if(axis===-1||a.some((x,k)=>k!==axis&&x!==b[k]))throw Error('Expected an axial pipe');
        D(metal,'xyz'[axis],...(a[axis]<b[axis]?a:b),Math.abs(b[axis]-a[axis]),r);
      }
      for(const [x,y,z] of points.slice(1,-1))
        B(metal,x-r,y-r,z-r,x+r,y+r,z+r);
    }
    function spinnerFeed(){
      // The pump replaces the back corner of the base. Its roof carries
      // the riser and runs forward under the starter.
      port('L',8,8,16,'blue','熔体');
      B('plate',1,8,16,17,11,32);
      B('cast',2,11,16,15,16,31);
      B('plate',.5,16,.5,15.5,18,29);
      D('patina','y',9,18,8,1.5,3.5);
      D('bronze','y',9,19.5,8,1,3);
      pipe([[9,20.5,8],[9,39,8],[9,39,33],[26,39,33],[26,39,29]],'copper',2.05);
      D('patina','z',9,39,19,2,2.5);
      for(const x of [12,21])D('patina','x',x,39,33,1.25,2.42);
      D('bronze','z',26,39,28.5,2,3);
      // The front starter and rear take-up drive each bear on their own frame.
      D('cast','z',8,24,13,17,6.55);
      for(const z of [15,18,21,24,27])D('iron','z',8,24,z,1.25,7.1);
      B('cast',49,8,.8,64,16,12);
      B('door',49,16,5,64,31,11);
    }
    function reactorFeed(){
      // The inlet sits on the front leg and seats against the curved kettle.
      B('plate',0,8,32,12,11,48);
      B('cast',.5,11,33,11,31,47);
      B('louver',.25,15,36,.5,27,44);
      B('iron',0,31,32,11,32,48);
      port('L',40,40,10,'blue','共用流体');
      B('cast',9.75,32.1,31,17,46,38.75);
      B('iron',9.9,34,38.5,14,45,46);
      B('plate',0,48,32,11,49,48);
      // Extend the control housing, under the valve or condenser, and the motor end cap.
      B('plate',45,8,33,64,11,47);
      B('cast',47,11,34,63,15,46);
      B('door',48,15,33,64,32,46);
      B('louver',47.7,18,36,48,29,44);
      B('iron',48,32,33,64,33,47);
      B('iron',58,49,17,59,60,31);
    }
    function finish(){
      if(!revised){
        const center=Math.floor(W/32)*16+8;
        panel('F',center,8,6,'control');
        panel('B',center,8,6,'power');
        return;
      }
      switch(slug){
        case 'breeder':
          panel('F',8,24,6,'control');
          panel('B',56,lowVat?8:24,lowVat?9:7,'power');
          break;
        case 'settler-line':
          panel('F',8,24,1.5,'control');
          panel('B',72,24,7,'power');
          break;
        case 'settler':
          panel('F',8,24,1.5,'control');
          panel('B',40,24,7,'power');
          break;
        case 'spinner':
          panel('F',8,24,2.5,'control',32);
          panel('B',56,24,5,'power');
          break;
        case 'reactor-pe':case 'reactor-ptfe':
          panel('F',56,24,2,'control');
          panel('R',24,56,5,'power');
          break;
        case 'compressor':
          B('plate',1,11,1,16,16,16);
          B('cast',2,8,1,15,11,16);
          // Stop the cabinet at the control box and the shelf at the motor
          // deck. Overlapping their side faces produces a striped seam.
          B('door',3,16,1,12,32,16);
          B('plate',1,32,3,8,34,16);
          B('cast',1,34,3,16,47,16);
          B('louver',.7,36,5,1,45,14);
          panel('L',8,24,3,'control');
          panel('B',8,40,3,'power');
          break;
        case 'loom':
          panel('L',40,24,4,'control');
          panel('B',40,24,3,'power');
          break;
        case 'exchanger':
          // Seat the control below the right copper bends on the pump side of the frame.
          panel('F',frontFoot,8,6,'control');
          D('dark','z',104,24,5,12,5.9);
          for(const z of [5,8,11,14])D('steel','z',104,24,z,1.5,6.65);
          B('plate',97,8,2,111,11,18);
          B('cast',98,11,3,110,17,17);
          B('cast',100,16,6,108,19,16);
          panel('B',104,24,5,'power');
          break;
      }
    }
    return {revised,lowVat,previousHandling,frontFoot,finish,spinnerFeed,reactorFeed};
  };
}
