#version 150
#moj_import <fog.glsl>

uniform vec4 ColorModulator, FogColor;
uniform float FogStart, FogEnd;
uniform sampler2D Sampler0;
in vec4 litTint, overlayTint, skyLight;
in float fogDepth;
in vec2 spriteUV;
out vec4 fragColor;

void main() {
    vec4 face = (ColorModulator * litTint) * texture(Sampler0, spriteUV);
    if (face.a < 0.1) discard;
    vec3 surface = mix(face.rgb, overlayTint.rgb, 1.0 - overlayTint.a);
    fragColor = linear_fog(skyLight * vec4(surface, face.a), fogDepth, FogStart, FogEnd, FogColor);
}
