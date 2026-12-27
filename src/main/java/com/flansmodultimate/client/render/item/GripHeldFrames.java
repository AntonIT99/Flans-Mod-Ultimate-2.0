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
    /** Long weapons lean away from the holder, as their heads would otherwise leave the screen */
    private static final float FIRST_PERSON_LONG_LEAN = -20F;
    /** Height of the tip above the grip, in model units, from which a weapon counts as long */
    private static final float LONG_TIP_HEIGHT = 16F;
    /** On top of vanilla's movement of the arm, which already raises it for the throw */
    private static final float FIRST_PERSON_THROW_LEAN = -25F;
    private static final float THIRD_PERSON_LEAN = -10F;
    /** Upright while the arm hangs down */
    private static final float THIRD_PERSON_STANDARD_LEAN = 70F;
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

    /**
     * Leans the weapon about its grip in first person, last of all movements.
     *
     * @param tipHeight
     *            height of the tip above the grip, in model units
     */
    public static void leanFirstPerson(PoseStack poseStack, float tipHeight, boolean chargingThrow)
    {
        float rest = tipHeight >= LONG_TIP_HEIGHT ? FIRST_PERSON_LONG_LEAN : FIRST_PERSON_LEAN;
        poseStack.mulPose(Axis.ZP.rotationDegrees(chargingThrow ? FIRST_PERSON_THROW_LEAN : rest));
    }

    /** Leans the weapon about its grip in third person, last of all movements. */
    public static void leanThirdPerson(PoseStack poseStack, boolean chargingThrow)
    {
        poseStack.mulPose(Axis.ZP.rotationDegrees(chargingThrow ? THIRD_PERSON_THROW_LEAN : THIRD_PERSON_LEAN));
    }

    /**
     * Stands a standard upright beside its holder, last of all movements.
     *
     * @param lift
     *            how far it is raised in the hand, in model units
     */
    public static void carryStandard(PoseStack poseStack, float lift)
    {
        poseStack.mulPose(Axis.ZP.rotationDegrees(THIRD_PERSON_STANDARD_LEAN));
        poseStack.translate(0F, lift / 16F, 0F);
    }

    /** Turns the front of a standard out of its item frame. */
    public static void frameStandard(PoseStack poseStack)
    {
        poseStack.mulPose(Axis.YP.rotationDegrees(-90F));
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
