// Linear HDR sky and procedural planets. All noise is sampled in world space.
uniform vec3 sun, sunCol, zenith, horizon, air, earthDir, moonDir, eye, ambient;
uniform float clockT, atmosphere, earthSize, moonSize, haze, sunRadius;
uniform sampler3D cloud;
const float PI=3.14159265359;
const vec3 UP=vec3(0,1,0);
float sat(float x){return clamp(x,0.,1.);}
float nz(vec3 p){return textureLod(cloud,p/96.,0.).r;}
float fractal(vec3 p){
    float r=.48*nz(p);
    p=2.04*p.zyx+vec3(.1,86.,5.);
    r+=.26*nz(p);
    p=2.06*p.yzx+vec3(31.,.04,3.);
    r+=.14*nz(p);
    p=2.07*p.zxy+vec3(0.,22.,37.);
    r+=.078*nz(p);
    r+=.042*nz(p*2.08);
    return r;
}
float h31(vec3 p){
    p=fract(p*.1031);
    p+=dot(p,p.yzx+33.33);
    return fract((p.x+p.y)*p.z);
}
vec3 rnd(vec3 p){
    p=fract(p*vec3(.1031,.1030,.0973));
    p+=dot(p,p.yxz+33.33);
    return fract((p.xxy+p.yxx)*p.zyx);
}
vec3 starLayer(vec3 d, float scale, float width, float prob) {
    vec3 cell=floor(d*scale);
    vec3 q=fract(d*scale);
    vec3 r=rnd(cell);
    float size = width*(.48+pow(r.y,5.)*.6);
    vec3 offset=(q-mix(vec3(.18),vec3(.82),rnd(cell+5.73)))/size;
    float g=dot(offset,offset);
    float star=(exp(-g*3.2)+.086*exp(-g*.35))*step(1.-prob,r.x);
    return mix(vec3(.48,.71,1.),vec3(1.,.86,.62),r.z)*star*(.26+r.y*r.y*2.7);
}
vec3 space(vec3 d) {
    float band=dot(d,normalize(vec3(.32,.89,.16)))+.05;
    float a=fractal(d*4.+vec3(6.,4.,1.));
    float dust=exp(-pow(abs(band)*4.6,1.45))*(.04+a*a);
    vec3 tint=mix(vec3(.025,.091,.215),vec3(.22,.09,.08),smoothstep(.4,.75,fractal(d*7.8)));
    vec3 c=vec3(.001,.0026,.006)+dust*tint*pow(a,1.6)+tint*.013*a;
    c+=starLayer(d,113.,.14,.032)*1.8;
    c+=starLayer(d,258.,.19,.061)*.74;
    c+=starLayer(d,543.,.31,.08)*(.1+dust*.59);
    return c;
}
vec3 globe(vec3 sky,vec3 d,vec3 dir,float radius,bool rock){
    if(radius<.0001 || dot(d,dir)<0.)return sky;
    vec3 r=(d-dir*dot(dir,d))/radius;
    float k=length(r);
    if(k>1.25) return sky;
    vec3 n=normalize(r-dir*sqrt(max(.0,1.-k*k)));
    vec3 l=normalize(sun - .47*dir);
    float nl=dot(n,l);
    vec3 rim=vec3(.12,.49,1.)*(.056+1.8*sat(nl+.38));
    float edge=abs(k-1.);
    vec3 outer=rock?vec3(0.):rim*(exp(-edge*126.)*1.8+.21*exp(-edge*22.));
    if(k>1.)return sky+outer;
    vec3 surf=vec3(.05);
    vec3 p = n.yzx+vec3(14.,5.,7.);
    if(!rock) {
        vec3 coords=p*3.45;
        float f=fractal(coords+fractal(coords*3.)*.61)+.08*(fractal(coords*28.)-.5);
        float land=smoothstep(.497,.513,f);
        float high=smoothstep(.56,.72,f);
        float lat=abs(n.y);
        float ice=smoothstep(.87,.95,lat+(f-.50)*.4);
        vec3 ocean=mix(vec3(.008,.079,.20),vec3(.026,.33,.49),smoothstep(.4,.52,f));
        vec3 continent=mix(vec3(.07,.23,.132),vec3(.43,.36,.207),high);
        continent=mix(continent,vec3(.55,.405,.24),.63*smoothstep(.55,.76,fractal(coords.yxz*2.5)));
        surf=mix(ocean,continent,land);
        surf=mix(surf,vec3(.8,.9,1.),ice);
        vec3 q=p*9.8+vec3(.0,clockT*.003,0.);
        q.x+=.46*sin(q.z*3.)+.6*fractal(q*2.);
        float cloudA=fractal(q+fractal(q*3.)*.9);
        float cirrus=fractal(q*vec3(2.,1.,3.)+1.2*cloudA);
        float cover=smoothstep(.426,.694,cloudA+.28*(cirrus-.5));
        float glint=pow(sat(dot(reflect(-l,n),-d)),78.);
        surf+=vec3(1.,.86,.59)*glint*(1.-land);
        surf=mix(surf*.88,vec3(.95,.976,1.)*(.63+cirrus),cover);
        vec3 light=mix(vec3(1.,.49,.27),vec3(1.,.98,.975),smoothstep(.0,.36,nl));
        vec3 cities=vec3(1.,.49,.13)*land*(1.-smoothstep(-.3,0.,nl))*smoothstep(.73,.89,nz(p*188.))*smoothstep(.6,.79,fractal(p*42.))*.33;
        surf=surf*(vec3(.011,.024,.057)+light*(1.92*max(nl,0.)))+cities;
        surf+=rim*pow(k,5.)*.24+vec3(.014,.045,.1)*sat(nl+.21);
    } else {
        float f=fractal(p*4.4);
        float soil=.25+.32*fractal(p*17.)+.16*nz(p*145.)-.27*smoothstep(.54,.6,f);
        for(int j=0;j<3;j++){
            vec3 q=p*(j==0?6.:j==1?23.:86.);
            vec3 cell=floor(q);
            vec3 a=fract(q)-.5;
            float k=length(a)*2.0;
            soil+=step(.57,h31(cell))*(.12*exp(-abs(k-.78)*18.)-.121*(1.-smoothstep(.66,.79,k)));
        }
        surf=vec3(.86,.87,.9)*soil*(.039+1.69*max(0.,nl));
    }
    return mix(surf,sky,smoothstep(.9975,1.0025,k))+outer;
}
vec3 skyColor(vec3 d) {
    vec3 a=vec3(0.);
    float mu=dot(d,sun);
    if(atmosphere<.999){
        a=space(d);
        a=globe(a,d,earthDir,earthSize,false);
        a=globe(a,d,moonDir,moonSize,true);
    }
    float trans=1.;
    if(atmosphere>.001) {
        float y=max(0.,d.y);
        vec3 sky=mix(zenith,horizon,exp(-y*3.6));
        sky+=sunCol*(.009*pow(sat(mu),4.)+.048*pow(sat(mu),20.)+.095*pow(sat(mu),130.));
        if(d.y>.001) {
            vec3 q=vec3(d.x,.31,d.z)/(.022+y)*vec3(1.85,1.,1.85)+vec3(clockT*.02,0.,.5);
            float f=fractal(q+fractal(q*2.5)*.42);
            float amount=smoothstep(.493,.658,f)*smoothstep(.01,.27,y);
            trans-=amount*.82;
            vec3 white=mix(ambient*.72+.065,horizon*1.1+sunCol*.103,.4+.6*smoothstep(.46,.72,f+fractal(q*3.)*.05));
            white+=sunCol*pow(sat(mu),12.)*(.05+.08*pow(1.-amount,2.));
            sky=mix(sky,white,amount*.87);
        } else sky=mix(sky,air,sat(-d.y*3.));
        a=mix(a,sky,atmosphere);
    }
    float ds=length(d-sun)/max(.0001,sunRadius);
    float halo=13.*(1.-smoothstep(.925,1.,ds))+2.95*exp(-ds*1.42)+.23*exp(-ds*.23);
    a+=sunCol*halo*trans*step(.00001,sunRadius);
    return a;
}
