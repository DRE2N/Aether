#version 330
#extension GL_ARB_separate_shader_objects : require

// The ink of Strix: blots at the edge of the picture that run down. The middle stays clear, so that marks on the ground can
// be read.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;

const float ROWS = 270.0;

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
    vec2 edge = abs(vec2(place.x / aspect, place.y)) * 2.0;
    float outside = length(edge * vec2(0.92, 0.95));

    // Large blots with a ragged edge.
    float blot = noise(place * 7.0 + 11.0) * 0.6 + noise(place * 19.0 + 4.0) * 0.28 + noise(place * 47.0) * 0.12;
    float reach = outside + 0.62 * (blot - 0.5);

    // Drops run down from the upper edge, each at its own speed. Whole ways per 240 ticks, or they would jump.
    float column = floor(place.x * 34.0);
    float chance = hash(vec2(column, 5.0));
    float way = fract(worldTicks() / 240.0 + hash(vec2(column, 9.0)));
    float end = 0.52 - (0.12 + 0.42 * chance) * smoothstep(0.0, 0.8, way);
    float thin = abs(fract(place.x * 34.0) - 0.5);
    float run = step(0.45, chance) * step(end, place.y) * step(thin, 0.17 + 0.10 * smoothstep(0.03, 0.0, place.y - end));
    run *= smoothstep(0.10, 0.45, abs(place.x));

    float ink = max(smoothstep(0.86, 0.93, reach), run * 0.94);
    float wet = smoothstep(0.70, 0.88, reach) * (1.0 - ink);
    vec3 black = mix(vec3(0.016, 0.020, 0.052), vec3(0.070, 0.085, 0.190), smoothstep(0.55, 0.85, noise(place * 23.0 + 30.0)));
    color *= 1.0 - 0.55 * wet;
    fragColor = vec4(mix(color, black, ink * 0.97), 1.0);
}
