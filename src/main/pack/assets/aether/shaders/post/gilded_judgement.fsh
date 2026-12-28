#version 330
#extension GL_ARB_separate_shader_objects : require

// The judgement of the Gilded: the light of his blade swallows the colours, and rays run over the picture.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float TWO_PI = 6.2831853;

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    vec2 from = (texCoord - vec2(0.5, 0.62)) * vec2(aspect, 1.0);
    float away = length(from);
    vec3 color = scene(texCoord).rgb;
    float light = dot(color, TWINS_LUMA);

    // Dark places stay dark, so that the shadows of the pillars and the marks on the ground can still be read.
    vec3 gold = mix(vec3(0.16, 0.07, 0.01), vec3(1.0, 0.80, 0.40), smoothstep(0.0, 0.85, light));
    color = mix(color, gold * (0.55 + 0.75 * light), 0.42);

    // The periods divide a day, or the rays would jump at dawn.
    float turn = worldTicks() / 400.0;
    float angle = atan(from.y, from.x) / TWO_PI;
    float rays = 0.5 + 0.5 * sin((angle * 14.0 + turn) * TWO_PI);
    rays *= 0.5 + 0.5 * sin((angle * 9.0 - turn * 2.0) * TWO_PI);
    float beat = 0.8 + 0.2 * sin(worldTicks() * TWO_PI / 20.0);
    color += vec3(1.0, 0.74, 0.28) * rays * smoothstep(0.25, 1.1, away) * 0.26 * beat;
    color += vec3(1.0, 0.70, 0.22) * smoothstep(0.55, 1.35, away) * 0.22 * beat;
    fragColor = vec4(color, 1.0);
}
