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
in vec3 vCoord;
in vec3 vN;
in vec3 vV;

uniform vec4 Params; // x = tempo, y = modo, z = fade, w = extra

out vec4 fragColor;

void main() {
    float t = Params.x;
    int mode = int(Params.y + 0.5);
    float fade = Params.z;
    float len = Params.w;
    float d = abs(vCoord.x);
    float along = vCoord.y;
    float flow = fbm(vec3(along * len * 0.35 - t * 5.0, vCoord.x * 2.0, t));
    float core = exp(-d * d * 22.0);
    float glow = exp(-d * d * 3.5);
    float ends = sst(0.0, 0.04, along) * sst(1.0, 0.94, along);
    vec3 col;
    float a;
    if (mode == 1) {
        // raio eletrico
        float zig = abs(vCoord.x + (fbm(vec3(along * len * 0.8, t * 12.0, 1.0)) - 0.5) * 1.2);
        float bolt = exp(-zig * zig * 60.0);
        col = mix(vColor.rgb, vec3(1.0), bolt);
        a = bolt + glow * 0.15;
    } else if (mode == 2) {
        // feixe escuro
        col = mix(vColor.rgb * 0.5, vec3(0.9, 0.6, 1.0), core);
        a = glow * 0.6 * (0.6 + flow) + core;
    } else if (mode == 4) {
        // ponte de filamentos finos (ampulheta) entre dois buracos negros
        float pinch = abs(along - 0.5) * 2.0;
        float width = 0.12 + 0.75 * pinch * pinch;
        float s = 0.0;
        for (int k = 0; k < 7; k++) {
            float fk = float(k);
            float xk = sin(along * (9.0 + fk) + t * (1.2 + 0.3 * fk) + fk * 1.7) * width;
            s += exp(-pow((vCoord.x - xk) * 26.0, 2.0));
        }
        col = mix(vColor.rgb, vec3(1.0), 0.6);
        a = clamp(s * 0.55, 0.0, 1.0) + glow * 0.12;
    } else if (mode == 3) {
        // rastro de fogo do meteoro: cauda que some, chamas e brasas
        float tail = pow(1.0 - along, 1.6);
        float fire = fbm(vec3(vCoord.x * 3.0, along * len * 0.5 - t * 8.0, 1.0));
        float embers = step(0.975, hash31(vec3(floor(vec2(vCoord.x * 14.0, along * len * 1.2 - t * 18.0)), 4.0))) * (1.0 - along);
        col = mix(vColor.rgb, vec3(1.0, 0.95, 0.8), core + 0.2);
        a = (core * 1.1 + glow * (0.35 + 0.8 * fire)) * tail + embers * 1.4;
    } else if (mode == 5) {
        // laser: nucleo branco finissimo, bainha de borda dura, fitas helicoidais e tremulacao
        float flick = 0.85 + 0.15 * sin(t * 70.0 + along * len * 0.5);
        float wob = vnoise(vec3(along * len * 0.25 - t * 9.0, 0.0, 1.0)) - 0.5;
        float dx = vCoord.x - wob * 0.18;
        float lcore = exp(-dx * dx * 260.0);
        float sheath = sst(0.34, 0.26, abs(dx)) * (0.55 + 0.45 * flow);
        float ph = along * len * 0.9 - t * 16.0;
        float h1 = sin(ph) * 0.46;
        float h2 = sin(ph + 3.14159) * 0.46;
        float strand = exp(-pow((vCoord.x - h1) * 22.0, 2.0)) + exp(-pow((vCoord.x - h2) * 22.0, 2.0));
        float halo = exp(-d * d * 5.0) * 0.28;
        col = mix(vColor.rgb, vec3(1.0), lcore) + vColor.rgb * strand * 0.8;
        a = (lcore * 1.3 + sheath * 0.75 + strand * 0.6 + halo) * flick;
    } else if (mode == 6) {
        // pilar de luz vindo do ceu: faixas verticais, nucleo fino e particulas caindo
        float streak = fbm(vec3(vCoord.x * 7.0, along * len * 0.08 + t * 2.5, 0.5));
        float pcore = exp(-d * d * 60.0);
        float pedge = sst(0.95, 0.55, d);
        float motes = step(0.985, hash31(vec3(floor(vec2(vCoord.x * 18.0, along * len * 0.7 + t * 14.0)), 2.0))) * sst(1.0, 0.2, d);
        col = mix(vColor.rgb, vec3(1.0), pcore * 0.8 + streak * 0.2);
        a = (pcore * 1.2 + pedge * (0.15 + 0.7 * streak) + motes * 1.5) * (0.4 + 0.6 * along);
    } else {
        col = mix(vColor.rgb, vec3(1.0), core * 0.9 + flow * 0.1);
        a = glow * 0.55 * (0.6 + 0.8 * flow) + core;
    }
    fragColor = vec4(col, clamp(a * ends * fade, 0.0, 1.0));
}
