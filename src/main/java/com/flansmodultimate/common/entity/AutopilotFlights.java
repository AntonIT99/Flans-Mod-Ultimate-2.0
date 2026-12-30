package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.AutopilotGoal;
import com.flansmodultimate.api.driveables.AutopilotGoals;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.Optional;

/** Way of the API to the autopilots of aircraft. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AutopilotFlights
{
    public static void addGoals(AutopilotGoals goals)
    {
        PlaneAutopilot.addGoals(goals);
    }

    /** @return why the autopilot cannot fly there, or empty once it does */
    public static Optional<Component> start(Entity entity, AutopilotGoal goal, @Nullable Component note, boolean freeFuel)
    {
        return entity instanceof Plane plane ? Optional.ofNullable(plane.startAutopilot(goal, note, freeFuel)) : Optional.of(PlaneAutopilot.unavailable());
    }
}
