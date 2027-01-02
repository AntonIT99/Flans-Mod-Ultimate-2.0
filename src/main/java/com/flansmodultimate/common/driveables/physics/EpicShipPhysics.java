package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Labjac naval damage rules, evaluated without a world or mutable entity state. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EpicShipPhysics
{
    private static final double RESPONSE = 0.35D;
    private static final float ROLL_STEP = (float) Math.toDegrees(0.0005D);
    private static final float PITCH_STEP = (float) Math.toDegrees(0.00025D);
    private static final float MAX_ROLL = (float) Math.toDegrees(1.5D);
    private static final float MAX_PITCH = (float) Math.toDegrees(0.6D);
    /** How far water on one side heels a hull that still holds, and how far water at one end trims it, in degrees. */
    private static final float MAX_FLOODING_LIST = 30F;
    private static final float MAX_FLOODING_TRIM = 10F;
    private static final float FLOODING_STEP = 0.1F;
    private static final float MIN_JAMMING_RUDDER = 0.5F;

    /** Undefined parts are healthy rather than zero-health naval compartments. */
    public record PartHealth(float health, float maximum)
    {
        public float ratio()
        {
            if (!Float.isFinite(maximum) || maximum <= 0F)
                return 1F;
            return Float.isFinite(health) ? Math.max(0F, Math.min(1F, health / maximum)) : 1F;
        }

        public boolean destroyed()
        {
            return ratio() <= 0F;
        }
    }

    /**
     * @param list
     *            the roll in degrees that water on one side heels a hull to while it still holds, likewise the trim
     */
    public record Damage(float buoyancyRatio, boolean bowLost, boolean sternLost, boolean portLost, boolean starboardLost, boolean midsectionLost, float list, float trim)
    {
        public boolean hullLost()
        {
            return bowLost || sternLost || portLost || starboardLost || midsectionLost;
        }

        public boolean sinking()
        {
            return buoyancyRatio < 0.1F || hullLost();
        }
    }

    public static Damage damage(PartHealth buoyancy, PartHealth bow, PartHealth stern, PartHealth port, PartHealth starboard, PartHealth midsection)
    {
        return new Damage(buoyancy.ratio(), bow.destroyed(), stern.destroyed(), port.destroyed(), starboard.destroyed(), midsection.destroyed(), 0F, 0F);
    }

    /** As {@link #damage}, for a hull that heels to the side it takes on water, by how much is aboard. */
    public static Damage listingDamage(PartHealth buoyancy, PartHealth bow, PartHealth stern, PartHealth port, PartHealth starboard, PartHealth midsection)
    {
        float water = 1F - buoyancy.ratio();
        return new Damage(buoyancy.ratio(), bow.destroyed(), stern.destroyed(), port.destroyed(), starboard.destroyed(), midsection.destroyed(),
            MAX_FLOODING_LIST * water * (starboard.ratio() - port.ratio()), MAX_FLOODING_TRIM * water * (stern.ratio() - bow.ratio()));
    }

    /** The fork's three wide, deep water samples; a single bucket cannot pass. */
    public static boolean atSea(Vec3 origin, Predicate<Vec3> water)
    {
        return water.test(origin.add(6D, -4D, 6D)) && water.test(origin.add(-6D, -4D, -6D)) && water.test(origin.add(0D, -6D, 0D));
    }

    /**
     * @param machinery
     *            what the engine and the steering gear still allow, as {@link #machinery} counts it
     */
    public static float throttleLimit(Damage damage, float machinery, boolean atSea, double depth)
    {
        if (damage.hullLost() || damage.buoyancyRatio() < 0.1F && depth > 1D)
            return 0F;
        return Math.min(Math.min(damage.buoyancyRatio(), machinery), atSea ? 1F : 0.3F);
    }

    /**
     * The share of full throttle a ship keeps by the state of its engine and its steering gear, as in the Labjac fork. A rudder
     * that can jam holds the ship in its turn instead of costing it speed.
     */
    public static float machinery(PartHealth engine, PartHealth steering, boolean rudderJams)
    {
        return rudderJams ? engine.ratio() : Math.min(engine.ratio(), steering.ratio());
    }

    /**
     * How well the rudder answers by the state of the steering gear. One that can jam keeps at least half of its effect until
     * then; it would otherwise have come back amidships by the time it jams.
     */
    public static float rudderShare(PartHealth steering, boolean rudderJams)
    {
        return rudderJams && !steering.destroyed() ? Math.max(MIN_JAMMING_RUDDER, steering.ratio()) : steering.ratio();
    }

    public static double verticalVelocity(double current, double healthy, boolean deeplySubmerged, Damage damage)
    {
        if (damage.sinking())
        {
            double target = -0.5D;
            if (deeplySubmerged)
                target = damage.hullLost() ? -0.009D : 0.3D * (1.1D * damage.buoyancyRatio() - 0.5D);
            return current + (target - current) * RESPONSE;
        }
        if (damage.buoyancyRatio() >= 1F)
            return healthy;
        if (deeplySubmerged)
        {
            double target = Math.min(healthy, 0.3D * (1.1D * damage.buoyancyRatio() - 0.5D));
            return current + (target - current) * RESPONSE;
        }
        return healthy > 0D ? healthy * damage.buoyancyRatio() : healthy;
    }

    /** Vertical speed of a diving hull: water aboard takes its lift, and a broken one goes down whatever the helm asks for. */
    public static double divingVelocity(double current, double ordered, Damage damage)
    {
        return Math.min(ordered, verticalVelocity(current, ordered, true, damage));
    }

    public static float roll(float current, Damage damage)
    {
        if (damage.portLost() != damage.starboardLost())
            return Math.max(-MAX_ROLL, Math.min(MAX_ROLL, current + (damage.portLost() ? ROLL_STEP : -ROLL_STEP)));
        return damage.hullLost() ? current : settle(current, damage.list());
    }

    public static float pitch(float current, Damage damage)
    {
        if (damage.bowLost() != damage.sternLost())
            return Math.max(-MAX_PITCH, Math.min(MAX_PITCH, current + (damage.bowLost() ? PITCH_STEP : -PITCH_STEP)));
        return damage.hullLost() ? current : settle(current, damage.trim());
    }

    public static boolean shouldDestroy(Damage damage, double depth)
    {
        return damage.sinking() && Double.isFinite(depth) && depth > 15D;
    }

    private static float settle(float current, float target)
    {
        return target == 0F ? approachLevel(current) : current + Math.max(-FLOODING_STEP, Math.min(FLOODING_STEP, target - current));
    }

    private static float approachLevel(float current)
    {
        return Math.copySign(Math.max(0F, Math.abs(current) - 1.5F), current);
    }
}
