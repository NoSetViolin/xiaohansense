#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 v_Local;
layout(location = 1) flat in vec2 v_Size;
layout(location = 3) flat in vec2 v_Parameters;
layout(location = 4) flat in vec4 v_Top;
layout(location = 0) out vec4 fragColor;

// Coordinates are relative to the center of a 16 x 16 design grid, Y down.
const float DIAGONAL = 0.70710678;

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 ab = b - a;
    return length(p - a - ab * clamp(dot(p - a, ab) / dot(ab, ab), 0.0, 1.0));
}

float sword(vec2 p, float r) {
    float blade = max(abs(p.y) - r - 0.25, (p.x + abs(p.y) - 8.95) * DIAGONAL);
    float grip = segment(p, vec2(-8.55, 0), vec2(-5.4, 0)) - r;
    float guard = segment(p, vec2(-5.4, -2.5), vec2(-5.4, 2.5)) - r;
    return min(max(blade, -p.x - 5.4), min(grip, guard));
}

float person(vec2 p, float r) {
    float head = abs(length(p + vec2(0, 3.55)) - 2.75);
    vec2 q = vec2(abs(p.x) - 1.85, p.y - 5.6);
    float shoulders = abs(length(vec2(max(q.x, 0.0), min(q.y, 0.0))) - 3.7);
    if (p.y > 6.1) shoulders = length(vec2(q.x - 3.7, p.y - 6.1));
    return min(head, shoulders) - r;
}

float sliders(vec2 p, float r) {
    vec2 q = vec2(p.x, abs(p.y));
    float knob = min(length(q - vec2(-2.9, 5)), length(q - vec2(2.9, 0)));
    float track = length(vec2(max(abs(p.x) - 6.35, 0.0), min(q.y, abs(q.y - 5.0))));
    return max(min(track - r * 0.88, knob - 2.08), 0.73 - knob);
}

float star(vec2 p, float r, bool filled) {
    // Fold the ten equal sectors onto the edge from the top point to the first valley.
    const vec2 n72 = vec2(0.30901699, 0.95105652);
    const vec2 n36 = vec2(0.80901699, 0.58778525);
    p.y -= 0.45;
    p.x = abs(p.x);
    p -= 2.0 * max(dot(p, n72), 0.0) * n72;
    p.x = abs(p.x);
    p -= 2.0 * max(dot(p, n36), 0.0) * n36;
    vec2 a = vec2(0, -6.85), b = vec2(2.09, -2.877);
    float d = segment(p, a, b);
    if (filled && (p.y - a.y) * b.x > p.x * (b.y - a.y)) d = -d;
    return d - r;
}

float sun(vec2 p, float r) {
    p = abs(p);
    p = vec2(max(p.x, p.y), min(p.x, p.y));
    if (p.y > 0.41421356 * p.x) p = vec2(p.x + p.y, p.x - p.y) * DIAGONAL;
    float rays = segment(p, vec2(5.25, 0), vec2(6.75, 0));
    return min(abs(length(p) - 3.0), rays) - r;
}

// Distance to a circular arc, including its round end at the tip of the crescent.
float arc(vec2 p, vec2 tip, float radius) {
    return p.x * tip.y > p.y * tip.x ? length(p - tip) : abs(length(p) - radius);
}

float moon(vec2 p, float r) {
    vec2 q = vec2(p.x - p.y, abs(p.x + p.y)) * DIAGONAL;
    const vec2 tip = vec2(3.3, 5.367);
    const vec2 offset = vec2(4.5, 0);
    return min(arc(q, tip, 6.3), arc(q - offset, tip - offset, 5.5)) - r;
}

float pencil(vec2 p) {
    // Work along the pencil axis, with a separate cap and a tapered tip.
    vec2 q = vec2(p.x - p.y, p.x + p.y) * DIAGONAL;
    float tip = (abs(q.y) * 1.5 - q.x - 8.7) * 0.555;
    float shaft = max(max(abs(q.y) - 2.15, q.x - 3.65), tip);
    vec2 end = abs(q - vec2(6.32, 0.0)) - vec2(0.52, 1.23);
    float cap = length(max(end, 0.0)) + min(max(end.x, end.y), 0.0) - 0.92;
    return min(shaft, cap);
}

