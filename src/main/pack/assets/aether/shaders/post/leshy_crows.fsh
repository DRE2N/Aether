#version 330
#extension GL_ARB_separate_shader_objects : require

// The crows of the Leshy around the head: they flap across the screen, mostly at the edges, so that marks on the ground stay readable.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(std140) uniform CrowConfig {
    // How much a crow hides, 0 to 1.
    float Strength;
    // How dark it gets at the edges, 0 to 1.
    float Gloom;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;
const float ROWS = 270.0;
const int CROWS = 11;

// Whether a place is inside of a crow that flies to the right. Its wings span from -1 to 1.
float crow(vec2 p, float flap) {
    float body = step(length(p * vec2(1.6, 5.2)), 1.0);
    float head = step(length((p - vec2(0.58, 0.05)) * vec2(6.0, 7.0)), 1.0);
    float beak = step(abs(p.y - 0.04), 0.06 * (1.0 - (p.x - 0.68) / 0.22)) * step(0.68, p.x) * step(p.x, 0.9);
    float tail = step(abs(p.y), 0.05 + 0.16 * (-0.45 - p.x)) * step(-0.95, p.x) * step(p.x, -0.45);
    // Both wings are seen from the side, the far one is a little ahead.
    float wings = 0.0;
    for (int i = 0; i < 2; i++) {
        float up = p.y * (flap >= 0.0 ? 1.0 : -1.0);
        float reach = 0.95 * abs(flap) + 0.12;
        float along = clamp(up / reach, 0.0, 1.0);
        float middle = 0.12 + (i == 0 ? 0.0 : 0.2) - 0.35 * along * along;
        // Single feathers at the end.
        float ragged = 0.05 * step(0.5, fract(along * 7.0)) * along;
        wings = max(wings, step(0.0, up) * step(up, reach) * step(abs(p.x - middle), 0.30 * (1.0 - along * 0.75) - ragged));
    }
    return max(max(max(body, head), max(beak, tail)), wings);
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
    vec2 place = (cell + 0.5) / ROWS;
    float ticks = worldTicks();

    vec2 edge = abs(texCoord - 0.5) * 2.0;
    float out_ = clamp(length(edge * vec2(0.85, 0.9)), 0.0, 1.25);
    color *= 1.0 - Gloom * smoothstep(0.35, 1.15, out_);

    for (int i = 0; i < CROWS; i++) {
        float number = float(i);
        // Every period divides a day, or they would jump at dawn.
        float period = i % 3 == 0 ? 40.0 : (i % 3 == 1 ? 50.0 : 60.0);
        float laps = ticks / period + hash(vec2(number, 1.0));
        float t = fract(laps);
        float lap = mod(floor(laps), 40.0);
        float chance = hash(vec2(number + 13.0, lap));
        float way = mod(number + lap, 2.0) < 0.5 ? 1.0 : -1.0;
        // Above or below the middle, and one of them right through it.
        float height = i == 0 ? 0.08 * (chance - 0.5) : (i % 2 == 0 ? 1.0 : -1.0) * (0.2 + 0.28 * chance);
        float big = i == 0 ? 0.13 : 0.10 + 0.13 * hash(vec2(number + 41.0, lap));
        vec2 at = vec2(way * mix(-0.5 * aspect - big, 0.5 * aspect + big, t), height + 0.05 * sin(t * TAU + number));
        vec2 p = (place - at) / big;
        if (max(abs(p.x), abs(p.y)) > 1.2) continue;
        p.x *= way;
        float flap = sin(ticks * TAU / 8.0 + number * 1.7);
        float there = crow(p, flap);
        // Some of the feathers catch a little light.
        vec3 feathers = vec3(0.035, 0.035, 0.05) + vec3(0.03, 0.035, 0.055) * step(0.72, hash(floor(p * 9.0) + number));
        // Their eyes glow.
        feathers = mix(feathers, vec3(0.85, 0.42, 0.10), step(length((p - vec2(0.62, 0.08)) * vec2(1.0, 1.0)), 0.035));
        color = mix(color, feathers, there * Strength);
    }
    fragColor = vec4(color, 1.0);
}
