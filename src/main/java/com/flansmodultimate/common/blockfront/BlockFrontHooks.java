package com.flansmodultimate.common.blockfront;

import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The members of BlockFront its vehicles and bullets are reached by, looked up by the names of the installed release.
 * They are used only for a release named in {@link BlockFrontRelease} and switched off for good when one fails.
 */
// The other mod keeps these members to itself, and there is no other way to reach them.
@SuppressWarnings("java:S3011")
final class BlockFrontHooks
{
    /** A hook that is missing or failed. */
    static final class HookException extends RuntimeException
    {
        private HookException(Throwable cause)
        {
            super(cause);
        }
    }

    /** Whether a class is a vehicle in any known release; only that release's own hooks decide whether it is one here. */
    private static final ClassValue<Boolean> VEHICLE_NAMES = new ClassValue<>()
    {
        @Override
        protected Boolean computeValue(Class<?> type)
        {
            for (Class<?> parent = type; parent != null; parent = parent.getSuperclass())
            {
                String name = parent.getName();
                if (Arrays.stream(BlockFrontRelease.values()).anyMatch(release -> BlockFrontRelease.className(release.vehicle.type()).equals(name)))
                    return true;
            }
            return false;
        }
    };

    /** Holds the hooks, empty when they are off. A class of its own, so they are looked up when first asked for. */
    private static final class Installed
    {
        private static final AtomicReference<Optional<BlockFrontHooks>> HOOKS = new AtomicReference<>(lookUp());
    }

    private final Class<?> vehicle;
    private final Method statistics;
    private final Field maxHealth;
    private final Method damage;
    @Nullable
    private final Method shape;
    @Nullable
    private final Method traceShape;
    @Nullable
    private final Method shapePosition;
    private final Constructor<?> newHit;
    private final int hitFlags;
    private final Method hitEntityId;
    private final Method hitPosition;
    @Nullable
    private final Method mod;
    @Nullable
    private final Method verifyingServer;

    BlockFrontHooks(BlockFrontRelease release, ClassLoader loader) throws ReflectiveOperationException
    {
        vehicle = find(loader, release.vehicle.type());
        Class<?> vehicleStatistics = find(loader, release.vehicle.statistics());
        statistics = method(vehicle, "b", vehicleStatistics);
        maxHealth = open(vehicleStatistics.getDeclaredField(release.vehicle.maxHealth()));
        damage = method(vehicle, "a", void.class, ItemStack.class, Player.class, float.class);

        BlockFrontRelease.ShapeNames shapeNames = release.shape;
        if (shapeNames == null)
        {
            shape = null;
            traceShape = null;
            shapePosition = null;
        }
        else
        {
            Class<?> shapeType = find(loader, shapeNames.type());
            shape = method(vehicle, "a", shapeType, float.class);
            traceShape = method(shapeType, "a", null, Vec3.class, Vec3.class);
            shapePosition = method(traceShape.getReturnType(), shapeNames.position(), Vec3.class);
        }

        Class<?> hit = find(loader, release.hit.type());
        hitFlags = release.hit.flags();
        List<Class<?>> hitParameters = new ArrayList<>(List.of(int.class, float.class));
        for (int flag = 0; flag < hitFlags; flag++)
            hitParameters.add(boolean.class);
        hitParameters.addAll(List.of(Direction.class, Vec3.class));
        newHit = open(hit.getDeclaredConstructor(hitParameters.toArray(Class<?>[]::new)));
        hitEntityId = method(hit, release.hit.entityId(), int.class);
        hitPosition = method(hit, release.hit.position(), Vec3.class);

        BlockFrontRelease.ServerNames server = release.server;
        Class<?> modType = server == null ? null : find(loader, server.mod());
        mod = server == null ? null : method(modType, "a", modType);
        verifyingServer = server == null ? null : method(modType, "a", find(loader, server.verifyingServer()));
    }

    private static Class<?> find(ClassLoader loader, String name) throws ClassNotFoundException
    {
        return Class.forName(BlockFrontRelease.className(name), false, loader);
    }

