#version 150

#moj_import <light.glsl>
#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform vec4 ColorModulator;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
flat in vec4 turn;
out vec4 fragColor;

// The lights every picture was captured under, in the frame of its model.
const vec3 CAPTURE_LIGHT_0 = vec3(0.2, 1.0, -0.7);
const vec3 CAPTURE_LIGHT_1 = vec3(-0.2, 1.0, 0.7);

// The picture holds the model as the level lights it when it is not turned. Sampler3 holds which way each of its
// texels faces, so the light it was captured under is taken out again and the light it has as it is turned now is
// put in its place.
void main() {
    vec4 sampled = texture(Sampler0, texCoord0);
    if (sampled.a < 0.1) discard;
    vec4 lit = sampled * vertexColor * ColorModulator;
    vec4 facing = texture(Sampler3, texCoord0);
    vec3 normal = facing.rgb * 2.0 - 1.0;
    float size = length(normal);
    if (facing.a > 0.5 && size > 0.5) {
        normal /= size;
        vec3 turned = normal + 2.0 * cross(turn.xyz, cross(turn.xyz, normal) + turn.w * normal);
        float captured = minecraft_mix_light(CAPTURE_LIGHT_0, CAPTURE_LIGHT_1, normal, vec4(1.0)).r;
        float now = minecraft_mix_light(Light0_Direction, Light1_Direction, turned, vec4(1.0)).r;
        lit.rgb = min(lit.rgb * now / captured, vec3(1.0));
    }
    lit.rgb = mix(overlayColor.rgb, lit.rgb, overlayColor.a);
    fragColor = linear_fog(lit * lightMapColor, vertexDistance, FogStart, FogEnd, FogColor);
}
