package com.flansmodultimate.common.explosions;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.DriveableType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What an explosion of another mod does to Flan's driveables. The other mod breaks the blocks, hurts living entities
 * and plays the effects itself, so this explosion does nothing else.
 */
public final class DriveableBlast extends FlanExplosion
{
    private DriveableBlast(ServerLevel level, @Nullable Entity direct, @Nullable LivingEntity owner, Vec3 at, Stats stats)
    {
        super(level, direct, owner, at.x, at.y, at.z, stats, false, false, false, 0, 0, true);
    }

    /** Hurts the driveables in reach, if there are any. */
    // The explosion takes place in the constructor, as every one of Flan's does.
    @SuppressWarnings("java:S1848")
    public static void detonate(ServerLevel level, Vec3 at, @Nullable Entity direct, @Nullable Entity owner, Stats stats)
    {
        AABB reach = new AABB(at, at).inflate(stats.blastRadius() + DriveableType.getMaxBulletDetectionRadius());
        if (!level.getEntitiesOfClass(Driveable.class, reach).isEmpty())
            new DriveableBlast(level, direct, owner instanceof LivingEntity living ? living : null, at, stats);
    }

    @Override
    public void explode()
    {
        hurtDriveables();
    }

    /** The other mod shows and sounds its own burst. */
    @Override
    public void finalizeExplosion(boolean spawnParticles)
    {
        // Nothing is left to do.
    }
}
