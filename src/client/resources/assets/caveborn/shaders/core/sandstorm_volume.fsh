#version 330

uniform sampler2D Depth;
uniform sampler2D Terrain;

layout(std140) uniform Storm {
    mat4 InverseViewProjection;
    vec4 Eye;    // position relative to the terrain atlas, extinction per block
    vec4 Flow;   // wind-relative world XZ, daylight
    vec4 Bounds; // vertical extent relative to the camera
};

in vec2 texCoord;
out vec4 fragColor;

vec2 texel(vec2 p) {
    return p / vec2(textureSize(Terrain, 0));
}

float noiseAt(vec3 p) {
    vec3 f = fract(p);
    f = f*f*(3.0 - 2.0*f);
    vec2 uv = mod(floor(p.xy) + floor(p.z) * vec2(37.0, 17.0), 128.0) + f.xy;
    vec2 slices = textureLod(Terrain, texel(vec2(0.5, 80.5) + uv), 0.0).rg;
    return mix(slices.r, slices.g, f.z);
}

vec4 fieldAt(vec2 p) {
    float edge = max(abs(p.x), abs(p.y));
    // Four-block samples taken at integer block centres, one half-block off the coarse grid.
    vec4 farField = textureLod(Terrain, texel(vec2(104.0, 40.0) + (p - 0.5) * 0.25), 0.0);
    if (edge >= 30.0) return farField;
    vec4 nearField = textureLod(Terrain, texel(vec2(32.0) + p), 0.0);
    return mix(nearField, farField, smoothstep(18.0, 30.0, edge));
}

void main() {
    float depth = texture(Depth, texCoord).r;
    vec4 hit = InverseViewProjection * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 ray = normalize(hit.xyz);
    float start = 0.25;
    float end = min(148.0, length(hit.xyz) / max(hit.w, 0.000001));
    // Clip to the atmospheric layer before marching, especially for views from above.
    if (abs(ray.y) > 0.00001) {
        vec2 span = Bounds.xy / ray.y;
        start = max(start, min(span.x, span.y));
        end = min(end, max(span.x, span.y));
    }
    if (end <= start) discard;

    vec3 color = vec3(0.0);
    float transmission = 1.0;
    float t = start;
    for (int i = 0; i < 56 && t < end && transmission > 0.012; i++) {
        float stepSize = min(end - t, min(3.75, 0.65 + t * 0.065));
        vec3 offset = ray * (t + stepSize * 0.5);
        t += stepSize;
        vec4 field = fieldAt(Eye.xz + offset.xz);
        float coverage = field.b + field.a;
        float altitude = Eye.y + offset.y - dot(field.rg, vec2(255.0, 65280.0));
        if (coverage < 0.001 || altitude < -1.5 || altitude > 35.0) continue;

        // Wind translates a continuous 3D density field across the terrain.
        vec2 p = Flow.xy + offset.xz;
        float y = Eye.y + offset.y;
        float billow = noiseAt(vec3(p / 16.0, y / 12.0));
        float curl = noiseAt(vec3(p / 8.0, y / 6.0) + billow * 1.7);
        float ripple = noiseAt(vec3(p / 4.0, y / 4.0) + curl);
        float gust = 0.55 * billow + 0.30 * curl + 0.15 * ripple;
        float ceiling = 10.0 + 25.0 * gust;
        float density = (1.0 - smoothstep(1.0, ceiling, altitude)) * (0.18 + 1.64 * gust);
        density *= smoothstep(-min(1.5, 0.04 * t), 0.65, altitude);
        density *= coverage * (1.0 - smoothstep(94.0, 145.0, length(offset)));
        float scatter = 1.0 - exp(-Eye.w * stepSize * density);
        vec3 sand = mix(vec3(0.90, 0.73, 0.48), vec3(0.90, 0.49, 0.26), field.a / coverage);
        color += transmission * scatter * sand * (0.69 + 0.44 * gust + 0.13 * curl);
        transmission *= 1.0 - scatter;
    }
    float alpha = 1.0 - transmission;
    if (alpha < 0.002) discard;
    fragColor = vec4(color * Flow.z / alpha, alpha);
}
