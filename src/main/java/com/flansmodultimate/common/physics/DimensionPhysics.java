package com.flansmodultimate.common.physics;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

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

    /** @param environment answers for the dimensions it knows and returns null for all others */
    public static void register(Function<Level, FlightEnvironment> environment)
    {
        ENVIRONMENTS.add(Objects.requireNonNull(environment));
    }

    public static FlightEnvironment of(Level level)
    {
        for (Function<Level, FlightEnvironment> environment : ENVIRONMENTS)
        {
            FlightEnvironment found = environment.apply(level);
            if (found != null)
                return found;
        }
        return FlightEnvironment.DEFAULT;
    }
}
