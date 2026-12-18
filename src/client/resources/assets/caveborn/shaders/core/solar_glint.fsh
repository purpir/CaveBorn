#version 330

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec4 pattern = texture(Sampler0, texCoord0);
    float alpha = pattern.a * ColorModulator.a;
    if (alpha < 0.1) discard;

    float intensity = max(pattern.r, max(pattern.g, pattern.b));
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
        FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    vec3 yellow = vec3(1.0, 0.92, 0.08) * intensity * ColorModulator.rgb;
    fragColor = vec4(yellow * GlintAlpha * (1.0 - fog), alpha);
}
