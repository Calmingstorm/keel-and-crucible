#version 150
#moj_import <fog.glsl>
#moj_import <light.glsl>

in vec3 Position, Normal;
in ivec2 UV1, UV2;
in vec2 UV0;
in vec4 Color;
uniform mat4 ProjMat, ModelViewMat;
uniform mat3 IViewRotMat;
uniform sampler2D Sampler1, Sampler2;
uniform vec3 Light0_Direction, Light1_Direction;
uniform int FogShape;
out float fogDepth;
out vec4 litTint, overlayTint, skyLight;
out vec2 spriteUV;

void main() {
    gl_Position = ProjMat * (ModelViewMat * vec4(Position, 1.0));
    spriteUV = UV0;
    fogDepth = fog_distance(ModelViewMat, IViewRotMat * Position, FogShape);
    skyLight = texelFetch(Sampler2, UV2 >> 4, 0);
    overlayTint = texelFetch(Sampler1, UV1, 0);
    litTint = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
}
