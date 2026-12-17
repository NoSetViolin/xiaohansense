#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D u_Texture;
layout(location = 0) in vec2 v_Local;
layout(location = 1) flat in vec2 v_Size;
layout(location = 3) flat in vec2 v_Parameters;
layout(location = 0) out vec4 fragColor;

void main() {
    // The shape mesh includes an AA margin. Only the integer-aligned interior was copied.
    if (any(lessThan(v_Local, vec2(0.0))) || any(greaterThanEqual(v_Local, v_Size))) discard;
    ivec2 pixel = ivec2(v_Local.x, v_Size.y - v_Local.y);
    // The framebuffer's alpha is unrelated to the visibility of the group.
    fragColor = vec4(texelFetch(u_Texture, pixel, 0).rgb, 1.0 - v_Parameters.y);
}
