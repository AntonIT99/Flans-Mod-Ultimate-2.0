package com.flansmodultimate.common;

import com.flansmodultimate.common.immersivevehicles.ImmersiveVehicles;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;

/**
 * Recognises Superb Warfare's vehicles by the class they all extend, so that vehicles of its add-ons, which carry
 * ids of their own, are known without listing them. Works by reflection; the mod need not be installed.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ForeignVehicles
{
    static final String SUPERB_WARFARE = "superbwarfare";
    private static final String SUPERB_WARFARE_VEHICLE = "com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity";
    /** Names of Superb Warfare's vehicle types that fly. */
    private static final Set<String> AIRCRAFT_TYPES = Set.of("AIRPLANE", "HELICOPTER", "AIRSHIP", "DRONE");
    /** The type of a vehicle whose data names none. */
    private static final String NO_TYPE = "EMPTY";

    private static final ClassValue<Boolean> SUPERB_WARFARE_VEHICLES = new ClassValue<>()
    {
        @Override
        protected Boolean computeValue(Class<?> type)
        {
            return inherits(type, SUPERB_WARFARE_VEHICLE);
        }
    };
    private static final ClassValue<Optional<Method>> TYPE_GETTERS = new ClassValue<>()
    {
        @Override
        protected Optional<Method> computeValue(Class<?> type)
        {
            return typeGetter(type);
        }
    };

    /** What another mod says its vehicle is. */
    public enum Kind
    {
        GROUND, AIRCRAFT,
        /** Not a known vehicle, or one that does not tell. */
        UNKNOWN
    }

    /** @return whether the entity answers damage by Superb Warfare's rules: its own content, or a vehicle of an add-on */
    public static boolean isSuperbWarfare(Entity entity)
    {
        return SUPERB_WARFARE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace()) || SUPERB_WARFARE_VEHICLES.get(entity.getClass());
    }

    /** @return whether a vehicle flies, by the type it reports itself */
    public static Kind kind(Entity entity)
    {
        return SUPERB_WARFARE_VEHICLES.get(entity.getClass()) ? reportedKind(entity) : ImmersiveVehicles.kind(entity);
    }

    static Kind reportedKind(Object vehicle)
    {
        Method getter = TYPE_GETTERS.get(vehicle.getClass()).orElse(null);
        if (getter == null)
            return Kind.UNKNOWN;
        try
        {
            return kindOf(getter.invoke(vehicle));
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            return Kind.UNKNOWN;
        }
    }

    private static Kind kindOf(@Nullable Object type)
    {
        if (!(type instanceof Enum<?> constant) || NO_TYPE.equals(constant.name()))
            return Kind.UNKNOWN;
        return AIRCRAFT_TYPES.contains(constant.name()) ? Kind.AIRCRAFT : Kind.GROUND;
    }

    /** @return whether the class or one of its parents has the given name */
    public static boolean inherits(Class<?> type, String ancestor)
    {
        for (Class<?> current = type; current != null; current = current.getSuperclass())
        {
            if (current.getName().equals(ancestor))
                return true;
        }
        return false;
    }

    private static Optional<Method> typeGetter(Class<?> type)
    {
        try
        {
            return Optional.of(type.getMethod("getVehicleType"));
        }
        catch (NoSuchMethodException | SecurityException | LinkageError e)
        {
            return Optional.empty();
        }
    }
}
