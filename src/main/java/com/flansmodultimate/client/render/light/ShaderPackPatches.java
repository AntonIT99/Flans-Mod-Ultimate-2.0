package com.flansmodultimate.client.render.light;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lets the programs of known shader packs add the coloured lights to their own block light, while the shader mod loads them: the files of the
 * packs stay as they are. A pack counts as known by the statement that sums up its light, so most versions and edits of it work as well. A
 * program without such a statement is returned unchanged.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ShaderPackPatches
{
    static final String BLOCK = "FlansModUltimateLights";
    /** Well above the few that Minecraft, Sodium and this mod's own models use */
    static final int BINDING = 13;
    static final int MAX_LIGHTS = 48;
    static final int VECTORS_PER_LIGHT = 4;

    /** Distant Horizons draws with a projection of its own, in which the lights would end up in the wrong place. */
    private static final String DISTANT_HORIZONS = "dh_";

    /**
     * @param anchor
     *            the statement of the pack
     * @param replacement
     *            the statement with the lights, as a replacement of {@link Matcher#replaceAll}
     */
    private record Patch(Pattern anchor, String replacement)
    {
        private static Patch of(String anchor, String replacement)
        {
            return new Patch(Pattern.compile(anchor), replacement);
        }
    }

    // The numbers of the lights: how bright they are, and the power that turns screen colours into those a pack calculates with
    // spotless:off
    private static final List<Patch> PATCHES = List.of(
        // Complementary Reimagined and Unbound, also with Euphoria Patches
        Patch.of("vec3 finalDiffuse\\s*=(?=[^;]*\\bblockLighting\\b)",
            "blockLighting = flansmodultimateLight(blockLighting, 1.4, 2.0);\n    $0"),
        // BSL, BSL Classic, Prismarine and AstraLex
        Patch.of("albedo\\s*\\*=\\s*max\\(sceneLighting\\s*\\+\\s*blockLighting\\b",
            "blockLighting = flansmodultimateLight(blockLighting, 1.0, 2.0);\n    $0"),
        // Solas
        Patch.of("diffuseAlbedo\\s*\\*=\\s*sceneLighting\\s*\\+\\s*blockLighting\\b",
            "blockLighting = flansmodultimateLight(blockLighting, 1.2, 2.0);\n    $0"),
        // Super Duper Vanilla
        Patch.of("\\b(totalIllumination|totalDiffuse)\\s*\\+=\\s*([^;]*\\bblockLightColor\\b[^;]*);",
            "$1 += flansmodultimateLight($2, 3.0, 2.2);"),
        // MakeUp, its solid blocks and its water
        Patch.of("(vec3 finalCandleColor\\s*=|\\+)\\s*candleColor;",
            "$1 flansmodultimateLight(candleColor, 1.0, 1.5);"),
        // Sildur's Vibrant lights the finished picture, so the place of a pixel is in its depth
        Patch.of("ambientC\\s*=\\s*max\\(vec3\\(0\\.0\\),\\s*ambientC\\);(?=[\\s\\S]*\\bdepth0\\b)", """
            if (depth0 < 1.0) {
                vec3 flansmodultimateTorch = emissiveLightC * torch_lightmap * ao * 0.66;
                ambientC += flansmodultimateLightAt(flansmodultimateTorch, flansmodultimatePosition(vec3(texcoord.xy, depth0)),
                    normalize(mat3(gbufferModelViewInverse) * normal), 0.35, 2.2) - flansmodultimateTorch;
            }
            $0"""),
        // Sildur's Enhanced Default uses Minecraft's own light colours
        Patch.of("vec4 tex\\s*=\\s*texture2D\\(texture, texcoord\\.st\\)\\s*\\*\\s*texture2D\\(lightmap, lmcoord\\.xy\\)\\s*\\*\\s*color;", """
            vec4 tex = texture2D(texture, texcoord.st) * color;
            vec3 flansmodultimateTorch = texture2D(lightmap, vec2(lmcoord.x, 0.5 / 16.0)).rgb;
            tex.rgb *= max(texture2D(lightmap, lmcoord.xy).rgb + flansmodultimateLight(flansmodultimateTorch, 1.8, 1.0) - flansmodultimateTorch, vec3(0.0));
            """),
        // Eclipse multiplies the colour of a surface again and again, so its own one is kept for the lights
        Patch.of("(color\\.rgb = pow\\(color\\.rgb, vec3\\(2\\.2\\)\\);)([\\s\\S]*?)color\\.rgb \\*= mix\\(vec3\\(1\\.0\\), (blockLight(?:Color)?), lm\\.x\\);", """
            $1
            vec3 flansmodultimateSurface = color.rgb;
            $2
            vec3 flansmodultimateTorch = flansmodultimateLight($3, 3.0, 2.2);
            flansmodultimateTorch -= flansmodultimateAdded;
            color.rgb = color.rgb * mix(vec3(1.0), flansmodultimateTorch, lm.x) + flansmodultimateSurface * flansmodultimateAdded;
            """));
    // spotless:on

    /** Where a program begins to work. */
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void)?\\s*\\)\\s*\\{");

    /** The lights of the frame, then the function that adds them to a pack's block light. */
    private static final String LIGHTS = """
        #extension GL_ARB_shading_language_420pack : enable
        layout(std140, binding = %d) uniform %s {
            mat4 flansmodultimateToWorld;
            vec4 flansmodultimatePixel;
            vec4 flansmodultimateCount;
            vec4 flansmodultimateData[%d];
        };

        // The last result without the block light
        vec3 flansmodultimateAdded = vec3(0.0);

        float flansmodultimatePeak(vec3 colour) {
            return max(colour.r, max(colour.g, colour.b));
        }

        // Relative to the camera, along the world's axes
        vec3 flansmodultimatePosition(vec3 screen) {
            vec4 world = flansmodultimateToWorld * vec4(screen * 2.0 - 1.0, 1.0);
            return world.xyz / world.w;
        }

        vec3 flansmodultimateLightAt(vec3 blockLight, vec3 position, vec3 normal, float brightness, float curve) {
            int count = int(flansmodultimateCount.x);
            vec3 added = vec3(0.0);
            for (int i = 0; i < count; i++) {
                vec4 from = flansmodultimateData[i * 4];
                vec4 to = flansmodultimateData[i * 4 + 1];
                vec3 line = to.xyz - from.xyz;
                float along = clamp(dot(position - from.xyz, line) / max(dot(line, line), 1.0e-6), 0.0, 1.0);
                vec3 toLight = from.xyz + line * along - position;
                float reach = length(toLight);
                if (reach < from.w) {
                    toLight /= max(reach, 1.0e-4);
                    vec4 colour = flansmodultimateData[i * 4 + 2];
                    vec4 cone = flansmodultimateData[i * 4 + 3];
                    float fade = 1.0 - reach / from.w;
                    fade *= fade;
                    bool directed = dot(cone.xyz, cone.xyz) > 0.0;
                    if (directed) fade *= smoothstep(cone.w, colour.w, dot(-toLight, cone.xyz));
                    if (directed || dot(line, line) > 0.0) fade *= smoothstep(0.04, 0.16, reach);
                    float facing = clamp(dot(normal, toLight) * 0.85 + 0.15, 0.0, 1.0);
                    float peak = flansmodultimatePeak(colour.rgb);
                    // Minecraft has already spread the light of a block, so only its colour is missing
                    if (to.w > 0.0 && peak > 0.0) {
                        vec3 tinted = pow(colour.rgb / peak, vec3(curve)) * flansmodultimatePeak(blockLight);
                        blockLight = mix(blockLight, tinted, to.w * min(fade * 2.0, 1.0));
                    }
                    added += pow(mix(colour.rgb, vec3(peak), 0.1) * fade * facing, vec3(curve));
                }
            }
            flansmodultimateAdded = added * brightness;
            return blockLight + flansmodultimateAdded;
        }

        // Where the pixel is and where its surface faces
        vec3 flansmodultimatePlace;
        vec3 flansmodultimateFacing;

        // Called first in the program: where a pack skips transparent pixels, neighbours can no longer be compared
        void flansmodultimateStart() {
            // From the distance instead of gl_FragCoord.z, since the hand in first person has a depth range of its own
            float depth = flansmodultimatePixel.w * gl_FragCoord.w - flansmodultimatePixel.z;
            flansmodultimatePlace = flansmodultimatePosition(vec3(gl_FragCoord.xy * flansmodultimatePixel.xy, depth * 0.5 + 0.5));
            vec3 normal = cross(dFdx(flansmodultimatePlace), dFdy(flansmodultimatePlace));
            normal *= inversesqrt(max(dot(normal, normal), 1.0e-20));
            flansmodultimateFacing = dot(normal, flansmodultimatePlace) > 0.0 ? -normal : normal;
        }

        vec3 flansmodultimateLight(vec3 blockLight, float brightness, float curve) {
            return flansmodultimateLightAt(blockLight, flansmodultimatePlace, flansmodultimateFacing, brightness, curve);
        }
        """.formatted(BINDING, BLOCK, MAX_LIGHTS * VECTORS_PER_LIGHT);

    /**
     * @param program
     *            name of the program, such as {@code gbuffers_terrain}
     * @param source
     *            its text, with all includes and conditions resolved
     */
    static String apply(String program, String source)
    {
        // Only a fragment program knows the position of a pixel
        if (program.startsWith(DISTANT_HORIZONS) || source.contains("gl_Position") || source.contains(BLOCK))
            return source;
        for (Patch patch : PATCHES)
        {
            Matcher matcher = patch.anchor.matcher(source);
            if (!matcher.find())
                continue;
            Matcher main = MAIN.matcher(matcher.replaceAll(patch.replacement));
            if (!main.find())
                return source;
            String patched = main.replaceFirst("$0\n    flansmodultimateStart();");
            int start = endOfHead(patched);
            return patched.substring(0, start) + LIGHTS + patched.substring(start);
        }
        return source;
    }

    /** Where the code starts: the version and extensions, which the shader mod collects at the top, must come first. */
    private static int endOfHead(String source)
    {
        int start = 0;
        int end;
        while ((end = source.indexOf('\n', start)) >= 0)
        {
            String line = source.substring(start, end).strip();
            if (!line.isEmpty() && !line.startsWith("#version") && !line.startsWith("#extension"))
                break;
            start = end + 1;
        }
        return start;
    }
}
