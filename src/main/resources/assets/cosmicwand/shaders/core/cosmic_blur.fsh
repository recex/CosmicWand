#version 150

// smoothstep seguro (funciona com bordas invertidas, que o GLSL deixa indefinido)
float sst(float e0, float e1, float x) {
    float t = clamp((x - e0) / (e1 - e0), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

uniform sampler2D Sampler0;
uniform vec2 BlurDir;    // direcao do desfoque (0,0 = so copia)
uniform vec2 TexelSize;  // 1 / tamanho da textura de origem
uniform float Intensity;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec3 sum;
    if (BlurDir.x == 0.0 && BlurDir.y == 0.0) {
        sum = texture(Sampler0, texCoord).rgb;
    } else {
        float w0 = 0.227027;
        float w1 = 0.1945946;
        float w2 = 0.1216216;
        float w3 = 0.054054;
        float w4 = 0.016216;
        vec2 step1 = BlurDir * TexelSize * 1.5;
        sum = texture(Sampler0, texCoord).rgb * w0;
        sum += (texture(Sampler0, texCoord + step1).rgb + texture(Sampler0, texCoord - step1).rgb) * w1;
        sum += (texture(Sampler0, texCoord + step1 * 2.0).rgb + texture(Sampler0, texCoord - step1 * 2.0).rgb) * w2;
        sum += (texture(Sampler0, texCoord + step1 * 3.0).rgb + texture(Sampler0, texCoord - step1 * 3.0).rgb) * w3;
        sum += (texture(Sampler0, texCoord + step1 * 4.0).rgb + texture(Sampler0, texCoord - step1 * 4.0).rgb) * w4;
    }
    fragColor = vec4(sum * Intensity, 1.0);
}
