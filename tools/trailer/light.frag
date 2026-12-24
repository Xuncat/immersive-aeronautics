#version 430
in vec2 v;
out vec4 result;
uniform sampler2D surfaceTex, normalTex, zTex;
uniform sampler2DShadow shadows;
uniform mat4 inv, lightVP;
uniform vec3 lights[8], colors[8];
uniform float brightness, cabin, scorch;
uniform vec2 pixel;
#include sky

vec3 world(vec2 texcoord,float z){
    vec4 s=inv*vec4(2.*texcoord-1.,2.*z-1.,1.);
    return s.xyz/s.w;
}
float PCF(vec3 p, vec3 n,float seed){
    vec3 u=(lightVP*vec4(p+n*.016,1.)).xyz*.5+.5;
    if(any(greaterThan(abs(u-.5),vec3(.495)))) return 1.;
    float bias=.000023+.00008*(1.-sat(dot(n,sun)));
    float size=(.00037+.00014*atmosphere);
    float s=0.;
    for(int i=0;i<12;i++){
        float a=6.28*seed+2.4*float(i);
        vec2 offset=vec2(cos(a),sin(a))*sqrt(float(i)/12.);
        s+=texture(shadows,vec3(u.xy+size*offset,u.z-bias));
    }
    return s/12.;
}
float ao(vec3 p,vec3 n, float len,float seed) {
    float occlusion=0.;
    float scale=clamp(len*1.9,2.,70.);
    for(int i=0;i<14;i++){
        float a=2.4*i+seed*6.28;
        float steps=(float(i)+.45)/14.;
        vec2 t=v+vec2(cos(a),sin(a))*pixel*(2.+steps*min(86.,1460./scale));
        vec3 diff=world(t,texture(zTex,t).r)-p;
        float dist=max(length(diff),.0001);
        occlusion+=max(0.,(dot(n,diff)-.001*scale)/dist-.025)*(1.-smoothstep(.03*scale,.128*scale,dist));
    }
    return max(.33,1.-occlusion*.123);
}
vec3 spec(vec3 h,vec3 n,float rough){
    float d=sat(dot(h,n));
    float x=rough*rough;
    float d2=(d*d*(x-1.)+1.);
    return vec3(.023*x/(d2*d2))+.026*pow(d,8.);
}
void main(){
    float z=texture(zTex,v).r;
    vec3 d=normalize(world(v,0.)-eye);
    if(z>=.9999999){
        result=vec4(skyColor(d)*brightness,1.);
        return;
    }
    vec3 p=world(v,z);
    float r=length(p-eye);
    vec4 m=texture(surfaceTex,v);
    vec4 normal=texture(normalTex,v);
    vec3 n=normalize(normal.xyz);
    float tag=normal.a;
    float rng=h31(vec3(gl_FragCoord.xy,0.));
    float shadow=PCF(p,n,rng);
    float occ=ao(p,n,r,rng);
    vec3 col=m.rgb;
    float nl=sat(dot(n,sun));
    float up=n.y*.5+.5;
    vec3 fill=ambient*(.38+.74*up)+vec3(.065,.035,.019)*atmosphere*(1.-up);
    vec3 reflection=reflect(d,n);
    float rim=pow(1.-sat(dot(-d,n)),4.);
    float metal=(tag==1. || tag==2. || tag==5.)?1.:0.;
    float variation=nz(p*29.);
    vec3 gloss=vec3(0.);
    if(metal>.5){
        float rough=mix(.17,.36,variation);
        vec3 h=normalize(sun-d);
        gloss=spec(h,n,rough)*sunCol*shadow*nl;
        gloss+=(.105*rim+.014)*mix(air,ambient,sat(reflection.y))*1.8;
        gloss+=vec3(.08,.153,.204)*rim;
    }
    vec3 c=(fill*occ + shadow*sunCol*nl)*col+gloss*occ;
    if(tag==3.) {
        float fresnel=.12+.76*rim;
        c=mix(c,skyColor(reflection),fresnel);
        c+=vec3(.002,.021,.028);
    }
    if(tag==4.) {
        vec3 q=p*vec3(.47,0.,1.43)+vec3(clockT*.25,.05*clockT,0.);
        vec2 slope=vec2(nz(q),nz(q+3.66))-.5;
        slope+=vec2(nz(q*2.9)-.5,nz(q*2.9+6.)-.5)*.55;
        vec3 w=normalize(vec3(slope.x*.222,1.,slope.y*.31));
        vec3 ref=reflect(d,w);
        float f=pow(1.-sat(dot(-d,w)),4.);
        c=mix(vec3(.007,.09,.135)*(ambient+shadow*sunCol*sun.y),mix(horizon,zenith,sat(ref.y*2.5)),.1+.85*f);
        c+=sunCol*shadow*(2.*pow(sat(dot(sun,ref)),970.)+.075*pow(sat(dot(sun,ref)),45.));
    }
    for(int i=0;i<8;i++){
        if(dot(colors[i],colors[i])<=.000001)continue;
        vec3 delta=lights[i]-p;
        vec3 l=normalize(delta);
        float k=dot(delta,delta);
        float light=sat(dot(n,l));
        vec3 a=colors[i]/(.27+k);
        vec3 shine=metal*spec(normalize(l-d),n,.31)*.76;
        c+=a*(col+shine)*light*(.54+.46*occ);
    }
    if(tag==2. && cabin>.0)c+=col*vec3(.19,.27,.33)*occ*cabin;
    c+=col*m.a;
    if(tag==2. && scorch>.0) {
        c+=scorch*vec3(3.2,.34,.05)*(.25+rim*1.7)*(.6+.4*fractal(p*1.2+clockT*3.));
    }
    float f=1.-exp(-r*haze);
    vec3 fog=mix(air,horizon,.57*max(0.,d.y));
    fog+=sunCol*(.067*pow(sat(dot(d,sun)),6.)+.28*pow(sat(dot(d,sun)),64.));
    c=mix(c,fog,f);
    // Occluded sunlight through the launch tower and the open factory roof.
    if(atmosphere>.2 && haze>.001) {
        vec3 s0=(lightVP*vec4(eye,1.)).xyz*.5+.5;
        vec3 stepS=(lightVP*vec4(d*min(r,70.),0.)).xyz*.5/12.;
        float wet=0.;
        for(int i=0;i<12;i++){
            vec3 q=s0+(float(i)+rng)*stepS;
            if(all(lessThan(abs(q-.5),vec3(.5)))) wet+=texture(shadows,q);
        }
        c+=sunCol*(.14+.68*pow(sat(dot(d,sun)),7.))*wet/12.*min(r,70.)*haze*.45;
    }
    result=vec4(max(c*brightness,vec3(0.)),1.);
}
