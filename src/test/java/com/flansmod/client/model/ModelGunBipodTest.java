package com.flansmod.client.model;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.types.GunType;
import com.mojang.blaze3d.vertex.PoseStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModelGunBipodTest
{
    /** Hinge below the muzzle, with the legs folded back along the barrel */
    private static final float HINGE = 0.9F;
    private static final float LEG = 0.4F;

    @Test
    void theLegsStayInPlaceWhileFolded()
    {
        assertPoint(foot(true, 0F, 0F), HINGE - LEG, 0F, 0.02F);
        assertPoint(foot(false, 0F, 0F), HINGE - LEG, 0F, -0.02F);
    }

    @Test
    void theLegsStandBelowTheHingeAndSpreadToTheirSides()
    {
        float down = -LEG * (float) Math.cos(Math.toRadians(40D));
        float out = 0.02F + LEG * (float) Math.sin(Math.toRadians(40D));
        assertPoint(foot(true, 1F, 0F), HINGE, down, out);
        assertPoint(foot(false, 1F, 0F), HINGE, down, -out);
    }

    @Test
    void theFeetTurnOutwards()
    {
        // A foot bent down while folded points away from the gun once deployed
        assertTrue(foot(true, 1F, -0.05F).z > foot(true, 1F, 0F).z + 0.03F);
        assertTrue(foot(false, 1F, -0.05F).z < foot(false, 1F, 0F).z - 0.03F);
    }

    @Test
    void theLegsNeverCrossOnTheWay()
    {
        float side = foot(true, 0F, 0F).z;
        for (float deployed = 0.1F; deployed <= 1F; deployed += 0.1F)
        {
            assertTrue(foot(true, deployed, 0F).z > side);
            assertEquals(foot(true, deployed, 0F).z, -foot(false, deployed, 0F).z, 1.0E-4F);
            side = foot(true, deployed, 0F).z;
        }
    }

    @Test
    void theBipodFollowsTheStanceAndStartsFoldedOnAnotherGun()
    {
        GunType type = new GunType();
        GunAnimations animations = new GunAnimations();
        animations.followBipod(type, true);
        assertEquals(0F, animations.getBipodDeployment(1F));
        animations.update();
        float started = animations.getBipodDeployment(1F);
        assertTrue(started > 0F && started < 1F);
        for (int i = 0; i < 5; i++)
            animations.update();
        assertEquals(1F, animations.getBipodDeployment(0F), 1.0E-4F);

        animations.followBipod(type, false);
        for (int i = 0; i < 6; i++)
            animations.update();
        assertEquals(0F, animations.getBipodDeployment(0F), 1.0E-4F);

        animations.followBipod(type, true);
        animations.update();
        animations.followBipod(new GunType(), true);
        assertEquals(0F, animations.getBipodDeployment(1F));
    }

    private static org.joml.Vector3f foot(boolean right, float deployed, float bend)
    {
        ModelGun model = new ModelGun();
        model.setBipodHinge(new Vector3f(HINGE, 0F, 0.02F));
        model.setBipodTwistAngle(90F);
        model.setBipodSpreadAngle(40F);
        PoseStack poseStack = new PoseStack();
        model.applyBipodPose(poseStack, right, deployed);
        return poseStack.last().pose().transformPosition(new org.joml.Vector3f(HINGE - LEG, bend, right ? 0.02F : -0.02F));
    }

    private static void assertPoint(org.joml.Vector3f point, float x, float y, float z)
    {
        assertEquals(x, point.x, 1.0E-4F);
        assertEquals(y, point.y, 1.0E-4F);
        assertEquals(z, point.z, 1.0E-4F);
    }
}
