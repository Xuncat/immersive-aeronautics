#version 430
in vec2 uv;
in vec3 pigment, world;
flat in float radius, opacity, kind, offset;
uniform float clockT, nearP, farP;
uniform vec2 pixel;
uniform sampler2D zTex;
uniform sampler3D cloud;
uniform vec3 sun,eye;
out vec4 result;
float nz(vec3 p){return textureLod(cloud,p/96.,0.).r;}
float fbm(vec3 p){
    return nz(p)*.5+nz(p*2.1)*.276+nz(p*4.2)*.15+nz(p*8.5)*.074;
}
float depth(float z) {return nearP*farP/(farP-z*(farP-nearP));}
void main(){
    float k=dot(uv,uv);
    if(k>=1.) discard;
    float a=opacity;
    vec3 c=pigment;
    float fade=depth(texture(zTex,gl_FragCoord.xy*pixel).r)-depth(gl_FragCoord.z);
    if(fade<=0.)discard;
    a*=smoothstep(.0,radius*.46,fade);
    if(kind<.5){
        // A soft, lit volume slice. A new particle samples a different region of 3-D noise.
        vec3 p=vec3(uv*1.8,offset*23.+clockT*.48);
        float f=fbm(p+vec3(0.,-.11*clockT,0.));
        float density=1.-k+(f-.54)*2.75;
        a*=smoothstep(.06,.9,density)*(1.-smoothstep(.49,1.,k));
        float lit=clamp(1.38-f+dot(vec3(uv,sqrt(1.-k)),sun)*.32,.25,1.36);
        c*=lit;
        a=min(1.,a);
        result=vec4(c*a,a);
    }else{
        float g=exp(-k*3.6)*(1.-k);
        result=vec4(c*g*a,0.);
    }
}
