package com.flansmodultimate.client.render.effects;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BladeEffectRendererTest
{
    @Test
    void theBladeExtendsFromItsBaseAndKeepsItsThickness()
    {
        Vector3f base = new Vector3f(1F, 2F, 3F);
        Vector3f axis = new Vector3f(1F, 2F, -2F).normalize();
        Vector3f across = new Vector3f(2F, -1F, 0F).normalize();
        Vector3f tip = new Vector3f(axis).mul(4F).add(base);
        Matrix4f half = BladeEffectRenderer.extensionMatrix(base, tip, 0.5F);

        assertNear(base, half.transformPosition(new Vector3f(base)));
        assertNear(new Vector3f(axis).mul(2F).add(base), half.transformPosition(new Vector3f(tip)));
        Vector3f edge = new Vector3f(across).mul(0.3F).add(base);
        assertNear(edge, half.transformPosition(new Vector3f(edge)));
    }

    @Test
    void aBladeWithoutLengthIsLeftAlone()
    {
        assertEquals(new Matrix4f(), BladeEffectRenderer.extensionMatrix(new Vector3f(1F), new Vector3f(1F), 0.5F));
    }

    @Test
    void theBladesOfAStaffExtendAwayFromEachOther()
    {
        Vector3f base = new Vector3f(0F, 0.25F, 0F);
        Vector3f tip = new Vector3f(0F, 1.25F, 0F);
        Vector3f secondBase = new Vector3f(base).negate();
        Vector3f secondTip = new Vector3f(tip).negate();

        assertNear(new Vector3f(0F, 0.5F, 0F), BladeEffectRenderer.extensionMatrix(base, tip, 0.25F).transformPosition(new Vector3f(tip)));
        assertNear(new Vector3f(0F, -0.5F, 0F), BladeEffectRenderer.extensionMatrix(secondBase, secondTip, 0.25F).transformPosition(new Vector3f(secondTip)));
    }

    @Test
    void flickerOnlyTakesItsShareOfTheLight()
    {
        for (long millis = 0L; millis < 5000L; millis += 7L)
        {
            assertEquals(1F, BladeEffectRenderer.flicker(0F, millis, 3));
            float strength = BladeEffectRenderer.flicker(0.3F, millis, 3);
            assertTrue(strength >= 0.7F - 1.0E-6F && strength <= 1F, () -> "strength " + strength);
        }
    }

    @Test
    void theTrailHasNoHardEdgeAtItsOldestEnd()
    {
        assertEquals(0F, BladeEffectRenderer.trailStrength(0.2F, 0, 10));
        assertEquals(0F, BladeEffectRenderer.trailStrength(1F, 9, 10));
        for (int section = 1; section < 10; section++)
            assertTrue(BladeEffectRenderer.trailStrength(0F, section, 10) >= BladeEffectRenderer.trailStrength(0F, section - 1, 10), "section " + section);
        assertTrue(BladeEffectRenderer.trailStrength(0F, 1, 2) > 0F);
    }

    private static void assertNear(Vector3f expected, Vector3f actual)
    {
        assertEquals(0F, expected.distance(actual), 1.0E-5F);
    }
}
