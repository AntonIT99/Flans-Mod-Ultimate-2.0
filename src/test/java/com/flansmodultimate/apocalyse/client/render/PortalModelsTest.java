package com.flansmodultimate.apocalyse.client.render;

import com.flansmodultimate.platform.render.TestVertexSink;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalModelsTest
{
    @Test
    void thePortalSphereIsVisibleFromOutsideOnly()
    {
        Quads quads = new Quads();
        new TeleporterModel().render(new PoseStack(), quads, 0, 0);

        assertTrue(quads.vertices.size() > 500);
        for (Vector3f vertex : quads.vertices)
            assertTrue(vertex.length() < 1.0001F);
        quads.assertWoundOutwards();
    }

    @Test
    void thePowerCubeCoreIsCentredAndHalfABlockWide()
    {
        Quads quads = new Quads();
        new PowerCubeCoreModel().render(new PoseStack(), quads, 0, 0);

        assertEquals(24, quads.vertices.size());
        for (Vector3f vertex : quads.vertices)
        {
            assertEquals(0.25F, Math.abs(vertex.x), 1.0E-5F);
            assertEquals(0.25F, Math.abs(vertex.y), 1.0E-5F);
            assertEquals(0.25F, Math.abs(vertex.z), 1.0E-5F);
        }
    }

    private static final class Quads extends TestVertexSink
    {
        private final List<Vector3f> vertices = new ArrayList<>();

        @Override
        protected void accept(float x, float y, float z, float red, float green, float blue, float opacity, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
        {
            vertices.add(new Vector3f(x, y, z));
        }

        /** Back faces are culled, so a quad must run anticlockwise as seen from outside. */
        private void assertWoundOutwards()
        {
            int inwards = 0;
            for (int i = 0; i + 3 < vertices.size(); i += 4)
            {
                Vector3f a = vertices.get(i);
                Vector3f diagonal = new Vector3f(vertices.get(i + 2)).sub(a);
                Vector3f normal = diagonal.cross(new Vector3f(vertices.get(i + 3)).sub(vertices.get(i + 1)));
                Vector3f centre = new Vector3f(a).add(vertices.get(i + 1)).add(vertices.get(i + 2)).add(vertices.get(i + 3));
                if (normal.dot(centre) < 0F)
                    inwards++;
            }
            assertEquals(0, inwards);
        }
    }
}
