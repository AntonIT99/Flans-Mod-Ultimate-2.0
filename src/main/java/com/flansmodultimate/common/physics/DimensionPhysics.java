package com.flansmodultimate.common.physics;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/** Knows what the dimensions of other mods do to flight. Asked several times a tick for every driveable and shot, on both sides. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DimensionPhysics
{
    private static final List<Function<Level, FlightEnvironment>> ENVIRONMENTS = new CopyOnWriteArrayList<>();
    private static final List<Function<Level, FlightEnvironment>> FALLBACKS = new CopyOnWriteArrayList<>();

    /** @param environment answers for the dimensions it knows and returns null for all others */
    public static void register(Function<Level, FlightEnvironment> environment)
    {
        ENVIRONMENTS.add(Objects.requireNonNull(environment));
    }

    /** As {@link #register}, but asked only where no addon answers, whichever of them registers first. */
    public static void registerFallback(Function<Level, FlightEnvironment> environment)
    {
        FALLBACKS.add(Objects.requireNonNull(environment));
    }

    public static FlightEnvironment of(Level level)
    {
        FlightEnvironment found = firstAnswer(ENVIRONMENTS, level);
        if (found == null)
            found = firstAnswer(FALLBACKS, level);
        return found != null ? found : FlightEnvironment.DEFAULT;
    }

    @Nullable
    private static FlightEnvironment firstAnswer(List<Function<Level, FlightEnvironment>> environments, Level level)
    {
        for (Function<Level, FlightEnvironment> environment : environments)
        {
            FlightEnvironment found = environment.apply(level);
            if (found != null)
                return found;
        }
        return null;
    }
}
