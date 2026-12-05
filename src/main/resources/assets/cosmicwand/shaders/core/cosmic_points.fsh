#version 150

// smoothstep seguro (funciona com bordas invertidas, que o GLSL deixa indefinido)
float sst(float e0, float e1, float x) {
    float t = clamp((x - e0) / (e1 - e0), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

in vec4 vColor;
in vec2 vCorner;
in float vSeed;
in float vPuff;

uniform vec4 Params;

out vec4 fragColor;

void main() {
    float d = length(vCorner);
    if (d > 1.0) {
        discard;
    }
    float puff = step(0.6, vPuff);
    float core = exp(-d * d * mix(10.0, 3.0, puff));
    float halo = exp(-d * d * 2.5) * 0.3;
    float tw = 0.65 + 0.35 * sin(Params.x * (2.0 + vSeed * 7.0) + vSeed * 50.0);
    float cross4 = exp(-abs(vCorner.x * vCorner.y) * 70.0) * sst(1.0, 0.0, d) * step(0.93, vSeed) * 0.9;
    vec3 col = vColor.rgb * (core + halo) + vec3(cross4);
    float a = (core + halo + cross4) * tw * vColor.a * mix(1.0, 0.16, puff) * Params.z;
    fragColor = vec4(col, clamp(a, 0.0, 1.0));
}
