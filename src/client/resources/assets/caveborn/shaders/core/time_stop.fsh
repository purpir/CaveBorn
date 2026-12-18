#version 330

uniform sampler2D Scene;
uniform sampler2D Depth;
layout(std140) uniform TimeStopData {
    mat4 InverseViewProjection;
    vec4 Sphere;
    vec4 Effect; // seconds, crossing pulse, burst progress, accessibility scale
};

in vec2 texCoord;
out vec4 fragColor;

const vec3 gold = vec3(1.0, .66, .21);
const vec3 ice = vec3(.24, .88, 1.0);

float line(float d, float width) {
    return 1.0 - smoothstep(width, width + max(.001, fwidth(d)), abs(d));
}

void main() {
    vec2 p = texCoord * 2.0 - 1.0;
    float depth = texture(Depth, texCoord).r;
    vec4 point = InverseViewProjection * vec4(p, depth * 2.0 - 1.0, 1.0);
    vec3 ray = normalize(point.xyz);
    float sceneDist = length(point.xyz) / max(point.w, .000001);
    float t = Effect.x;
    float burst = Effect.z;
    vec3 center = Sphere.xyz;
    float radius = Sphere.w + burst * 3.5;

    // Clip the segment in stopped time against opaque geometry, including from inside.
    float along = dot(center, ray);
    float gap = dot(center, center) - radius * radius;
    float disc = along * along - gap;
    float halfChord = sqrt(max(disc, 0.0));
    float nearHit = along - halfChord;
    float farHit = along + halfChord;
    float span = min(sceneDist, farHit) - max(nearHit, 0.0);
    float volume = smoothstep(0.0, 1.1, span);
    float shellDist = gap < 0.0 ? farHit : nearHit;
    float shell = volume * smoothstep(-.04, .06, sceneDist - shellDist);
    float rim = pow(1.0 - clamp(halfChord / radius, 0.0, 1.0), 2.6);
    vec3 n = (ray * shellDist - center) / radius;
    float fade = 1.0 - smoothstep(.08, 1.0, burst);
    float shock = sin(burst * 3.141593);
    float edge = 1.0 - (1.0 - p.x*p.x) * (1.0 - p.y*p.y);
    float pulse = Effect.y * Effect.y * edge;

    // A refracting shell and a separate, screen-wide impact when crossing it.
    vec2 waves = sin(n.xy * 18.0 + n.z * 11.0 + vec2(2.4, -1.7) * t);
    vec2 warp = shell * ((.012 + .06 * rim) * waves - .036 * p * rim);
    warp += volume * (.006 * sin(p.yx * 9.0 + t) - p * edge * .023);
    warp += pulse * (-.29 * p + .105 * vec2(-p.y, p.x) + .061 * sin(p.yx * 21.0 + t * 28.0));
    warp += volume * shock * (.085 * waves - p * .07);
    warp *= fade * Effect.w;
    vec2 uv = clamp(texCoord + warp, .001, .999);
    vec2 split = (.028 * pulse + .008 * shell * rim + .014 * shock * volume) * p * Effect.w * fade;
    vec3 color = vec3(texture(Scene, clamp(uv + split, .001, .999)).r,
                      texture(Scene, uv).g, texture(Scene, clamp(uv - split, .001, .999)).b);

    // Sixty gold divisions on the equator and two tilted rings of light.
    float angle = atan(n.z, n.x + .000001);
    float dial = angle * 9.549297;
    float major = 1.0 - step(.5, abs(mod(dial + 2.5, 5.0) - 2.5));
    float width = .04 + .055 * major;
    float ticks = (1.0 - smoothstep(width, width + fwidth(dial) + .001, abs(fract(dial + .5) - .5)))
        * (1.0 - smoothstep(.025 + .052 * major, .028 + .052 * major, abs(n.y)))
        * (1.0 - smoothstep(.25, .6, fwidth(dial)));
    float band = dot(n, vec3(.43, .81, .398));
    float arc = dot(n, vec3(-.57, .78, .255));
    float rings = line(band, .002) + line(arc, .0015) + .45 * line(n.y, .002);
    float motes = pow(max(0.0, sin(53.0 * n.x + 37.0 * n.z) * cos(61.0 * n.y - t)), 22.0);
    float gleam = .5 + .5 * cos(angle * 3.0 - t * 1.6);
    float luminance = dot(color, vec3(.2126, .7152, .0722));
    color = mix(color, vec3(.62, .83, 1.06) * luminance + vec3(.012, .032, .065), volume * fade * .67);
    color += fade * shell * (gold * (ticks + rings * (.25 + gleam) + motes * (.3 + shock))
        + mix(ice, gold, gleam) * (rim * 1.65 + .16 * shock + .055));
    color += fade * (pulse * ice * .31 + volume * shock * gold * .18);
    fragColor = vec4(color, 1.0);
}
