package com.flansmodultimate.client.render.light;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.List;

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
        "color.rgb = pow(color.rgb, vec3(2.2)); color.rgb *= mix(vec3(1.0), blockLight, lm.x);"
    })
    void addsTheLightsToTheOtherPacks(String statement)
    {
        String patched = ShaderPackPatches.apply("gbuffers_terrain", "#version 130\nvoid main() {\n" + statement + "\n}\n");

        String program = patched.substring(patched.indexOf("void main()"));
        assertTrue(program.contains("flansmodultimateLight(") || program.contains("flansmodultimateLightAt("));
        assertEquals(program.chars().filter(c -> c == '(').count(), program.chars().filter(c -> c == ')').count());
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

        ShaderPackLights.write(out, List.of(light), new Matrix4f(), new Matrix4f().scaling(2F), 200, 100);

        float[] header = new float[24];
        float[] written = new float[16];
        out.get(header).get(written);
        assertFalse(out.hasRemaining());
        assertEquals(0.5F, header[0]);
        assertArrayEquals(new float[]{0.005F, 0.01F, 2F, 0F, 1F, 0F, 0F, 0F}, Arrays.copyOfRange(header, 16, 24));
        assertArrayEquals(new float[]{1F, 2F, 3F, 7F, 4F, 5F, 6F, 0.3F, 2F, 1F, 0.5F, 0.9F, 0F, 1F, 0F, 0.8F}, written);
    }
}
