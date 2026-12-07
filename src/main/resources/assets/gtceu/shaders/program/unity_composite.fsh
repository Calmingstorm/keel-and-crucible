#version 150

uniform sampler2D HighlightSampler, MainSampler, DiffuseSampler;
uniform float BloomStrength, MaxBrightness, MinBrightness, BaseBrightness;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 mark = texture(HighlightSampler, texCoord);
    vec4 halo = texture(DiffuseSampler, texCoord);
    vec3 scene = mix(texture(MainSampler, texCoord).rgb, mark.rgb, mark.a);
    float exposure = clamp(dot(scene, vec3(0.25, 0.5, 0.25)), 0.0, 1.0);
    float power = max(0.0, BaseBrightness + mix(MaxBrightness, MinBrightness, exposure));
    fragColor = vec4(scene + halo.rgb * (power * BloomStrength), halo.a * BloomStrength);
}
