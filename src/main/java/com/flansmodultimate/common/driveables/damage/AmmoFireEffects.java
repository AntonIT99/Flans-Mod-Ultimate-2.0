package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.outside.OutsideViews;
import com.flansmodultimate.platform.PlatformSounds;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** What an ammunition fire looks and sounds like while it smoulders, is put out and burns. Server side, seen by everyone near. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AmmoFireEffects
{
    private static final int SMOKE_INTERVAL = 4;

    /** One tick of a smouldering fire: smoke and small flames out of the part, and a warning tone every second. */
    public static void smoulder(ServerLevel level, Vec3 centre, AmmoFire fire, long time)
    {
        if (time % SMOKE_INTERVAL == 0)
        {
            OutsideViews.showParticles(level, ParticleTypes.LARGE_SMOKE, centre.x, centre.y + 0.6D, centre.z, 3, 0.3D, 0.3D, 0.3D, 0.03D);
            OutsideViews.showParticles(level, ParticleTypes.SMALL_FLAME, centre.x, centre.y + 0.6D, centre.z, 3, 0.3D, 0.2D, 0.3D, 0.02D);
        }
        if (fire.warnsNow())
        {
            level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 1.2F, 1.8F);
            level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.FIRE_AMBIENT, SoundSource.NEUTRAL, 1.5F, 0.8F);
        }
    }

    public static void extinguished(ServerLevel level, Vec3 centre)
    {
        OutsideViews.showParticles(level, ParticleTypes.CLOUD, centre.x, centre.y + 0.6D, centre.z, 20, 0.4D, 0.4D, 0.4D, 0.05D);
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 1.5F, 0.9F);
    }

    /** One pulse of ammunition cooking off. */
    public static void cookOff(ServerLevel level, Vec3 centre)
    {
        OutsideViews.showParticles(level, ParticleTypes.LAVA, centre.x, centre.y + 0.5D, centre.z, 6, 0.4D, 0.3D, 0.4D, 0.1D);
        OutsideViews.showParticles(level, ParticleTypes.FLAME, centre.x, centre.y + 0.5D, centre.z, 8, 0.3D, 0.6D, 0.3D, 0.08D);
        OutsideViews.showParticles(level, ParticleTypes.LARGE_SMOKE, centre.x, centre.y + 1D, centre.z, 4, 0.3D, 0.5D, 0.3D, 0.04D);
        OutsideViews.showParticles(level, ParticleTypes.EXPLOSION, centre.x, centre.y + 0.5D, centre.z, 1, 0.2D, 0.2D, 0.2D, 0D);
        level.playSound(null, centre.x, centre.y, centre.z, PlatformSounds.genericExplode(), SoundSource.BLOCKS, 1.5F, 0.9F + level.random.nextFloat() * 0.3F);
    }
}
