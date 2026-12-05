#version 150

in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec4 vColor;
out vec3 vCoord;
out vec3 vN;
out vec3 vV;

void main() {
    vec4 vp = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * vp;
    vColor = Color;
    vCoord = Normal;
    vN = mat3(ModelViewMat) * Normal;
    vV = -vp.xyz;
}
