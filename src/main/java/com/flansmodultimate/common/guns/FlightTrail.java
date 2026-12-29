package com.flansmodultimate.common.guns;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps what a round leaves along its flight in one piece on a client.
 *
 * <p>
 * The client flies the round itself, but the server puts it where it has it every tick. When two such updates arrive between two client ticks
 * the round jumps ahead, and when none does it is set back afterwards. The trail therefore goes on from where it was last drawn to, not from
 * where the round happens to start its tick. The round itself is not touched.
 * </p>
 */
public final class FlightTrail
{
    /** A jump over more ticks of flight than this is not lag, so the trail starts anew after it. */
    private static final double MAX_JUMP = 10D;
    /** Part of a tick's flight that is too short to be drawn by itself; the next tick draws it along. */
    private static final double MIN_PART = 0.1D;
    private static final double MIN_STEP = 1.0E-6D;

    /** Where the trail has been drawn to. */
    private Vec3 end;
    /** Where the round was at the end of its last tick. */
    private Vec3 last;

    /** A stretch of the flight, a tick's worth at most as a rule. */
    public record Stretch(Vec3 from, Vec3 to)
    {}

    public FlightTrail(Vec3 start)
    {
        restart(start);
    }

    /** Starts anew where the round was sent off in another direction. */
    public void restart(Vec3 start)
    {
        end = start;
        last = start;
    }

    /** @return how much farther the round has come since its last tick, including what the server moved it in between */
    public double fly(Vec3 from, Vec3 to)
    {
        Vec3 motion = to.subtract(from);
        double step = motion.length();
        double jump = step < MIN_STEP ? 0D : from.subtract(last).dot(motion) / step;
        last = to;
        return Math.abs(jump) > MAX_JUMP * step ? step : step + jump;
    }

    /**
     * Takes the trail on to the end of this tick's flight.
     *
     * @return what is still to be drawn for that, in order; empty when the round only flew again where the trail already is
     */
    public List<Stretch> advance(Vec3 from, Vec3 to)
    {
        Vec3 motion = to.subtract(from);
        double step = motion.length();
        double gap = from.distanceTo(end);
        if (step < MIN_STEP || gap > MAX_JUMP * step)
        {
            end = to;
            return List.of(new Stretch(from, to));
        }
        if (to.subtract(end).dot(motion) < MIN_PART * step * step)
            return List.of();

        List<Stretch> stretches = new ArrayList<>();
        Vec3 start = end;
        if (from.subtract(end).dot(motion) > MIN_PART * step * step)
        {
            int missed = Math.max(1, (int) Math.round(gap / step));
            for (int i = 1; i <= missed; i++)
            {
                Vec3 next = i == missed ? from : end.lerp(from, (double) i / missed);
                stretches.add(new Stretch(start, next));
                start = next;
            }
        }
        stretches.add(new Stretch(start, to));
        end = to;
        return stretches;
    }
}
