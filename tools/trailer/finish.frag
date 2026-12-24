#version 430
in vec2 v;
out vec4 result;
uniform sampler2D hdr, zTex;
uniform vec2 pixel;
uniform vec3 grade;
uniform float focus, aperture, nearP, farP, bloom, weight, flash;
float depth(vec2 uv) {
    float z=texture(zTex,uv).r;
    return nearP*farP/(farP-z*(farP-nearP));
}
float blur(float z) {
    return min(18.,aperture*abs(focus-z)/max(.035,z));
}
vec3 lens(vec2 pos) {
    float r=blur(depth(pos));
    vec3 c=textureLod(hdr,pos,0.).rgb;
    if (r<.67)return c;
    float w=1.;
    float mip=clamp(log2(r)*.57-.37,0.,2.4);
    for(int i=0;i<22;i++){
        float a=2.39996*float(i);
        float x=sqrt((float(i)+.4)/22.)*r;
        vec2 q=pos+vec2(cos(a),sin(a))*pixel*x;
        float k=smoothstep(x*.35,x,blur(depth(q))+.3);
        c+=textureLod(hdr,q,mip).rgb*k;
        w+=k;
    }
    return c/w;
}
vec3 film(vec3 a){
    a=max(a,vec3(0.));
    vec3 b=(a*(2.51*a+.03))/(a*(2.43*a+.59)+.14);
    return pow(clamp(b,0.,1.),vec3(1./2.2));
}
void main(){
    vec3 c=lens(v);
    vec3 shine=vec3(0.);
    for(int i=2;i<8;i++){
        vec3 s=textureLod(hdr,v,float(i)).rgb;
        shine+=max(s-.59,vec3(.0))*.17+s*.029;
    }
    c+=shine*bloom;
    c+=vec3(1.,.64,.35)*flash;
    float vign=dot(v-.5,v-.5);
    c=c*(1.-.82*vign)*grade;
    vec3 b=film(c*.86);
    b=mix(vec3(dot(b,vec3(.2126,.7152,.0722))),b,1.11);
    b=b*.992+vec3(.007,.012,.018);
    result=vec4(clamp(b,0.,1.),1.)*weight;
}
