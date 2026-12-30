package com.flansmodultimate.client.render.layer;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FemaleShapeTest
{
    private static final float SHEET = 64F;

    @Test
    void theChestShowsWhatTheSkinHasThere()
    {
        for (FemaleShape.Corner[] face : FemaleShape.faces(false))
            for (FemaleShape.Corner corner : face)
            {
                assertEquals(24F + corner.x(), corner.u() * SHEET, 1E-4F);
                assertEquals(20F + corner.y(), corner.v() * SHEET, 1E-4F);
            }
    }

    @Test
    void theSecondLayerLiesOutsideTheFirst()
    {
        FemaleShape.Corner[][] skin = FemaleShape.faces(false);
        FemaleShape.Corner[][] jacket = FemaleShape.faces(true);
        for (int face = 0; face < skin.length; face++)
            for (int i = 0; i < skin[face].length; i++)
            {
                assertTrue(jacket[face][i].z() < skin[face][i].z());
                assertTrue(Math.abs(jacket[face][i].x()) > Math.abs(skin[face][i].x()));
                assertEquals(skin[face][i].u(), jacket[face][i].u());
                assertEquals(16F, (jacket[face][i].v() - skin[face][i].v()) * SHEET, 1E-4F);
            }
    }

    @Test
    void theFacesLookOutwards()
    {
        FemaleShape.Corner[][] faces = FemaleShape.faces(false);
        assertTrue(front(faces[0]).z < -0.9F);
        assertTrue(front(faces[1]).y > 0.5F);
        assertTrue(front(faces[2]).x < -0.9F);
        assertTrue(front(faces[3]).x > 0.9F);
    }

    private static Vector3f front(FemaleShape.Corner[] face)
    {
        return FemaleShape.normal(face);
    }
}
