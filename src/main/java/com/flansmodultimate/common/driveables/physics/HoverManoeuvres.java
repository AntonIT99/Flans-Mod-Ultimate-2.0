package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.api.driveables.HoverManoeuvre;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Watches one aircraft tick by tick and tells when it begins a manoeuvre, so that each is heard once. */
public final class HoverManoeuvres
{
    /** Ticks in which the same manoeuvre does not begin again, so that an aircraft that bobs up and down does not repeat it. */
    public static final int PAUSE_TICKS = 160;
    /** Speed in blocks per tick from which braking is an approach, 36 km/h. */
    static final double APPROACH_SPEED = 0.5D;
    /** Descent in blocks per tick from which a hovering aircraft is on its way down. */
    static final double SINK_SPEED = 0.03D;
    private static final double SINK_TOLERANCE = 1.0E-4D;

    private final Map<HoverManoeuvre, Integer> begun = new EnumMap<>(HoverManoeuvre.class);
    @Nullable
    private HoverFlight.State state;
    private double speed;
    private double climb;
    private boolean landing;
    private int ticks;

    /** Takes the aircraft as it is next time, such as after it was moved elsewhere. */
    public void reset()
    {
        state = null;
        landing = false;
    }

    /**
     * Looks at the aircraft once a tick.
     *
     * @param now
     *            its hover state
     * @param speedNow
     *            its speed in blocks per tick
     * @param climbNow
     *            its climb in blocks per tick, negative while it sinks
     * @param overGround
     *            whether the ground is close enough below for a landing, but not reached yet; only asked while it sinks
     * @return what it has just begun, or null
     */
    @Nullable
    public HoverManoeuvre tick(HoverFlight.State now, double speedNow, double climbNow, BooleanSupplier overGround)
    {
        ticks++;
        HoverFlight.State before = state;
        double speedBefore = speed;
        // A descent that is only what is left of the flight grows weaker from tick to tick.
        boolean steady = climbNow <= climb + SINK_TOLERANCE;
        state = now;
        speed = speedNow;
        climb = climbNow;
        if (before == null)
            return null;

        HoverManoeuvre change = ofChange(before, now, speedBefore);
        if (change != null)
            return begin(change);
        if (!now.isHovering() || climbNow > -SINK_SPEED)
        {
            landing = false;
            return null;
        }
        if (landing || !steady || !overGround.getAsBoolean())
            return null;
        landing = true;
        return begin(HoverManoeuvre.LANDING);
    }

    /** @return the manoeuvre a change of the hover state begins, or null */
    @Nullable
    static HoverManoeuvre ofChange(HoverFlight.State before, HoverFlight.State now, double speedBefore)
    {
        if (before == now)
            return null;
        if (now == HoverFlight.State.LIFTING_OFF || before == HoverFlight.State.LANDED && now.isHovering())
            return HoverManoeuvre.TAKEOFF;
        if (before.isHovering())
            return now == HoverFlight.State.STARTING ? HoverManoeuvre.FLY_AWAY : null;
        return now.isHovering() && speedBefore >= APPROACH_SPEED ? HoverManoeuvre.APPROACH : null;
    }

    @Nullable
    private HoverManoeuvre begin(HoverManoeuvre manoeuvre)
    {
        Integer last = begun.get(manoeuvre);
        if (last != null && ticks - last < PAUSE_TICKS)
            return null;
        begun.put(manoeuvre, ticks);
        return manoeuvre;
    }
}
