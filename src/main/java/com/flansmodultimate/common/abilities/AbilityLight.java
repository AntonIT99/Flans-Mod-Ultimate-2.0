package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.platform.entity.EffectPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A flash against the other side: it breaks off what somebody holds or draws strength from with an ability of that side, takes their energy and closes those
 * abilities to them for a while, the more so the further they went down that side. The undead burn in it, and it takes harmful effects
 * from the caster and their allies.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityLight
{
    private static final int BURN_TICKS = 80;

    /** Server side: lets the light shine on everyone it reaches, and shows it to everyone who sees the caster. */
    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 origin = caster.getEyePosition();
        float range = type.getRange(level);
        List<LivingEntity> reached = new ArrayList<>(caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && AbilityTargets.canHarm(target, caster)
                && AbilityTargets.reaches(target, origin, look, type.getAngle(level)) && AbilityTargets.isInSight(caster, origin, target)));
        reached.sort(Comparator.comparingDouble(caster::distanceToSqr));
        List<Entity> touched = new ArrayList<>();
        for (LivingEntity target : reached)
        {
            if (touched.size() >= type.getTargets(level))
                break;
            if (shineOn(target, caster, type, level))
                touched.add(target);
        }
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, origin, look, touched), caster);
        boolean helped = cleanse(caster, type, level);
        if (touched.isEmpty() && helped)
            AbilityPoints.earnInFight(caster, type);
    }

    /** @return whether the target had anything to fear from it */
    private static boolean shineOn(LivingEntity target, LivingEntity caster, AbilityType type, int level)
    {
        AbilitySide against = type.getSide().opposite();
        AbilityEnergy energy = energy(target);
        float share = energy == null ? 0F : alignment(target).share(against);
        boolean broken = breakOff(target, against);
        if (energy != null && share > 0F)
        {
            energy.spend(type.getEnergyLoss(level) * share);
            energy.startCooldown(AbilityRules.sideKey(against), Math.round(type.getDurationTicks(level) * share));
            if (target instanceof ServerPlayer player)
                AbilitySupport.sendEnergy(player);
        }
        boolean undead = target.isInvertedHealAndHarm();
        float damage = type.getDamage(level) * (undead ? 1F : share);
        if (undead && damage > 0F)
            target.setRemainingFireTicks(Math.max(target.getRemainingFireTicks(), BURN_TICKS));
        Vec3 away = target.position().subtract(caster.position()).multiply(1D, 0D, 1D).normalize();
        if (damage > 0F)
            AbilityDamage.strike(target, caster, type, damage, away.scale(type.getStrength(level) * AbilityTargets.give(target)));
        if (broken)
            AbilityPoints.earn(caster, target, type, AbilityPoints.THROW_POINTS);
        return broken || damage > 0F || share > 0F;
    }

    /** @return whether it ended anything the target had going on that side */
    private static boolean breakOff(LivingEntity target, AbilitySide against)
    {
        // An ability of neither side has nobody to shine against.
        if (against == AbilitySide.NEUTRAL)
            return false;
        // Both have to run, whatever the first one finds.
        boolean held = AbilityHolds.stop(target, against);
        return AbilityBoosts.breakOff(target, against) || held;
    }

    /** @return what the target can lose, or null */
    @Nullable
    static AbilityEnergy energy(LivingEntity target)
    {
        if (target instanceof ServerPlayer player)
            return AbilitySupport.hasEndlessEnergy(player) ? null : AbilitySupport.getProgress(player).getEnergy();
        return MobAbilities.isUser(target) ? MobAbilities.getEnergy(target) : null;
    }

    /** Whether the light would do anything to the target. Server side. */
    public static boolean isFeared(LivingEntity target, AbilityType type)
    {
        return target.isInvertedHealAndHarm() || alignment(target).share(type.getSide().opposite()) > 0F;
    }

    private static AbilityAlignment alignment(LivingEntity target)
    {
        return target instanceof ServerPlayer player ? AbilitySupport.getProgress(player).getAlignment() : MobAbilities.getAlignment(target);
    }

    /** @return whether it took a harmful effect from anybody */
    private static boolean cleanse(LivingEntity caster, AbilityType type, int level)
    {
        boolean helped = relieve(caster);
        float range = type.getAllyRange(level);
        if (range <= 0F)
            return helped;
        for (LivingEntity ally : caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range), target -> target.distanceTo(caster) <= range && AbilityTargets.isAlly(target, caster)))
            helped |= relieve(ally);
        return helped;
    }

    private static boolean relieve(LivingEntity target)
    {
        boolean soothed = AbilityFear.soothe(target);
        return EffectPlatform.removeHarmful(target) || soothed;
    }
}
