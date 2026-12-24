#version 430
layout(location=0) out vec4 surface;
layout(location=1) out vec4 normal;
in vec3 world, base;
in vec2 uv;
flat in float matID, kind;
in float line;
uniform float clockT, scan;
uniform sampler2DArray atlas;
uniform sampler2D workshop;
uniform int tag;
void main(){
    vec3 n = normalize(cross(dFdx(world),dFdy(world)));
    if(scan!=0. && (scan>0. ? world.y>scan : world.y < -scan)) discard;
    vec2 p = uv;
    if (kind==-6.) p -= vec2(clockT*1.3,0.);
    if (kind==-3. && length(p-.5)<.36) {
        float a = clockT*15.;
        p = mat2(cos(a),sin(a),-sin(a),cos(a))*(p-.5)+.5;
    }
    vec4 raw = matID < 0. ? texture(workshop,p) : texture(atlas,vec3(p,matID));
    if (raw.a<.48 && kind!=-1.) discard;
    if(kind==-1. && raw.a<.67 && abs(n.z)>.5 && tag==2) discard;
    vec3 c = raw.rgb * base;
    float em = max(0.,kind);
    if (kind==-2.) {
        float lit = smoothstep(.32,.61,max(c.r,max(c.g,c.b))) * smoothstep(.07,.26,max(abs(c.r-c.b),abs(c.g-c.r)));
        em += lit*(2.25+.35*cos(clockT*5.8+uv.y*6.3));
    }
    if(kind==-1. && raw.a<.7){
        c=vec3(.12,.245,.33);
    }
    if (line>0.) {
        em+=line*5.;
        c=mix(c,vec3(1.,.69,.24),min(1.,line*1.5));
    }
    surface=vec4(pow(max(c, vec3(0.)),vec3(2.08)),em);
    normal=vec4(n,kind==-4.?4.:kind==-1.?3.:float(tag));
}
