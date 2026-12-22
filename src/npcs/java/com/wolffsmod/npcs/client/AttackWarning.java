package com.wolffsmod.npcs.client;

import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

/**
 * One marking of where a round comes down, and how long it lasts: until the round goes off, or, for one the client does not
 * see, a little past when it was to land. A round that comes to rest before going off, as a grenade does, takes the marking
 * with it.
 */
final class AttackWarning
{
    /** Ticks a marking outlasts the landing of a round the client never sees go off. */
    static final int LINGER = 10;
    /** Ticks a round lying still keeps its marking, beyond which its fuse is not waited out. */
    static final int RESTING_LIMIT = 300;
    /** Share of the flight after which the marking flashes. */
    static final float IMMINENT_SHARE = 0.75F;

    @Getter
    private final float radius;
    private final long started;
    private final int flight;
    @Getter
    private Vec3 centre;
    /** Whether the client has seen the round, whose disappearance then means it went off. */
    private boolean seen;
    private long rested = -1L;

    AttackWarning(Vec3 impact, float radius, long now, int flight)
    {
        this.centre = impact;
        this.radius = radius;
        this.started = now;
        this.flight = Math.max(1, flight);
    }

    /**
     * @param position
     *            where the round is, or null when the client does not have it
     * @param resting
     *            whether the round lies still
     * @return whether the marking stays
     */
    boolean update(@Nullable Vec3 position, boolean resting, long now)
    {
        if (position == null)
            return !seen && now <= started + flight + LINGER;
        seen = true;
        if (!resting)
            return now <= started + flight + RESTING_LIMIT;
        centre = position;
        if (rested < 0L)
            rested = now;
        return now - rested <= RESTING_LIMIT;
    }

    /** @return the share of the flight done, 1 once the round has landed or lies still */
    float progress(long now, float partialTick)
    {
        if (rested >= 0L)
            return 1F;
        return Math.min(1F, Math.max(0F, (now - started + partialTick) / flight));
    }

    boolean imminent(long now, float partialTick)
    {
        return progress(now, partialTick) >= IMMINENT_SHARE;
    }
}
