package com.flansmodultimate.client.render.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyHeldItemFramesTest
{
    /** The reload of a rifle, which shifts the gun by 0.7 blocks for the first-person view. */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aReloadTurnsTheGunWithoutLiftingItOutOfTheHand(boolean leftHand)
    {
        PoseStack pose = new PoseStack();
        pose.translate(3F, 1F, -2F);
        pose.mulPose(Axis.XP.rotationDegrees(40F));
        LegacyHeldItemFrames.beginHand(pose, leftHand);
        Matrix4f hand = new Matrix4f(pose.last().pose());
        LegacyHeldItemFrames.thirdPerson(pose);
        Matrix4f rest = new Matrix4f(pose.last().pose());
        Vector3f held = new Matrix4f(rest).invert().transformPosition(hand.getTranslation(new Vector3f()));

        PoseStack reload = new PoseStack();
        reload.mulPose(Axis.ZP.rotationDegrees(30F));
        reload.mulPose(Axis.XP.rotationDegrees(-30F));
        reload.translate(0.5F, 0F, -0.5F);
        LegacyHeldItemFrames.turnInHand(pose, hand, reload.last().pose());

        Matrix4f turned = pose.last().pose();
        assertEquals(0F, turned.transformPosition(new Vector3f(held)).distance(hand.getTranslation(new Vector3f())), 1.0E-4F);
        Vector3f before = rest.transformDirection(new Vector3f(1F, 0F, 0F));
        assertTrue(before.angle(turned.transformDirection(new Vector3f(1F, 0F, 0F))) > 0.4F);
    }
}
