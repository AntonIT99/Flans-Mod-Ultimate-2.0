#version 150

// A quadcopter's first-person feed as a faint CRT picture: line wobble, scanlines, grain and a vignette, as the Labjac
// fork's drone_crt shader.
uniform sampler2D DiffuseSampler;
// Seconds, wrapping every 1000
uniform float FeedTime;

in vec2 texCoord;
out vec4 fragColor;

float noise(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    float wobble = sin(texCoord.y * 90.0 + FeedTime * 3.0) * 0.0004;
    vec3 color = texture(DiffuseSampler, vec2(clamp(texCoord.x + wobble, 0.0, 1.0), texCoord.y)).rgb;
    float scanline = sin(texCoord.y * 720.0 + FeedTime * 4.0) * 0.010;
    float grain = (noise(floor(texCoord * vec2(640.0, 360.0)) + floor(FeedTime * 30.0)) - 0.5) * 0.012;
    float vignette = 1.0 - smoothstep(0.55, 1.0, length(texCoord - vec2(0.5)) * 1.414) * 0.08;
    color = (color - 0.5) * 1.03 + 0.5;
    fragColor = vec4(clamp((color + scanline + grain) * vignette, 0.0, 1.0), 1.0);
}
