package com.flansmodultimate.compat.adastra;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import com.flansmodultimate.common.driveables.ClosedCrew;
import com.flansmodultimate.common.driveables.CrewHazards;
import com.flansmodultimate.common.physics.DimensionPhysics;
import com.flansmodultimate.common.species.Breathing;
import earth.terrarium.adastra.api.events.AdAstraEvents;
import earth.terrarium.adastra.api.planets.PlanetApi;
import earth.terrarium.adastra.api.systems.GravityApi;
import earth.terrarium.adastra.api.systems.TemperatureApi;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** Answers the questions Ad Astra asks about crews, and takes the gravity of its planets over for driveables and shots. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AdAstraLink
{
    private static final ResourceKey<DamageType> NO_AIR = damageType("oxygen");
    private static final ResourceKey<DamageType> ACID_RAIN = damageType("acid_rain");

    static void register()
    {
        AdAstraEvents.EntityOxygenEvent.register((entity, hasOxygen) -> hasOxygen || ClosedCrew.shelters(entity) || entity instanceof LivingEntity living && !Breathing.needsAir(living));
        AdAstraEvents.HotTemperatureTickEvent.register((level, entity) -> !ClosedCrew.shelters(entity));
        AdAstraEvents.ColdTemperatureTickEvent.register((level, entity) -> !ClosedCrew.shelters(entity));
        AdAstraEvents.AcidRainTickEvent.register((level, entity) -> !ClosedCrew.shelters(entity));
        CrewHazards.register(AdAstraLink::isPlanetDamage);
        DimensionPhysics.registerFallback(AdAstraLink::flightOn);
    }

    /** Whether the planet does this damage. Heat and cold use the damage types of vanilla, so they count only where it is too hot or cold. */
    private static boolean isPlanetDamage(LivingEntity entity, DamageSource source)
    {
        return source.is(NO_AIR) || source.is(ACID_RAIN)
            || source.is(DamageTypes.ON_FIRE) && TemperatureApi.API.isHot(entity.level(), entity.blockPosition())
            || source.is(DamageTypes.FREEZE) && TemperatureApi.API.isCold(entity.level(), entity.blockPosition());
    }

    private static ResourceKey<DamageType> damageType(String path)
    {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(AdAstraCompat.MOD_ID, path));
    }

    /** The flight on a planet, or null where it is as on Earth. That includes the orbits: vehicles stand on the floor of a station. */
    @Nullable
    private static FlightEnvironment flightOn(Level level)
    {
        return PlanetApi.API.isSpace(level) ? null : PlanetGravity.environment(GravityApi.API.getGravity(level));
    }
}
