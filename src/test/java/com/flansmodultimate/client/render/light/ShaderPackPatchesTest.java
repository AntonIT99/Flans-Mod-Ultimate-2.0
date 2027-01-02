package com.flansmodultimate.client.render.light;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.*;

class ShaderPackPatchesTest
{
    private static final String COMPLEMENTARY = """
        #version 130
        #extension GL_ARB_shader_image_load_store : enable

        uniform vec3 blocklightCol;
        void DoLighting(inout vec4 color) {
            vec3 blockLighting = lightmapXM * blocklightCol;
            vec3 finalDiffuse = pow2(directionShade * vanillaAO) * (blockLighting + pow2(sceneLighting) + minLighting) + pow2(emission);
        }
        void main() {
            DoLighting(color);
        }
        """;

    @Test
    void addsTheLightsBeforeThePackSumsUpItsOwn()
    {
        String patched = ShaderPackPatches.apply("gbuffers_terrain", COMPLEMENTARY);

        int call = patched.indexOf("blockLighting = flansmodultimateLight(blockLighting,");
        assertTrue(call > patched.indexOf("lightmapXM * blocklightCol"));
        assertTrue(call < patched.indexOf("vec3 finalDiffuse = pow2("));
    }

    @Test
    void findsTheSurfaceBeforeTheProgramSkipsPixels()
    {
        String patched = ShaderPackPatches.apply("gbuffers_terrain", COMPLEMENTARY);

        assertTrue(patched.contains("void main() {\n    flansmodultimateStart();"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        // BSL and its relatives
        "albedo *= max(sceneLighting + blockLighting + minLighting, vec3(0.0));",
        // Solas
        "diffuseAlbedo *= sceneLighting + blockLighting;",
        // Super Duper Vanilla
        "totalIllumination += toLinear(lightmapCurve(lmCoord.x) * blockLightColor);", "totalDiffuse += toLinear(lmCoord.x * blockLightColor);",
        // MakeUp
        "vec3 finalCandleColor = candleColor;", "realLight = omniLight + candleColor;",
        // Sildur's Vibrant
        "ambientC = max(vec3(0.0), ambientC); float d = depth0;",
        // Sildur's Enhanced Default
        "vec4 tex = texture2D(texture, texcoord.st) * texture2D(lightmap, lmcoord.xy) * color;",
        // Eclipse
        "color.rgb = pow(color.rgb, vec3(2.2)); color.rgb *= mix(vec3(1.0), blockLight, lm.x);",
        // Bliss
        "vec3 blockLightColor = doBlockLightLighting( vec3(1.0,0.75,0.5), lightmap.x, exposure, feetPlayerPos, lpvPos);",
        "Indirect_lighting += doBlockLightLighting( vec3(1.0,0.75,0.5), lightmap.x, exposure, feetPlayerPos, lpvPos);",
        // Noble
        "vec3 blockLight   = blockLightValue * getBlocklightFalloff(material.lightmap.x); translucentsOut = vec4(blockLight, 1.0);",
        // Nostalgia, Kappa and UShader
        "vec3 sceneNormal = decodeNormal(tex1.xy); sceneColor.rgb     *= directLight + indirectLight.rgb + emission;",
        "sceneColor.rgb     *= directLight * directCol + indirectLight + emission;", "sceneColor.rgb *= indirectLight + blockLight;",
        // Tukel
        "vec3 localLight = combineBlockAndHeldLight(\n blockL, torchColor, 1, 1, 1, 1, camDist, 1.0, flicker\n);",
        "vec3 localLight = END_BLOCK_LIGHT_COLOR * flicker * max(blockL, handL);", "vec3 torchCol = vec3(1.55, 0.64, 0.16) * blockL;",
        // SEUS PTGI, with the sun and without
        "GBufferData v=GetGBufferData(Texcoord); r+=colorSunlight; r*=.001;\n r=LinearToGamma(r);", "GBufferData v=GetGBufferData(Texcoord); n*=.001;\n n=LinearToGamma(n);"
    })
    void addsTheLightsToTheOtherPacks(String statement)
    {
        String patched = ShaderPackPatches.apply("gbuffers_terrain", "#version 130\nvoid main() {\n" + statement + "\n}\n");

        String program = patched.substring(patched.indexOf("void main()"));
        assertTrue(program.contains("flansmodultimateLight"));
        assertEquals(program.chars().filter(c -> c == '(').count(), program.chars().filter(c -> c == ')').count());
    }

    @Test
    void addsTheLightsToFunctionsAboveTheProgram()
    {
        String photon = "#version 400\nvec3 get_block_lighting(vec3 scene_pos, vec3 flat_normal) {\n    return lighting;\n}\nvoid main() {\n}\n";
        String noble = """
            #version 430
            vec3 computeDiffuse() {
                vec3 blockLight   = blockLightValue * getBlocklightFalloff(material.lightmap.x);
            }
            void main() {
                Material material = getMaterial(vertexCoords);
                lightingOut = computeDiffuse();
                lightingOut *= exposure;
            }
            """;

        assertTrue(ShaderPackPatches.apply("deferred4", photon).contains("return flansmodultimateLightAt(lighting, scene_pos, flat_normal,"));
        String patched = ShaderPackPatches.apply("deferred3", noble);
        assertTrue(patched.indexOf("lightingOut = material.albedo * min(") > patched.indexOf("lightingOut *= exposure;"));
        assertTrue(patched.contains("vec3 blockLight   = flansmodultimateLightAround(blockLightValue * getBlocklightFalloff(material.lightmap.x),"));
        assertTrue(patched.indexOf("flansmodultimatePlace = flansmodultimatePosition(vec3(textureCoords") > patched.indexOf("getMaterial(vertexCoords)"));
    }

    @Test
    void findsTheShareOfThePictureThatAPackDrawsIn()
    {
        String shrinking = "vec2 ViewProjectionDownscaling(vec2 Position) {\n    return Position * 0.75 - (1-0.75);\n}\n";

        assertEquals(OptionalDouble.of(0.75), ShaderPackPatches.pictureScale(shrinking));
        assertEquals(OptionalDouble.empty(), ShaderPackPatches.pictureScale("void main() {\n}\n"));
    }

    @Test
    void handsTheColourOfTheGlowThroughMakeUp()
    {
        String vertex = "varying vec2 texcoord;\nvoid main() {\n    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;\n    gl_Position = ftransform();\n}\n";
        String fragment = "varying vec2 texcoord;\nvoid main() {\n    vec4 blockColor = texture2D(tex, texcoord);\n}\n";

        String first = ShaderPackPatches.apply("gbuffers_spidereyes", vertex);
        String second = ShaderPackPatches.apply("gbuffers_spidereyes", fragment);

        assertTrue(first.contains("flansmodultimateTint = gl_Color;"));
        assertTrue(second.contains("blockColor *= flansmodultimateTint;"));
        assertTrue(first.contains("varying vec4 flansmodultimateTint;") && second.contains("varying vec4 flansmodultimateTint;"));
        assertSame(vertex, ShaderPackPatches.apply("gbuffers_textured", vertex));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        // Sildur's Vibrant
        "gbuffers_textured | gl_FragData[2] = utilEncode(newnormal.xyz, getPCSS); | gl_FragData[2] = vec4(0.0);",
        // Bliss
        "gbuffers_spidereyes | gl_FragData[0] = vec4(emissiveColor*0.1, Albedo.a * sqrt(color.a)); | gl_FragData[0].a = 2.0;",
        // Tukel
        "gbuffers_spidereyes | outData   = vec4(0.5, 1.0, 0.4, 0.75); | outNormal = vec4(0.0);",
        // Photon
        "gbuffers_spidereyes | base_color = read_tex(gtexture) * tint; float mask = float(material_mask); | flansmodultimateThinned(base_color);",
        // Noble
        "gbuffers_spidereyes | albedoTexture *= vertexColor; material.lightmap = vec2(lightmapCoords.x, 0.0); | flansmodultimateThinned(albedoTexture);",
        "gbuffers_block | lightmap.x = max(handLight, lightmap.x); | emission = 1.0;",
        // SEUS PTGI
        "gbuffers_block | gbuffer.materialID = (MAT_ID_DYNAMIC_ENTITY + 0.1) / 255.0; | gbuffer.materialID = 250.1 / 255.0;",
        "gbuffers_textured | albedo *= color; OutputGBufferDataTransparent(gbuffer, frag1, frag2); | frag1 = vec4("
    })
    void letsProgramsThatStoreSurfacesDrawTheGlow(String program, String statement, String expected)
    {
        String source = "#version 130\nvoid main() {\n" + statement + "\n}\n";

        String patched = ShaderPackPatches.apply(program, source);

        String main = patched.substring(patched.indexOf("void main()"));
        assertTrue(main.indexOf(expected) > main.indexOf("if (" + ShaderPackPatches.GLOW));
        assertTrue(main.indexOf("if (" + ShaderPackPatches.GLOW) > main.indexOf(statement));
        assertTrue(patched.contains("uniform " + ShaderPackPatches.BLOCK));
        assertSame(source, ShaderPackPatches.apply("gbuffers_basic", source));
    }

