package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.types.JetpackType;
import lombok.Getter;
import lombok.Setter;

import net.minecraft.util.Mth;

/**
 * A player's jetpack: whether it thrusts and how full its tank is. The server's copy decides; the wearer's client runs its own
 * copy between the server's updates, and other clients only follow whether it thrusts.
 */
public class JetpackState
{
    /** Twice the speed vanilla gravity adds each tick, which turns a falling speed into the height that gives it. */
    private static final double DOUBLE_GRAVITY = 0.16D;

    @Getter
    @Setter
    private boolean thrusting;
    /** How full the tank is, from 0 to 1. It belongs to the player, so taking the jetpack off and on does not fill it. */
    @Getter
    private float fuel = 1F;
    private double lastHeight = Double.NaN;

    public void setFuel(float fuel)
    {
        this.fuel = Mth.clamp(fuel, 0F, 1F);
    }

    /** Burns fuel for a tick of thrust, or fills the tank for a tick at rest on the ground. */
    public void tickFuel(JetpackType jetpack, boolean resting, boolean endless)
    {
        if (endless)
            fuel = 1F;
        else if (thrusting)
            setFuel(fuel - jetpack.fuelPerTick());
        else if (resting)
            setFuel(fuel + jetpack.rechargePerTick());
    }

    /**
     * @return the fall distance left this tick: thrust that slows a fall takes the danger out of it, as far as the wearer is no
     *         longer falling at the speed of a long drop
     */
    public float brakedFall(float fallDistance, double height)
    {
        double falling = Double.isNaN(lastHeight) ? 0D : Math.max(0D, lastHeight - height);
        boolean known = !Double.isNaN(lastHeight);
        lastHeight = height;
        return thrusting && known ? (float) Math.min(fallDistance, falling * falling / DOUBLE_GRAVITY) : fallDistance;
    }

    /** Forgets where the player was, after a teleport or respawn. */
    public void forgetHeight()
    {
        lastHeight = Double.NaN;
    }
}
