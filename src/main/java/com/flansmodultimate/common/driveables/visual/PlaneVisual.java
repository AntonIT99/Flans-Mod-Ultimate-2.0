package com.flansmodultimate.common.driveables.visual;

import com.flansmodultimate.common.driveables.EnumPlaneMode;
import com.flansmodultimate.common.driveables.ValkyrieAnimation;
import org.jetbrains.annotations.Nullable;

/** Propeller, rotor and control-surface motion of an aircraft. */
public interface PlaneVisual extends DriveableVisual
{
    EnumPlaneMode getPlaneMode();

    default boolean isAfterburnerBurning()
    {
        return false;
    }

    default boolean isLandingFlapsDeployed()
    {
        return false;
    }

    float getPropellerAngle();

    float getPrevPropellerAngle();

    /**
     * @param speedRatio
     *            speed of the rotor relative to the main one
     * @return rotor angle in degrees at the given partial tick
     */
    float getRotorRenderAngle(float partialTick, float speedRatio);

    float getFlapYaw();

    float getPrevFlapYaw();

    float getFlapPitchLeft();

    float getPrevFlapPitchLeft();

    float getFlapPitchRight();

    float getPrevFlapPitchRight();

    /** @return ground in blocks the legs at positive model Z have walked over, less what they went backwards */
    default double getLeftWalk(float partialTick)
    {
        return 0D;
    }

    /** @return the same for the legs at negative model Z */
    default double getRightWalk(float partialTick)
    {
        return 0D;
    }

    /** @return how far the legs are taken from standing into walking, from 0 to 1 */
    default float getWalkPose(float partialTick)
    {
        return 0F;
    }

    /** @return how high the feet are lifted in a step, from 0 to 1 */
    default float getWalkLift(float partialTick)
    {
        return 0F;
    }

    /** @return the transforming-fighter animation, or {@code null} for an ordinary aircraft */
    @Nullable
    ValkyrieAnimation getValkyrieAnimation();
}
