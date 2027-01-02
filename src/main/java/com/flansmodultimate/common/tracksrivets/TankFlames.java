package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.driveables.collision.DriveableSearch;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Lets the flamethrowers of Tracks &amp; Rivets set Flan's driveables alight, which their fuel does not look for. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TankFlames
{
    /** What the other mod's burning fuel does to a living entity it meets. */
    private static final float DAMAGE = 4F;
    /** Overlap of two steps in metres, which makes up for reading the flight backwards from its end. */
    private static final double OVERLAP = 0.05D;

    /**
     * Checks the stretch the fuel has just flown.
     *
     * @param fuel    the other mod's own object
     * @param seconds length of the step
     * @return whether the fuel splashed against a driveable and is gone
     */
    public static boolean strike(Object fuel, ServerLevel level, double seconds)
    {
        TracksRivetsHooks.Gulp gulp = TracksRivetsHooks.gulp(fuel);
        if (gulp == null)
            return false;
        Vec3 to = gulp.position();
        Vec3 velocity = gulp.velocity();
        Vec3 from = to.subtract(velocity.scale(seconds)).subtract(velocity.normalize().scale(OVERLAP));
        DriveableHit hit = firstHit(level, from, to, gulp.shooter());
        if (hit == null)
            return false;
        hit.getDriveable().hurtByForeignFlame(hit, TankShellHits.damageSource(level, "flame", null, gulp.shooter()), DAMAGE);
        return true;
    }

    @Nullable
    private static DriveableHit firstHit(ServerLevel level, Vec3 from, Vec3 to, @Nullable Entity shooter)
    {
        DriveableHit first = null;
        double nearest = Double.MAX_VALUE;
        for (Driveable driveable : DriveableSearch.reaching(level, null, new AABB(from, to)))
        {
            if (driveable.getConfigType() == null || shooter != null && driveable.isAboard(shooter))
                continue;
            DriveableHit hit = driveable.attackFromBullet(from, to.subtract(from)).stream().filter(DriveableHit.class::isInstance).map(DriveableHit.class::cast).findFirst().orElse(null);
            if (hit != null && hit.getHitPosition().distanceTo(from) < nearest)
            {
                first = hit;
                nearest = hit.getHitPosition().distanceTo(from);
            }
        }
        if (first == null)
            return null;
        HitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, first.getDriveable()));
        return block.getType() != HitResult.Type.MISS && block.getLocation().distanceTo(from) < nearest ? null : first;
    }
}
