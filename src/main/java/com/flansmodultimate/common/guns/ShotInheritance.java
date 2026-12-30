package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.entity.Driveable;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What the shots of a vehicle with {@code ShotsInheritSpeed} get of its speed: the share along the barrel. Speed to the side is left
 * out, so that they still go where the crosshair is. Speeds are in blocks per tick.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ShotInheritance
{
    /** Share of its own speed a shot fired against the flight of a fast vehicle keeps at least, so that it still leaves the barrel. */
    static final double MIN_SHARE = 0.1D;

    /** @return the speed the shooter adds to a shot in that direction; 0 for everybody but a vehicle that hands on its speed */
    public static double carrierSpeed(@Nullable Entity shooter, Vec3 direction)
    {
        if (!(shooter instanceof Driveable driveable) || driveable.getConfigType() == null || !driveable.getConfigType().isShotsInheritSpeed())
            return 0D;
        return along(driveable.getDeltaMovement(), direction);
    }

    /** @return the share of a velocity that points in the direction, negative against it */
    static double along(Vec3 velocity, Vec3 direction)
    {
        return velocity.dot(direction.normalize());
    }

    static float launchSpeed(float muzzleVelocity, double carrierSpeed)
    {
        return carrierSpeed == 0D ? muzzleVelocity : (float) Math.max(muzzleVelocity * MIN_SHARE, muzzleVelocity + carrierSpeed);
    }
}
