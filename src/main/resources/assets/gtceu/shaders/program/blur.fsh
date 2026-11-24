#version 150

uniform float Radius;
uniform sampler2D DiffuseSampler;
in vec2 uv, strideUV;
out vec4 fragColor;

// Separable tent, sampled at five points; the chain supplies footprint and axis.
void main() {
    vec2 d = strideUV * max(Radius - 1.0, 0.0) * 0.5;
    vec4 sum = 3.0 * texture(DiffuseSampler, uv);
    sum += 2.0 * (texture(DiffuseSampler, uv + d) + texture(DiffuseSampler, uv - d));
    sum += texture(DiffuseSampler, uv + 2.0 * d) + texture(DiffuseSampler, uv - 2.0 * d);
    fragColor = sum / 9.0;
}
