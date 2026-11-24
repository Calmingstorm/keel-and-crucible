#version 150
#moj_import <fog.glsl>

uniform float FogEnd, FogStart;
uniform vec4 FogColor, ColorModulator;
uniform sampler2D Sampler0;
in vec2 spriteUV;
in vec4 tint;
in float fogDepth;
out vec4 fragColor;

void main() {
    vec4 paint = (ColorModulator * tint) * texture(Sampler0, spriteUV);
    if (paint.a <= 0.0) discard;
    fragColor = linear_fog(paint, fogDepth, FogStart, FogEnd, FogColor);
}
