package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The Labjac fork's helicopter hover hold: once the pilot engages it, the helicopter climbs or sinks back to the height
 * it was at, at most {@link #MAX_VERTICAL_SPEED} blocks a tick, and its horizontal drift is damped.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HoverHold
{
    /** Fastest climb or descent the hold commands, in blocks per tick. */
    public static final double MAX_VERTICAL_SPEED = 0.22D;
    /** Commanded vertical speed per block off the held height. */
    public static final double ALTITUDE_GAIN = 0.08D;
    /** Share of the gap to the commanded vertical speed closed each tick. */
    public static final double VERTICAL_RESPONSE = 0.18D;
    /** Share of horizontal speed kept each tick. */
    public static final double DRIFT_RETENTION = 0.985D;

    /**
     * @param velocity this tick's velocity from the rotor
     * @param altitudeError held height minus current height, in blocks
     * @return the velocity steered back to the held height, with its drift damped
     */
    public static Vec3 hold(Vec3 velocity, double altitudeError)
    {
        if (!Double.isFinite(altitudeError))
            return velocity;
        double commanded = Mth.clamp(altitudeError * ALTITUDE_GAIN, -MAX_VERTICAL_SPEED, MAX_VERTICAL_SPEED);
        double vertical = velocity.y + (commanded - velocity.y) * VERTICAL_RESPONSE;
        return new Vec3(velocity.x * DRIFT_RETENTION, vertical, velocity.z * DRIFT_RETENTION);
    }

    /**
     * Keeps an aircraft that cannot carry itself yet at its height. On its wings it keeps its forward speed, so that it can gather
     * the speed to fly. Its weight and what lift it has this tick are left out, or a heavy fall would outweigh the hold.
     *
     * @param winged whether it flies on its wings rather than on its lift
     * @param before velocity before this tick's flight
     * @param after velocity its own flight gives it this tick
     * @param altitudeError held height minus current height, in blocks
     */
    public static Vec3 station(boolean winged, Vec3 before, Vec3 after, double altitudeError)
    {
        Vec3 held = hold(new Vec3(after.x, before.y, after.z), altitudeError);
        return winged ? new Vec3(after.x, held.y, after.z) : held;
    }

    /**
     * @param before velocity before this tick's flight
     * @param after velocity its own flight gives it this tick
     * @return whether the aircraft stays up without the hold: on its lift once that outweighs it, on its wings from its takeoff speed
     */
    public static boolean carriesItself(boolean winged, float throttle, Vec3 before, Vec3 after, double takeoffSpeed)
    {
        if (throttle <= 0F)
            return false;
        return winged ? after.horizontalDistance() >= takeoffSpeed : after.y > before.y;
    }
}
