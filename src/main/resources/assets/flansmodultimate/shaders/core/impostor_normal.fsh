#version 150

uniform sampler2D Sampler0;

in vec2 texCoord0;
in vec3 normal;
out vec4 fragColor;

// Writes which way the surface faces rather than its colour. A surface given no normal lights itself, and is
// written as the middle grey that stands for none.
void main() {
    if (texture(Sampler0, texCoord0).a < 0.1) discard;
    fragColor = vec4(normal * 0.5 + 0.5, 1.0);
}
