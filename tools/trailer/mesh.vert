#version 430
layout(location=0) in vec3 position;
layout(location=1) in vec2 coord;
layout(location=2) in vec3 tint;
layout(location=3) in float layer;
layout(location=4) in float mode;
layout(location=5) in float birth;
uniform mat4 vp, model;
uniform float phase, scan;
uniform float clockT;
out vec3 world, base;
out vec2 uv;
flat out float matID, kind;
out float line;
void main() {
    vec3 local = position;
    if(layer < 0.) {
        float lift=.140625*sin(clockT*5.23598776);
        if(layer==-2. && abs(local.z-1.5)<.0625) local.y+=lift;
        if(layer==-3. && abs(local.z-1.625)<.0625) local.y-=lift;
        if(layer==-4. && local.x>3.75) local.x+=.296875*sin(clockT*1.57079633);
        if(layer==-5. && abs(local.y-1.34375)<.03125) local.y+=.04375*sin(clockT*3.14159265);
    }
    float age = phase - birth;
    float progress = 1.0-smoothstep(0., .035, age);
    if (birth>=0.) local.y += progress*progress*1.65;
    world = (model*vec4(local,1)).xyz;
    gl_Position = vp * vec4(world,1);
    if (age < 0.0) gl_Position = vec4(0.,0.,2.,1.);
    uv=coord;
    if(layer<=-2.) uv.y+=.03125*(1.-fract(clockT/(layer==-4. || layer==-5. ? .8 : 1.5)));
    base=tint;
    matID=layer;
    kind=mode;
    line = birth> -900. ? .165*progress : 0.;
    if (scan != 0.) line+=exp(-4.*abs(world.y - abs(scan)));
}
