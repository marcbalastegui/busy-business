#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;

// From the place seen from the eye to the screen, and back.
uniform mat4 Ahead;
uniform mat4 Back;
uniform vec2 OutSize;
// Where the eye is, so that what is drawn on the walls and the ground stays on them.
uniform vec3 Eye;
uniform float Clock;
// From 0 to 1.
uniform float Trip;

in vec2 texCoord;

out vec4 fragColor;

const float TAU = 6.2831853;

float hash(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
            mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

vec3 seen(vec2 uv, float depth) {
    vec4 p = Back * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

// Past the edge of the screen, the picture again in a mirror.
vec2 within(vec2 uv) { return 1.0 - abs(1.0 - mod(uv, 2.0)); }

vec2 onScreen(vec3 p, vec2 otherwise) {
    vec4 q = Ahead * vec4(p, 1.0);
    return q.w < 0.05 ? otherwise : within(q.xy / q.w * 0.5 + 0.5);
}

vec3 rainbow(float h) { return 0.5 + 0.5 * cos(TAU * (h + vec3(0.0, 0.33, 0.67))); }

vec3 turned(vec3 c, float angle) {
    vec3 k = vec3(0.57735);
    return c * cos(angle) + cross(k, c) * sin(angle) + k * dot(k, c) * (1.0 - cos(angle));
}

// A slice of a cake, mirrored all round.
vec2 slices(vec2 p, float n) {
    float a = atan(p.y, p.x), s = TAU / n;
    a = abs(mod(a, s) - s * 0.5);
    return length(p) * vec2(cos(a), sin(a));
}

// Lines within lines, always moving: lattices, cobwebs and petals by turns.
float filigree(vec2 p, float t) {
    float r = length(p);
    p = slices(p, 8.0);
    float lines = 0.0, weight = 1.0;
    for (int i = 0; i < 4; i++) {
        p = abs(p * 1.55) - vec2(0.62 + 0.10 * sin(t * 0.31), 0.30 + 0.10 * cos(t * 0.23));
        float turn = 0.55 + 0.12 * sin(t * 0.17);
        p = mat2(cos(turn), -sin(turn), sin(turn), cos(turn)) * p;
        lines += weight * smoothstep(0.075, 0.015, abs(length(p) - 0.45 - 0.12 * sin(t * 0.8 - r * 2.0)));
        weight *= 0.75;
    }
    return clamp(lines, 0.0, 1.4);
}

void main() {
    float t = Clock;
    // It comes in waves.
    float trip = Trip * (0.88 + 0.12 * sin(t * 0.5));

    // All of what one sees sways, as if under water. By direction, so that it does not turn with the head.
    vec3 ray = normalize(seen(texCoord, 1.0));
    vec3 s = ray * 2.3;
    vec3 sway = vec3(noise(s + t * 0.30), noise(s + 17.0 - t * 0.26), noise(s + 41.0 + t * 0.23)) - 0.5;
    s = ray * 6.5;
    sway += 0.35 * (vec3(noise(s - t * 0.5), noise(s + 23.0 + t * 0.45), noise(s + 57.0 - t * 0.4)) - 0.5);
    ray = normalize(ray + sway * 0.21 * trip * trip);
    vec2 uv = onScreen(ray * 10.0, texCoord);

    float depth = texture(DepthSampler, uv).r;
    float bright = smoothstep(0.3, 1.0, trip);
    vec3 colour;

    if (depth < 0.99999) {
        vec3 p = seen(uv, depth);
        float far = length(p);
        // Which way this face looks, from the places beside it.
        vec2 px = 1.0 / OutSize;
        vec3 r = seen(uv + vec2(px.x, 0), texture(DepthSampler, uv + vec2(px.x, 0)).r) - p;
        vec3 l = p - seen(uv - vec2(px.x, 0), texture(DepthSampler, uv - vec2(px.x, 0)).r);
        vec3 u = seen(uv + vec2(0, px.y), texture(DepthSampler, uv + vec2(0, px.y)).r) - p;
        vec3 d = p - seen(uv - vec2(0, px.y), texture(DepthSampler, uv - vec2(0, px.y)).r);
        vec3 n = abs(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(d, d) ? u : d));
        vec3 a = n.y >= n.x && n.y >= n.z || n.x > n.z ? (n.y >= n.x ? vec3(1, 0, 0) : vec3(0, 0, 1)) : vec3(1, 0, 0);
        vec3 b = n.y >= n.x && n.y >= n.z ? vec3(0, 0, 1) : vec3(0, 1, 0);
        vec3 w = p + Eye;
        vec2 q = vec2(dot(w, a), dot(w, b));

        // The surface breathes and flows.
        float near = min(1.0, far / 5.0);
        vec2 flow = vec2(noise(w * 0.8 + vec3(0, t * 0.45, 0)), noise(w * 0.8 + vec3(19, -t * 0.4, 7))) - 0.5;
        flow += 0.22 * sin(t * 1.4 + noise(w * 0.25) * 9.0) * vec2(sin(q.x * 1.3), sin(q.y * 1.3));
        flow *= 0.85 * trip * near;
        vec3 there = p + a * flow.x + b * flow.y;
        colour = texture(DiffuseSampler, onScreen(there, uv)).rgb;

        // And its own drawing is repeated in mirrors, here and there.
        const float CELL = 3.0;
        vec2 middle = (floor(q / CELL) + 0.5) * CELL;
        vec2 mirrored = middle + slices(q + flow - middle, 6.0) - q;
        float where = smoothstep(0.42, 0.62, noise(w * 0.16 + t * 0.07)) * smoothstep(0.35, 0.9, trip) * 0.75;
        colour = mix(colour, texture(DiffuseSampler, onScreen(p + a * mirrored.x + b * mirrored.y, uv)).rgb, where);

        // The colours come alive, and run over things.
        float drift = noise(w * 0.13 + vec3(0, t * 0.12, 0));
        float light = dot(colour, vec3(0.299, 0.587, 0.114));
        colour = max(turned(colour, (drift - 0.5) * 9.0 * trip * trip), 0.0);
        colour = max(mix(vec3(light), colour, 1.0 + 1.1 * trip), 0.0);

        // Even what was grey.
        vec3 tint = rainbow(drift * 2.2 + t * 0.05);
        colour = mix(colour, light * (0.35 + 1.3 * tint), 0.42 * trip * trip);

        // Lines on everything, as big as the wall or the ground they are on.
        const float WHEEL = 4.0;
        vec2 wheel = (fract(q / WHEEL) - 0.5) * 3.2 + flow * 0.5;
        float lines = filigree(wheel, t) * bright * (1.0 - smoothstep(20.0, 60.0, far));
        colour += lines * rainbow(drift * 1.6 + length(wheel) * 0.3 - t * 0.12) * (0.24 + 0.95 * light);

        // A halo round whatever stands out.
        float edge = 0.0;
        for (int i = 0; i < 8; i++) {
            float o = TAU * float(i) / 8.0;
            vec2 at = uv + vec2(cos(o), sin(o)) * px * OutSize.y * 0.007;
            edge = max(edge, (far - length(seen(at, texture(DepthSampler, at).r))) / far);
        }
        colour += smoothstep(0.12, 0.5, edge) * trip * 0.55 * rainbow(t * 0.2 + uv.y * 2.0);
    } else {
        // The sky: a wheel over one's head, which goes in and in.
        colour = texture(DiffuseSampler, uv).rgb;
        float light = dot(colour, vec3(0.299, 0.587, 0.114));
        colour = max(mix(vec3(light), turned(colour, (noise(ray * 2.0 + t * 0.15) - 0.5) * 7.0 * trip * trip), 1.0 + 0.6 * trip), 0.0);
        float up = max(ray.y, 0.0) + 0.12;
        float round = atan(ray.z, ray.x), in_ = log(length(ray.xz) / up + 0.03);
        // Spirals and tunnels are but straight lines and lattices, seen so.
        vec2 grid = vec2(round * 12.0 / TAU + in_ * 1.2, in_ * 1.9 - t * 0.28);
        vec2 cell = abs(fract(grid) - 0.5);
        float web = smoothstep(0.07, 0.01, abs(cell.x + cell.y - 0.5 - 0.12 * sin(t * 0.7))) + 0.7 * smoothstep(0.06, 0.01, abs(length(cell) - 0.24 - 0.08 * sin(t + in_ * 3.0)));
        float wave = 0.5 + 0.5 * sin(TAU * (round * 6.0 / TAU - in_ * 0.8 + t * 0.1));
        vec3 hue = rainbow(in_ * 0.35 + t * 0.09 + wave * 0.25);
        float high = smoothstep(-0.02, 0.25, ray.y) * bright;
        colour = mix(colour, colour * (0.55 + 0.9 * hue), high * 0.75);
        colour += web * hue * high * (0.18 + 0.5 * light);
    }
    fragColor = vec4(clamp(mix(texture(DiffuseSampler, texCoord).rgb, colour, smoothstep(0.0, 0.08, Trip)), 0.0, 1.0), 1.0);
}
