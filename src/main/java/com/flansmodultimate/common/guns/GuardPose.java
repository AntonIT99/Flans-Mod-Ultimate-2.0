package com.flansmodultimate.common.guns;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

/**
 * How the arms hold a weapon raised in a melee block: the hand in front of the chest, from where the default
 * {@code BlockStanceRotate} leads the blade past the face to the other side. The client renders these angles and the server
 * builds its hitboxes from them.
 *
 * <p>
 * The arms follow the head only in part, and not at all downwards, so that the blade never passes through the head.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GuardPose
{
    private static final float ARM_PITCH = -1F;
    private static final float ARM_YAW = -0.45F;
    private static final float SUPPORT_ARM_PITCH = -1.1F;
    private static final float SUPPORT_ARM_YAW = -0.8F;
    /** Share of the head's rotation the arms follow, and how far they do, in radians */
    private static final float HEAD_SHARE = 0.5F;
    private static final float MAX_HEAD_PITCH = 1F;
    private static final float MAX_HEAD_YAW = Mth.PI / 6F;

    /**
     * @param headPitch
     *            pitch of the head, down positive, in radians
     * @param supporting
     *            whether this is the free arm at the grip rather than the one holding the weapon
     * @return the pitch of the arm, in radians
     */
    public static float armPitch(float headPitch, boolean supporting)
    {
        return (supporting ? SUPPORT_ARM_PITCH : ARM_PITCH) + HEAD_SHARE * Mth.clamp(headPitch, -MAX_HEAD_PITCH, 0F);
    }

    /**
     * @param headYaw
     *            yaw of the head relative to the body, in radians
     * @param side
     *            1 for the right arm, -1 for the left
     * @param supporting
     *            whether this is the free arm at the grip rather than the one holding the weapon
     * @return the yaw of the arm, in radians
     */
    public static float armYaw(float headYaw, float side, boolean supporting)
    {
        return side * (supporting ? SUPPORT_ARM_YAW : ARM_YAW) + HEAD_SHARE * Mth.clamp(Mth.wrapDegrees(headYaw * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD, -MAX_HEAD_YAW, MAX_HEAD_YAW);
    }
}
