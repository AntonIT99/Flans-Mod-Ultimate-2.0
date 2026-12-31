#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

in vec3 Position;
in vec2 UV0;
in ivec2 UV1;
in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform int FogShape;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

// One palette entry per distinct part transform: 144 bytes in std140, so 96 entries fit the 16 KiB
// uniform block OpenGL 3.1 guarantees. Each draw binds the range of a ring buffer it just wrote.
// Veil treats each field of a struct array as a standalone uniform and warns about its missing location.
// Expose one array instead, keeping the nine vec4 slots per part in RigidBatch's upload order.
layout(std140) uniform PartPalette {
    vec4 parts[96 * 9];
};

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;

void main() {
    int base = UV1.x * 9;
    mat4 pose = mat4(parts[base], parts[base + 1], parts[base + 2], parts[base + 3]);
    mat3 normalMatrix = mat3(parts[base + 4].xyz, parts[base + 5].xyz, parts[base + 6].xyz);
    vec3 position = (pose * vec4(Position, 1.0)).xyz;
    vec3 normal = normalMatrix * Normal;
    ivec4 lighting = ivec4(parts[base + 8]);
    gl_Position = ProjMat * ModelViewMat * vec4(position, 1.0);
    vertexDistance = fog_distance(ModelViewMat, IViewRotMat * position, FogShape);
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, parts[base + 7]);
    lightMapColor = texelFetch(Sampler2, lighting.xy / 16, 0);
    overlayColor = texelFetch(Sampler1, lighting.zw, 0);
    texCoord0 = UV0;
}
