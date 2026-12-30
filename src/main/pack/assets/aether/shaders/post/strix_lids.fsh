#version 330
#extension GL_ARB_separate_shader_objects : require

// Strix blinks: two lids of dark feathers close over the picture, stay shut for a moment and open again. The times have to
// match StrixBlink.
#include <minecraft:globals.glsl>

uniform sampler2D MainSampler;

#include <hecate:shader_data.glsl>
#include <aether:twins.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;

const float PERIOD = 60.0;
const float SHUT = 14.0;
const float OPENS = 26.0;
const float OPEN = 42.0;

// How far the lids are apart, 1 for open.
float gap(float tick) {
    if (tick < SHUT) return 1.0 - smoothstep(0.0, SHUT, tick);
    return smoothstep(OPENS, OPEN, tick);
}

void main() {
    if (keepsData()) {
        fragColor = untouched();
        return;
    }
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    float tick = mod(worldTicks(), PERIOD);
    vec3 color = scene(texCoord).rgb;
    if (tick >= OPEN) {
        fragColor = vec4(color, 1.0);
        return;
    }
    float open = gap(tick);
    vec2 place = vec2((texCoord.x - 0.5) * 2.0, texCoord.y - 0.5);
    // Closed they meet a little below the middle, and open they are outside of the picture.
    float bend = 1.0 - place.x * place.x * 0.55;
    float upper = -0.06 + open * 0.86 * bend + 0.02 * open;
    float lower = -0.06 - open * 0.70 * bend;
    float inside = min(upper - place.y, place.y - lower);

    // Rows of small feathers that lie on top of each other.
    vec2 feather = vec2(place.x * aspect * 9.0, (place.y - (place.y > -0.06 ? upper : lower)) * 22.0);
    float row = floor(feather.y);
    feather.x += 0.5 * mod(row, 2.0);
    vec2 part = fract(feather) - vec2(0.5, 0.0);
    float scale = smoothstep(0.62, 0.2, length(part * vec2(1.0, 0.8)));
    vec3 lid = mix(vec3(0.010, 0.011, 0.018), vec3(0.060, 0.058, 0.085), scale * (0.5 + 0.5 * hash(vec2(floor(feather.x), row))));
    // The light of her eye shines on the edge until it is shut.
    lid += vec3(1.0, 0.45, 0.06) * exp(min(inside, 0.0) * 34.0) * 0.55 * smoothstep(0.0, 0.25, open);
    lid *= smoothstep(0.0, 0.12, open);

    color *= mix(0.15, 1.0, smoothstep(0.0, 0.28, inside)) * mix(0.5, 1.0, open);
    fragColor = vec4(mix(lid, color, step(0.0, inside)), 1.0);
}
