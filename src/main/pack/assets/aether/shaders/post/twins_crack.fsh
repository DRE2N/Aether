#version 330
#extension GL_ARB_separate_shader_objects : require

// The posture breaks: for a moment everything stands still, and light shines through a crack.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    vec2 p = (texCoord - 0.5) * vec2(aspect, 1.0);

    float crack = 1.0;
    for (int i = 0; i < 5; i++) {
        float angle = float(i) * 1.2566 + 0.5 + hash(vec2(float(i), 4.0)) * 0.7;
        vec2 way = vec2(cos(angle), sin(angle));
        float along = dot(p, way);
        float bend = (noise(vec2(along * 11.0, float(i) * 7.0)) - 0.5) * 0.13 + (noise(vec2(along * 43.0, float(i) * 3.0)) - 0.5) * 0.03;
        float aside = abs(dot(p, vec2(-way.y, way.x)) - bend * smoothstep(0.0, 0.25, along));
        if (along > 0.0) crack = min(crack, aside / max(0.15, 1.0 - along));
    }
    vec2 push = normalize(p + 0.0001) * 0.006 * exp(-crack * 25.0);
    vec3 color = scene(texCoord - push / vec2(aspect, 1.0)).rgb;
    float light = dot(color, TWINS_LUMA);
    color = mix(vec3(light), color, 0.35);
    color = clamp((color - 0.32) * 1.5 + 0.30, 0.0, 1.0);
    color += vec3(1.0, 0.93, 0.80) * (smoothstep(0.006, 0.001, crack) + exp(-crack * 60.0) * 0.5);
    fragColor = vec4(color, 1.0);
}
