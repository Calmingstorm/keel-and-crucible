#version 150

uniform sampler2D DiffuseSampler, DiffuseDepthSampler, MainDepthSampler;
uniform float DepthNear, DepthFar;
in vec2 texCoord;
out vec4 fragColor;

// Distance from the eye for a stored depth, given the perspective projection's near and far planes.
float eyeDistance(float stored) {
    float ndc = stored * 2.0 - 1.0;
    return 2.0 * DepthNear * DepthFar / (DepthFar + DepthNear - ndc * (DepthFar - DepthNear));
}

// A bloom texel survives only where its surface is the one the world pass kept; anything hidden behind
// other geometry contributes nothing to the glow.
void main() {
    float glowAt = eyeDistance(texture(DiffuseDepthSampler, texCoord).r);
    float sceneAt = eyeDistance(texture(MainDepthSampler, texCoord).r);
    fragColor = abs(glowAt - sceneAt) <= 1.0e-5 ? texture(DiffuseSampler, texCoord) : vec4(0.0);
}
