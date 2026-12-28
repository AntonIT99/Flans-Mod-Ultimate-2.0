package com.flansmodultimate.common.abilities;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Whom an ability holds in place, on the ground or in the air. They can look around and nothing else. Each side keeps its own: the
 * server for everybody, and a client for its own player, who is moved by nobody else.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityVictims
{
    /** Ticks after which whoever was let go can be held again. */
    static final int REST_TICKS = 100;
    /** Ticks within which whoever held somebody has to notice that they were freed. */
    private static final int FREED_TICKS = 40;
    /** Ticks a hold lasts without being renewed. */
    private static final int LEASE_TICKS = 2;
    /** Ticks it takes to lift somebody. */
    private static final float LIFT_TICKS = 14F;
    private static final double PULL = 0.4D;
    private static final double MAX_SPEED = 0.6D;
    /** The same for those who are carried about. */
    private static final double CARRY_SPEED = 1.3D;
    /** Blocks a player may be away from where they are held before the server moves them itself. */
    private static final double TOLERANCE = 2D;

    private static final Map<LivingEntity, Grip> SERVER = new HashMap<>();
    private static final Map<LivingEntity, Grip> CLIENT = new HashMap<>();
    /** The game time until which nothing seizes those who were freed, on both sides, as their holders only learn of it later. */
    private static final Map<LivingEntity, Long> FREED = new WeakHashMap<>();
    /** The game time from which those who were held can be held again. */
    private static final Map<LivingEntity, Long> RESTED = new WeakHashMap<>();

    private static final class Grip
    {
        private final Level world;
        private final Vec3 start;
        private final double lift;
        /** Where the one who holds the victim wants it, or null for above where it was seized */
        @Nullable
        private Vec3 carried;
        private int lease;
        private int age;

        private Grip(LivingEntity victim, double lift)
        {
            world = victim.level();
            start = victim.position();
            this.lift = lift;
        }

        private Vec3 place()
        {
            return carried == null ? start.add(0D, lift * ease(age / LIFT_TICKS), 0D) : carried;
        }
    }

    /** Rises quickly and comes to rest softly, from 0 to 1. */
    static double ease(double time)
    {
        double left = 1D - Mth.clamp(time, 0D, 1D);
        return 1D - left * left * left;
    }

    /** Whether an ability holds the entity right now. Either side. */
    public static boolean isHeld(LivingEntity entity)
    {
        return grips(entity.level()).containsKey(entity);
    }

    private static Map<LivingEntity, Grip> grips(Level level)
    {
        return level.isClientSide ? CLIENT : SERVER;
    }

    /** Whether the entity can be held at all, or again already. Server side. */
    static boolean canHold(LivingEntity entity)
    {
        return !(entity instanceof WitherBoss) && !(entity instanceof EnderDragon) && !AbilityBoosts.isUnstoppable(entity) && RESTED.getOrDefault(entity, Long.MIN_VALUE) <= entity.level().getGameTime();
    }

    /** Holds the entity for the next moment, raised by this many blocks. Has to be called again every tick. Either side. */
    public static void hold(LivingEntity entity, double lift)
    {
        if (!isFreed(entity))
            renew(entity, lift);
    }

    /** Holds the entity for the next moment and carries its feet to the place. Has to be called again every tick. Either side. */
    public static void carry(LivingEntity entity, Vec3 place)
    {
        if (!isFreed(entity))
            renew(entity, 0D).carried = place;
    }

    /** Like {@link #carry}, but by a friend, whom it does not matter to that the entity was just freed. */
    public static void bring(LivingEntity entity, Vec3 place)
    {
        renew(entity, 0D).carried = place;
    }

    /** Takes the entity from whoever holds it and keeps it from being seized again for a while. Either side. */
    public static void free(LivingEntity entity)
    {
        FREED.put(entity, entity.level().getGameTime() + FREED_TICKS);
        grips(entity.level()).remove(entity);
        rest(entity);
    }

    /** Whether the entity was freed a moment ago, so that whoever held it has to let go. */
    static boolean isFreed(LivingEntity entity)
    {
        return !FREED.isEmpty() && FREED.getOrDefault(entity, Long.MIN_VALUE) > entity.level().getGameTime();
    }

    private static Grip renew(LivingEntity entity, double lift)
    {
        Map<LivingEntity, Grip> grips = grips(entity.level());
        Grip grip = grips.get(entity);
        if (grip == null)
        {
            grip = new Grip(entity, lift);
            grips.put(entity, grip);
            if (!entity.level().isClientSide)
                seize(entity);
        }
        grip.lease = LEASE_TICKS;
        return grip;
    }

    private static void seize(LivingEntity entity)
    {
        entity.stopRiding();
        entity.stopUsingItem();
        AbilityHolds.stop(entity);
        if (entity instanceof Mob mob)
            mob.getNavigation().stop();
    }

    /** Lets the entity go at once. Either side. */
    public static void release(LivingEntity entity)
    {
        if (grips(entity.level()).remove(entity) != null)
            rest(entity);
    }

    /** Keeps the entity from being held again at once. */
    static void rest(LivingEntity entity)
    {
        if (!entity.level().isClientSide)
            RESTED.put(entity, entity.level().getGameTime() + REST_TICKS);
    }

    /** Once per tick on each side. */
    public static void tick(boolean client)
    {
        for (Iterator<Map.Entry<LivingEntity, Grip>> all = (client ? CLIENT : SERVER).entrySet().iterator(); all.hasNext();)
        {
            Map.Entry<LivingEntity, Grip> entry = all.next();
            LivingEntity entity = entry.getKey();
            Grip grip = entry.getValue();
            if (--grip.lease < 0 || !entity.isAlive() || entity.isRemoved() || entity.level() != grip.world)
            {
                all.remove();
                rest(entity);
                continue;
            }
            grip.age++;
            move(entity, grip);
        }
    }

    private static void move(LivingEntity entity, Grip grip)
    {
        entity.resetFallDistance();
        Vec3 way = grip.place().subtract(entity.position());
        Vec3 velocity = way.scale(PULL);
        double most = grip.carried == null ? MAX_SPEED : CARRY_SPEED;
        if (velocity.length() > most)
            velocity = velocity.normalize().scale(most);
        if (entity instanceof ServerPlayer)
        {
            // Their own client holds them, which looks smoother; this is for one that does not.
            if (way.length() <= (grip.carried == null ? TOLERANCE : TOLERANCE * 2D))
                return;
            entity.hurtMarked = true;
        }
        entity.setDeltaMovement(velocity);
        entity.hasImpulse = true;
    }

    /** Forgets everybody on one side. */
    public static void clear(boolean client)
    {
        (client ? CLIENT : SERVER).clear();
        FREED.keySet().removeIf(entity -> entity.level().isClientSide == client);
        if (!client)
            RESTED.clear();
    }
}
