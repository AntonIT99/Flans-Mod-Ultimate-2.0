package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bends the minds of mobs and NPCs: they forget the caster and the caster's allies, and from a level on fight for them instead. A wound
 * from the caster brings them back to their senses. Players keep theirs and only see everything blurred for a while. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityMindTrick
{
    /** Blocks around somebody tricked in which they look for an enemy of the caster, and ticks between two looks. */
    private static final double SEARCH = 20D;
    private static final int SEARCH_TICKS = 10;
    /** Longest time a player's sight is blurred. */
    private static final int MAX_BLUR_TICKS = 160;

    private static final Map<LivingEntity, Trick> tricks = new HashMap<>();

    private static final class Trick
    {
        private final LivingEntity caster;
        private final AbilityType type;
        private final int level;
        private final boolean fights;
        /** Ticks since the last wound, of the kind {@link LivingEntity#getLastHurtByMobTimestamp} counts in, at the start */
        private final int since;
        private int left;

        private Trick(Mob mob, LivingEntity caster, AbilityType type, int level)
        {
            this.caster = caster;
            this.type = type;
            this.level = level;
            fights = type.turnsMinds(level);
            since = mob.tickCount;
            left = type.getDurationTicks(level);
        }

        private boolean isOver(Mob mob)
        {
            return --left <= 0 || !mob.isAlive() || mob.isRemoved() || !caster.isAlive() || caster.isRemoved() || caster.level() != mob.level()
                || mob.getLastHurtByMob() == caster && mob.getLastHurtByMobTimestamp() > since;
        }

        private boolean forgets(LivingEntity target)
        {
            return target == caster || AbilityTargets.isAlly(target, caster);
        }
    }

    /** Whether the mind of the entity is bent so that it does not see the target as an enemy. */
    public static boolean forgets(LivingEntity entity, @Nullable LivingEntity target)
    {
        Trick trick = target == null || tricks.isEmpty() ? null : tricks.get(entity);
        return trick != null && trick.forgets(target);
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 origin = caster.getEyePosition();
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        List<LivingEntity> found = caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && AbilityTargets.canHarm(target, caster) && isPliable(target)
                && AbilityTargets.reaches(target, origin, look, angle) && AbilityTargets.isInSight(caster, origin, target))
            .stream().sorted(Comparator.comparingDouble(target -> target.distanceTo(caster) + (angle >= 180F ? 0D : AbilityTargets.offLine(target, origin, look)))).limit(type.getTargets(level)).toList();
        int ticks = type.getDurationTicks(level);
        for (LivingEntity target : found)
        {
            AbilityPoints.earn(caster, target, type, AbilityPoints.THROW_POINTS);
            if (target instanceof Mob mob)
            {
                Trick trick = new Trick(mob, caster, type, level);
                tricks.put(mob, trick);
                calm(mob, trick);
            }
            else
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, Math.min(MAX_BLUR_TICKS, ticks), 0), caster);
        }
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, origin, look, new ArrayList<Entity>(found)), caster);
    }

    private static boolean isPliable(LivingEntity target)
    {
        return target instanceof Player || target instanceof Mob && !(target instanceof WitherBoss) && !(target instanceof EnderDragon);
    }

    /** Makes the mob let go of the caster and their allies. */
    private static void calm(Mob mob, Trick trick)
    {
        LivingEntity target = mob.getTarget();
        if (target != null && trick.forgets(target))
        {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        if (mob.getLastHurtByMob() != null && trick.forgets(mob.getLastHurtByMob()))
            mob.setLastHurtByMob(null);
        // Some mobs keep whom they fight in their memory instead.
        if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET) && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).filter(trick::forgets).isPresent())
            mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        if (mob.getBrain().hasMemoryValue(MemoryModuleType.ANGRY_AT))
            mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
    }

    /** Finds the mob an enemy of the caster to fight. */
    private static void fight(Mob mob, Trick trick)
    {
        LivingEntity target = mob.getTarget();
        if (target != null && target.isAlive() && isFoe(target, trick.caster))
            return;
        mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(SEARCH), other -> other != mob && isFoe(other, trick.caster) && mob.hasLineOfSight(other)).stream()
            .min(Comparator.comparingDouble(mob::distanceToSqr)).ifPresent(foe ->
            {
                mob.setTarget(foe);
                if (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED))
                    mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, foe);
            });
    }

    /** Whether the entity is an enemy of the caster that is still one: something hostile, or whoever is after the caster. */
    private static boolean isFoe(LivingEntity entity, LivingEntity caster)
    {
        if (!AbilityTargets.canHarm(entity, caster) || AbilityTargets.isAlly(entity, caster))
            return false;
        Trick own = tricks.get(entity);
        if (own != null && own.caster == caster)
            return false;
        return entity instanceof Enemy || entity instanceof Mob mob && mob.getTarget() == caster || caster.getLastHurtByMob() == entity;
    }

    static void tick()
    {
        for (Map.Entry<LivingEntity, Trick> entry : List.copyOf(tricks.entrySet()))
        {
            Mob mob = (Mob) entry.getKey();
            Trick trick = entry.getValue();
            if (trick.isOver(mob))
            {
                tricks.remove(mob);
                PacketHandler.sendToTracking(PacketAbilityCast.freed(mob, trick.type, trick.level, mob.getEyePosition(), Vec3.ZERO), mob);
                // Whom it fought for the caster is no enemy of its own.
                if (trick.fights && mob.isAlive())
                    mob.setTarget(null);
                continue;
            }
            calm(mob, trick);
            if (trick.fights && trick.left % SEARCH_TICKS == 0)
                fight(mob, trick);
        }
    }

    static void clear()
    {
        tricks.clear();
    }
}
