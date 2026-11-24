#version 150

uniform sampler2D HighlightSampler, DiffuseSampler;
uniform sampler2D BlurTexture1, BlurTexture2, BlurTexture3, BlurTexture4;
uniform float BloomRadius, BloomStrength, BaseBrightness, MinBrightness, MaxBrightness;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 nearGlow = mix(texture(BlurTexture1, texCoord), texture(BlurTexture2, texCoord), 0.4);
    vec4 farGlow = mix(texture(BlurTexture3, texCoord), texture(BlurTexture4, texCoord), 0.4);
    vec4 glow = mix(nearGlow, farGlow, clamp(0.25 + 0.5 * BloomRadius, 0.0, 1.0));
    vec4 mark = texture(HighlightSampler, texCoord);
    vec3 scene = mix(texture(DiffuseSampler, texCoord).rgb, mark.rgb, mark.a);
    float exposure = clamp(dot(scene, vec3(0.25, 0.5, 0.25)), 0.0, 1.0);
    float gain = max(0.0, BaseBrightness + mix(MaxBrightness, MinBrightness, exposure));
    // Saturating exponential shoulder, independent of the number of blur levels.
    vec3 light = 1.0 - exp(-2.0 * max(glow.rgb, 0.0) * max(BloomStrength, 0.0));
    fragColor = vec4(scene + gain * light, clamp(glow.a * BloomStrength, 0.0, 1.0));
}
