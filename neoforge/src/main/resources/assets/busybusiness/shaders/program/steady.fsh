#version 150

uniform sampler2D DiffuseSampler;

uniform vec2 OutSize;
// How sharp all is, how concentrated, the beat of the heart, and how much the hands shake and where to.
uniform float Sharp;
uniform float Focus;
uniform float Heart;
uniform float Shake;
uniform float ShakeX;
uniform float ShakeY;

in vec2 texCoord;

out vec4 fragColor;

vec3 at(vec2 p) { return texture(DiffuseSampler, clamp(p, 0.0, 1.0)).rgb; }

void main() {
    vec2 px = 1.0 / OutSize;
    vec2 c = texCoord - 0.5;
    c.x *= OutSize.x / OutSize.y;
    float far = length(c);
    // Seen twice when the hands shake.
    vec2 off = vec2(ShakeX, ShakeY);
    vec3 here = Shake > 0.0 ? 0.5 * (at(texCoord + off) + at(texCoord - off)) : at(texCoord);

    // What is round it, near and not so near: with the first the edges come out, with the second the shapes.
    vec3 near = vec3(0.0), wide = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        float a = float(i) * 0.7853982;
        vec2 d = vec2(cos(a), sin(a));
        near += at(texCoord + d * px * 1.2);
        wide += at(texCoord + d * px * 9.0);
    }
    near /= 8.0;
    wide /= 8.0;
    float outside = smoothstep(0.2, 0.62, far) * Focus;
    float crisp = Sharp * (1.0 - outside);
    vec3 edge = clamp(here - near, -0.16, 0.16), shape = clamp(here - wide, -0.22, 0.22);
    vec3 now = here + crisp * (0.85 * edge + 0.3 * shape);

    // Concentrated, what is not looked at goes soft, grey and dark.
    if (outside > 0.0) {
        vec3 soft = vec3(0.0);
        for (int i = 0; i < 16; i++) {
            float r = sqrt((float(i) + 0.5) / 16.0), a = float(i) * 2.3999632;
            soft += at(texCoord + vec2(cos(a), sin(a)) * r * px * OutSize.y * 0.011 * outside);
        }
        now = mix(now, soft / 16.0, min(1.0, outside * 1.6));
    }
    float light = dot(now, vec3(0.299, 0.587, 0.114));
    now = mix(now, light * vec3(0.93, 1.0, 1.07), 0.55 * outside + 0.12 * Sharp);
    now *= 1.0 - outside * (0.38 + 0.1 * Heart);
    // A cold sweat: paler, and the edges close with each beat.
    now = mix(now, vec3(light) * vec3(0.96, 1.0, 0.97), 0.4 * Shake);
    now *= 1.0 - Shake * smoothstep(0.35, 0.95, far) * (0.3 + 0.35 * Heart);
    fragColor = vec4(clamp(now, 0.0, 1.0), 1.0);
}
