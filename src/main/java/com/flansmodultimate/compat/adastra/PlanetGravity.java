package com.flansmodultimate.compat.adastra;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

/** Turns the gravity of a planet into an environment for flight. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PlanetGravity
{
    /**
     * Flight as on Earth but for the gravity. Wings carry without air too, or no aircraft could be landed.
     *
     * @param gravity
     *            as a share of Earth's
     * @return null for the gravity of Earth and for values that make no sense
     */
    @Nullable
    static FlightEnvironment environment(float gravity)
    {
        if (!Float.isFinite(gravity) || gravity <= 0F || gravity == 1F)
            return null;
        FlightEnvironment earth = FlightEnvironment.DEFAULT;
        return new FlightEnvironment(gravity, earth.dragFactor(), earth.air(), earth.zeroHeight(), earth.kmhPerMglt(), earth.climbTop(), earth.climbStart(), earth.climbStrength());
    }
}
