package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.Shootable;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Projectiles that hang still in the air. Each side keeps its own, as the clients fly them by themselves. The rounds and grenades of
 * this mod leave out their ticks; all others are put back to their place after each of theirs.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StoppedProjectiles
{
    /** What is left of the speed of a projectile that has to keep its direction, in blocks per tick. */
    private static final double CREEP = 0.002D;

    private static final Map<Entity, Stop> SERVER = new HashMap<>();
    private static final Map<Entity, Stop> CLIENT = new HashMap<>();

    private static final class Stop
    {
        private final Vec3 at;
        private final Vec3 velocity;
        private int left;

        private Stop(Vec3 at, Vec3 velocity, int left)
        {
            this.at = at;
            this.velocity = velocity;
            this.left = left;
        }
    }

    private static Map<Entity, Stop> stops(boolean client)
    {
        return client ? CLIENT : SERVER;
    }

    public static boolean isStopped(Entity projectile)
    {
        Map<Entity, Stop> stops = stops(projectile.level().isClientSide);
        return !stops.isEmpty() && stops.containsKey(projectile);
    }

    /** Stops the projectile at the place, for this many ticks unless it is let go before. */
    public static void stop(Entity projectile, Vec3 at, int ticks)
    {
        Stop stop = new Stop(at, projectile.getDeltaMovement(), ticks);
        projectile.setPos(at);
        stops(projectile.level().isClientSide).put(projectile, stop);
        pin(projectile, stop);
    }

    private static void pin(Entity projectile, Stop stop)
    {
        if (projectile instanceof Shootable)
            return;
        projectile.setPos(stop.at);
        projectile.setDeltaMovement(stop.velocity.normalize().scale(CREEP));
    }

    /**
     * Lets the projectile fly on as before.
     *
     * @return its velocity, or null if it was not stopped
     */
    @Nullable
    public static Vec3 release(Entity projectile)
    {
        Stop stop = stops(projectile.level().isClientSide).remove(projectile);
        if (stop == null)
            return null;
        if (!(projectile instanceof Shootable))
            projectile.setDeltaMovement(stop.velocity);
        return stop.velocity;
    }

    /** Once per tick on each side. */
    public static void tick(boolean client)
    {
        for (Iterator<Map.Entry<Entity, Stop>> all = stops(client).entrySet().iterator(); all.hasNext();)
        {
            Map.Entry<Entity, Stop> entry = all.next();
            Entity projectile = entry.getKey();
            Stop stop = entry.getValue();
            if (projectile.isRemoved() || --stop.left < 0)
            {
                all.remove();
                if (!(projectile instanceof Shootable))
                    projectile.setDeltaMovement(stop.velocity);
                continue;
            }
            pin(projectile, stop);
        }
    }

    public static void clear(boolean client)
    {
        stops(client).clear();
    }
}
