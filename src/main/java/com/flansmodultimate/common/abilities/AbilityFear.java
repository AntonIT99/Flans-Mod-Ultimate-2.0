package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.abilities.AbilityBoosts.Change;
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
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Makes mobs and NPCs run from the caster for their lives, without a thought of fighting. Players keep control of themselves, but darkness
 * closes in on their view and their blows are weaker. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityFear
{
    /** Longest time it holds a player, whatever the level. */
    private static final int MAX_PLAYER_TICKS = 140;
    /** Ticks between two thoughts of where to run, and how far and how fast. */
    private static final int THINK_TICKS = 5;
    private static final int RUN_DISTANCE = 16;
    private static final int RUN_HEIGHT = 7;
    private static final double RUN_SPEED = 1.45D;

    private static final Map<LivingEntity, Fright> frights = new HashMap<>();

    private static final class Fright
    {
        private final AbilityType type;
        private final int level;
        /** What it runs from, which follows the caster while they are around */
        private final LivingEntity caster;
        @Nullable
        private Path path;
        private int left;

        private Fright(LivingEntity caster, AbilityType type, int level, int ticks)
        {
            this.caster = caster;
            this.type = type;
            this.level = level;
            left = ticks;
        }
    }

    /** Whether the entity is too afraid to fight anybody. */
    public static boolean isAfraid(LivingEntity entity)
    {
        return !frights.isEmpty() && entity instanceof Mob && frights.containsKey(entity);
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        // Nothing frightens somebody in a rage.
        List<LivingEntity> found = AbilityTargets.ahead(caster, type, level, target -> AbilityMindTrick.isPliable(target) && !AbilityBoosts.isUnstoppable(target));
        for (LivingEntity target : found)
        {
            int ticks = durationFor(type.getDurationTicks(level), !(target instanceof Mob));
            frights.put(target, new Fright(caster, type, level, ticks));
            AbilityHolds.stop(target);
            AbilityPoints.earn(caster, target, type, AbilityPoints.THROW_POINTS);
            float loss = type.getWeakness(level);
            if (loss > 0F)
                AbilityBoosts.give(target, type, level, new Change(0F, -loss, 0F), ticks, false);
            if (target instanceof Mob mob)
                run(mob, frights.get(target));
            else if (!AbilitySense.isSensing(target))
                target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, ticks, 0, false, false), caster);
        }
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, caster.getEyePosition(), AbilityTargets.look(caster), new ArrayList<Entity>(found)), caster);
    }

    static int durationFor(int ticks, boolean player)
    {
        return player ? Math.min(MAX_PLAYER_TICKS, ticks) : ticks;
    }

    private static void run(Mob mob, Fright fright)
    {
        AbilityMindTrick.calm(mob, foe -> true);
        boolean running = fright.path != null && mob.getNavigation().getPath() == fright.path && !mob.getNavigation().isDone();
        if (running || !(mob instanceof PathfinderMob runner))
            return;
        Vec3 goal = DefaultRandomPos.getPosAway(runner, RUN_DISTANCE, RUN_HEIGHT, fright.caster.position());
        if (goal == null)
            return;
        mob.getNavigation().moveTo(goal.x, goal.y, goal.z, RUN_SPEED);
        fright.path = mob.getNavigation().getPath();
    }

    static void tick()
    {
        for (Map.Entry<LivingEntity, Fright> entry : List.copyOf(frights.entrySet()))
        {
            LivingEntity victim = entry.getKey();
            Fright fright = entry.getValue();
            if (--fright.left <= 0 || !victim.isAlive() || victim.isRemoved())
                end(victim);
            else if (victim instanceof Mob mob && (fright.left % THINK_TICKS == 0 || mob.getTarget() != null))
                run(mob, fright);
        }
    }

    /** Takes the fear from somebody. @return whether they had any */
    static boolean soothe(LivingEntity victim)
    {
        if (!frights.containsKey(victim))
            return false;
        end(victim);
        return true;
    }

    private static void end(LivingEntity victim)
    {
        Fright fright = frights.remove(victim);
        if (victim instanceof Mob mob && mob.isAlive())
            mob.getNavigation().stop();
        else
            victim.removeEffect(MobEffects.DARKNESS);
        PacketHandler.sendToTracking(PacketAbilityCast.freed(victim, fright.type, fright.level, victim.getEyePosition(), Vec3.ZERO), victim);
    }

    static void clear()
    {
        frights.clear();
    }
}
