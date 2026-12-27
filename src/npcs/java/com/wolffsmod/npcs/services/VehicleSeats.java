package com.wolffsmod.npcs.services;

import com.flansmodultimate.api.driveables.ISeat;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.Entity;

import java.util.Objects;
import java.util.stream.Stream;

/** The seats of a placed driveable, which are entities of their own. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class VehicleSeats
{
    private static final double SEARCH = 12D;

    private static Stream<ISeat> seats(Entity vehicle)
    {
        return vehicle.level().getEntities(vehicle, vehicle.getBoundingBox().inflate(SEARCH), entity -> entity instanceof ISeat seat && seat.getDriveable() == vehicle).stream()
            .map(ISeat.class::cast);
    }

    /** @return everybody aboard */
    static Stream<Entity> riders(Entity vehicle)
    {
        return Stream.concat(seats(vehicle).map(ISeat::getRiddenByEntity), vehicle.getPassengers().stream().filter(entity -> !(entity instanceof ISeat))).filter(Objects::nonNull);
    }

    /** Whether the entity rides this vehicle, in whichever seat. */
    static boolean aboard(Entity rider, Entity vehicle)
    {
        Entity mount = rider.getVehicle();
        return mount == vehicle || mount instanceof ISeat seat && seat.getDriveable() == vehicle;
    }
}
