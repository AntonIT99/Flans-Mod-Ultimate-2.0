package com.flansmodultimate.common.tracksrivets;

import net.minecraft.util.Mth;

/**
 * One of Flan's rounds as the armour of a Tracks &amp; Rivets tank meets it.
 *
 * @param calibre        diameter in metres; below 0.015 the tank takes it for a bullet, which cannot break a track
 * @param massKg         mass of the projectile
 * @param penetrationMm  plate it defeats at the speed it arrives with
 * @param burstingCharge strength of the charge that goes off behind the plate, on the other mod's scale, 0 for solid shot
 */
record TankRound(double calibre, double massKg, double penetrationMm, double burstingCharge)
{
    /** Mass of a bullet over the cube of its calibre, in kg/m³: 7.92 mm to 14.5 mm rounds weigh 21000 to 26000. */
    private static final double BULLET_BULK = 23000D;
    /** The same for shells, which are stubbier: 20 mm to 88 mm armour-piercing shells weigh 13500 to 18500. */
    private static final double SHELL_BULK = 15000D;
    private static final double HEAVIEST_BULLET_KG = 0.07D;
    private static final double MIN_CALIBRE = 0.005D;
    private static final double MAX_CALIBRE = 0.5D;
    /** Explosive share of the mass above which a shell is high explosive, whose blast Flan's own explosion deals outside. */
    private static final double MAX_BURSTING_SHARE = 0.05D;

    /**
     * @param massGrams     mass of the projectile, 0 when its definition gives none
     * @param penetrationMm penetration on arrival, 0 when it is not rated
     * @param explosiveKg   explosive it carries, in kg TNT
     * @param shapedOrSquash whether it is a HEAT or HESH warhead, which has no charge left behind the plate
     */
    static TankRound of(float massGrams, float penetrationMm, float explosiveKg, boolean shapedOrSquash)
    {
        double penetration = positive(penetrationMm);
        double mass = positive(massGrams) / 1000D;
        double calibre;
        if (mass > 0D)
            calibre = Math.cbrt(mass / (mass <= HEAVIEST_BULLET_KG ? BULLET_BULK : SHELL_BULK));
        else
        {
            // A gun of the period defeats about its own calibre.
            calibre = Mth.clamp(penetration / 1000D, 0.008D, 0.15D);
            mass = calibre * calibre * calibre * (calibre < 0.015D ? BULLET_BULK : SHELL_BULK);
        }
        double explosive = positive(explosiveKg);
        boolean bursts = !shapedOrSquash && explosive > 0D && explosive <= mass * MAX_BURSTING_SHARE;
        // The other mod gives armour-piercing shells charges from 0.5 to 1.4.
        double charge = bursts ? Math.min(1.4D, 0.5D + explosive * 8D) : 0D;
        return new TankRound(Mth.clamp(calibre, MIN_CALIBRE, MAX_CALIBRE), mass, penetration, charge);
    }

    private static double positive(float value)
    {
        return Float.isFinite(value) && value > 0F ? value : 0D;
    }
}
