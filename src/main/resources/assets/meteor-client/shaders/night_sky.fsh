#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec2 uv;
layout(location=0) out vec4 color;
layout(std140) uniform AuroraData {
    mat4 Inverse; mat4 ViewProjection;
    vec4 Base; vec4 Primary; vec4 Secondary; vec4 Params;
};
// Direction-space drifting noise, adapted from NeoRaven onyx_sky.fsh (GPL-3.0).
float hash(vec3 p) {
    p=fract(p*.3183099+.1)*17.0;
    return fract(p.x*p.y*p.z*(p.x+p.y+p.z));
}
float noise(vec3 p) {
    vec3 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);
    return mix(mix(mix(hash(i),hash(i+vec3(1,0,0)),f.x),
                   mix(hash(i+vec3(0,1,0)),hash(i+vec3(1,1,0)),f.x),f.y),
               mix(mix(hash(i+vec3(0,0,1)),hash(i+vec3(1,0,1)),f.x),
                   mix(hash(i+vec3(0,1,1)),hash(i+vec3(1,1,1)),f.x),f.y),f.z);
}
// Project the upper hemisphere onto a disc so the stars stay fixed through a full turn.
float stars(vec3 dir) {
    vec2 grid = dir.xz * (96.0 / (1.0 + max(dir.y, 0.0)));
    vec2 cell = floor(grid);
    float seed = hash(vec3(cell, 7.0));
    vec2 center = 0.25 + 0.5 * vec2(hash(vec3(cell, 2.0)), hash(vec3(cell, 5.0)));
    vec2 delta = fract(grid) - center;
    float radius = clamp(length(fwidth(grid)) * 0.58, 0.065, 0.22);
    float point = 1.0 - smoothstep(0.0, radius, length(delta));
    return point * smoothstep(0.973, 1.0, seed) * smoothstep(0.16, 0.55, dir.y);
}

void main() {
    vec4 p=Inverse*vec4(uv*2.0-1.0,Params.y>.5 ? .001 : -.998,1);
    vec3 dir=normalize(p.xyz);
    float t=Secondary.a;
    float n=noise(dir*2.4+vec3(t*.006,t*.002,0));
    float n2=noise(dir*4.8+vec3(n*.8)+vec3(1.7,9.2,3.3)+t*.005);
    float altitude = smoothstep(0.05, 0.87, dir.y);
    vec3 dusk = Base.rgb * mix(vec3(0.86, 0.79, 1.02), vec3(0.34, 0.29, 0.62), altitude);
    vec3 sky = dusk * (0.80 + 0.28 * n + 0.14 * n2);
    sky += Secondary.rgb * stars(dir) * 0.84;
    float horizon=1.0-smoothstep(0.0,.16,abs(dir.y));
    sky=mix(sky,vec3(.82,.84,.86),horizon*Params.x);
    color=vec4(sky,min(1.0,Base.a*1.54));
}
