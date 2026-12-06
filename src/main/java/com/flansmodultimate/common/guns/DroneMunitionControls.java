package com.flansmodultimate.common.guns;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What each player commands their drone munitions with, as their client last reported it, on the server. A rotorcraft drone reads the
 * held keys; a TPV drone reads the fork's missile control signals, which each tap of a missile key raises by one and which die away
 * by a fifth every tick, as the fork's launcher signals do. How long ago the report came is how the server tells that the player still
 * controls their drones, as the fork's guidance packets told it.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DroneMunitionControls
{
    public static final int CLIMB = 1;
    public static final int SINK = 1 << 1;
    public static final int YAW_LEFT = 1 << 2;
    public static final int YAW_RIGHT = 1 << 3;
    public static final int HOVER = 1 << 4;
    public static final int HELD_MASK = CLIMB | SINK | YAW_LEFT | YAW_RIGHT | HOVER;
    /** The most taps of one missile key a single report counts. */
    public static final int MAX_TAPS = 8;
    static final float SIGNAL_DECAY = 0.8F;
    static final float SIGNAL_FLOOR = 0.5F;
    static final float SIGNAL_LIMIT = 9F;
    /** Ticks of decay worked out at most: by then any signal has long died away. */
    private static final int MAX_DECAY_TICKS = 40;

    private static final Map<UUID, Controls> CONTROLS = new ConcurrentHashMap<>();

    /**
     * One player's controls.
     *
     * @param held
     *            the held keys, of {@link #HELD_MASK}
     * @param reportedAt
     *            the game time of their last report
     * @param pitchSignal
     *            the missile up and down signal, from {@code -9} to {@code 9}, as of {@code signalAt}
     * @param yawSignal
     *            the missile right and left signal, as of {@code signalAt}
     */
    public record Controls(int held, long reportedAt, float pitchSignal, float yawSignal, long signalAt)
    {
        public boolean isHeld(int key)
        {
            return (held & key) != 0;
        }

        /** @return {@code 1}, {@code -1} or {@code 0}, as one key of the pair is held, the other, or both or neither */
        public float axis(int positive, int negative)
        {
            return isHeld(positive) == isHeld(negative) ? 0F : isHeld(positive) ? 1F : -1F;
        }

        /** @return these controls with their signals died away to the given game time */
        Controls decayedTo(long gameTime)
        {
            long ticks = Math.min(MAX_DECAY_TICKS, Math.max(0L, gameTime - signalAt));
            float pitch = pitchSignal;
            float yaw = yawSignal;
            for (long tick = 0; tick < ticks; tick++)
            {
                pitch = decay(pitch);
                yaw = decay(yaw);
            }
            return new Controls(held, reportedAt, pitch, yaw, Math.max(signalAt, gameTime));
        }
    }

    /** A report from a player's client: their held keys and how often each missile key was tapped since their last report. */
    public static void report(UUID player, long gameTime, int held, int upTaps, int downTaps, int rightTaps, int leftTaps)
    {
        CONTROLS.compute(player, (id, previous) ->
        {
            Controls current = previous == null ? new Controls(0, gameTime, 0F, 0F, gameTime) : previous.decayedTo(gameTime);
            float pitch = Mth.clamp(current.pitchSignal() + taps(upTaps) - taps(downTaps), -SIGNAL_LIMIT, SIGNAL_LIMIT);
            float yaw = Mth.clamp(current.yawSignal() + taps(rightTaps) - taps(leftTaps), -SIGNAL_LIMIT, SIGNAL_LIMIT);
            return new Controls(held & HELD_MASK, gameTime, pitch, yaw, gameTime);
        });
    }

    /** @return the player's controls as of the given game time, or null if their client never reported any */
    @Nullable
    public static Controls get(UUID player, long gameTime)
    {
        Controls controls = CONTROLS.get(player);
        return controls == null ? null : controls.decayedTo(gameTime);
    }

    /** Scales the player's missile up and down signal, as a TPV drone over its speed limit does to the fork's launcher signal. */
    public static void scalePitchSignal(UUID player, long gameTime, float factor)
    {
        CONTROLS.computeIfPresent(player, (id, controls) ->
        {
            Controls current = controls.decayedTo(gameTime);
            return new Controls(current.held(), current.reportedAt(), current.pitchSignal() * factor, current.yawSignal(), current.signalAt());
        });
    }

    private static int taps(int taps)
    {
        return Mth.clamp(taps, 0, MAX_TAPS);
    }

    /** One tick of the fork's signal decay: a fifth lost, and nothing left once under half a tap. */
    static float decay(float signal)
    {
        float decayed = signal * SIGNAL_DECAY;
        return Math.abs(decayed) < SIGNAL_FLOOR ? 0F : Mth.clamp(decayed, -SIGNAL_LIMIT, SIGNAL_LIMIT);
    }
}
