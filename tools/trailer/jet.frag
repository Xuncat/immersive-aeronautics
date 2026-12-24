#version 430
in vec2 v;
uniform sampler2D zTex;
uniform sampler3D cloud;
uniform vec3 eye;
uniform mat4 inv;
uniform vec4 sources[3];
uniform vec3 direction;
uniform float clockT, power, entry;
out vec4 result;

vec3 world(vec2 uv,float z){
    vec4 p=inv*vec4(uv*2.-1.,z*2.-1.,1.);
    return p.xyz/p.w;
}
float n(vec3 p){return textureLod(cloud,p/96.,0.).r;}
float hash(vec2 p){return fract(52.982*fract(dot(p,vec2(.06711,.005837))));}
void main(){
    vec3 d=normalize(world(v,.0)-eye);
    float maxLen=length(world(v,texture(zTex,v).r)-eye);
    vec3 c=vec3(0.);
    for(int i=0;i<3;i++){
        float radius=sources[i].w;
        if(radius<=0.)continue;
        vec3 offset=eye-sources[i].xyz;
        vec3 a=offset-direction*dot(offset,direction);
        vec3 b=d-direction*dot(d,direction);
        float t=dot(b,b);
        float k=dot(a,b);
        float R=radius*(entry>.0?3.6:2.25);
        float disk=k*k-t*(dot(a,a)-R*R);
        if(disk<=0.)continue;
        float lo=max(0.,(-k-sqrt(disk))/max(t,.000001));
        float hi=min(maxLen,(-k+sqrt(disk))/max(t,.000001));
        float ay=dot(offset,direction);
        float by=dot(d,direction);
        float span=radius*(entry>.0?12.:14.)*power;
        float bot=-ay/by;
        float top=(span-ay)/by;
        lo=max(lo,min(bot,top));
        hi=min(hi,max(bot,top));
        if(lo>=hi)continue;
        float jitter=hash(gl_FragCoord.xy);
        float stepT=(hi-lo)/28.;
        vec3 light=vec3(0.);
        for(int j=0;j<28;j++){
            vec3 p=(offset+d*(lo+stepT*(j+jitter)))/radius;
            float y=dot(p,direction);
            vec3 v=p-y*direction;
            float x=y*radius/span;
            float r=length(v);
            vec3 q=v*1.8+direction*(y*.53-clockT*12.3);
            float f=n(q)*.47+n(q*2.2)*.32+n(q*4.65)*.21;
            float field=(f-.5)*(.76+x*2.75);
            float fall=1.-smoothstep(.33,1.,x);
            float plume=.76-.47*x+.118*cos(6.3*y)*exp(-y*.24);
            float dist=r/(plume+.1)+field;
            vec3 glow;
            if(entry>.0){
                float ring=pow(abs(r-1.6-.5*sqrt(max(y,0.))+field),2.);
                float hull=exp(-ring*6.37)*(.23+f);
                glow=vec3(4.,.46,.036)*hull*fall+vec3(1.3,.23,.02)*exp(-r*.51)*fall;
            }else{
                float halo=exp(-2.*r*r/(.86+x*1.4));
                float hot=exp(-max(0.,dist)*max(0.,dist)*2.85);
                float mach=1.+.54*cos(y*4.25)*exp(-y*.18);
                glow=mix(vec3(.48,.69,1.35),vec3(1.52,.36,.04),smoothstep(.0,.235,x))*hot*mach*5.6;
                glow+=vec3(1.,.37,.075)*halo*(1.-x)*1.25;
                glow+=vec3(1.,.094,.012)*hot*3.5;
                glow*=fall*(.48+f)*(1.-smoothstep(.8,1.,x));
            }
            light+=glow*stepT/radius;
        }
        c+=light*power;
    }
    result=vec4(c,0.);
}
