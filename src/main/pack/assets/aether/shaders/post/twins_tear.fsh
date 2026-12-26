#version 330
#extension GL_ARB_separate_shader_objects : require

// The picture tears along the red thread, and the other world is behind it.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(std140) uniform TearConfig {
    float ToHollow;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float PERIOD = 40.0;
const float OPEN_TICKS = 24.0;

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    float age = mod(worldTicks(), PERIOD);
    // The clock of the client can be a little behind, and then the tear has not begun yet.
    if (age > PERIOD - 6.0) age = 0.0;
    float open = clamp(age / OPEN_TICKS, 0.0, 1.0);
    open = open * open * (3.0 - 2.0 * open);

    // The thread hangs across the picture, a little slanted, and its edges are torn.
    float hang = (texCoord.y - 0.5) * 0.22 + (noise(vec2(texCoord.y * 5.0, 2.0)) - 0.5) * 0.10;
    float torn = (noise(vec2(texCoord.y * 26.0, 8.0)) - 0.5) * 0.045 + (noise(vec2(texCoord.y * 90.0, 5.0)) - 0.5) * 0.014;
    float side = (texCoord.x - 0.5) * aspect - hang * aspect;
    float width = open * (aspect * 0.68) + torn * smoothstep(0.0, 0.15, open);
    float away = abs(side) - width;

    // What is torn moves apart and bends at the edge.
    float pull = open * 0.20 + 0.018 * exp(-max(away, 0.0) * 18.0) * step(0.001, open);
    vec2 old = texCoord - vec2(sign(side) * pull / aspect, 0.0);
    vec2 shown = away > 0.0 ? clamp(old, 0.001, 0.999) : texCoord;
    bool inHollow = (ToHollow > 0.5) == (away <= 0.0);
    vec3 color = inHollow ? hollow(shown) : waking(shown);

    float fading = 1.0 - smoothstep(0.75, 1.0, open);
    float shadow = away > 0.0 ? exp(-away * 22.0) * 0.65 : exp(away * 30.0) * 0.45;
    color *= 1.0 - shadow * fading;
    float thread = smoothstep(0.0055, 0.0015, abs(away));
    float shine = exp(-abs(away) * 45.0);
    color = mix(color, THREAD_RED * 1.15, thread * fading);
    color += THREAD_RED * shine * 0.55 * fading;
    // The moment in which it rips.
    color += vec3(1.0, 0.86, 0.84) * exp(-age * 0.75) * 0.5 * exp(-abs(side) * 2.5);
    fragColor = vec4(color, 1.0);
}