    @Test
    void makesPhotonTakeSolidGlowForABrightMaterial()
    {
        String patched = ShaderPackPatches.apply("gbuffers_spidereyes", "#version 400\nvoid main() {\nbase_color = read_tex(gtexture) * tint;\nfloat mask = float(material_mask);\n}\n");

        assertTrue(patched.contains("float mask = float(abs(flansmodultimateCount.y - 0.5) < 0.25 ? 32u : material_mask);"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        // Bliss
        "composite4 | vec4 TranslucentShader = texture2D(colortex2, texcoord); | TranslucentShader.a = 0.0001;"
    })
    void letsLaterProgramsKeepTheGlow(String program, String statement, String expected)
    {
        String source = "#version 130\nvoid main() {\n" + statement + "\n}\n";

        String patched = ShaderPackPatches.apply(program, source);

        assertTrue(patched.contains(expected));
        assertFalse(patched.contains(ShaderPackPatches.BLOCK));
        assertSame(source, ShaderPackPatches.apply("composite", source));
    }

    @Test
    void declaresTheLightsBelowVersionAndExtensions()
    {
        String patched = ShaderPackPatches.apply("gbuffers_terrain", COMPLEMENTARY);

        assertTrue(patched.startsWith("#version 130\n#extension GL_ARB_shader_image_load_store : enable\n"));
        int block = patched.indexOf("uniform " + ShaderPackPatches.BLOCK);
        assertTrue(block > patched.lastIndexOf("#extension"));
        assertTrue(block < patched.indexOf("uniform vec3 blocklightCol"));
    }

    @Test
    void leavesOtherProgramsAlone()
    {
        String unknown = COMPLEMENTARY.replace("finalDiffuse", "result");
        String vertex = COMPLEMENTARY.replace("DoLighting(color);", "gl_Position = vec4(0.0);");
        String part = COMPLEMENTARY.replace("main", "other");

        assertSame(unknown, ShaderPackPatches.apply("gbuffers_terrain", unknown));
        assertSame(vertex, ShaderPackPatches.apply("gbuffers_terrain", vertex));
        assertSame(part, ShaderPackPatches.apply("gbuffers_terrain", part));
        assertSame(COMPLEMENTARY, ShaderPackPatches.apply("dh_terrain", COMPLEMENTARY));
    }

    @Test
    void laysTheLightsOutAsTheProgramsReadThem()
    {
        // JOML writes matrices to native memory, without checking the kind of buffer
        FloatBuffer out = BufferUtils.createFloatBuffer(256);
        ColouredLight light = new ColouredLight(new Vector3f(1F, 2F, 3F), new Vector3f(4F, 5F, 6F), 1F, 0.5F, 0.25F, 7F, 2F, new Vector3f(0F, 1F, 0F), 0.9F, 0.8F, 0.3F);

        ShaderPackLights.write(out, List.of(light), new Matrix4f(), new Matrix4f().scaling(2F), 200, 100, 5, 0.75F);

        float[] header = new float[24];
        float[] written = new float[16];
        out.get(header).get(written);
        assertFalse(out.hasRemaining());
        assertEquals(0.5F, header[0]);
        assertArrayEquals(new float[]{0.005F, 0.01F, 2F, 0F, 1F, 0F, 5F, 0.75F}, Arrays.copyOfRange(header, 16, 24));
        assertArrayEquals(new float[]{1F, 2F, 3F, 7F, 4F, 5F, 6F, 0.3F, 2F, 1F, 0.5F, 0.9F, 0F, 1F, 0F, 0.8F}, written);
    }
}
