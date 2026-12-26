// The two worlds of the twins. Needs MainSampler, globals.glsl and hecate:shader_data.glsl.

// The top rows of the frame carry data for the maps, which run last. Nothing may change or show them.
vec4 scene(vec2 uv) {
    float height = float(textureSize(MainSampler, 0).y);
    return texture(MainSampler, vec2(uv.x, min(uv.y, (height - float(LAST_ROW) - 1.5) / height)));
}

bool keepsData() {
    return isMapData(ivec2(gl_FragCoord.xy));
}

vec4 untouched() {
    return vec4(texelFetch(MainSampler, ivec2(gl_FragCoord.xy), 0).rgb, 1.0);
}

const vec3 TWINS_LUMA = vec3(0.2126, 0.7152, 0.0722);
const vec3 THREAD_RED = vec3(0.86, 0.06, 0.09);

// Ticks of the world. A day has 24000 of them, so everything that repeats has to divide that.
float worldTicks() {
    return GameTime * 24000.0;
}

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 cell = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(cell), hash(cell + vec2(1.0, 0.0)), f.x), mix(hash(cell + vec2(0.0, 1.0)), hash(cell + vec2(1.0, 1.0)), f.x), f.y);
}

// Small specks on a grid of cells that drift along y. x: how bright, always 0 to 1.
float specks(vec2 uv, float aspect, float cells, float speed, float size) {
    vec2 p = vec2(uv.x * aspect, uv.y) * cells;
    float column = floor(p.x);
    // Whole cells per day, or they would jump at dawn.
    float drift = GameTime * floor(24000.0 * speed * (0.6 + 0.8 * hash(vec2(column, 7.0))));
    p.y -= drift;
    vec2 cell = vec2(column, mod(floor(p.y), 64.0));
    float chance = hash(cell + 3.7);
    if (chance > 0.34) return 0.0;
    vec2 place = 0.25 + 0.5 * vec2(hash(cell + 11.0), hash(cell + 23.0));
    float away = length(fract(p) - place);
    return smoothstep(size, size * 0.35, away) * (0.4 + 0.6 * hash(cell + 41.0));
}

// Oren's world: candlelight, haze above the water, gold dust.
vec3 waking(vec2 uv) {
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    float ticks = worldTicks();
    float heat = smoothstep(0.75, 0.1, uv.y) * 0.0011;
    vec2 wobble = vec2(sin(uv.y * 70.0 + ticks * 6.2831853 / 50.0), cos(uv.x * 45.0 + ticks * 6.2831853 / 80.0)) * heat;
    vec3 color = scene(uv + wobble).rgb;
    vec3 glow = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float angle = float(i) * 0.7853982;
        vec3 around = scene(uv + vec2(cos(angle), sin(angle)) * vec2(1.0 / aspect, 1.0) * (i % 2 == 0 ? 0.006 : 0.013)).rgb;
        glow += max(around - 0.55, 0.0);
    }
    float light = dot(color, TWINS_LUMA);
    vec3 graded = mix(vec3(light), color, 1.08) * mix(vec3(0.84, 0.70, 0.62), vec3(1.10, 0.99, 0.80), smoothstep(0.0, 0.65, light));
    graded += glow * vec3(0.22, 0.15, 0.06);
    float edge = length((uv - 0.5) * vec2(1.1, 1.25)) * 2.0;
    graded *= mix(vec3(1.0), vec3(0.50, 0.33, 0.22), smoothstep(0.65, 1.6, edge));
    float dust = specks(uv, aspect, 9.0, 0.006, 0.035) + 0.7 * specks(uv + 0.37, aspect, 16.0, 0.01, 0.045);
    return graded + dust * vec3(1.0, 0.74, 0.32) * 0.5;
}

float inkLight(vec2 uv) {
    return sqrt(dot(scene(uv).rgb, TWINS_LUMA));
}

// Iva's world: washed out like thin ink, with dark outlines, and only red is left. Ash falls upwards.
vec3 hollow(vec2 uv) {
    vec2 size = vec2(textureSize(MainSampler, 0));
    float aspect = size.x / size.y;
    vec2 pixel = max(1.0, size.y / 720.0) / size;
    vec3 color = scene(uv).rgb;
    float light = inkLight(uv);

    float a = inkLight(uv + pixel * vec2(-1.0, -1.0)), b = inkLight(uv + pixel * vec2(1.0, -1.0));
    float c = inkLight(uv + pixel * vec2(-1.0, 1.0)), d = inkLight(uv + pixel * vec2(1.0, 1.0));
    float line = smoothstep(0.12, 0.46, length(vec2(b + d - a - c, c + d - a - b)));

    // No texture over the picture: it stays on the screen while the world moves, and tires the eyes.
    float tone = smoothstep(0.04, 0.72, light);
    float shade = tone - 0.10 * smoothstep(0.62, 0.30, tone);
    vec3 paper = vec3(0.88, 0.87, 0.84);
    vec3 drawn = mix(vec3(0.085, 0.09, 0.115), paper, clamp(shade, 0.0, 1.0));
    drawn = mix(drawn, vec3(0.045, 0.045, 0.06), line * 0.8);

    // Red stays, and everything that warns players is red.
    float strongest = max(color.r, max(color.g, color.b));
    float red = smoothstep(0.35, 0.75, (color.r - max(color.g, color.b)) / max(strongest, 0.02)) * smoothstep(0.08, 0.25, color.r);
    drawn = mix(drawn, THREAD_RED * (0.45 + 0.85 * color.r), red);

    float edge = length((uv - 0.5) * vec2(1.1, 1.25)) * 2.0;
    drawn = mix(drawn, vec3(0.80, 0.80, 0.80), smoothstep(0.8, 1.7, edge) * 0.6);
    float ash = specks(uv, aspect, 11.0, 0.022, 0.05) + specks(uv + 0.61, aspect, 21.0, 0.03, 0.06);
    return mix(drawn, vec3(0.20, 0.20, 0.23), clamp(ash, 0.0, 1.0) * 0.55);
}
