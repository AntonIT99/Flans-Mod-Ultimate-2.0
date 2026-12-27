package com.flansmodultimate.client.render.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

/**
 * Places the models of bows, which set {@code ModelGun.bow}: X points where the arrow flies, Y along the upper limb, and the
 * arrow passes through the origin, just above the hand.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BowHeldFrames
{
    private static final float FIRST_PERSON_SCALE = 0.62F;
    /** Lean of the lowered bow about the line of the arrow, with its upper limb towards the middle of the view, in degrees */
    private static final float FIRST_PERSON_REST_ROLL = 24F;
    private static final float FIRST_PERSON_REST_PITCH = -12F;
    /** An archer cants the bow a little to see past it */
    private static final float FIRST_PERSON_DRAWN_ROLL = -14F;
    /** Degrees by which the upper limb of a bow carried in a lowered hand is lifted */
    private static final float THIRD_PERSON_CARRY_LIFT = 35F;

    /**
     * From vanilla's first-person item origin to the bow, in the axes of the gun frames.
     *
     * @param raised
     *            how far the bow is brought up in front of the eye, from 0 to 1
     */
    public static void firstPerson(PoseStack poseStack, float raised)
    {
        float share = raised * raised * (3F - 2F * raised);
        poseStack.translate(Mth.lerp(share, -0.02F, -0.20F), Mth.lerp(share, 0.06F, 0.33F), Mth.lerp(share, -0.35F, -0.22F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(share, FIRST_PERSON_REST_ROLL, FIRST_PERSON_DRAWN_ROLL)));
        poseStack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(share, FIRST_PERSON_REST_PITCH, 0F)));
        poseStack.mulPose(Axis.YP.rotationDegrees(90F));
        poseStack.scale(FIRST_PERSON_SCALE, FIRST_PERSON_SCALE, FIRST_PERSON_SCALE);
    }

    /**
     * From vanilla's third-person item origin, at the end of the arm: the bow stands across a raised arm.
     *
     * @param armRaised
     *            whether the arm points where the holder looks
     */
    public static void thirdPerson(PoseStack poseStack, boolean armRaised)
    {
        poseStack.translate(0F, 0F, 1.5F / 16F);
        if (!armRaised)
            poseStack.mulPose(Axis.XP.rotationDegrees(THIRD_PERSON_CARRY_LIFT));
        poseStack.mulPose(Axis.YP.rotationDegrees(90F));
    }

    /** Lays a dropped bow flat. */
    public static void ground(PoseStack poseStack)
    {
        poseStack.mulPose(Axis.XP.rotationDegrees(90F));
    }
}
