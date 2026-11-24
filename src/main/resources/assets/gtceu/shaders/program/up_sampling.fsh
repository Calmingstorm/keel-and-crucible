#version 150

uniform sampler2D DownTexture, DiffuseSampler;
uniform vec2 OutSize;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 halfPixel = 0.5 / max(OutSize, vec2(1.0));
    vec4 spread = vec4(0.0);
    for (int y = -1; y <= 1; y += 2) {
        for (int x = -1; x <= 1; x += 2) {
            spread += texture(DiffuseSampler, texCoord + vec2(x, y) * halfPixel);
        }
    }
    fragColor = mix(spread * 0.25, texture(DownTexture, texCoord), 0.40);
}
