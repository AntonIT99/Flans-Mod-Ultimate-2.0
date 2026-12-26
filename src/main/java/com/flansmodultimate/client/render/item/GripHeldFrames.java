package com.flansmodultimate.client.render.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Places the models of blades, spears and other weapons held by a grip, which set {@code ModelGun.tipHeight}: modelled
 * upright, with the grip at the origin and the tip straight above it.
 *
 * <p>
 * They sit in the hand where a flat handheld item would, turn over in the fist while a throw is charged and fly tip first.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GripHeldFrames
{
    /** How far the tip of a thrown weapon reaches ahead of its entity, in blocks, so only the tip sinks into a block */
    public static final float TIP_LEAD = 0.25F;

    private static final float FIRST_PERSON_SCALE = 0.6F;
    /** Lean of the held weapon about its side axis, in degrees; positive leans the tip back towards the holder */
    private static final float FIRST_PERSON_LEAN = 20F;
    private static final float FIRST_PERSON_THROW_LEAN = -25F;
    private static final float THIRD_PERSON_LEAN = -10F;
    /** The arm is drawn back over the shoulder, so the weapon turns over to keep its tip forward */
    private static final float THIRD_PERSON_THROW_LEAN = THIRD_PERSON_LEAN + 180F;

    /** From vanilla's first-person item origin to the fist, in the axes of the gun frames: X forward, Y up. */
    public static void firstPerson(PoseStack poseStack)
    {
        // Where vanilla's handheld item models put the grip of a sword
        poseStack.translate(1.13F / 16F, -1.3F / 16F, -0.5F / 16F);
        poseStack.mulPose(Axis.YP.rotationDegrees(90F));
        poseStack.scale(FIRST_PERSON_SCALE, FIRST_PERSON_SCALE, FIRST_PERSON_SCALE);
    }

    /** Leans the weapon about its grip, last of all movements. */
    public static void lean(PoseStack poseStack, boolean firstPerson, boolean chargingThrow)
    {
        float angle;
        if (firstPerson)
            angle = chargingThrow ? FIRST_PERSON_THROW_LEAN : FIRST_PERSON_LEAN;
        else
            angle = chargingThrow ? THIRD_PERSON_THROW_LEAN : THIRD_PERSON_LEAN;
        poseStack.mulPose(Axis.ZP.rotationDegrees(angle));
    }

    /** Lays a dropped weapon level, as an upright spear would stand halfway in the ground. */
    public static void ground(PoseStack poseStack)
    {
        poseStack.mulPose(Axis.ZP.rotationDegrees(-90F));
    }

    /**
     * From a thrown weapon's entity, with X along the flight path, to the weapon.
     *
     * @param tipHeight
     *            height of the tip above the grip in blocks, as drawn
     */
    public static void flight(PoseStack poseStack, float tipHeight)
    {
        poseStack.translate(TIP_LEAD - tipHeight, 0F, 0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(-90F));
    }
}
