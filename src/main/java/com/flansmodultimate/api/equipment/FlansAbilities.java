/*
 * Copyright (c) 2026 Wolff (AntonIT99)
 * SPDX-License-Identifier: MIT
 * See LICENSE-API at the root of the Flan's Mod Ultimate repository.
 */
package com.flansmodultimate.api.equipment;

import com.flansmodultimate.common.abilities.AbilityBehaviour;
import com.flansmodultimate.common.abilities.AbilityCloak;
import com.flansmodultimate.common.abilities.AbilityFear;
import com.flansmodultimate.common.abilities.AbilityHolds;
import com.flansmodultimate.common.abilities.AbilityLight;
import com.flansmodultimate.common.abilities.AbilityMindTrick;
import com.flansmodultimate.common.abilities.AbilityPhaseWalk;
import com.flansmodultimate.common.abilities.MobAbilities;
import com.flansmodultimate.common.types.AbilityType;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * The abilities content packs define, such as Force powers, for living entities an addon controls. An ability is named by its short
 * name, and a level beyond its highest counts as the highest. Players use their own abilities themselves, so all that use one here
 * refuse them.
 */
@ApiStatus.Experimental
public final class FlansAbilities
{
    private FlansAbilities()
    {}

    /** @return what the ability does at a level; empty for one no content pack defines. Either side. */
    public static Optional<AbilityProperties> getProperties(String ability, int level)
    {
        return AbilityType.find(ability).map(type -> MobAbilities.describe(type, level(type, level)));
    }

    /** @return the energy of a living entity other than a player, from 0 to 100. Server thread. */
    public static float getEnergy(LivingEntity user)
    {
        return MobAbilities.getEnergy(user).getEnergy();
    }

    /**
     * @return whether the entity could use the ability now: it has the energy, no cooldown runs, and neither its state nor the rules
     *         of the server or the round forbid it. Server thread.
     */
    public static boolean isReady(LivingEntity user, String ability, int level)
    {
        return AbilityType.find(ability).filter(type -> MobAbilities.isReady(user, type, level(type, level))).isPresent();
    }

    /** @return whether lightning of this level would end in a storm if it was held for {@link #getStormTicks()}. Server thread. */
    public static boolean isStormReady(LivingEntity user, String ability, int level)
    {
        return AbilityType.find(ability).filter(type -> MobAbilities.isStormReady(user, type, level(type, level))).isPresent();
    }

    /** @return ticks after which lightning that can end in a storm does */
    public static int getStormTicks()
    {
        return AbilityHolds.CHARGE_TICKS;
    }

    /** @return a grenade or projectile that is about to hit the entity and that the ability would throw back. Server thread. */
    public static Optional<Entity> findThreat(LivingEntity user, String ability, int level)
    {
        return AbilityType.find(ability).map(type -> MobAbilities.findThreat(user, type, level(type, level)));
    }

    /**
     * @return whether an ability that acts against the other side would do anything to the entity: it belongs to the undead, or it
     *         used abilities of that side before. Server thread.
     */
    public static boolean isFeared(LivingEntity target, String ability)
    {
        return AbilityType.find(ability).filter(type -> AbilityLight.isFeared(target, type)).isPresent();
    }

    /** @return whether an ability keeps the entity from fighting the target for a while: it forgot that this is its enemy, is too afraid, or does not see it. Server thread. */
    public static boolean forgets(LivingEntity entity, LivingEntity target)
    {
        return AbilityMindTrick.forgets(entity, target) || AbilityFear.isAfraid(entity) || AbilityCloak.hides(target, entity);
    }

    /**
     * Makes the entity use an ability, for the energy and with the cooldown a player would have. Everyone around sees and hears it.
     * Server thread.
     *
     * @param aim
     *            the point it turns to first, for a leap the one it wants to land at; null for where it looks
     * @param ticks
     *            how long to hold an ability that is held, 0 for as long as the energy lasts; one held for longer than
     *            {@link #getStormTicks()} ends in a storm when one is ready
     * @return whether it uses the ability
     */
    public static boolean use(LivingEntity user, String ability, int level, @Nullable Vec3 aim, int ticks)
    {
        return AbilityType.find(ability).filter(type -> MobAbilities.use(user, type, level(type, level), aim, ticks)).isPresent();
    }

    /** @return whether the entity left a mark that the next use of the ability takes it back to. Server thread. */
    public static boolean isMarked(LivingEntity user, String ability)
    {
        return AbilityType.find(ability).filter(type -> AbilityPhaseWalk.isMarked(user, type)).isPresent();
    }

    /** @return the badly wounded ally that the ability would bring to the entity first. Server thread. */
    public static Optional<LivingEntity> findInNeed(LivingEntity user, String ability, int level)
    {
        return AbilityType.find(ability).filter(type -> type.getBehaviour() == AbilityBehaviour.RESCUE).flatMap(type -> MobAbilities.findInNeed(user, type, level(type, level)));
    }

    /**
     * Ends the cloak of an entity that attacks, as it does by itself for players and for whoever hits somebody; the attack may come
     * as a surprise. For attacks of mobs that miss or take a while to arrive. Does nothing without a cloak. Server thread.
     */
    public static void reveal(LivingEntity attacker)
    {
        AbilityCloak.reveal(attacker);
    }

    /** @return whether the entity holds an ability at the moment. Server thread. */
    public static boolean isHolding(LivingEntity user)
    {
        return AbilityHolds.isHolding(user);
    }

    /** Ends the ability the entity holds, if any. Server thread. */
    public static void stop(LivingEntity user)
    {
        AbilityHolds.stop(user);
    }

    private static int level(AbilityType type, int level)
    {
        return Mth.clamp(level, 1, type.getMaxLevel());
    }
}
