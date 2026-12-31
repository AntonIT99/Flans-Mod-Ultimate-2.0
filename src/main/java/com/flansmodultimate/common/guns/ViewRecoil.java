package com.flansmodultimate.common.guns;

import lombok.Getter;
import lombok.Setter;

/**
 * The kick that shots without {@code FancyRecoil} give the shooter's view. Each tick both axes fade by the gun's recoil control, move the
 * view, and are pulled back towards where the shooter was aiming.
 */
public class ViewRecoil
{
    private static final float RETURN_SHARE = 0.2F;

    /** Upwards kick per tick, in degrees */
    @Getter @Setter
    private float pitch;
    /** Sideways kick per tick, in degrees, positive to the left */
    @Getter @Setter
    private float yaw;
    /** What the view still has to come back by */
    private float antiPitch;
    private float antiYaw;

    /** One tick's movement of the view: the kick, and the return that counters it. */
    public record Step(float pitchKick, float pitchReturn, float yawKick, float yawReturn) {}

    /**
     * @param control       share of the kick left after a tick; lower recovers faster
     * @param returnsPitch  whether the view sinks back down this tick
     */
    public Step update(float control, boolean returnsPitch)
    {
        if (pitch > 0F)
            pitch *= control;
        yaw *= control;

        antiPitch += pitch;
        antiYaw += yaw;
        Step step = new Step(pitch, returnsPitch ? antiPitch * RETURN_SHARE : 0F, yaw, antiYaw * RETURN_SHARE);
        antiPitch *= 1F - RETURN_SHARE;
        antiYaw *= 1F - RETURN_SHARE;
        return step;
    }

    public boolean isKicking()
    {
        return pitch > 0F || yaw != 0F;
    }
}
