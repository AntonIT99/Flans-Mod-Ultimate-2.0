package com.flansmod.client.model;

import com.flansmodultimate.client.render.EnumRenderPass;
import com.flansmodultimate.platform.render.TestVertexSink;
import com.mojang.blaze3d.vertex.PoseStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModelBowTest
{
    private static final float BRACE = 2.5F;
    private static final float FULL_DRAW = 7F;

    @Test
    void theLimbsBendJustEnoughForTheStringToReachTheHand()
    {
        TestBow bow = new TestBow();
        for (boolean upper : new boolean[]{true, false})
        {
            float string = bow.distanceToNock(upper, 0F, BRACE);
            for (float progress = 0.1F; progress <= 1F; progress += 0.1F)
            {
                float nock = bow.nockDistance(progress);
                assertEquals(string, bow.distanceToNock(upper, bow.bend(upper, nock), nock), 0.01F, "the string neither stretches nor sags");
            }
            float[] rest = bow.tip(upper, 0F);
            float[] drawn = bow.tip(upper, bow.bend(upper, FULL_DRAW));
            assertTrue(drawn[0] < rest[0] - 0.5F, "the tip comes back towards the archer");
            assertTrue(Math.abs(drawn[1]) < Math.abs(rest[1]), "and in towards the arrow");
        }
        assertEquals(0F, bow.bend(true, BRACE - 0.3F), "a humming string does not push the limbs");
    }

    @Test
    void theArrowIsSeenOnlyWhileTheStringIsHeld()
    {
        GunAnimations animations = new GunAnimations();
        Bounds rest = render(animations);
        assertTrue(rest.front < 1.5F / 16F, "no arrow lies on a slack string");
        assertEquals(-BRACE / 16F, rest.back, 0.02F);

        animations.updateDraw(1F, 20F, 100D);
        Bounds drawn = render(animations);
        assertEquals((13F - FULL_DRAW) / 16F, drawn.front, 0.02F);
        assertEquals(-FULL_DRAW / 16F, drawn.back, 0.05F);
        assertEquals(1F, animations.getBowRaised());

        animations.updateDraw(-1F, 0F, 200D);
        assertEquals(rest.front, render(animations).front, 1.0E-4F);
        assertEquals(0F, animations.getBowRaised(), "the bow goes down again after the shot");
    }

    private static Bounds render(GunAnimations animations)
    {
        Bounds bounds = new Bounds();
        new TestBow().renderCustom(new PoseStack(), bounds, 0, 0, 1F, 1F, 1F, 1F, 1F, animations, EnumRenderPass.DEFAULT);
        assertTrue(bounds.vertices > 0 && bounds.vertices % 4 == 0);
        return bounds;
    }

    private static final class TestBow extends ModelBow
    {
        private TestBow()
        {
            super(64, 256, 8F, BRACE, FULL_DRAW);
            grip(0F, 16F, new float[][]{{-4F, 0.3F, 0.5F, 0.5F}, {0F, 0.3F, 0.5F, 0.5F}});
            limbs(new float[][]{{5F, 10F, 0.6F, 0.3F, 0.5F}, {5F, 15F, 0.4F, 0.1F, 0.2F}}, new float[][]{{4F, 10F, 0.6F, 0.3F, 0.5F}, {4F, 15F, 0.4F, 0.1F, 0.2F}});
            string(20F, 0.08F);
            arrow(28F, 13F, 0.15F, 1F, 0.3F);
            feathers(40F, 2F, 0.4F);
        }
    }

    private static final class Bounds extends TestVertexSink
    {
        private int vertices;
        private float front = Float.NEGATIVE_INFINITY;
        private float back = Float.POSITIVE_INFINITY;

        @Override
        protected void accept(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
        {
            vertices++;
            front = Math.max(front, x);
            back = Math.min(back, x);
            assertEquals(1F, normalX * normalX + normalY * normalY + normalZ * normalZ, 0.01F);
        }
    }
}
