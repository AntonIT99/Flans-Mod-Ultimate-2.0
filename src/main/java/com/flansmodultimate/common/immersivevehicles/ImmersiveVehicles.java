package com.flansmodultimate.common.immersivevehicles;

import com.flansmodultimate.common.ForeignVehicles;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.Set;

/**
 * Lets Flan's rounds reach the vehicles of Immersive Vehicles. These consist of many boxes, of which Minecraft only
 * knows the outer one, and look for the box that was struck along the flight of the projectile behind the damage.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ImmersiveVehicles
{
    private static final Set<String> VEHICLES = Set.of("mcinterface1201.BuilderEntityExisting", "mcinterface1211.BuilderEntityExisting");
    private static final Set<String> SEATS = Set.of("mcinterface1201.BuilderEntityLinkedSeat", "mcinterface1211.BuilderEntityLinkedSeat");
    /** How far in front of the point of impact the stand-in for a round starts, in blocks */
    static final double RUN_UP = 0.05D;
    /** How far the stand-in for a round reaches, in blocks: through any vehicle, whose outer boxes may be there only to click on. */
    static final double REACH = 32D;

    private static final ClassValue<Boolean> IS_VEHICLE = new ClassValue<>()
    {
        @Override
        protected Boolean computeValue(Class<?> type)
        {
            return VEHICLES.stream().anyMatch(name -> ForeignVehicles.inherits(type, name));
        }
    };
    private static final ClassValue<Boolean> IS_SEAT = new ClassValue<>()
    {
        @Override
        protected Boolean computeValue(Class<?> type)
        {
            return SEATS.stream().anyMatch(name -> ForeignVehicles.inherits(type, name));
        }
    };

    /** Whether the entity is a vehicle or another structure of that mod; false once the integration is switched off. */
    public static boolean isVehicle(@Nullable Entity entity)
    {
        return entity != null && !ImmersiveHooks.isDisabled() && IS_VEHICLE.get(entity.getClass());
    }

    /** Only loaded, functioning vehicles can be targeted. Builders also carry loose parts. */
    public static ForeignVehicles.Kind kind(Entity builder)
    {
        if (!isVehicle(builder))
            return ForeignVehicles.Kind.UNKNOWN;
        try
        {
            Object body = ImmersiveHooks.get(builder, "entity");
            if (body == null || !ForeignVehicles.inherits(body.getClass(), "minecrafttransportsimulator.entities.instances.EntityVehicleF_Physics"))
                return ForeignVehicles.Kind.UNKNOWN;
            return vehicleKind(body);
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
            return ForeignVehicles.Kind.UNKNOWN;
        }
    }

    static ForeignVehicles.Kind vehicleKind(Object body)
    {
        if (ImmersiveHooks.flag(body, "outOfHealth"))
            return ForeignVehicles.Kind.UNKNOWN;
        Object motor = ImmersiveHooks.get(ImmersiveHooks.get(body, "definition"), "motorized");
        return ImmersiveHooks.flag(motor, "isAircraft") || ImmersiveHooks.flag(motor, "isBlimp") ? ForeignVehicles.Kind.AIRCRAFT : ForeignVehicles.Kind.GROUND;
    }

    /** The builder itself is moved by setPos, so use the body's displacement over the last tick. */
    public static Vec3 targetVelocity(Entity target)
    {
        if (isVehicle(target))
        {
            try
            {
                Object body = ImmersiveHooks.get(target, "entity");
                if (body != null)
                    return ImmersiveHooks.vector(ImmersiveHooks.get(body, "position")).subtract(ImmersiveHooks.vector(ImmersiveHooks.get(body, "prevPosition")));
            }
            catch (ImmersiveHooks.HookException e)
            {
                ImmersiveHooks.disable(e);
            }
        }
        return target.getDeltaMovement();
    }

    public static Vec3 targetPoint(Entity target, Vec3 fallback)
    {
        return isVehicle(target) ? boxes(target).getCenter() : fallback;
    }

    /** @return where the segment first meets one of the vehicle's boxes */
    public static Optional<Vec3> trace(Entity vehicle, Vec3 from, Vec3 to)
    {
        return boxes(vehicle).clip(from, to);
    }

    /** Whether the entity sits in the vehicle or on one of its parts. */
    public static boolean isAboard(@Nullable Entity rider, Entity vehicle)
    {
        Entity mount = rider == null ? null : rider.getVehicle();
        return isVehicle(vehicle) && mount != null && IS_SEAT.get(mount.getClass()) && seatBelongsTo(mount, vehicle);
    }

    static boolean seatBelongsTo(Object seat, Object vehicle)
    {
        try
        {
            Object part = ImmersiveHooks.get(seat, "entity");
            Object body = ImmersiveHooks.get(vehicle, "entity");
            if (part == null || body == null)
                return false;
            return part == body || ImmersiveHooks.has(part, "masterEntity") && ImmersiveHooks.get(part, "masterEntity") == body;
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
            return false;
        }
    }

    /**
     * The projectile a round is delivered with. It is never added to the world: it only tells the vehicle where the
     * round struck and where it was heading, which an instant shot has no entity for.
     */
    public static Entity standIn(Level level, Vec3 hit, Vec3 motion)
    {
        Vec3 direction = motion.normalize();
        Entity round = new Marker(EntityType.MARKER, level);
        round.setPos(hit.subtract(direction.scale(RUN_UP)));
        round.setDeltaMovement(direction.scale(REACH));
        return round;
    }

    /** The boxes that can be struck. The entity's own bounding box holds only those one can stand on. */
    private static AABB boxes(Entity vehicle)
    {
        try
        {
            return ImmersiveHooks.get(vehicle, "interactAttackBoxes") instanceof AABB boxes ? boxes : vehicle.getBoundingBox();
        }
        catch (ImmersiveHooks.HookException e)
        {
            ImmersiveHooks.disable(e);
            return vehicle.getBoundingBox();
        }
    }
}
