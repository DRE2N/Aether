#version 330
#extension GL_ARB_separate_shader_objects : require

// The night of Strix: everything is swallowed except for what glows, which are her eyes, fires and the marks on the ground.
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
    float strongest = max(color.r, max(color.g, color.b)), weakest = min(color.r, min(color.g, color.b));
    float vivid = (strongest - weakest) / max(strongest, 0.02);
    // Strong colours that are bright as well. Sand and stone are bright too, but never that vivid.
    float glows = smoothstep(0.52, 0.80, vivid) * smoothstep(0.38, 0.66, strongest);
    float light = dot(color, TWINS_LUMA);

    vec2 from = (texCoord - vec2(0.5, 0.42)) * vec2(aspect, 1.0);
    float near = smoothstep(0.95, 0.10, length(from));
    float breath = 0.94 + 0.06 * sin(worldTicks() * TAU / 80.0);
    vec3 dark = mix(vec3(light), color, 0.35) * vec3(0.55, 0.66, 1.0) * mix(0.035, 0.17, near) * breath;
    dark += vec3(0.004, 0.005, 0.012);
    fragColor = vec4(mix(dark, color * 1.12, glows), 1.0);
}
