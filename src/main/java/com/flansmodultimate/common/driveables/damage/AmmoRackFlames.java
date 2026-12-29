package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.hooks.ClientHooks;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * The column of fire, smoke and flares a pulse of an ammunition cook-off throws up, after the Labjac fork's
 * {@code fancyAmmoRackCookoff}: most of it stays low and a few pieces shoot far up. Client side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AmmoRackFlames
{
    /** The fork throws 95 of each kind every pulse, sent one packet each. */
    private static final int PIECES = 32;
    private static final double FLAME_SPREAD = 0.45D;
    private static final double FLAME_RISE = 3.5D;
    private static final double SMOKE_SPREAD = 0.75D;
    private static final double SMOKE_RISE = 3D;
    private static final double FLARE_SPREAD = 0.45D;
    private static final double FLARE_RISE = 4.6D;

    /** @param hull whether the hull burns, which throws molten metal about as well */
    public static void spawn(Vec3 centre, boolean hull, RandomSource random)
    {
        for (int piece = 0; piece < PIECES; piece++)
        {
            Vec3 at = centre.add(0D, 0.8D + random.nextDouble() * 0.3D, 0D);
            throwUp(FlanParticles.FLAME, at, velocity(random, FLAME_SPREAD, FLAME_RISE));
            throwUp(piece % 4 == 0 ? FlanParticles.SMOKE : FlanParticles.LARGE_SMOKE, at, velocity(random, SMOKE_SPREAD, SMOKE_RISE));
            throwUp(FlanParticles.FM_FLARE, at, velocity(random, FLARE_SPREAD, FLARE_RISE));
            if (hull && piece % 4 == 0)
                throwUp(FlanParticles.LAVA, at, Vec3.ZERO);
        }
    }

    /** @return a velocity in blocks per tick whose parts share one random factor, so fast pieces are rare */
    static Vec3 velocity(RandomSource random, double spread, double rise)
    {
        double strength = random.nextDouble();
        return new Vec3((random.nextDouble() * 2D - 1D) * strength * spread, random.nextDouble() * strength * rise, (random.nextDouble() * 2D - 1D) * strength * spread);
    }

    private static void throwUp(String particle, Vec3 at, Vec3 velocity)
    {
        ClientHooks.RENDER.spawnParticle(particle, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z, 1F);
    }
}
