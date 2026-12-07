#version 150

uniform float Radius;
uniform vec2 BlurDir, OutSize;
uniform sampler2D DiffuseSampler;
in vec2 texCoord;
out vec4 fragColor;

// Separable tent, sampled at five points; the chain supplies footprint and axis. On 1.20.1 the program runs on
// Minecraft's blit vertex stage, so the step along the axis comes from the target size here.
void main() {
    vec2 d = (BlurDir / max(vec2(1.0), OutSize)) * max(Radius - 1.0, 0.0) * 0.5;
    vec4 sum = 3.0 * texture(DiffuseSampler, texCoord);
    sum += 2.0 * (texture(DiffuseSampler, texCoord + d) + texture(DiffuseSampler, texCoord - d));
    sum += texture(DiffuseSampler, texCoord + 2.0 * d) + texture(DiffuseSampler, texCoord - 2.0 * d);
    fragColor = sum / 9.0;
}
