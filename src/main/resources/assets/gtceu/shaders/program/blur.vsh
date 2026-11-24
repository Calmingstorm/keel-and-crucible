#version 150

uniform mat4 ProjMat;
uniform vec2 BlurDir, InSize, OutSize;
uniform float SampleStep;
in vec4 Position;
out vec2 uv, strideUV;

void main() {
    uv = Position.xy / max(vec2(1.0), OutSize);
    strideUV = (BlurDir * SampleStep) / max(vec2(1.0), InSize);
    gl_Position = ProjMat * vec4(Position.xy, 0.0, 1.0);
    gl_Position.z = 0.2 * gl_Position.w;
}
