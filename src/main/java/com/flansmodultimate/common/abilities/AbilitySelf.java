package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.abilities.AbilityBoosts.Change;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * The abilities that strengthen their caster for a while: speed, rage, and the meditation that also carries allies along and weighs
 * down the enemies around. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AbilitySelf
{
    /** Points for each ally a meditation strengthens. */
    private static final float ALLY_POINTS = 1F;

    /** Speed and rage, which are for the caster alone. */
    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        AbilityBoosts.give(caster, type, level, AbilityBoosts.gain(type, level), type.getDurationTicks(level), true);
        show(caster, type, level, List.of());
        AbilityPoints.earnInFight(caster, type);
    }

    static void meditate(LivingEntity caster, AbilityType type, int level)
    {
        int ticks = type.getDurationTicks(level);
        Change gain = AbilityBoosts.gain(type, level);
        AbilityBoosts.give(caster, type, level, gain, ticks, true);
        List<Entity> shown = new ArrayList<>();
        for (LivingEntity ally : around(caster, type.getAllyRange(level), type.getTargets(level) - 1, target -> AbilityTargets.isAlly(target, caster)))
        {
            AbilityBoosts.give(ally, type, level, gain, ticks, false);
            AbilityPoints.earn(caster, ally, type, ALLY_POINTS);
            shown.add(ally);
        }
        // The caster stands between the allies and the enemies, which tells the clients who is who.
        shown.add(caster);
        if (type.weakens(level))
        {
            float loss = type.getWeakness(level);
            for (LivingEntity enemy : around(caster, type.getRange(level), type.getTargets(level), target -> AbilityTargets.canHarm(target, caster) && !AbilityTargets.isAlly(target, caster)))
            {
                AbilityBoosts.give(enemy, type, level, new Change(-loss, -loss, 0F), ticks, false);
                AbilityPoints.earn(caster, enemy, type, AbilityPoints.THROW_POINTS);
                shown.add(enemy);
            }
        }
        show(caster, type, level, shown);
        AbilityPoints.earnInFight(caster, type);
    }

    private static List<LivingEntity> around(LivingEntity caster, float range, int most, Predicate<LivingEntity> which)
    {
        if (range <= 0F || most <= 0)
            return List.of();
        return caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range), target -> target != caster && target.distanceTo(caster) <= range && which.test(target)).stream()
            .sorted(Comparator.comparingDouble(caster::distanceToSqr)).limit(most).toList();
    }

    private static void show(LivingEntity caster, AbilityType type, int level, List<Entity> shown)
    {
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, caster.position(), AbilityTargets.look(caster), shown), caster);
    }
}
