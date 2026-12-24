#version 430
in vec3 world;
uniform float scan;
void main() {
    if(scan!=0. && (scan>0. ? world.y>scan : world.y < -scan)) discard;
}
