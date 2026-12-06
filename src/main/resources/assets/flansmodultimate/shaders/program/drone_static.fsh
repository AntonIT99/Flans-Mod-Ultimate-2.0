#version 150

// A remote drone feed lost to static: snow over rolling bands, as the Labjac fork's drone_static shader.
uniform sampler2D DiffuseSampler;
// Seconds, wrapping every 1000
uniform float FeedTime;

in vec2 texCoord;
out vec4 fragColor;

float noise(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

void main() {
    vec2 cell = floor(texCoord * vec2(820.0, 460.0));
    float snow = noise(cell + floor(FeedTime * 95.0));
    float band = noise(vec2(floor(texCoord.y * 160.0), floor(FeedTime * 18.0)));
    fragColor = vec4(vec3(mix(snow, band, 0.32)), 1.0);
}
