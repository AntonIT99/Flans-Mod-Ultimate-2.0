package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.damage.DriveableExplosion;

/**
 * The Labjac fork's {@code Kamikaze} warhead: an aircraft, typically an FPV drone, that goes off when it strikes something or when
 * its pilot pulls the trigger, and is gone afterwards.
 *
 * @param manualDetonation
 *            {@code KamikazeManualDetonation}: the primary trigger sets it off once it is armed
 * @param armDelay
 *            {@code KamikazeArmDelay}: ticks after the aircraft appears before it can go off
 * @param impactSpeed
 *            {@code KamikazeImpactSpeed}: blocks per tick the aircraft needs for a strike to set it off
 * @param fuse
 *            what a strike sets it off on
 * @param direct
 *            the damage the strike itself does to what it hits
 * @param blast
 *            the explosion, with {@code KamikazeExplosionRadius} and its damage multipliers; no fire
 */
public record KamikazeWarhead(boolean manualDetonation, int armDelay, float impactSpeed, Fuse fuse, DirectHit direct, DriveableExplosion blast)
{
    /** The fork's longest arm delay, a minute. */
    public static final int MAX_ARM_DELAY = 1200;
    public static final float DEFAULT_IMPACT_SPEED = 0.2F;
    public static final float MAX_IMPACT_SPEED = 4F;
    public static final int MAX_ARMOR_PEN = 1000;
    public static final float MAX_EXPLOSION_RADIUS = 128F;

    /** {@code KamikazeDetonateOnBlockImpact}, {@code KamikazeDetonateOnEntityImpact} and {@code KamikazeDetonateOnDriveableImpact}. */
    public record Fuse(boolean onBlock, boolean onEntity, boolean onDriveable)
    {}

    /**
     * The strike's own damage: {@code KamikazeDamageVsLiving} to a living thing hit, and {@code KamikazeDamageVsVehicles} or
     * {@code KamikazeDamageVsPlanes} to the part of a driveable hit, which its armour may stop.
     *
     * @param heat
     *            {@code KamikazeHEAT}: the part's armour is read against a shaped charge
     * @param armorPen
     *            {@code KamikazeArmorPen}: millimetres of armour the strike gets through
     */
    public record DirectHit(boolean heat, int armorPen, float damageVsLiving, float damageVsVehicles, float damageVsPlanes)
    {
        /**
         * The fork's rule for armour: a strike stopped by nine tenths of the armour does nothing, one stopped by the whole of it does
         * half its damage, and one that gets through does all of it.
         */
        public float throughArmor(float damage, float armorMm)
        {
            if (!Float.isFinite(armorMm) || armorMm <= 0F)
                return damage;
            if (armorPen <= armorMm * 0.9F)
                return 0F;
            return armorPen <= armorMm ? damage * 0.5F : damage;
        }
    }

    /** @return whether the warhead can go off this long after the aircraft appeared */
    public boolean isArmed(int ticksExisted)
    {
        return ticksExisted >= armDelay;
    }
}
