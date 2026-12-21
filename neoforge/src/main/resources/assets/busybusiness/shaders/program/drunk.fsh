#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;

// How much of the picture before stays, and how far apart the two pictures of the double sight are.
uniform float Keep;
uniform float Apart;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 off = vec2(Apart, Apart * 0.35);
    vec3 now = 0.5 * (texture(DiffuseSampler, clamp(texCoord + off, 0.0, 1.0)).rgb
            + texture(DiffuseSampler, clamp(texCoord - off, 0.0, 1.0)).rgb);
    fragColor = vec4(mix(now, texture(PrevSampler, texCoord).rgb, Keep), 1.0);
}
