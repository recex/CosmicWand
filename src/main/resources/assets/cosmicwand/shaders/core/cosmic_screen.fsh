#version 150

// smoothstep seguro (funciona com bordas invertidas, que o GLSL deixa indefinido)
float sst(float e0, float e1, float x) {
    float t = clamp((x - e0) / (e1 - e0), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

float hash31(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float vnoise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash31(i + vec3(0.0, 0.0, 0.0)), hash31(i + vec3(1.0, 0.0, 0.0)), f.x),
                   mix(hash31(i + vec3(0.0, 1.0, 0.0)), hash31(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
               mix(mix(hash31(i + vec3(0.0, 0.0, 1.0)), hash31(i + vec3(1.0, 0.0, 1.0)), f.x),
                   mix(hash31(i + vec3(0.0, 1.0, 1.0)), hash31(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float a = 0.5;
    float s = 0.0;
    for (int i = 0; i < 5; i++) {
        s += a * vnoise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return s;
}

vec3 hsv2rgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(1.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}

in vec4 vColor;

uniform vec4 Params; // x = tempo, y = modo, z = intensidade
uniform vec2 ScreenSize;

out vec4 fragColor;

void main() {
    float t = Params.x;
    int mode = int(Params.y + 0.5);
    float inten = Params.z;
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    vec2 c = uv - 0.5;
    c.x *= ScreenSize.x / ScreenSize.y;
    float r = length(c);
    float ang = atan(c.y, c.x);
    vec3 col;
    float a;
    if (mode == 0) {
        // clarao de luz com raios
        float rays = fbm(vec3(cos(ang) * 3.0, sin(ang) * 3.0, t * 1.5));
        float burst = sst(1.1, 0.0, r);
        col = mix(vColor.rgb, vec3(1.0), burst);
        a = (burst * 0.55 + rays * 0.35 * burst) * inten;
    } else if (mode == 1) {
        // escuridao com vinheta e ruido
        float n = fbm(vec3(c * 4.0, t * 0.5));
        col = vec3(0.0);
        a = (sst(0.15, 0.85, r) * 0.9 + n * 0.12) * inten;
    } else {
        // arco-iris cosmico
        float h = fract(r * 1.6 - t * 0.35 + fbm(vec3(c * 3.0, t * 0.4)) * 0.6);
        col = hsv2rgb(vec3(h, 0.8, 1.0));
        a = (sst(0.2, 0.95, r) * 0.55 + 0.08) * inten;
    }
    fragColor = vec4(col, clamp(a, 0.0, 1.0));
}
