package com.flansmodultimate.client.damage;

import com.flansmodultimate.client.sound.SoundHelper;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.damage.DamageVisualCurves;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.types.PlaneType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The death of a ship that repulsors held up: explosions run along its hull from the stern to the bow while it sinks, and a
 * large one burns from several wounds for as long as its wreck does. All of it grows with the hull.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ShipDeathEffects
{
    /** Ticks the explosions go on, for each square root of a block of its length. */
    private static final double TICKS_PER_ROOT = 20D;
    /** Ticks between two explosions, on average. */
    private static final float INTERVAL = 9F;
    /** Length in blocks for which an explosion has the size of a vehicle's. */
    private static final double LENGTH_PER_SCALE = 45D;
    private static final float MIN_SCALE = 1.2F;
    private static final float MAX_SCALE = 16F;
    private static final float MAX_LOUDNESS = 48F;
    /** Places drawn for each explosion, of which the one closest to where they have got to along the hull is used. */
    private static final int CANDIDATES = 8;
    private static final int WOUNDS = 6;

    static boolean isShip(DamageEffectSource source)
    {
        return source.type() instanceof PlaneType type && type.isHasHover();
    }

    static void tick(DamageEffectSource source)
    {
        int age = source.wreckAge();
        if (age < 0 || !isShip(source) || source.parts().isEmpty() || DamageParticles.density() <= 0D || !(source.entity() instanceof Plane ship))
            return;
        double reach = source.type().getHullReach();
        double range = DamageParticles.LANDMARK_RANGE + reach;
        if (ship.position().distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > range * range)
            return;
        double length = 2D * Math.max(1D, reach);
        float scale = (float) Mth.clamp(length / LENGTH_PER_SCALE, MIN_SCALE, MAX_SCALE);
        RandomSource random = ship.level().random;
        double duration = TICKS_PER_ROOT * Math.sqrt(length);
        if (age < duration && random.nextFloat() < 1F / INTERVAL)
            explode(skinNear(source, ship, (2D * age / duration - 1D) * reach, random), scale * (0.6F + 0.7F * random.nextFloat()), source.motion(), reach, random);
        if (source.type().isLargeHull())
            burn(source, ship, scale, reach, random);
    }

    /** @return a place on the skin of the hull, about the given distance ahead of its position */
    private static Vec3 skinNear(DamageEffectSource source, Plane ship, double ahead, RandomSource random)
    {
        List<DriveablePart> parts = source.parts();
        Vec3 bow = ship.flightForwardVector();
        Vec3 best = ship.position();
        double nearest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < CANDIDATES; i++)
        {
            Vec3 at = onSkin(source, parts.get(random.nextInt(parts.size())), random);
            double off = Math.abs(at.subtract(ship.position()).dot(bow) - ahead);
            if (off < nearest)
            {
                nearest = off;
                best = at;
            }
        }
        return best;
    }

    /** @return a place on one of the sides or the top of the part */
    private static Vec3 onSkin(DamageEffectSource source, DriveablePart part, RandomSource random)
    {
        double x = random.nextDouble();
        double y = random.nextDouble();
        double z = random.nextDouble();
        return switch (random.nextInt(5))
        {
            case 0 -> source.pointInPart(part, 0D, y, z);
            case 1 -> source.pointInPart(part, 1D, y, z);
            case 2 -> source.pointInPart(part, x, y, 0D);
            case 3 -> source.pointInPart(part, x, y, 1D);
            default -> source.pointInPart(part, x, 1D, z);
        };
    }

    private static void explode(Vec3 at, float scale, Vec3 motion, double reach, RandomSource random)
    {
        DamageParticles.puff(DamageParticles.FLASH, at, motion.x, motion.y, motion.z, 1.3F * scale, 7, true, reach);
        for (int i = 0; i < 12; i++)
        {
            Vec3 out = scatter(random, 0.07D * scale);
            DamageParticles.puff(DamageParticles.FIRE, at, motion.x + out.x, motion.y + Math.abs(out.y), motion.z + out.z, (0.5F + 0.6F * random.nextFloat()) * scale, 16 + random.nextInt(16), true,
                reach);
        }
        for (int i = 0; i < 7; i++)
        {
            Vec3 out = scatter(random, 0.05D * scale);
            DamageParticles.puff(DamageParticles.BLACK_SMOKE, at, out.x, Math.abs(out.y), out.z, (0.7F + 0.6F * random.nextFloat()) * scale, 70 + random.nextInt(50), true, reach);
        }
        DamageParticles.sparks(DamageParticles.SPARK, at, 10, 0.2D + 0.1D * scale, random);
        SoundHelper.playDistantBlast(at, Math.min(MAX_LOUDNESS, 6F * scale));
    }

    private static Vec3 scatter(RandomSource random, double speed)
    {
        return new Vec3((random.nextDouble() - 0.5D) * 2D * speed, random.nextDouble() * speed, (random.nextDouble() - 0.5D) * 2D * speed);
    }

    /** Fires in the same places for everyone, with smoke above them that is seen from afar and goes on, thinner, when they are out. */
    private static void burn(DamageEffectSource source, Driveable ship, float scale, double reach, RandomSource random)
    {
        if (!ship.hasWreckSmoke())
            return;
        int lifetime = ship.getWreckLifetimeTicks();
        float fire = DamageVisualCurves.wreckFire(source.wreckAge(), lifetime) * source.load().fireStrength();
        float smoke = DamageVisualCurves.wreckSmoke(source.wreckAge(), lifetime);
        List<DriveablePart> parts = source.parts();
        RandomSource places = RandomSource.create(ship.getUUID().getMostSignificantBits());
        for (int i = 0; i < WOUNDS; i++)
        {
            DriveablePart part = parts.get(places.nextInt(parts.size()));
            Vec3 at = source.pointInPart(part, 0.1D + 0.8D * places.nextDouble(), part.getType() == EnumDriveablePart.CORE ? 0.9D : 1D, 0.1D + 0.8D * places.nextDouble());
            if (random.nextFloat() < 0.5F * fire)
                DamageParticles.puff(DamageParticles.FIRE, at.add(scatter(random, 0.4D * scale)), 0D, 0.03D * scale, 0D, (0.4F + 0.4F * random.nextFloat()) * scale, 14 + random.nextInt(12), true, reach);
            if (random.nextFloat() < 0.2F * smoke)
                DamageParticles.puff(fire > 0F ? DamageParticles.COLUMN_SMOKE : DamageParticles.THIN_SMOKE, at, 0D, 0.03D * scale, 0D, (0.6F + 0.4F * random.nextFloat()) * scale, 120 + random.nextInt(60),
                    true, reach);
        }
    }
}
