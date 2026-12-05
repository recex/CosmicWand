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

vec3 hash33(vec3 p) {
    p = vec3(dot(p, vec3(127.1, 311.7, 74.7)), dot(p, vec3(269.5, 183.3, 246.1)), dot(p, vec3(113.5, 271.9, 124.6)));
    return fract(sin(p) * 43758.5453);
}

// devolve as 3 menores distancias (F1, F2, F3) de um voronoi 3D
vec3 voronoi(vec3 x) {
    vec3 p = floor(x);
    vec3 f = fract(x);
    float d1 = 8.0;
    float d2 = 8.0;
    float d3 = 8.0;
    for (int k = -1; k <= 1; k++) {
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                vec3 b = vec3(float(i), float(j), float(k));
                vec3 r = b + hash33(p + b) - f;
                float d = dot(r, r);
                if (d < d1) { d3 = d2; d2 = d1; d1 = d; }
                else if (d < d2) { d3 = d2; d2 = d; }
                else if (d < d3) { d3 = d; }
            }
        }
    }
    return sqrt(vec3(d1, d2, d3));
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
    float life = Params.w;
    vec3 n = normalize(vCoord);
    float ndv = clamp(dot(normalize(vN), normalize(vV)), 0.0, 1.0);
    float rim = pow(1.0 - ndv, 2.2);
    vec3 base = vColor.rgb;
    vec3 col = vec3(0.0);
    float a = 0.0;
    vec3 sp = n * 2.5;

    if (mode == 0) {
        // estrela: granulacao convectiva, manchas solares e escurecimento de borda
        vec3 v = voronoi(sp * 1.6 + vec3(t * 0.12, 0.0, 0.0));
        float gran = sst(0.75, 0.15, v.x);
        float lanes = sst(0.0, 0.12, v.y - v.x);
        float spots = sst(0.58, 0.68, fbm(sp * 0.7 + 3.0));
        float limb = pow(ndv, 0.5);
        col = mix(base * 0.7, vec3(1.0, 0.97, 0.85), gran * 0.75) * (0.55 + 0.45 * lanes);
        col *= (0.45 + 0.9 * limb) * (1.0 - 0.55 * spots);
        col += base * pow(1.0 - ndv, 3.0) * 0.8;
        a = 1.0;
    } else if (mode == 1) {
        // nebulosa: nuvem macia colorida
        float f = fbm(sp * 0.9 + t * 0.1);
        float g = fbm(sp * 1.7 - t * 0.12 + 3.3);
        col = mix(base, base.bgr + vec3(0.1), g) * (0.6 + f);
        a = sst(0.30, 0.85, f) * (0.35 + 0.5 * ndv) + rim * 0.15;
    } else if (mode == 2) {
        // sombra do buraco negro: preto opaco com borda suave
        col = vec3(0.0);
        a = sst(0.0, 0.12, ndv);
    } else if (mode == 3) {
        // omniverso: arco-iris cosmico com estrelas
        float f = fbm(sp + t * 0.3);
        float h = fract(f * 1.5 + rim * 0.4 + t * 0.15);
        col = hsv2rgb(vec3(h, 0.85, 1.0));
        float stars = step(0.985, hash31(floor(n * 40.0 + t)));
        col += vec3(stars);
        a = 0.55 + 0.45 * f + rim * 0.5;
    } else if (mode == 4) {
        // luz: sol branco quente com granulacao suave
        vec3 v = voronoi(sp * 1.2 + vec3(t * 0.2, 0.0, 0.0));
        float f = sst(0.8, 0.1, v.x);
        col = mix(base, vec3(1.0), 0.55 + 0.45 * f) * (0.8 + 0.6 * pow(ndv, 0.4));
        a = 1.0;
    } else if (mode == 5) {
        // rocha derretida (meteoro)
        float f = fbm(sp * 2.0);
        float crack = sst(0.07, 0.0, abs(f - 0.5));
        vec3 rock = vec3(0.12, 0.09, 0.08) * (0.6 + f);
        col = mix(rock, base * 2.0, crack) + base * rim * 1.2;
        a = 1.0;
    } else if (mode == 6) {
        // cupula: paineis escuros entre as rachadas (voronoi)
        vec3 v = voronoi(n * 3.4 + 7.0);
        float edge = v.y - v.x;
        float panel = sst(0.015, 0.085, edge);
        col = vec3(0.015, 0.025, 0.045) + base * 0.06 * rim;
        col += vec3(0.03, 0.05, 0.07) * sst(0.1, 0.35, edge) * fbm(n * 9.0);
        a = panel * 0.92 + rim * 0.2;
    } else if (mode == 7) {
        // cupula: luz saindo das rachaduras, que se abrem com o tempo de vida
        vec3 v = voronoi(n * 3.4 + 7.0);
        float edge = v.y - v.x;
        float w = mix(0.012, 0.10, clamp(life * 1.6, 0.0, 1.0));
        float crack = sst(w, 0.0, edge);
        float glow = sst(w * 6.0, 0.0, edge) * 0.4;
        float junc = sst(0.09, 0.0, v.z - v.x);
        float pulse = 0.75 + 0.25 * sin(t * 5.0 + hash31(floor(n * 3.4 + 7.0)) * 20.0);
        col = mix(base, vec3(0.92, 1.0, 1.0), crack) * (crack * 1.8 + glow) + vec3(junc) * base * 1.5;
        a = clamp(crack + glow + junc * 0.8, 0.0, 1.0) * pulse;
    } else if (mode == 8) {
        // casca de remanescente de supernova: bolha de filamentos brilhando na borda
        float ridge = 1.0 - abs(2.0 * fbm(n * 4.0 + vec3(t * 0.25)) - 1.0);
        float fil = pow(ridge, 3.0);
        float edge = pow(1.0 - ndv, 1.2);
        col = mix(base, vec3(1.0, 0.95, 0.85), fil * 0.6) * (0.5 + 1.5 * fil);
        a = (edge * 0.9 + 0.08) * (0.25 + 1.3 * fil);
    } else {
        // halo: so a borda brilha
        col = base * (0.6 + rim);
        a = pow(1.0 - ndv, 1.6) * 0.8;
    }
    fragColor = vec4(col, clamp(a, 0.0, 1.0) * fade * vColor.a);
}
