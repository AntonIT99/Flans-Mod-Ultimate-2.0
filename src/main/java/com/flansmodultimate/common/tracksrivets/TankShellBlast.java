package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.explosions.ExplosionScaling;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.types.DamageStats;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a high-explosive burst of Tracks &amp; Rivets does to Flan's driveables. The other mod breaks the blocks, hurts
 * living entities and plays the effects itself, so this explosion does nothing else.
 */
public final class TankShellBlast extends FlanExplosion
{
    /** The other mod rates a 75 mm high-explosive shell, which holds about 0.7 kg TNT, at 4. */
    static final double KG_TNT_PER_STRENGTH = 0.17D;

    private TankShellBlast(ServerLevel level, @Nullable Entity direct, @Nullable LivingEntity owner, Vec3 at, Stats stats)
    {
        super(level, direct, owner, at.x, at.y, at.z, stats, false, false, false, 0, 0, true);
    }

    /** Hurts the driveables in reach of a burst of the given strength on the other mod's scale. */
    public static void detonate(ServerLevel level, Vec3 at, @Nullable Entity direct, @Nullable Entity owner, double strength)
    {
        float charge = chargeKg(strength);
        if (charge <= 0F)
            return;
        Stats stats = stats(charge);
        AABB reach = new AABB(at, at).inflate(stats.blastRadius() + DriveableType.getMaxBulletDetectionRadius());
        if (!level.getEntitiesOfClass(Driveable.class, reach).isEmpty())
            detonate(level, direct, owner instanceof LivingEntity living ? living : null, at, stats);
    }

    static float chargeKg(double strength)
    {
        return Double.isFinite(strength) && strength > 0D ? (float) (strength * KG_TNT_PER_STRENGTH) : 0F;
    }

    private static Stats stats(float charge)
    {
        CommonConfigSnapshot config = ModCommonConfig.get();
        DamageStats blast = new DamageStats();
        blast.setDamage(ExplosionScaling.blastDamage(config.newDamageSystemExplosiveDamageReference(), charge));
        blast.calculate();
        return new Stats(0F, 0F, ExplosionScaling.blastRadius(config.newDamageSystemBlastRadiusReference(), charge), blast, 0F, 0F, new DamageStats(), charge);
    }

    // The explosion takes place in the constructor, as every one of Flan's does.
    @SuppressWarnings("java:S1848")
    private static void detonate(ServerLevel level, @Nullable Entity direct, @Nullable LivingEntity owner, Vec3 at, Stats stats)
    {
        new TankShellBlast(level, direct, owner, at, stats);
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
