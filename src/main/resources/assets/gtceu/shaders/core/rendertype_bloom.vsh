#version 150
#moj_import <fog.glsl>

in vec3 Position;
in vec2 UV0;
in ivec2 UV2;
in vec4 Color;
uniform vec3 ChunkOffset;
uniform mat4 ProjMat, ModelViewMat;
uniform int FogShape;
uniform sampler2D Sampler2;
out vec2 spriteUV;
out vec4 tint;
out float fogDepth;

void main() {
    vec3 world = ChunkOffset + Position;
    spriteUV = UV0;
    tint = texelFetch(Sampler2, UV2 >> 4, 0) * Color;
    fogDepth = fog_distance(ModelViewMat, world, FogShape);
    gl_Position = ProjMat * (ModelViewMat * vec4(world, 1.0));
}
