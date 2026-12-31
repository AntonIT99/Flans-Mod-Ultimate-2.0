package com.flansmodultimate.common.immersivevehicles;

import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reads the objects of Immersive Vehicles by name, because Flan's Mod is not built against it. That mod offers no
 * interface for this, so an update may rename any member: the first failure is logged and switches the whole
 * integration off, and its vehicles and bullets are then treated like those of any other mod.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ImmersiveHooks
{
    private static final AtomicBoolean DISABLED = new AtomicBoolean();
    private static final ClassValue<Map<String, Optional<Field>>> FIELDS = new ClassValue<>()
    {
        @Override
        protected Map<String, Optional<Field>> computeValue(Class<?> type)
        {
            return new ConcurrentHashMap<>();
        }
    };
    /** The method that wraps an entity, by the class of the wrapped world, which lies in the same package. */
    private static final ClassValue<Method> WRAPPERS = new ClassValue<>()
    {
        @Override
        protected Method computeValue(Class<?> world)
        {
            try
            {
                return Class.forName(world.getPackageName() + ".WrapperEntity", false, world.getClassLoader()).getMethod("getWrapperFor", Entity.class);
            }
            catch (ReflectiveOperationException | LinkageError e)
            {
                throw new HookException(e);
            }
        }
    };

    /** A hook that is missing or failed. */
    static final class HookException extends RuntimeException
    {
        private HookException(Throwable cause)
        {
            super(cause);
        }
    }

    static boolean isDisabled()
    {
        return DISABLED.get();
    }

    static void disable(HookException failure)
    {
        if (DISABLED.compareAndSet(false, true))
            FlansLog.log.warn("Could not use the vehicles and bullets of Immersive Vehicles; they are treated like those of any other mod", failure.getCause());
    }

    static boolean has(Object owner, String field)
    {
        return field(owner, field).isPresent();
    }

    @Nullable
    static Object get(Object owner, String field)
    {
        try
        {
            return required(owner, field).get(owner);
        }
        catch (IllegalAccessException e)
        {
            throw new HookException(e);
        }
    }

    static double number(Object owner, String field)
    {
        return get(owner, field) instanceof Number number ? number.doubleValue() : 0D;
    }

    static boolean flag(Object owner, String field)
    {
        return Boolean.TRUE.equals(get(owner, field));
    }

    // Only public members are written; the lookup is shared with those that are not.
    @SuppressWarnings("java:S3011")
    static void set(Object owner, String field, double value)
    {
        try
        {
            required(owner, field).setDouble(owner, value);
        }
        catch (IllegalAccessException | IllegalArgumentException e)
        {
            throw new HookException(e);
        }
    }

    /** Converts a point of the other mod. */
    static Vec3 vector(Object point)
    {
        return new Vec3(number(point, "x"), number(point, "y"), number(point, "z"));
    }

    /** @return the entity behind a wrapper of the other mod, or null without one */
    @Nullable
    static Entity unwrap(@Nullable Object wrapper)
    {
        return wrapper != null && get(wrapper, "entity") instanceof Entity entity ? entity : null;
    }

    /** Wraps an entity the way the given wrapped world would. */
    static Object wrap(Object world, Entity entity)
    {
        try
        {
            return WRAPPERS.get(world.getClass()).invoke(null, entity);
        }
        catch (ReflectiveOperationException e)
        {
            throw new HookException(e);
        }
    }

    /** @return the unit vector an orientation of the other mod points along */
    static Vec3 forward(Object orientation, Class<?> pointType)
    {
        try
        {
            Constructor<?> point = pointType.getConstructor(double.class, double.class, double.class);
            Object forward = point.newInstance(0D, 0D, 1D);
            orientation.getClass().getMethod("rotate", pointType).invoke(orientation, forward);
            return vector(forward).normalize();
        }
        catch (ReflectiveOperationException e)
        {
            throw new HookException(e);
        }
    }

    @Nullable
    static Object invoke(Object owner, String name, Class<?>[] parameters, Object... arguments)
    {
        try
        {
            return owner.getClass().getMethod(name, parameters).invoke(owner, arguments);
        }
        catch (ReflectiveOperationException | LinkageError e)
        {
            throw new HookException(e);
        }
    }

    static Object copyDamage(Object damage, Object box, double factor)
    {
        try
        {
            return damage.getClass().getConstructor(damage.getClass(), double.class, box.getClass()).newInstance(damage, factor, box);
        }
        catch (ReflectiveOperationException | LinkageError e)
        {
            throw new HookException(e);
        }
    }

    private static Field required(Object owner, String field)
    {
        return field(owner, field).orElseThrow(() -> new HookException(new NoSuchFieldException(owner.getClass().getName() + "." + field)));
    }

    private static Optional<Field> field(Object owner, String name)
    {
        return FIELDS.get(owner.getClass()).computeIfAbsent(name, key -> find(owner.getClass(), key));
    }

    // The other mod keeps several of the values out of reach and has no getters for them.
    @SuppressWarnings("java:S3011")
    private static Optional<Field> find(Class<?> type, String name)
    {
        for (Class<?> current = type; current != null; current = current.getSuperclass())
        {
            try
            {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return Optional.of(field);
            }
            catch (NoSuchFieldException e)
            {
                // A parent class may declare it.
            }
            catch (RuntimeException | LinkageError e)
            {
                throw new HookException(e);
            }
        }
        return Optional.empty();
    }
}
