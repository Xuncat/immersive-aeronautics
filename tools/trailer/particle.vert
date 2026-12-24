#version 430
layout(location=0) in vec3 origin;
layout(location=1) in vec3 axis;
layout(location=2) in vec3 tint;
layout(location=3) in vec4 shape; // radius, aspect, opacity, type
layout(location=4) in float index;
uniform mat4 vp;
uniform vec3 eye, rightCam, upCam;
out vec2 uv;
out vec3 pigment, world;
flat out float radius, opacity, kind, offset;
void main(){
    vec2 st=vec2(gl_VertexID&1,(gl_VertexID>>1)&1)*2.-1.;
    vec3 b=length(axis)>.0001?normalize(axis):upCam;
    vec3 a=length(axis)>.0001?normalize(cross(b,origin-eye)):rightCam;
    uv=st;
    opacity=shape.z;kind=shape.w;radius=shape.x;offset=index;
    world=origin+(a*st.x+b*st.y*shape.y)*radius;
    pigment=tint;
    gl_Position=vp*vec4(world,1);
}