float trash(vec2 p) {
    float lid = segment(p, vec2(-5.1, -4.25), vec2(5.1, -4.25)) - 1.0;
    float handle = segment(p, vec2(-1.6, -5.75), vec2(1.6, -5.75)) - 0.95;
    vec2 q = vec2(abs(p.x) + 0.075 * p.y, abs(p.y - 2.3)) - vec2(3.35, 3.2);
    float body = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 1.15;
    float slots = segment(vec2(abs(p.x), p.y), vec2(1.55, -0.15), vec2(1.35, 4.45)) - 0.64;
    return min(min(lid, handle), max(body, -slots));
}

// IDs match GuiRenderer.Icon. Combine the geometry before applying coverage once.
float iconDistance(int icon, vec2 p, float r) {
    switch (icon) {
        case 0: { // Crossed swords
            vec2 q = vec2(p.x - p.y, -p.x - p.y) * DIAGONAL;
            return min(sword(q, r), sword(q.yx, r));
        }
        case 1: return person(p, r);
        case 2: { // Paper plane
            p.y = abs(p.y);
            vec2 tail = vec2(-5.85, 5.95);
            return min(segment(p, tail, vec2(6.55, 0)), segment(p, tail, vec2(-3.55, 0))) - r;
        }
        case 3: { // Eye
            float lid = abs(length(vec2(p.x, abs(p.y) + 2.65)) - 7.15);
            return min(lid - r, length(p) - 2.0);
        }
        case 4: { // Globe
            float rim = abs(length(p) - 6.35) - r;
            float meridian = abs(length(vec2(abs(p.x) + 5.85, p.y)) - 8.6);
            return min(rim, max(length(p) - 6.35, min(meridian, abs(p.y)) - r * 0.85));
        }
        case 5: return sliders(p, r);
        case 6: { // Four rounded tiles
            vec2 q = abs(abs(p) - 3.9) - 1.45;
            float tile = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.85;
            return abs(tile) - r;
        }
        case 7: return star(p, r, false);
        case 8: return min(abs(length(p + 1.1) - 5.0), segment(p, vec2(2.45), vec2(6.15))) - r;
        case 9: return sun(p, r);
        case 10: return moon(p, r);
        case 11: return star(p, r, true);
        case 12: return segment(vec2(p.x, abs(p.y)), vec2(-3, 0), vec2(3, 5)) - r;
        case 13: return pencil(p);
        case 14: return trash(p);
        case 15: return min(segment(p, vec2(-4.9, 0), vec2(4.9, 0)), segment(p, vec2(0, -4.9), vec2(0, 4.9))) - r * 1.35;
        case 16: return min(segment(p, vec2(-5.0, 0.5), vec2(-1.5, 4.0)), segment(p, vec2(-1.5, 4.0), vec2(5.2, -4.0))) - r * 1.4;
        default: return 16.0;
    }
}

void main() {
    vec2 p = (v_Local / v_Size - 0.5) * 16.0;
    float angle = v_Parameters.y;
    if (angle != 0.0) {
        float c = cos(angle), s = sin(angle);
        p = mat2(c, -s, s, c) * p;
    }

    // Measure a screen pixel in the rotated design grid. Keep small strokes legible.
    vec2 dx = dFdx(p), dy = dFdy(p);
    float pixel = max(length(dx), length(dy));
    float radius = clamp(0.62 * pixel, 0.78, 0.96);

    // Integrate four subpixel samples so tips and narrow gaps survive fractional placement.
    float aa = 0.325 * pixel;
    float coverage = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 offset = ((i & 1) == 0 ? -0.25 : 0.25) * dx + (i < 2 ? -0.25 : 0.25) * dy;
        float d = iconDistance(int(v_Parameters.x), p + offset, radius);
        coverage += 0.25 * smoothstep(-aa, aa, -d);
    }
    fragColor = vec4(v_Top.rgb, v_Top.a * coverage);
}
