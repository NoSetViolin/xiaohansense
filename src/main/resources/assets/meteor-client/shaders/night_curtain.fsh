#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location=0) in vec2 texCoord;
layout(location=1) in vec4 vertexColor;
layout(location=0) out vec4 color;
layout(std140) uniform AuroraData {
    mat4 Inverse; mat4 ViewProjection;
    vec4 Base; vec4 Primary; vec4 Secondary; vec4 Params;
};
void main() {
    float u = texCoord.x, v = texCoord.y, time = Secondary.a;
    // Broad folds move more slowly than the thin filaments suspended in them.
    float fold = sin(4.6 * u + 0.21 * time + 1.2 * sin(2.8 * u));
    float ripple = sin(12.0 * u - 0.14 * time + 1.8 * fold);
    float x = u + 0.065 * fold + 0.024 * ripple + v * (0.09 * fold + 0.055 * v);
    float bundle = 0.5 + 0.5 * sin(23.0 * x + 1.6 * ripple);
    float phase = 123.0 * x + 2.5 * sin(39.0 * x);
    float fine = sin(phase) * (1.0 - smoothstep(1.0, 3.1, fwidth(phase)));
    float rays = 0.51 + 0.26 * bundle + 0.14 * sin(62.0 * x) + 0.09 * fine;

    // A single soft band avoids adding two bright surfaces along the lower edge.
    float h = v - (0.12 + 0.045 * fold + 0.024 * ripple);
    float rim = exp2(-330.0 * h * h);
    float veil = smoothstep(-0.07, 0.055, h) * (1.0 - smoothstep(0.0, 0.57 + 0.25 * bundle, h));
    float light = (0.46 * rim + 0.65 * veil * rays) * (0.76 + 0.24 * fold);
    float alpha = vertexColor.a * Base.a * Primary.a * light * smoothstep(0.0, 0.06, v);
    color = vec4(mix(Primary.rgb, Secondary.rgb, smoothstep(0.0, 0.56, h)), alpha);
}
