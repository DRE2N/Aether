#version 330
#extension GL_ARB_separate_shader_objects : require

// Shortly before the worlds flip: the heart beats faster, and threads pull tight at the edges.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float BEAT_TICKS = 12.0;

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    float phase = mod(worldTicks(), BEAT_TICKS) / BEAT_TICKS;
    float beat = exp(-phase * 5.0);
    vec2 from = texCoord - 0.5;
    float edge = length(from * vec2(1.05, 1.2)) * 2.0;

    vec2 shift = from * 0.010 * beat * smoothstep(0.3, 1.2, edge);
    vec3 color = vec3(scene(texCoord - shift).r, scene(texCoord).g, scene(texCoord + shift).b);

    float angle = atan(from.y, from.x * aspect);
    float lines = pow(noise(vec2(angle * 38.0, 3.0 + floor(worldTicks() / 4.0) * 1.7)), 5.0);
    float close = smoothstep(0.85 - 0.22 * beat, 1.55, edge);
    color = mix(color, vec3(0.30, 0.0, 0.02), close * (0.45 + 0.40 * beat));
    color += THREAD_RED * lines * smoothstep(0.75, 1.35, edge) * (0.35 + 0.65 * beat);
    fragColor = vec4(color, 1.0);
}
