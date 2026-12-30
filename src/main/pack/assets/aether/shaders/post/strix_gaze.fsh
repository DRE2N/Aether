#version 330
#extension GL_ARB_separate_shader_objects : require

// Somebody looks at Strix while her eyes glow: an ember at the edge of the picture that beats until they turn away.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    vec3 color = scene(texCoord).rgb;
    float outside = length((texCoord - 0.5) * vec2(1.75, 1.9));
    float beat = 0.72 + 0.28 * sin(worldTicks() * TAU / 8.0);
    float ember = smoothstep(0.55, 1.25, outside) * beat;
    color *= 1.0 - 0.45 * smoothstep(0.4, 1.2, outside);
    color += vec3(1.0, 0.42, 0.05) * ember * 0.6;
    fragColor = vec4(color, 1.0);
}
