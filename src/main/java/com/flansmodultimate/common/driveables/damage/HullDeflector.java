package com.flansmodultimate.common.driveables.damage;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * What is left of a hull's deflector shield on each side. Strengths are shares of a side's full strength, so that they survive a change of
 * the balance. A side recharges all the time, but once it has broken it holds nothing until it is full again.
 */
public final class HullDeflector
{
    private static final int BITS_PER_REGION = 8;
    private static final int BROKEN_BIT = 0x80;
    private static final int STRENGTH_STEPS = 0x7F;

    public static final int FRONT = 0;
    public static final int REAR = 1;
    public static final int LEFT = 2;
    public static final int RIGHT = 3;

    private final float[] strengths;
    private final boolean[] broken;
    private float limit = 1F;

    /**
     * What came of a hit.
     *
     * @param passed
     *            share of the damage that reaches the hull
     * @param held
     *            whether the shield was there to be hit
     * @param broke
     *            whether this hit broke the side
     */
    public record Outcome(float passed, boolean held, boolean broke)
    {
        public static final Outcome UNSHIELDED = new Outcome(1F, false, false);
    }

    /**
     * A hit as the shield sees it.
     *
     * @param share
     *            share of the damage the shield may take
     * @param cost
     *            what taking that share costs the shield, in hit points
     */
    public record Load(float share, float cost)
    {
        /**
         * @param damage
         *            damage to an unarmoured hull
         * @param shieldDamage
         *            damage to shields instead, as of an ion weapon, or 0 for the same
         * @param multiplier
         *            effect on shields
         * @param share
         *            share the shield takes of this kind of hit
         * @param pierce
         *            share that passes any shield
         */
        public static Load of(float damage, float shieldDamage, float multiplier, float share, float pierce)
        {
            float taken = Math.min(1F, Math.max(0F, share)) * (1F - Math.min(1F, Math.max(0F, pierce)));
            return new Load(taken, Math.max(0F, shieldDamage > 0F ? shieldDamage : damage) * Math.max(0F, multiplier) * taken);
        }
    }

    public HullDeflector(int regions)
    {
        strengths = new float[regions];
        broken = new boolean[regions];
        Arrays.fill(strengths, 1F);
    }

    /**
     * @param noseAtPositiveZ
     *            whether the front is at +Z, as of planes, or at -Z, as of other driveables; the right is at +X for both
     * @return the side at a point of the hull, by where it is nearest to an end or a flank
     */
    public static int region(int regions, AABB hull, Vec3 point, boolean noseAtPositiveZ)
    {
        if (regions < 2)
            return FRONT;
        double ahead = offset(point.z, hull.minZ, hull.maxZ);
        int end = ahead <= 0D ^ noseAtPositiveZ ? FRONT : REAR;
        if (regions < 4)
            return end;
        double aside = offset(point.x, hull.minX, hull.maxX);
        if (Math.abs(aside) <= Math.abs(ahead))
            return end;
        return aside > 0D ? RIGHT : LEFT;
    }

    private static double offset(double value, double min, double max)
    {
        double half = (max - min) / 2D;
        return half <= 0D ? 0D : (value - (min + max) / 2D) / half;
    }

    public int regions()
    {
        return strengths.length;
    }

    public boolean holds(int region)
    {
        return !broken[region] && strengths[region] > 0F;
    }

    public boolean isBroken(int region)
    {
        return broken[region];
    }

    /** @return share of its full strength a side has gathered, which counts only while it holds */
    public float strength(int region)
    {
        return strengths[region];
    }

    public Outcome hit(int region, Load load, float fullStrength)
    {
        if (!holds(region) || load.cost() <= 0F || fullStrength <= 0F)
            return Outcome.UNSHIELDED;
        float left = strengths[region] * fullStrength;
        float absorbed = Math.min(left, load.cost());
        boolean breaks = load.cost() >= left;
        strengths[region] = breaks ? 0F : (left - absorbed) / fullStrength;
        broken[region] = breaks;
        return new Outcome(1F - load.share() * absorbed / load.cost(), true, breaks);
    }

    /**
     * One tick of recharging.
     *
     * @param intact
     *            share of the generators that still run, which limits strength and recharge alike
     */
    public void tick(float rechargeTicks, float intact)
    {
        limit = Math.min(1F, Math.max(0F, intact));
        for (int region = 0; region < strengths.length; region++)
        {
            strengths[region] = Math.min(limit, strengths[region] + limit / Math.max(1F, rechargeTicks));
            if (limit <= 0F)
                broken[region] = true;
            else if (strengths[region] >= limit)
                broken[region] = false;
        }
    }

    /** @return the state of all sides in one number, to send to clients */
    public int pack()
    {
        int packed = 0;
        for (int region = 0; region < strengths.length; region++)
        {
            // A weak side that still holds must not look empty.
            int steps = strengths[region] > 0F ? Math.max(1, Math.round(strengths[region] * STRENGTH_STEPS)) : 0;
            packed |= (steps | (broken[region] ? BROKEN_BIT : 0)) << region * BITS_PER_REGION;
        }
        return packed;
    }

    public void unpack(int packed)
    {
        for (int region = 0; region < strengths.length; region++)
        {
            int state = packed >>> region * BITS_PER_REGION;
            strengths[region] = (float) (state & STRENGTH_STEPS) / STRENGTH_STEPS;
            broken[region] = (state & BROKEN_BIT) != 0;
        }
    }
}
