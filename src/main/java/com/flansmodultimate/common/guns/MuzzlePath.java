package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.entity.Shootable;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How the picture of a round gets from the muzzle of a hand-held weapon onto the round's true path, which starts at the shooter's eye.
 *
 * <p>
 * Purely visual: the round itself never leaves the path the server gave it. The picture starts at the muzzle and closes in on that path in
 * proportion to the distance flown, until both meet at what the round is about to strike, so the shot is still seen to land where it was aimed.
 * </p>
 */
public final class MuzzlePath
{
    /** The picture has joined the true path after this many blocks at the latest. */
    public static final double MAX_REACH = 48D;
    /** A muzzle farther than this from where the round starts belongs to a shooter who has since moved away. */
    private static final double MAX_OFFSET = 16D;
    /** Of the way to the target, the part a muzzle may be ahead of the start. A long weapon can reach past a target at arm's length. */
    private static final double MAX_LEAD = 0.5D;

    private final Vec3 start;
    private final Vec3 direction;
    private final double reach;
    private Vec3 offset = Vec3.ZERO;
    private double flown;
    private boolean settled;

    /**
     * @param start
     *            where the round's true path starts
     * @param direction
     *            where it flies, of any length
     * @param reach
     *            distance at which the picture has joined the true path
     */
    public MuzzlePath(Vec3 start, Vec3 direction, double reach)
    {
        this.start = start;
        this.direction = direction.normalize();
        this.reach = reach;
    }

    /** Lets the picture start at the given muzzle, or on the true path when there is none to start from. Does nothing once the start is settled. */
    @SuppressWarnings("java:S1940") // The negated comparison also turns down a muzzle that is not a finite point
    public void aimFrom(@Nullable Vec3 muzzle)
    {
        if (settled)
            return;
        offset = Vec3.ZERO;
        if (muzzle == null || reach <= 0D)
            return;
        Vec3 away = muzzle.subtract(start);
        if (!(away.lengthSqr() <= MAX_OFFSET * MAX_OFFSET))
            return;
        double excess = away.dot(direction) - reach * MAX_LEAD;
        offset = excess > 0D ? away.subtract(direction.scale(excess)) : away;
    }

    /**
     * Keeps the muzzle the picture starts at, if there is one, because a trail has been drawn from it. The shooter may lean or turn right after the
     * shot, and the rest of the trail would otherwise go on beside its first stretch.
     */
    public void settle()
    {
        settled = isOffset();
    }

    /** Whether the picture starts anywhere but on the true path. */
    public boolean isOffset()
    {
        return offset.lengthSqr() > 0D;
    }

    public void advance(double distance)
    {
        flown += distance;
    }

    /** Distance the round has flown since it was fired. */
    public double flown()
    {
        return flown;
    }

    /** How far the picture is from the true path once the round has flown the given distance. */
    public Vec3 offsetAt(double distance)
    {
        return distance >= reach ? Vec3.ZERO : offset.scale(1D - Math.max(0D, distance) / reach);
    }

    /** Distance to the first block or entity ahead, at most {@link #MAX_REACH}. */
    public static double reach(Level level, Entity round, @Nullable Entity shooter, Vec3 start, Vec3 direction)
    {
        Vec3 end = start.add(direction.normalize().scale(MAX_REACH));
        HitResult block = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, round));
        if (block.getType() != HitResult.Type.MISS)
            end = block.getLocation();
        double nearest = start.distanceTo(end);
        Entity vehicle = shooter == null ? null : shooter.getRootVehicle();
        for (Entity target : level.getEntities(round, new AABB(start, end),
            entity -> entity != shooter && entity.isPickable() && !(entity instanceof Shootable) && (vehicle == null || entity.getRootVehicle() != vehicle)))
        {
            Vec3 hit = target.getBoundingBox().clip(start, end).orElse(null);
            if (hit != null)
                nearest = Math.min(nearest, start.distanceTo(hit));
        }
        return nearest;
    }
}
