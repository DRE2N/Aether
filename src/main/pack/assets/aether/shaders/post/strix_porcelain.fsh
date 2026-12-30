#version 330
#extension GL_ARB_separate_shader_objects : require

// Somebody who has looked at Strix: the picture turns to white glaze with blue shadows, and cracks run in from the edge.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;

// Distance to the borders between irregular cells, which look like cracks.
float crack(vec2 p) {
    vec2 cell = floor(p), f = fract(p);
    float first = 8.0, second = 8.0;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            vec2 other = vec2(float(x), float(y));
            vec2 point = other + vec2(hash(cell + other), hash(cell + other + 31.0));
            float away = length(point - f);
            if (away < first) {
                second = first;
                first = away;
            } else if (away < second) second = away;
        }
    }
    return second - first;
}

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    vec3 color = scene(texCoord).rgb;
    float light = sqrt(dot(color, TWINS_LUMA));
    vec3 glaze = mix(vec3(0.10, 0.17, 0.42), vec3(0.95, 0.96, 0.98), smoothstep(0.05, 0.75, light));
    vec2 edge = abs(texCoord - 0.5) * 2.0;
    float outside = length(edge * vec2(0.9, 0.95));
    color = mix(color, glaze, 0.55 + 0.35 * smoothstep(0.3, 1.1, outside));
    vec2 place = (texCoord - 0.5) * vec2(aspect, 1.0);
    float line = smoothstep(0.045, 0.012, crack(place * 5.0 + 3.0)) * smoothstep(0.55, 0.95, outside + 0.25 * (noise(place * 4.0) - 0.5));
    color = mix(color, vec3(0.07, 0.11, 0.30), line * 0.9);
    color = mix(color, vec3(0.97, 0.98, 1.0), smoothstep(0.85, 1.45, outside) * 0.75);
    fragColor = vec4(color, 1.0);
}
