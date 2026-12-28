package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.platform.entity.EntityPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What makes somebody faster, stronger or harder to hurt for a while, and the weakness that can follow it. Of several at once only the
 * best and the worst count, so that they do not add up. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityBoosts
{
    private static final Map<LivingEntity, List<Boost>> boosts = new HashMap<>();

    /**
     * How far somebody differs from their usual self, where 0.5 is half as much again and -0.5 half as much.
     *
     * @param guard
     *            share of the damage they do not take
     */
    record Change(float speed, float damage, float guard)
    {
        static final Change NONE = new Change(0F, 0F, 0F);

        private boolean isBurden()
        {
            return speed < 0F || damage < 0F || guard < 0F;
        }

        /** The best and the worst of all changes together. */
        static Change sum(List<Change> changes)
        {
            Change best = NONE;
            Change worst = NONE;
            for (Change change : changes)
            {
                best = new Change(Math.max(best.speed, change.speed), Math.max(best.damage, change.damage), Math.max(best.guard, change.guard));
                worst = new Change(Math.min(worst.speed, change.speed), Math.min(worst.damage, change.damage), Math.min(worst.guard, change.guard));
            }
            return new Change(best.speed + worst.speed, best.damage + worst.damage, best.guard + worst.guard);
        }
    }

    private static final class Boost
    {
        private final AbilityType type;
        private final int level;
        private final Level world;
        private final Change change;
        /** Whether it is the entity's own ability, which clients show until they hear that it is over */
        private final boolean own;
        /** Whether it is what is left of an ability that is over */
        private final boolean aftermath;
        private int left;

        private Boost(LivingEntity entity, AbilityType type, int level, Change change, int ticks, boolean own, boolean aftermath)
        {
            this.type = type;
            this.level = level;
            world = entity.level();
            this.change = change;
            this.own = own;
            this.aftermath = aftermath;
            left = ticks;
        }
    }

    /** Changes the entity for a while. The same ability only counts once and starts anew, apart from what it does to enemies. */
    static void give(LivingEntity entity, AbilityType type, int level, Change change, int ticks, boolean own)
    {
        List<Boost> all = boosts.computeIfAbsent(entity, key -> new ArrayList<>());
        all.removeIf(boost -> boost.type == type && boost.change.isBurden() == change.isBurden());
        all.add(new Boost(entity, type, level, change, ticks, own, false));
        update(entity);
    }

    /** What an ability gives whoever it strengthens at a level. */
    static Change gain(AbilityType type, int level)
    {
        return new Change(type.getSpeedBonus(level), type.getDamageBonus(level), type.getResistance(level));
    }

    /** Ends what the entity gains from its own abilities of the side. @return whether there was any */
    static boolean breakOff(LivingEntity entity, AbilitySide side)
    {
        List<Boost> all = boosts.get(entity);
        if (all == null)
            return false;
        List<Boost> broken = all.stream().filter(boost -> boost.own && !boost.aftermath && boost.type.getSide() == side).toList();
        broken.forEach(boost -> end(entity, all, boost));
        update(entity);
        return !broken.isEmpty();
    }

    /** Whether nothing can throw the entity about or hold it in place now, which only the server knows. */
    static boolean isUnstoppable(LivingEntity entity)
    {
        List<Boost> all = entity.level().isClientSide ? null : boosts.get(entity);
        return all != null && all.stream().anyMatch(boost -> !boost.aftermath && boost.own && boost.type.isUnstoppable(boost.level));
    }

    /** The damage somebody takes once the strength of both sides is counted in. */
    public static float scale(LivingEntity victim, DamageSource source, float amount)
    {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            return amount;
        AbilityRoots.struck(victim, source);
        float dealt = AbilityCloak.strike(victim, source.getEntity() instanceof LivingEntity attacker ? attacker : null, amount);
        if (boosts.isEmpty())
            return dealt;
        float scaled = dealt * (1F - change(victim).guard);
        return source.getEntity() instanceof LivingEntity attacker && attacker != victim ? Math.max(0F, scaled * (1F + change(attacker).damage)) : scaled;
    }

    private static Change change(LivingEntity entity)
    {
        List<Boost> all = boosts.get(entity);
        return all == null ? Change.NONE : Change.sum(all.stream().map(boost -> boost.change).toList());
    }

    private static void update(LivingEntity entity)
    {
        EntityPlatform.setAbilitySpeed(entity, change(entity).speed);
        EntityPlatform.setAbilityStand(entity, isUnstoppable(entity));
    }

    static void tick()
    {
        for (LivingEntity entity : List.copyOf(boosts.keySet()))
        {
            List<Boost> all = boosts.get(entity);
            boolean gone = !entity.isAlive() || entity.isRemoved();
            boolean changed = false;
            for (Boost boost : List.copyOf(all))
                if (--boost.left <= 0 || gone || entity.level() != boost.world)
                {
                    end(entity, all, boost);
                    changed = true;
                }
            if (gone)
                all.clear();
            if (changed)
                update(entity);
            if (all.isEmpty())
                boosts.remove(entity);
        }
    }

    /** Ends one of the changes, which may leave the entity weak for a while. */
    private static void end(LivingEntity entity, List<Boost> all, Boost boost)
    {
        all.remove(boost);
        if (!boost.own || boost.aftermath)
            return;
        PacketHandler.sendToTracking(PacketAbilityCast.released(entity, boost.type, boost.level, entity.position()), entity);
        AbilitySupport.play(entity, boost.type, boost.type.getEndSound(boost.level));
        int weak = boost.type.getWeakTicks(boost.level);
        if (weak <= 0 || !entity.isAlive())
            return;
        float loss = boost.type.getWeakness(boost.level);
        all.add(new Boost(entity, boost.type, boost.level, new Change(-loss, -loss, 0F), weak, true, true));
    }

    static void clear()
    {
        boosts.clear();
    }
}
