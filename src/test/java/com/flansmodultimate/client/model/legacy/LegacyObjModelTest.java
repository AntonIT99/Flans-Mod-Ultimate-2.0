package com.flansmodultimate.client.model.legacy;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyObjModelTest
{
    private static final String MESH = """
        # two groups
        v 0 0 0
        v 1 0 0
        v 1 1 0
        v 0 1 0
        vt 0 0
        vt 1 0
        vt 1 1
        vt 0 1
        g Body_Color
        f 1/1 2/2 3/3 4/4
        o steer
        f 1/1 2/2 3/3
        """;

    @Test
    void groupsAreFoundByNameWhateverTheCase() throws IOException
    {
        LegacyObjModel.Mesh mesh = parse(MESH);

        assertEquals(2, mesh.groups().size());
        assertTrue(mesh.byName().containsKey("body_color"));
        assertTrue(mesh.byName().containsKey("steer"));
    }

    @Test
    void trianglesBecomeQuadsAndTextureVIsFlipped() throws IOException
    {
        LegacyObjModel.Mesh mesh = parse(MESH);
        LegacyObjModel.Group quad = mesh.byName().get("body_color").get(0);
        LegacyObjModel.Group triangle = mesh.byName().get("steer").get(0);

        assertEquals(4, quad.vertexCount());
        assertEquals(4, triangle.vertexCount());
        // First corner: position 0 0 0, texture 0 then 1 - 0, normal facing +Z.
        assertArrayEquals(new float[] {0F, 0F, 0F, 0F, 1F, 0F, 0F, 1F}, java.util.Arrays.copyOf(quad.vertices(), LegacyObjModel.FLOATS_PER_VERTEX));
    }

    @Test
    void legacyLocationsAreLowercasedAndJpegsReadAsPng()
    {
        LegacyResourceLocation location = new LegacyResourceLocation("minecraft:d33vaz/textures/model/VAZ_Main.jpg");

        assertEquals("minecraft", location.getNamespace());
        assertEquals("d33vaz/textures/model/vaz_main.png", location.getPath());
    }

    private static LegacyObjModel.Mesh parse(String text) throws IOException
    {
        return LegacyObjModel.parse(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
}
