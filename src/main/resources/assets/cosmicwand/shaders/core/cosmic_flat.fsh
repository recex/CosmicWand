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

uniform vec4 Tint;
uniform vec4 Params; // x = tempo, y = modo, z = fade, w = extra

out vec4 fragColor;

float starfield(vec2 q, float scale, float thr, float time) {
    vec2 g = floor(q * scale);
    float h = hash31(vec3(g, 5.0));
    vec2 fr = fract(q * scale) - 0.5;
    float d = length(fr);
    float tw = 0.6 + 0.4 * sin(time * (2.0 + h * 5.0) + h * 30.0);
    return step(thr, h) * exp(-d * d * 55.0) * tw;
}

void main() {
    float t = Params.x;
    int mode = int(Params.y + 0.5);
    float fade = Params.z;
    float prog = Params.w;
    vec2 p = vCoord.xy;
    vec3 base = vColor.rgb * Tint.rgb;
    vec3 col = base;
    float a = 0.0;

    if (mode == 0) {
        // onda de choque
        float r = length(p);
        float ang = atan(p.y, p.x);
        float rr = r + (fbm(vec3(cos(ang) * 2.0, sin(ang) * 2.0, t * 0.5)) - 0.5) * 0.06;
        float ring = exp(-pow((rr - prog) * 16.0, 2.0));
        float inner = sst(prog, 0.0, r) * 0.12;
        col = mix(base, vec3(1.0), ring * 0.7);
        a = (ring + inner) * (1.0 - prog * 0.8) * step(r, 1.0);
    } else if (mode == 2) {
        // disco de acrecao em filamentos finos; so a metade voltada para a camera (prog = angulo da camera)
        float r = length(p);
        float ang = atan(p.y, p.x);
        float band = sst(0.28, 0.33, r) * sst(1.0, 0.5, r);
        float angr = ang - t * 1.5 / (r + 0.25);
        float rot = fbm(vec3(cos(angr) * 1.6, sin(angr) * 1.6, r * 30.0));
        float dop = 0.55 + 0.45 * cos(ang - 0.6);
        float hot = sst(0.9, 0.3, r);
        float nearHalf = sst(-0.08, 0.08, cos(ang - prog));
        col = mix(base, vec3(1.0, 0.93, 0.8), hot * hot) * (0.3 + 1.5 * rot) * dop;
        a = band * (0.25 + 0.9 * rot) * dop * nearHalf * step(r, 1.0);
    } else if (mode == 3) {
        // borda do portal: anel fino com centelhas girando
        float r = length(p);
        float ang = atan(p.y, p.x);
        float ring = exp(-pow((r - 0.93) * 28.0, 2.0));
        float seg = pow(0.5 + 0.5 * cos(ang * 9.0 - t * 5.0), 6.0);
        float outer = exp(-pow((r - 0.93) * 6.0, 2.0)) * 0.2;
        col = mix(base, vec3(1.0), ring * 0.8);
        a = (ring * (0.6 + 0.9 * seg) + outer) * step(r, 1.0);
    } else if (mode == 4) {
        // borda do corte dimensional: linha irregular e brilhante com centelhas
        float dd = length(p - vec2(0.0, -1.1)) - 1.7;
        float jag = (fbm(vec3(p * 6.0, t * 0.5)) - 0.5) * 0.12;
        float w = 0.17 * (1.0 - p.x * p.x);
        float edge = exp(-pow((abs(dd + jag) - w) * 55.0, 2.0)) * sst(1.0, 0.5, abs(p.x));
        float sparks = step(0.97, hash31(vec3(floor(p * 45.0), floor(t * 10.0)))) * sst(0.3, 0.0, abs(abs(dd + jag) - w));
        col = mix(base, vec3(1.0), edge * 0.85);
        a = edge + sparks;
    } else if (mode == 5) {
        // fenda dimensional (x em -1..1, y em 0..1)
        float x = p.x + (fbm(vec3(0.0, p.y * 5.0, t * 2.0)) - 0.5) * 0.7 * (0.3 + p.y);
        float core = exp(-x * x * 90.0);
        float glow = exp(-x * x * 8.0);
        float stars = step(0.96, hash31(vec3(floor(vec2(p.x * 25.0, p.y * 70.0)), floor(t * 3.0)))) * glow;
        col = mix(base, vec3(1.0), core) + vec3(stars);
        a = (core + glow * 0.35 + stars) * sst(0.0, 0.05, p.y);
    } else if (mode == 6) {
        // grade (x = volta 0..1, y = altura 0..1)
        float fu = fract(p.x * 12.0);
        float fv = fract(p.y * 6.0);
        float lineU = sst(0.04, 0.0, min(fu, 1.0 - fu));
        float lineV = sst(0.04, 0.0, min(fv, 1.0 - fv));
        float pulse = 0.5 + 0.5 * sin(p.y * 20.0 - t * 6.0);
        col = mix(base, vec3(1.0), pulse * 0.6);
        a = max(lineU, lineV) * 0.9 + 0.06;
    } else if (mode == 7) {
        // pena: raquis central, barbas finas, bordas duras e base branca virando cor na ponta
        float w = 0.9 - 0.45 * p.y;
        float inside = sst(w, w - 0.12, abs(p.x)) * sst(1.0, 0.9, p.y);
        float rachis = exp(-p.x * p.x * 700.0);
        float barbs = 0.55 + 0.45 * sin((abs(p.x) * 26.0 + p.y * 10.0) * 3.0);
        col = mix(vec3(1.0), base, sst(0.0, 0.9, p.y)) * (0.55 + 0.6 * barbs) + vec3(rachis);
        a = inside * (0.35 + 0.55 * barbs) + rachis * inside * 0.9;
        a *= 0.65 + 0.35 * sin(t * 3.0 + p.y * 6.0 + p.x);
    } else if (mode == 8) {
        // estrela com espigoes de difracao e rastro anamorfico
        float d = length(p);
        float ang = atan(p.y, p.x);
        float spikes = pow(abs(cos(ang * 2.0)), 40.0) * exp(-d * 3.2);
        float diag = pow(abs(cos(ang * 2.0 + 1.5708)), 40.0) * exp(-d * 4.5) * 0.35;
        float streak = exp(-abs(p.y) * 28.0) * exp(-abs(p.x) * 2.2) * 0.5;
        float glow = exp(-d * d * 14.0);
        col = mix(base, vec3(1.0), glow);
        a = (glow * 0.9 + spikes + diag + streak) * step(max(abs(p.x), abs(p.y)), 1.0);
    } else if (mode == 10) {
        // lente gravitacional: anel de fotons e arcos do disco curvado (billboard; sombra em 1/3.4 do quad)
        vec2 q = p / 0.2941;
        float r = length(q);
        float ang = atan(q.y, q.x);
        float fil = fbm(vec3(cos(ang) * 1.8, sin(ang) * 1.8, r * 22.0 - t * 0.2));
        float ring = exp(-pow((r - 1.03) * 16.0, 2.0)) * step(0.97, r);
        float up = sst(-0.1, 0.5, q.y);
        float dn = sst(0.1, -0.5, q.y);
        float arcU = up * sst(1.0, 1.08, r) * sst(2.0, 1.1, r);
        float arcD = dn * sst(1.0, 1.05, r) * sst(1.35, 1.05, r);
        float body = (arcU + 0.6 * arcD) * (0.3 + 1.4 * fil);
        float dop = 0.55 + 0.45 * cos(ang - 0.6);
        float hot = sst(2.0, 1.0, r);
        float halo = exp(-(r - 1.0) * 1.6) * 0.25 * step(1.0, r);
        col = mix(base, vec3(1.0, 0.93, 0.8), hot * hot);
        a = (ring * 1.2 + body * dop + halo) * sst(3.4, 2.4, r);
    } else if (mode == 11) {
        // grade do espaco-tempo (poco gravitacional); coordenada = (x, z) do funil
        float r = length(p);
        float ang = atan(p.y, p.x);
        float rl = pow(r, 0.62) * 16.0;
        float lr = sst(0.06, 0.0, min(fract(rl), 1.0 - fract(rl)));
        float sa = ang / 6.2831853 * 48.0;
        float ls = sst(0.07, 0.0, min(fract(sa), 1.0 - fract(sa)));
        float lines = max(lr, ls * sst(0.03, 0.16, r));
        float glow = exp(-r * 3.0);
        col = mix(base, vec3(0.85, 0.95, 1.0), glow + lines * 0.3) * (0.5 + 1.2 * glow);
        float sparkle = step(0.985, hash31(vec3(floor(p * 70.0), 3.0)));
        a = (lines * (0.55 + 0.9 * glow) + sparkle * 0.9 * sst(0.1, 0.9, r))
            * sst(1.0, 0.8, r) * sst(0.02, 0.1, r);
    } else if (mode == 12) {
        // corona: raios finos saindo da estrela (billboard; esfera em 1/3.2 do quad)
        vec2 q = p / 0.3125;
        float r = length(q);
        float ang = atan(q.y, q.x);
        vec2 cd = vec2(cos(ang), sin(ang));
        float streak = fbm(vec3(cd * 2.2, r * 1.2 - t * 0.6));
        float rays = pow(fbm(vec3(cd * 3.0, t * 0.3)), 1.5);
        float falloff = exp(-(r - 1.0) * 1.7) * step(0.98, r);
        float glow = exp(-r * r * 0.9) * 0.25;
        col = mix(base, vec3(1.0, 0.95, 0.85), exp(-(r - 1.0) * 3.0));
        a = (falloff * (0.25 + 1.4 * streak * (0.4 + rays)) + glow) * sst(3.1, 1.6, r);
    } else if (mode == 13) {
        // brilho redondo suave (nucleo da galaxia)
        float d = length(p);
        col = mix(base, vec3(1.0), exp(-d * d * 20.0));
        a = exp(-d * d * 6.0);
    } else if (mode == 14) {
        // interior do corte: vazio escuro com estrelas (alpha)
        float dd = length(p - vec2(0.0, -1.1)) - 1.7;
        float jag = (fbm(vec3(p * 6.0, t * 0.5)) - 0.5) * 0.12;
        float w = 0.17 * (1.0 - p.x * p.x);
        float inside = sst(w, w * 0.7, abs(dd + jag));
        vec2 sq = p + vec2(t * 0.05, 0.0);
        float st = starfield(sq, 22.0, 0.93, t) + starfield(sq * 1.7 + 3.0, 22.0, 0.96, t) * 0.7;
        col = vec3(0.02, 0.0, 0.06) + base * 0.18 * fbm(vec3(p * 5.0, t * 0.2)) + vec3(st);
        a = inside * 0.96;
    } else if (mode == 15) {
        // interior do portal: espaco profundo girando com estrelas (alpha)
        float r = length(p);
        float k = r * 5.0 - t * 1.5;
        vec2 sq = vec2(cos(k) * p.x - sin(k) * p.y, sin(k) * p.x + cos(k) * p.y);
        float st = starfield(sq, 18.0, 0.92, t) + starfield(sq * 1.9 + 2.0, 18.0, 0.95, t) * 0.8;
        col = vec3(0.01, 0.0, 0.04) + base * 0.14 * fbm(vec3(sq * 3.0, t * 0.2)) + vec3(st);
        a = sst(0.92, 0.82, r) * 0.96;
    } else if (mode == 16) {
        // corpo escuro da lamina: vazio com estrelas (alpha)
        float shape = exp(-p.x * p.x * 5.0) * sst(0.0, 0.15, p.y) * sst(1.0, 0.7, p.y);
        float st = starfield(vec2(p.x * 0.6, p.y * 3.0) + vec2(0.0, t * 0.1), 14.0, 0.9, t);
        col = vec3(0.02, 0.0, 0.05) + base * 0.15 * fbm(vec3(p * 4.0, t * 0.3)) + vec3(st);
        a = shape * 0.92;
    } else if (mode == 17) {
        // nuvem de emissao da nebulosa (prog = semente)
        vec2 q = p * 2.2 + vec2(prog * 3.1, prog * 1.7);
        float warp = fbm(vec3(q * 1.7, prog + t * 0.05));
        float w = fbm(vec3(q + warp * 1.4, prog));
        float dens = sst(0.35, 0.8, w) * sst(1.0, 0.25, length(p));
        float g = fbm(vec3(q * 0.8 + 4.0, t * 0.04));
        col = mix(base, base.bgr + vec3(0.15), g) * (0.6 + 1.2 * w);
        a = dens * 0.5;
    } else if (mode == 18) {
        // faixas de poeira escura da nebulosa (alpha)
        vec2 q = p * 2.6 + vec2(prog * 2.3, prog * 4.1);
        float w = fbm(vec3(q + fbm(vec3(q * 1.5, prog)) * 1.2, prog + 3.0));
        col = vec3(0.01, 0.0, 0.03);
        a = sst(0.5, 0.85, w) * 0.55 * sst(1.0, 0.3, length(p));
    } else {
        // rastro da lamina (x em -1..1, y em 0..1)
        float shape = exp(-p.x * p.x * 6.0) * sst(0.0, 0.2, p.y) * sst(1.0, 0.6, p.y);
        float edge = exp(-pow(abs(p.x) - 0.35, 2.0) * 40.0);
        col = mix(base * 0.4, vec3(0.9, 0.7, 1.0), edge);
        a = shape * (0.35 + 0.65 * edge);
    }
    fragColor = vec4(col, clamp(a, 0.0, 1.0) * fade * vColor.a);
}
