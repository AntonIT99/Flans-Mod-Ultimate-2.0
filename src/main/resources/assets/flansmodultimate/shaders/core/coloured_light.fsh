#version 150

uniform sampler2D Picture;
uniform sampler2D Depth;
uniform mat4 InverseViewProjection;
uniform vec2 PixelSize;
uniform vec3 LightFrom;
uniform vec3 LightTo;
uniform vec3 LightColour;
uniform vec3 ConeDirection;
// Radius, then the cosines of the cone's inner and outer angle
uniform vec3 LightShape;
// Above 0, the result multiplies the picture to colour the white light in it, instead of adding to it
uniform float Tint;

in vec2 screen;
out vec4 fragColor;

// Relative to the camera, along the world's axes
vec3 positionAt(vec2 at) {
    vec4 world = InverseViewProjection * vec4(vec3(at, texture(Depth, at).r) * 2.0 - 1.0, 1.0);
    return world.xyz / world.w;
}

// The neighbour on the same surface is the one closer in depth, which keeps edges clean
vec3 slope(vec3 centre, vec2 pixel) {
    vec3 ahead = positionAt(screen + pixel) - centre;
    vec3 back = centre - positionAt(screen - pixel);
    return dot(ahead, ahead) < dot(back, back) ? ahead : back;
}

void main() {
    if (texture(Depth, screen).r >= 1.0) discard;
    vec3 position = positionAt(screen);

    vec3 line = LightTo - LightFrom;
    float along = clamp(dot(position - LightFrom, line) / max(dot(line, line), 1.0e-6), 0.0, 1.0);
    vec3 toLight = LightFrom + line * along - position;
    float distance = length(toLight);
    if (distance >= LightShape.x) discard;
    toLight /= max(distance, 1.0e-4);

    float fade = 1.0 - distance / LightShape.x;
    fade *= fade;
    bool cone = dot(ConeDirection, ConeDirection) > 0.0;
    if (cone)
        fade *= smoothstep(LightShape.z, LightShape.y, dot(-toLight, ConeDirection));
    // Blades and bolts already have their colour; a block's light sits inside its model and covers all of it
    if (cone || dot(line, line) > 0.0)
        fade *= smoothstep(0.04, 0.16, distance);

    vec3 normal = normalize(cross(slope(position, vec2(PixelSize.x, 0.0)), slope(position, vec2(0.0, PixelSize.y))));
    if (dot(normal, position) > 0.0) normal = -normal;
    // A little light wraps around, as blocks and models are never lit from one point alone
    float facing = clamp(dot(normal, toLight) * 0.85 + 0.15, 0.0, 1.0);

    if (Tint > 0.0) {
        // Minecraft's own light reaches around corners, so the side hardly matters
        fragColor = vec4(mix(vec3(1.0), LightColour * 1.15, Tint * min(fade * 2.0, 1.0) * (0.5 + 0.5 * facing)), 0.0);
        return;
    }

    // What the surface looks like in full light is not known; a dark pixel is taken for a badly lit one
    vec3 picture = texture(Picture, screen).rgb;
    float brightness = max(picture.r, max(picture.g, picture.b));
    vec3 surface = picture / (brightness + 0.13);
    // Even a pure colour lights other surfaces a little, and bright ones have less to gain
    vec3 colour = mix(LightColour, vec3(max(LightColour.r, max(LightColour.g, LightColour.b))), 0.1);
    fragColor = vec4(surface * colour * fade * facing * (1.0 - 0.8 * picture), 0.0);
}