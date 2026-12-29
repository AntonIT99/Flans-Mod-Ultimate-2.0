package com.flansmodultimate.common.driveables.physics;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * The course of a practice target, after the Labjac fork's target aircraft. Those hold fixed control inputs, which only some
 * aircraft survive; here the figure itself is fixed, so every aircraft keeps its height and closes its circles.
 */
public final class TargetFlight
{
    /** The figures of the fork. All but the straight line and the weave end where they began. */
    public enum Manoeuvre
    {
        STRAIGHT(0D), CIRCLE(80D), FIGURE8(56D), LOOP(40D), WEAVE(40D);

        /** Radius in blocks; of the weave, that of a circle as long as one of its waves. */
        private final double radius;

        Manoeuvre(double radius)
        {
            this.radius = radius;
        }

        public String id()
        {
            return name().toLowerCase(Locale.ROOT);
        }

        static Manoeuvre byId(String id)
        {
            for (Manoeuvre manoeuvre : values())
            {
                if (manoeuvre.id().equals(id))
                    return manoeuvre;
            }
            return STRAIGHT;
        }
    }

    /**
     * One tick of the course.
     *
     * @param heading
     *            entity yaw of the nose
     * @param pitch
     *            entity pitch of the nose, negative when it climbs
     * @param bank
     *            degrees the right wing is down
     * @param motion
     *            blocks to move this tick
     */
    public record Step(float heading, float pitch, float bank, Vec3 motion)
    {}

    public static final int MIN_SPEED_KMH = 50;
    /** Below the bound every driveable's motion is clamped to. */
    public static final int MAX_SPEED_KMH = 500;
    public static final int DEFAULT_SPEED_KMH = 250;

    private static final double KMH_TO_BLOCKS_PER_TICK = 1D / 72D;
    private static final double GRAVITY_BLOCKS_PER_TICK2 = 9.81D / 400D;
    private static final double WEAVE_HEADING = 35D;
    private static final double MAX_BANK = 75D;
    /** Ticks a figure of eight takes to roll into each of its circles, and out again. */
    private static final double ROLL_TICKS = 10D;
    private static final double HALF_TURN_BIAS = 0.1D;

    private static final String NBT_MANOEUVRE = "manoeuvre";
    private static final String NBT_SPEED = "speed_kmh";
    private static final String NBT_HEADING = "heading";
    private static final String NBT_TICK = "tick";

    private final Manoeuvre manoeuvre;
    private final int speedKmh;
    private final float heading;
    private int tick;

    public TargetFlight(Manoeuvre manoeuvre, int speedKmh, float heading)
    {
        this.manoeuvre = manoeuvre;
        this.speedKmh = Mth.clamp(speedKmh, MIN_SPEED_KMH, MAX_SPEED_KMH);
        this.heading = Float.isFinite(heading) ? Mth.wrapDegrees(heading) : 0F;
    }

    /** @return whether the figure carries the aircraft further and further away */
    public boolean leadsAway()
    {
        return manoeuvre == Manoeuvre.STRAIGHT || manoeuvre == Manoeuvre.WEAVE;
    }

    /** @return where the aircraft goes this tick; each call is one tick further along */
    public Step advance()
    {
        Step step = current();
        // Two circles, one each way, are the longest figure.
        tick = (tick + 1) % (2 * periodTicks());
        return step;
    }

    /** @return the step that {@link #advance()} takes next */
    public Step current()
    {
        // A whole number of ticks per circle, so that the figure closes and does not wander off.
        int period = periodTicks();
        int into = tick % period;
        double phase = 360D * into / period;
        return switch (manoeuvre)
        {
            case STRAIGHT -> level(heading, 0D);
            case CIRCLE -> level(heading + phase, circleBank());
            case FIGURE8 -> figureOfEight(phase, into, period);
            case LOOP -> loop(phase);
            case WEAVE -> level(heading + WEAVE_HEADING * Math.sin(Math.toRadians(phase)), circleBank() * Math.cos(Math.toRadians(phase)));
        };
    }

    int periodTicks()
    {
        return manoeuvre == Manoeuvre.STRAIGHT ? 1 : Math.max(8, (int) Math.round(2D * Math.PI * manoeuvre.radius / speed()));
    }

    private double speed()
    {
        return speedKmh * KMH_TO_BLOCKS_PER_TICK;
    }

    /** The bank that holds a level turn of this radius at this speed. */
    private double circleBank()
    {
        return Math.min(MAX_BANK, Math.toDegrees(Math.atan(speed() * speed() / (GRAVITY_BLOCKS_PER_TICK2 * manoeuvre.radius))));
    }

    private Step figureOfEight(double phase, int into, int period)
    {
        double side = tick < period ? 1D : -1D;
        double rolledIn = Mth.clamp(Math.min(into, period - into) / ROLL_TICKS, 0D, 1D);
        return level(heading + side * phase, side * rolledIn * circleBank());
    }

    /**
     * Past the vertical the nose points back the way it came, upside down. Both turns are kept a trifle off the half circle, so
     * that clients easing the angles take the way round on which they cancel out, and the aircraft does not spin at the vertical.
     */
    private Step loop(double climb)
    {
        boolean inverted = climb > 90D && climb < 270D;
        double pitch = -climb;
        if (inverted)
            pitch = climb - 180D;
        else if (climb >= 270D)
            pitch = 360D - climb;
        if (!inverted)
            return step(heading, pitch, 0D);
        double halfTurn = climb < 180D ? 180D - HALF_TURN_BIAS : 180D + HALF_TURN_BIAS;
        return step(heading + halfTurn, pitch, 180D - HALF_TURN_BIAS);
    }

    private Step level(double yaw, double bank)
    {
        return step(yaw, 0D, bank);
    }

    private Step step(double yaw, double pitch, double bank)
    {
        float wrapped = (float) Mth.wrapDegrees(yaw);
        return new Step(wrapped, (float) pitch, (float) bank, Vec3.directionFromRotation((float) pitch, wrapped).scale(speed()));
    }

    public CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        tag.putString(NBT_MANOEUVRE, manoeuvre.id());
        tag.putInt(NBT_SPEED, speedKmh);
        tag.putFloat(NBT_HEADING, heading);
        tag.putInt(NBT_TICK, tick);
        return tag;
    }

    /** @return the saved course, or null when the tag holds none */
    @Nullable
    public static TargetFlight load(CompoundTag tag)
    {
        if (!tag.contains(NBT_MANOEUVRE))
            return null;
        TargetFlight flight = new TargetFlight(Manoeuvre.byId(tag.getString(NBT_MANOEUVRE)), tag.getInt(NBT_SPEED), tag.getFloat(NBT_HEADING));
        flight.tick = Math.floorMod(tag.getInt(NBT_TICK), 2 * flight.periodTicks());
        return flight;
    }
}
