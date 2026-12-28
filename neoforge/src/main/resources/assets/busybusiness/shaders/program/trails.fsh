#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;

// How much of the picture before stays, how much it comes nearer meanwhile, and how far apart the colours are.
uniform float Keep;
uniform float Pull;
uniform float Split;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 c = texCoord - 0.5;
    vec2 off = Split * c;
    vec3 now = vec3(texture(DiffuseSampler, clamp(texCoord + off, 0.0, 1.0)).r, texture(DiffuseSampler, texCoord).g,
            texture(DiffuseSampler, clamp(texCoord - off, 0.0, 1.0)).b);
    vec3 was = texture(PrevSampler, 0.5 + c * (1.0 - Pull)).rgb;
    // What is left behind changes colour as it goes.
    was = mix(was, was.gbr, 0.05);
    // What was light stays longer than what was dark, so whatever moves draws a wake.
    vec3 wake = max(now, was - 0.004);
    fragColor = vec4(mix(now, mix(was, wake, 0.35), Keep), 1.0);
}