    /**
     * Obfuscation leaves methods that differ in nothing but what they return, which an ordinary look-up cannot tell apart.
     *
     * @param result what the method returns, or null when its name and parameters are enough
     */
    private static Method method(Class<?> owner, String name, @Nullable Class<?> result, Class<?>... parameters) throws NoSuchMethodException
    {
        for (Method method : owner.getDeclaredMethods())
        {
            if (method.getName().equals(name) && !method.isBridge() && (result == null || method.getReturnType() == result) && Arrays.equals(method.getParameterTypes(), parameters))
                return open(method);
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }

    private static <T extends AccessibleObject> T open(T member)
    {
        member.setAccessible(true);
        return member;
    }

    /** @return the hooks into the installed release, or empty when there are none for it */
    static Optional<BlockFrontHooks> get()
    {
        return Installed.HOOKS.get();
    }

    private static Optional<BlockFrontHooks> lookUp()
    {
        BlockFrontRelease release = BlockFrontRelease.of(PlatformEnvironment.modVersion(BlockFrontRelease.MOD_ID));
        if (release == null)
            return Optional.empty();
        try
        {
            return Optional.of(new BlockFrontHooks(release, BlockFrontHooks.class.getClassLoader()));
        }
        catch (ReflectiveOperationException | LinkageError e)
        {
            warn(e);
            return Optional.empty();
        }
    }

    static void disable(HookException failure)
    {
        if (Installed.HOOKS.getAndSet(Optional.empty()).isPresent())
            warn(failure.getCause());
    }

    private static void warn(Throwable cause)
    {
        FlansLog.log.warn("Could not use the vehicles and bullets of BlockFront; its bullets and Flan's vehicles pass through each other again", cause);
    }

    /** Whether the entity is a vehicle of the installed release. Asks the class name first, so other entities cost nothing. */
    static boolean isVehicle(@Nullable Entity entity)
    {
        return entity != null && VEHICLE_NAMES.get(entity.getClass()) && get().filter(hooks -> hooks.vehicle.isInstance(entity)).isPresent();
    }

    float maxHealth(Entity target)
    {
        try
        {
            return maxHealth.getFloat(call(statistics, target));
        }
        catch (IllegalAccessException | RuntimeException e)
        {
            throw e instanceof HookException known ? known : new HookException(e);
        }
    }

    /** Takes health from a vehicle, which destroys it and its crew at zero. The attacker is told by that mod itself. */
    void damage(Entity target, @Nullable Player attacker, float amount)
    {
        call(damage, target, null, attacker, amount);
    }

    boolean hasShape()
    {
        return shape != null;
    }

    /** @return where the segment first meets the precise shape of the vehicle, or null when it misses */
    @Nullable
    Vec3 trace(Entity target, Vec3 from, Vec3 to)
    {
        Object contact = call(traceShape, call(shape, target, 1F), from, to);
        return contact == null ? null : (Vec3) call(shapePosition, contact);
    }

    /** A bullet hit as that mod reports it to its server. */
    Object newHit(int entityId, float lostPower, Direction direction, Vec3 at)
    {
        List<Object> arguments = new ArrayList<>(List.of(entityId, lostPower));
        for (int flag = 0; flag < hitFlags; flag++)
            arguments.add(false);
        arguments.add(direction);
        arguments.add(at);
        try
        {
            return newHit.newInstance(arguments.toArray());
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            throw new HookException(e);
        }
    }

    int hitEntityId(Object hit)
    {
        return (int) call(hitEntityId, hit);
    }

    Vec3 hitPosition(Object hit)
    {
        return (Vec3) call(hitPosition, hit);
    }

    /** Whether hits are compared with a trace of the server's own, as on that mod's dedicated servers. */
    boolean areHitsVerified()
    {
        return verifyingServer != null && call(verifyingServer, call(mod, null)) != null;
    }

    private static Object call(@Nullable Method method, @Nullable Object target, Object... arguments)
    {
        try
        {
            return method.invoke(target, arguments);
        }
        catch (InvocationTargetException e)
        {
            throw new HookException(e.getCause());
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            throw new HookException(e);
        }
    }
}
