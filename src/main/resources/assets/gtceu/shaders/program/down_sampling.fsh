#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 InSize, OutSize;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 delta = 0.5 / max(min(InSize, OutSize), vec2(1.0));
    vec4 sum = vec4(0.0);
    for (int y = -1; y <= 1; ++y) {
        for (int x = -1; x <= 1; ++x) {
            sum += texture(DiffuseSampler, texCoord + vec2(x, y) * delta);
        }
    }
    fragColor = sum / 9.0;
}
