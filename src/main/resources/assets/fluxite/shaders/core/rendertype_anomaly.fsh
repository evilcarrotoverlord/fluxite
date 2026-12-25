#version 150

uniform vec4 ColorModulator;
uniform float GameTime;

in vec4 surface;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

void main() {
    vec3 d = surface.rgb * 2.0 - 1.0;
    float t = GameTime * 1200.0; // seconds

    vec3 warp = vec3(noise(d * 2.0 + t * 0.5),
                     noise(d * 2.0 + vec3(7.1) - t * 0.4),
                     noise(d * 2.0 + vec3(3.3) + t * 0.3));
    float n = noise(d * 3.5 + warp * 3.0);
    float veins = pow(1.0 - abs(n * 2.0 - 1.0), 7.0);
    float pockets = smoothstep(0.55, 0.85, noise(d * 5.0 - warp * 2.0 + t * 0.6));

    vec3 color = mix(vec3(0.01, 0.0, 0.04), vec3(0.18, 0.02, 0.32), noise(d * 2.5 - t * 0.35));
    color = mix(color, vec3(0.85, 0.1, 0.9), pockets * 0.7);
    color += vec3(0.2, 0.95, 1.0) * veins;
    // Blocky tears that jump around, as if the thing is not rendering properly.
    float tear = step(0.86, noise(floor(d * 6.0) * 1.7 + floor(t * 7.0) * 3.1));
    color = mix(color, color.brg * 1.6 + vec3(0.0, 0.15, 0.2), tear);

    float alpha = 1.0;
    if (surface.a < 0.9) {
        // Outer haze: only the veins and tears show.
        alpha = clamp(veins * 0.7 + tear * 0.35 + 0.04, 0.0, 1.0) * surface.a * 2.0;
        color = mix(vec3(0.5, 0.1, 0.9), vec3(0.3, 0.95, 1.0), veins);
    }
    fragColor = vec4(color, alpha) * ColorModulator;
}
