package com.flansmodultimate.common.driveables.visual;

/** Wheel and track motion of a ground vehicle. */
public interface VehicleVisual extends DriveableVisual
{
    /** @return rolling angle of the wheels, in degrees */
    float getWheelAngle();

    float getPrevWheelAngle();

    /** @return steering angle of the wheels, in degrees */
    float getWheelYaw();

    float getPrevWheelYaw();

    /** @return phase of the left track or walker leg cycle, from 0 to 1 */
    float getLeftTrackProgress();

    float getRightTrackProgress();

    /** @return how far the left track phase moved this tick; its sign tells forward from reverse */
    float getLeftTrackStep();

    float getRightTrackStep();

    /** @return whether another vehicle pulls it, so that it is drawn in its travelling position */
    default boolean isTowed()
    {
        return false;
    }

    /** @return how far a leaping walker has drawn up its legs, from 0 on the ground to 1 */
    default float getLeapPose(float partialTick)
    {
        return 0F;
    }

    /** @return degrees the fire control raises the drawn main gun by, above where it is aimed */
    default float getFireControlElevation(float partialTick)
    {
        return 0F;
    }
}
