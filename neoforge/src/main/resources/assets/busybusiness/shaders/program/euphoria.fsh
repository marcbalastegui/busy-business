#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;

uniform float Time;
// How much of the picture before stays; red goes last, so what moves leaves colours behind.
uniform float Keep;
// How much the picture ripples, how much the heart swells it, how far apart its colours are, and how much of them is gone.
uniform float Wave;
uniform float Swell;
uniform float Split;
uniform float Grey;

in vec2 texCoord;

out vec4 fragColor;

vec3 at(vec2 p) { return texture(DiffuseSampler, clamp(p, 0.0, 1.0)).rgb; }

void main() {
    vec2 c = texCoord - 0.5;
    float far = dot(c, c) * 2.0;
    // Out from the middle, as if breathing; the edges stay where they are, so nothing is seen past them.
    vec2 p = 0.5 + c * (1.0 - Swell * (1.0 - 0.6 * far));
    float still = smoothstep(0.0, 0.08, min(min(texCoord.x, 1.0 - texCoord.x), min(texCoord.y, 1.0 - texCoord.y)));
    p += Wave * still * vec2(sin(texCoord.y * 11.0 + Time * 1.7) + 0.5 * sin(texCoord.y * 23.0 - Time * 2.3),
            sin(texCoord.x * 9.0 + Time * 1.3) + 0.5 * sin(texCoord.x * 19.0 + Time * 2.1));
    // The colours slide apart, more the further from the middle, and slowly turn round each other.
    vec2 turn = vec2(cos(Time * 0.6), sin(Time * 0.6)) * 0.35;
    vec2 off = Split * (c * 1.6 + turn);
    vec3 now = vec3(at(p + off).r, at(p).g, at(p - off).b);
    float light = dot(now, vec3(0.299, 0.587, 0.114));
    // Livelier while it lasts, and dead at the end.
    now = clamp(mix(now, mix(vec3(light), now, 1.35), 1.0 - Grey), 0.0, 1.0);
    now = mix(now, vec3(light * 0.72), Grey);
    vec3 stays = vec3(Keep, Keep * 0.88, Keep * 0.76);
    fragColor = vec4(mix(now, texture(PrevSampler, texCoord).rgb, stays), 1.0);
}
