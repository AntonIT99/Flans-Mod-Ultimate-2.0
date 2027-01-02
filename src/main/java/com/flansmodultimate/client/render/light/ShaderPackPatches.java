package com.flansmodultimate.client.render.light;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.OptionalDouble;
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

    /**
     * Lets a program draw this mod's glow, whose colour lies in its corners and fades to black where it ends.
     *
     * @param program
     *            the program that the pack uses for it
     * @param lights
     *            whether the replacement reads the block of the lights
     */
    private record GlowPatch(String program, Pattern anchor, String replacement, boolean lights)
    {
        private static GlowPatch of(String program, String anchor, String replacement)
        {
            return new GlowPatch(program, Pattern.compile(anchor), replacement, replacement.contains(GLOW));
        }
    }

    /** What tells a program whether it draws this mod's glow: {@link #LIT_SURFACE}, {@link #HALO} or 0 for anything else. */
    static final String GLOW = "flansmodultimateCount.y";
    /** A solid surface that shines. Shader mods add it to what is behind it all the same. */
    static final float LIT_SURFACE = 0.5F;
    /** Glow that is meant to be added. */
    static final float HALO = 1F;
    /** What a program asks to find out whether it draws glow that is meant to be added. */
    static final String GLOWING = "if (" + GLOW + " > 0.75)";
    private static final String ANY_GLOW = "if (" + GLOW + " > 0.25)";
    private static final String EYES = "gbuffers_spidereyes";

    private static final String SEUS_COLOUR = "(\\balbedo\\s*\\*=\\s*color;)";
    private static final String SEUS_MATERIAL = "((?m:^)\\s*gbuffer\\.materialID\\s*=\\s*[^;]*;)";
    private static final String SEUS_THINNED = """

            %s albedo = flansmodultimateThinned(albedo);
            else %s if (albedo.a < 0.9) flansmodultimateThinOut(pow(albedo.a, 2.2));""".formatted(GLOWING, ANY_GLOW);

    // spotless:off
    private static final List<GlowPatch> GLOW_PATCHES = List.of(
        // MakeUp draws eyes without the colour of their corners: the first hands it on, the second uses it
        GlowPatch.of(EYES, "(varying vec2 texcoord;)([\\s\\S]*?texcoord\\s*=\\s*\\(gl_TextureMatrix\\[0\\]\\s*\\*\\s*gl_MultiTexCoord0\\)\\.xy;)",
            "$1\nvarying vec4 flansmodultimateTint;$2\n    flansmodultimateTint = gl_Color;"),
        GlowPatch.of(EYES, "(varying vec2 texcoord;)([\\s\\S]*?vec4 blockColor\\s*=\\s*texture2D\\(tex,\\s*texcoord\\);)",
            "$1\nvarying vec4 flansmodultimateTint;$2\n    blockColor *= flansmodultimateTint;"),
        // Sildur's Vibrant would add the normal and the light of the glow to those of the surface behind it
        GlowPatch.of("gbuffers_textured", "gl_FragData\\[2\\]\\s*=\\s*utilEncode\\(newnormal\\.xyz,\\s*getPCSS\\);", """
            $0
                %s gl_FragData[2] = vec4(0.0);
                %s gl_FragData[1] = vec4(flansmodultimatePeak(albedo.rgb) * albedo.a, 0.0, 0.0, 1.0);""".formatted(ANY_GLOW, GLOWING)),
        // Bliss lets each layer of glow cover what is behind it. An opacity that nothing else reaches marks the glow until the layers are put together
        GlowPatch.of(EYES, "gl_FragData\\[0\\]\\s*=\\s*vec4\\(emissiveColor\\s*\\*\\s*0\\.1,[^;]*;", "$0\n    " + GLOWING + " gl_FragData[0].a = 2.0;"),
        GlowPatch.of("composite4", "vec4 TranslucentShader\\s*=\\s*texture2D\\(colortex2,\\s*texcoord\\);",
            "$0\n    if (TranslucentShader.a > 1.01) TranslucentShader.a = 0.0001;"),
        // Tukel adds them up like Vibrant
        GlowPatch.of(EYES, "outData\\s*=\\s*vec4\\([^;]*\\);", """
            $0
                %s {
                    outNormal = vec4(0.0);
                    outData = vec4(0.0);
                }""".formatted(GLOWING)),
        // Photon and Noble cannot blend here, so the glow thins out pixel by pixel, which their smoothing over time evens out.
        // They take a see-through shell for a solid one too. Photon sees an ordinary surface in what shines unless it is made of one of its bright materials
        GlowPatch.of(EYES, "(\\bbase_color\\s*=\\s*[^;]*\\*\\s*tint;)([\\s\\S]*?)\\bfloat\\(material_mask\\)", """
            $1
                %s base_color = flansmodultimateThinned(base_color);
                else %s if (base_color.a < 0.9) flansmodultimateThinOut(pow(base_color.a, 2.2));$2float(abs(%s - %s) < 0.25 ? 32u : material_mask)""".formatted(GLOWING, ANY_GLOW, GLOW, LIT_SURFACE)),
        // In daylight Noble's eyes are almost black. Without ambient light they are told from its other bright surfaces when it lights them
        GlowPatch.of(EYES, "(albedoTexture\\s*\\*=\\s*vertexColor;)([\\s\\S]*?material\\.lightmap\\s*=\\s*vec2\\(lightmapCoords\\.x,\\s*0\\.0\\);)", """
            $1
                %s albedoTexture = flansmodultimateThinned(albedoTexture);
                else %s if (albedoTexture.a < 0.9) flansmodultimateThinOut(pow(albedoTexture.a, 2.2));$2
                %s material.ao = 0.0;""".formatted(GLOWING, ANY_GLOW, ANY_GLOW)),
        GlowPatch.of("gbuffers_block", "lightmap\\.x\\s*=\\s*max\\(handLight,\\s*lightmap\\.x\\);", "$0\n    " + ANY_GLOW + " emission = 1.0;"),
        // SEUS PTGI replaces the surface behind what it draws and knows no glow. A material of its own tells it apart when the pack lights the surfaces
        GlowPatch.of(EYES, SEUS_COLOUR + "([\\s\\S]*?)" + SEUS_MATERIAL, "$1" + SEUS_THINNED + "$2$3\n    " + ANY_GLOW + " gbuffer.materialID = 250.1 / 255.0;"),
        // Without a program for eyes it takes this one, which cannot store a colour where solid surfaces do
        GlowPatch.of("gbuffers_textured", SEUS_COLOUR + "([\\s\\S]*?OutputGBufferDataTransparent\\(gbuffer,\\s*(\\w+),\\s*(\\w+)\\);)", "$1" + SEUS_THINNED + """
            $2
                %s {
                    $3 = vec4(0.0, 0.0, PackTwo8BitTo16Bit(251.1 / 255.0, 0.0), 1.0);
                    $4 = vec4(EncodeNormal(gbuffer.geoNormal), PackTwo8BitTo16Bit(albedo.r, albedo.g), PackTwo8BitTo16Bit(albedo.b, 0.0));
                }""".formatted(ANY_GLOW)),
        GlowPatch.of("gbuffers_terrain", SEUS_MATERIAL, "$0\n    " + ANY_GLOW + " gbuffer.materialID = 250.1 / 255.0;"),
        GlowPatch.of("gbuffers_block", SEUS_MATERIAL, "$0\n    " + ANY_GLOW + " gbuffer.materialID = 250.1 / 255.0;"));
    // spotless:on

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
            """),
        // Bliss, its solid surfaces and then the others. It brightens its block light in the dark
        Patch.of("vec3 blockLightColor\\s*=\\s*doBlockLightLighting\\([^;]*\\);", """
            $0
            blockLightColor = flansmodultimateLightAt(blockLightColor, feetPlayerPos, slopednormal, mix(1.5, 45.0, clamp(exp(-10.0 * exposure), 0.0, 1.0)), 2.2);
            """),
        Patch.of("Indirect_lighting\\s*\\+=\\s*(doBlockLightLighting\\([^;]*\\));",
            "Indirect_lighting += flansmodultimateLight($1, mix(1.5, 45.0, clamp(exp(-10.0 * exposure), 0.0, 1.0)), 2.2);"),
        // Photon
        Patch.of("(vec3 get_block_lighting\\([\\s\\S]*?)return lighting;",
            "$1return flansmodultimateLightAt(lighting, scene_pos, flat_normal, 6.0, 2.2);"),
        // Noble, its solid surfaces and then the others
        Patch.of("(blockLightValue\\s*\\*\\s*getBlocklightFalloff\\(material\\.lightmap\\.x\\))([\\s\\S]*?Material material\\s*=\\s*getMaterial\\(vertexCoords\\);)([\\s\\S]*?lightingOut\\s*=\\s*computeDiffuse[\\s\\S]*?lightingOut\\s*\\*=\\s*exposure;)", """
            flansmodultimateLightAround($1, 30.0, 2.2, material.emission)$2
                    flansmodultimatePlace = flansmodultimatePosition(vec3(textureCoords, depth));
                    flansmodultimateFacing = normalize(mat3(gbufferModelViewInverse) * material.normal);
                    $3
                    if (material.emission > 0.99 && material.ao < 0.01) {
                        float flansmodultimateDay = flansmodultimatePeak(directIlluminance) * RCP_PI + flansmodultimatePeak(uniformSkyIlluminance);
                        lightingOut = material.albedo * min(max(flansmodultimateDay * 2.0, flansmodultimatePeak(blockLightValue) * 0.5) * exposure, 8.0);
                    }
            """),
        Patch.of("blockLightValue\\s*\\*\\s*getBlocklightFalloff\\(material\\.lightmap\\.x\\)(?=[\\s\\S]*\\btranslucentsOut\\b)",
            "flansmodultimateLightAround($0, 30.0, 2.2, max(material.emission, step(0.25, " + GLOW + ")))"),
        // Nostalgia, Kappa and UShader light the finished picture. Their block light is mixed with that of the sky, so its share is a guess.
        // No surface is brighter than 1, so what is above it glows by itself
        Patch.of("(vec3 sceneNormal\\s*=\\s*decodeNormal\\(tex1\\.xy\\);[\\s\\S]*?)sceneColor\\.rgb\\s*\\*=\\s*([^;]*\\bindirectLight\\b[^;]*);", """
            $1
            vec2 flansmodultimateShares = unpack2x8(tex1.z);
            flansmodultimateShares *= flansmodultimateShares;
            vec3 flansmodultimateTorch = indirectLight.rgb * flansmodultimateShares.x / (flansmodultimateShares.x + flansmodultimateShares.y * 4.0 + 0.001);
            vec3 flansmodultimateGlow = max(sceneColor.rgb - 1.0, vec3(0.0)) * 0.5;
            sceneColor.rgb *= $2 - flansmodultimateTorch
                + flansmodultimateLightAt(flansmodultimateTorch, flansmodultimatePosition(vec3(uv / flansmodultimateCount.w, sceneDepth)), sceneNormal, 0.7, 1.6);
            sceneColor.rgb += flansmodultimateGlow;
            """),
        Patch.of("(sceneColor\\.rgb\\s*\\*=\\s*[^;]*\\bindirectLight\\s*\\+\\s*)(emission|blockLight);", "$1flansmodultimateLight($2, 0.7, 1.6);"),
        // Tukel
        Patch.of("(vec3 localLight\\s*=\\s*)(combineBlockAndHeldLight\\([^;]*\\)|[^;]*\\bmax\\(blockL, handL\\));", "$1flansmodultimateLight($2, 2.0, 2.2);"),
        Patch.of("\\b(?:torchColor|vec3\\([\\d., ]+\\))\\s*\\*\\s*blockL\\b", "flansmodultimateLight($0, 2.0, 2.2)"),
        // SEUS PTGI, first where the sun shines
        seus("[\\s\\S]*?\\bcolorSunlight\\b", "flansmodultimatePeak(colorSunlight)"),
        seus("", "0.0"));
    // spotless:on

    /** How Nostalgia, Kappa and UShader shrink what they draw into a corner of the picture, which they enlarge at the end. */
    private static final Pattern PICTURE_SCALE = Pattern.compile("vec2 ViewProjectionDownscaling\\s*\\(vec2 Position\\)\\s*\\{\\s*return Position\\s*\\*\\s*([\\d.]+)");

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
        // Whether the surface belongs to the block that a light comes from
        bool flansmodultimateSource = false;
        // The share of the block light that kept its own colour
        float flansmodultimatePlain = 1.0;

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
                        flansmodultimateSource = flansmodultimateSource || reach < 1.0 && facing <= 0.0;
                        vec3 tinted = pow(colour.rgb / peak, vec3(curve)) * flansmodultimatePeak(blockLight);
                        float share = to.w * min(fade * 2.0, 1.0);
                        blockLight = mix(blockLight, tinted, share);
                        flansmodultimatePlain *= 1.0 - share;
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
            flansmodultimatePlace = flansmodultimatePosition(vec3(gl_FragCoord.xy * flansmodultimatePixel.xy / flansmodultimateCount.w, depth * 0.5 + 0.5));
            vec3 normal = cross(dFdx(flansmodultimatePlace), dFdy(flansmodultimatePlace));
            normal *= inversesqrt(max(dot(normal, normal), 1.0e-20));
            flansmodultimateFacing = dot(normal, flansmodultimatePlace) > 0.0 ? -normal : normal;
        }

        // Leaves out the more pixels the smaller the share is, other ones in each frame
        void flansmodultimateThinOut(float share) {
            vec2 place = gl_FragCoord.xy + 5.588238 * flansmodultimateCount.z;
            if (share <= fract(52.9829189 * fract(dot(place, vec2(0.06711056, 0.00583715))))) discard;
        }

        // Keeps the fewer pixels the darker the glow is, and those at full brightness
        vec4 flansmodultimateThinned(vec4 glow) {
            float peak = flansmodultimatePeak(glow.rgb);
            flansmodultimateThinOut(pow(peak * glow.a, 2.2));
            // Where it is strongest, something white usually shines behind it
            return vec4(mix(glow.rgb / peak, vec3(1.0), smoothstep(0.5, 0.75, peak * glow.a)), 1.0);
        }

        vec3 flansmodultimateLight(vec3 blockLight, float brightness, float curve) {
            return flansmodultimateLightAt(blockLight, flansmodultimatePlace, flansmodultimateFacing, brightness, curve);
        }

        // For packs that show what shines by itself so bright that a coloured light would change its colour
        vec3 flansmodultimateLightAround(vec3 blockLight, float brightness, float curve, float shining) {
            vec3 lit = flansmodultimateLight(blockLight, brightness, curve);
            return mix(lit, vec3(flansmodultimatePeak(blockLight) * 0.5), flansmodultimateSource ? 1.0 : shining);
        }
        """.formatted(BINDING, BLOCK, MAX_LIGHTS * VECTORS_PER_LIGHT);

    /**
     * SEUS PTGI traces the light of blocks that it knows and adds that of a held torch to each surface, where the coloured lights join it. Light
     * of other blocks is not in its picture, so it is added here in the colour of the block.
     *
     * @param part
     *            what the program contains besides
     * @param day
     *            how bright a white surface in the sun is
     */
    private static Patch seus(String part, String day)
    {
        return Patch.of("(GBufferData\\s+(\\w+)\\s*=\\s*GetGBufferData\\((\\w+)\\);" + part + "[\\s\\S]*?)\\b(\\w+)\\s*\\*=\\s*0?\\.001;(?=\\s*\\4\\s*=\\s*LinearToGamma\\(\\4\\);)", """
            $1
            float flansmodultimateMaterial = $2.materialID * 255.0;
            if (flansmodultimateMaterial > 249.5 && flansmodultimateMaterial < 251.5) {
                vec3 flansmodultimateColour = $2.albedo.rgb;
                if (flansmodultimateMaterial > 250.5) {
                    vec2 flansmodultimateStored = texture2DLod(colortex2, $3, 0.0).zw;
                    flansmodultimateColour = vec3(UnpackTwo8BitFrom16Bit(flansmodultimateStored.x), UnpackTwo8BitFrom16Bit(flansmodultimateStored.y).x);
                    flansmodultimateColour = TransformInputColor(GammaToLinear(flansmodultimateColour));
                }
                // White may outshine everything, but the pack turns a colour that is too bright into another one
                float flansmodultimateWhite = min(flansmodultimateColour.r, min(flansmodultimateColour.g, flansmodultimateColour.b)) / max(flansmodultimatePeak(flansmodultimateColour), 0.001);
                flansmodultimateWhite *= flansmodultimateWhite;
                $4 = flansmodultimateColour * max(%s * mix(8.0, 24.0, flansmodultimateWhite), mix(0.15, 1.0, flansmodultimateWhite));
            }
            else if ($2.depth < 1.0) {
                float flansmodultimateTorch = flansmodultimatePeak(colorTorchlight) * $2.mcLightmap.x * 0.0925;
                vec3 flansmodultimateLit = flansmodultimateLightAt(vec3(flansmodultimateTorch),
                    (gbufferModelViewInverse * vec4(GetViewPosition($3, $2.depth).xyz, 1.0)).xyz, normalize(mat3(gbufferModelViewInverse) * $2.normal), 0.18, 2.2);
                $4 += $2.albedo.rgb * (flansmodultimateSource ? vec3(0.15) : flansmodultimateLit - flansmodultimateTorch * flansmodultimatePlain);
            }
            $4 *= 0.001;""".formatted(day));
    }

    /**
     * @param program
     *            name of the program, such as {@code gbuffers_terrain}
     * @param source
     *            its text, with all includes and conditions resolved
     */
    static String apply(String program, String source)
    {
        if (program.startsWith(DISTANT_HORIZONS) || source.contains(BLOCK))
            return source;
        String glowing = applyGlow(program, source);
        // Only a fragment program knows the position of a pixel
        if (!glowing.equals(source) || source.contains("gl_Position"))
            return glowing;
        for (Patch patch : PATCHES)
        {
            Matcher matcher = patch.anchor.matcher(source);
            if (!matcher.find())
                continue;
            Matcher main = MAIN.matcher(matcher.replaceAll(patch.replacement));
            if (!main.find())
                return source;
            return declareLights(main.replaceFirst("$0\n    flansmodultimateStart();"));
        }
        return source;
    }

    /** The share of the picture's width and height that a pack draws in, if this program tells it. */
    static OptionalDouble pictureScale(String source)
    {
        Matcher matcher = PICTURE_SCALE.matcher(source);
        return matcher.find() ? OptionalDouble.of(Double.parseDouble(matcher.group(1))) : OptionalDouble.empty();
    }

    private static String applyGlow(String program, String source)
    {
        for (GlowPatch patch : GLOW_PATCHES)
        {
            Matcher matcher = patch.anchor.matcher(source);
            if (!patch.program.equals(program) || !matcher.find())
                continue;
            String patched = matcher.replaceAll(patch.replacement);
            return patch.lights ? declareLights(patched) : patched;
        }
        return source;
    }

    private static String declareLights(String source)
    {
        int start = endOfHead(source);
        return source.substring(0, start) + LIGHTS + source.substring(start);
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
