package com.flansmodultimate.common.entity;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Who occupies a driveable's controlling seat, for the public API. Seats are entities of their own, bound to the driveable rather than riding it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveableSeatSupport
{
    public static Optional<LivingEntity> driver(Entity entity)
    {
        if (!(entity instanceof Driveable driveable))
            return Optional.empty();
        Seat seat = driveable.getDriverSeat();
        return seat != null && seat.getRiddenByEntity() instanceof LivingEntity living ? Optional.of(living) : Optional.empty();
    }

    /** @return the seats in the order of the definition, made first if the driveable has none yet */
    public static List<Entity> seats(Driveable driveable)
    {
        driveable.ensureProxyEntities();
        List<Entity> seats = new ArrayList<>();
        for (int index = 0; index < driveable.seats.length; index++)
        {
            if (driveable.seats[index] != null && driveable.seats[index].isAlive())
                seats.add(driveable.seats[index]);
        }
        return List.copyOf(seats);
    }
}
