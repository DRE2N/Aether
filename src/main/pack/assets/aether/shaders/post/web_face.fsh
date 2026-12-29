#version 330
#extension GL_ARB_separate_shader_objects : require

// A web of the Broodmother in the face: dense at the edge, thin in the middle, so that marks on the ground stay readable.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(std140) uniform WebConfig {
    // How much the threads hide, 0 to 1.
    float Strength;
    // How much silk sticks to the edges, 0 to 1.
    float Clumps;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;
const float ROWS = 270.0;
const float SPOKES = 17.0;
const vec2 HUB = vec2(0.10, 0.06);
const float INNER = 0.055;
const float GROWTH = 1.33;

float spoke(float number) {
    return number + 0.62 * (hash(vec2(mod(number, SPOKES), 5.0)) - 0.5);
}

// How much silk is at a place, 0 to 1. The threads are as wide as the pixels, and wider further out.
float web(vec2 place) {
    vec2 p = place - HUB;
    float r = length(p);
    float around = atan(p.y, p.x) / TAU * SPOKES;
    float left = floor(around);
    if (around < spoke(left)) left -= 1.0;
    else if (around >= spoke(left + 1.0)) left += 1.0;
    float from = spoke(left), to = spoke(left + 1.0);
    float part = (around - from) / (to - from);
    float sector = mod(left, SPOKES);

    float wide = 0.0022 + 0.0042 * smoothstep(0.1, 0.9, r);
    float nearest = min(around - from, to - around) * TAU / SPOKES * r;
    float silk = step(nearest, wide);

    // Between two spokes the threads hang towards the middle.
    float hang = 1.0 - 0.95 * (to - from) / SPOKES * TAU * part * (1.0 - part) * (0.75 + 0.5 * hash(vec2(sector, 9.0)));
    float ring = log(max(r / hang, 0.001) / INNER) / log(GROWTH) + 0.45 * (hash(vec2(sector, 3.0)) - 0.5) * smoothstep(0.1, 0.4, r);
    float number = floor(ring + 0.5);
    float away = abs(ring - number) * log(GROWTH) * r;
    // Some of them are torn.
    if (number >= 0.0 && hash(vec2(sector, number + 20.0)) > 0.12) silk = max(silk, step(away, wide * 0.8) * 0.88);
    return silk;
}

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    vec3 color = scene(texCoord).rgb;

    vec2 cell = floor(vec2((texCoord.x - 0.5) * aspect, texCoord.y - 0.5) * ROWS);
    // It moves with the breath of whoever wears it.
    vec2 place = (cell + 0.5) / ROWS * (1.0 + 0.012 * sin(worldTicks() * TAU / 60.0));
    vec2 edge = abs(texCoord - 0.5) * 2.0;
    float out_ = clamp(length(edge * vec2(0.85, 0.9)), 0.0, 1.25);
    float dense = mix(0.34, 1.0, smoothstep(0.25, 0.95, out_)) * Strength;

    float silk = web(place);
    float shadow = web(place + vec2(-1.0, 1.0) / ROWS) * (1.0 - silk);
    float clump = noise(cell / 34.0 + 3.0) * 0.6 + noise(cell / 9.0) * 0.3 + hash(cell) * 0.35;
    float stuck = step(1.28 - 0.62 * Clumps * smoothstep(0.55, 1.2, out_), clump);

    color *= 1.0 - 0.45 * shadow * dense;
    vec3 white = vec3(0.90, 0.91, 0.95) * (0.86 + 0.14 * hash(cell + 7.0));
    // It lies in the dark as well, but it never glows.
    white *= 0.7 + 0.3 * smoothstep(0.0, 0.35, dot(color, TWINS_LUMA));
    color = mix(color, white, silk * dense);
    color = mix(color, white * 0.94, stuck * 0.9 * Strength);
    fragColor = vec4(color, 1.0);
}
