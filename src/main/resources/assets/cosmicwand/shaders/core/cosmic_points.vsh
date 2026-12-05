#version 150

in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 Params; // x = tempo, y = modo (0 galaxia, 1 nuvem), z = fade
uniform vec4 Extra;  // x = progresso 0..1, y = tamanho base (unidades do mundo)
uniform vec4 Tint;

out vec4 vColor;
out vec2 vCorner;
out float vSeed;
out float vPuff;

float h11(float p) {
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

void main() {
    int mode = int(Params.y + 0.5);
    float seed = h11(dot(Position, vec3(12.9898, 78.233, 37.719)) * 0.01 + Color.g * 7.0);
    vec3 c = Position;
    vec3 col;
    float bright;
    if (mode == 0) {
        // galaxia: rotacao diferencial (centro gira mais rapido)
        float r = length(c.xz);
        float ang = Params.x * 0.55 / (r + 0.2);
        float cs = cos(ang);
        float sn = sin(ang);
        c = vec3(c.x * cs - c.z * sn, c.y, c.x * sn + c.z * cs);
        vec3 inner = vec3(1.0, 0.93, 0.78);
        col = mix(inner, Tint.rgb, smoothstep(0.1, 0.75, Color.r));
        col = mix(col, vec3(1.0, 0.5, 0.8), step(0.94, Color.b) * 0.55);
        col = mix(col, vec3(0.6, 0.8, 1.0), step(0.97, Color.g) * 0.5);
        bright = 0.55 + 0.9 * Color.g;
    } else {
        // nuvem de poeira: expande rapido, desacelera e cai um pouco
        float p = clamp(Extra.x, 0.0, 1.0);
        float e = 1.0 - pow(1.0 - p, 2.2);
        float sp = 0.55 + 0.9 * seed;
        c = c * (0.08 + 0.92 * clamp(e * sp, 0.0, 1.0));
        c.y -= p * p * 0.18 * seed;
        col = mix(Tint.rgb, vec3(1.0), 0.25 + 0.55 * Color.g);
        bright = (0.6 + 0.8 * Color.b) * (1.0 - p * 0.7);
    }
    vec4 vp = ModelViewMat * vec4(c, 1.0);
    float sz = Extra.y * mix(0.35, 3.4, pow(Normal.z, 3.0)) * (0.7 + 0.6 * seed);
    vp.xy += Normal.xy * sz;
    gl_Position = ProjMat * vp;
    vColor = vec4(col, bright);
    vCorner = Normal.xy;
    vSeed = seed;
    vPuff = Normal.z;
}
