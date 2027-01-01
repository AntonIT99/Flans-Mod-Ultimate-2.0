package com.flansmodultimate.client.render.light;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ColouredLightTest
{
    private static final int WIDTH = 1600;
    private static final int HEIGHT = 900;
    /** Looks along negative z. */
    private static final Matrix4f VIEW_PROJECTION = new Matrix4f().perspective((float) Math.toRadians(70D), (float) WIDTH / HEIGHT, 0.05F, 500F);

    private static ColouredLight at(float x, float y, float z, float radius)
    {
        Vector3f position = new Vector3f(x, y, z);
        return ColouredLight.around(position, position, 1F, 0F, 0F, radius, 1F);
    }

    @Test
    void lightAheadOnlyCoversItsPartOfTheScreen()
    {
        int[] bounds = at(0F, 0F, -40F, 4F).screenBounds(VIEW_PROJECTION, WIDTH, HEIGHT);

        assertNotNull(bounds);
        assertTrue(bounds[0] > WIDTH / 3 && bounds[0] + bounds[2] < WIDTH * 2 / 3);
        assertTrue(bounds[1] > HEIGHT / 3 && bounds[1] + bounds[3] < HEIGHT * 2 / 3);
        assertEquals(WIDTH / 2D, bounds[0] + bounds[2] / 2D, 1D);
    }

    @Test
    void lightAroundTheCameraCoversTheWholeScreen()
    {
        assertArrayEquals(new int[]{0, 0, WIDTH, HEIGHT}, at(0.5F, 0F, -1F, 6F).screenBounds(VIEW_PROJECTION, WIDTH, HEIGHT));
    }

    @Test
    void lightOutOfViewIsSkipped()
    {
        assertNull(at(0F, 0F, 40F, 4F).screenBounds(VIEW_PROJECTION, WIDTH, HEIGHT));
        assertNull(at(200F, 0F, -40F, 4F).screenBounds(VIEW_PROJECTION, WIDTH, HEIGHT));
    }

    @Test
    void coneIsNarrowerInsideThanOutside()
    {
        ColouredLight cone = ColouredLight.cone(new Vector3f(), new Vector3f(0F, 0F, -3F), 1F, 1F, 1F, 20F, 1F, 9F, 21F);

        assertEquals(1F, cone.direction().length(), 1.0E-5F);
        assertTrue(cone.innerCos() > cone.outerCos());
    }
}
