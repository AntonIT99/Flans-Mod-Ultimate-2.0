package com.flansmodultimate.compat.adastra;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import com.flansmodultimate.common.driveables.ClosedCrew;
import com.flansmodultimate.common.physics.DimensionPhysics;
import earth.terrarium.adastra.api.events.AdAstraEvents;
import earth.terrarium.adastra.api.planets.PlanetApi;
import earth.terrarium.adastra.api.systems.GravityApi;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.Level;

/** Answers the questions Ad Astra asks about crews, and takes the gravity of its planets over for driveables and shots. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AdAstraLink
{
    static void register()
    {
        AdAstraEvents.EntityOxygenEvent.register((entity, hasOxygen) -> hasOxygen || ClosedCrew.shelters(entity));
        AdAstraEvents.HotTemperatureTickEvent.register((level, entity) -> !ClosedCrew.shelters(entity));
        AdAstraEvents.ColdTemperatureTickEvent.register((level, entity) -> !ClosedCrew.shelters(entity));
        AdAstraEvents.AcidRainTickEvent.register((level, entity) -> !ClosedCrew.shelters(entity));
        DimensionPhysics.registerFallback(AdAstraLink::flightOn);
    }

    /** The flight on a planet, or null where it is as on Earth. That includes the orbits: vehicles stand on the floor of a station. */
    @Nullable
    private static FlightEnvironment flightOn(Level level)
    {
        return PlanetApi.API.isSpace(level) ? null : PlanetGravity.environment(GravityApi.API.getGravity(level));
    }
}
