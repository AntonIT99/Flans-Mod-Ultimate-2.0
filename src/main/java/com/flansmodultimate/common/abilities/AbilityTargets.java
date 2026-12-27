package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.FriendlyFireRules;
import com.flansmodultimate.common.teams.TeamsManager;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Who abilities may act against. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityTargets
{
    /** Whether friendly fire rules or the protection after a spawn keep the target safe from the caster. */
    static boolean isSpared(LivingEntity target, LivingEntity caster)
    {
        return target == caster || target.isSpectator() || FriendlyFireRules.spares(target, caster) || isSpawnProtected(target);
    }

    private static boolean isSpawnProtected(LivingEntity target)
    {
        return target instanceof ServerPlayer player && TeamsManager.getInstance().isRoundRunning() && PlayerData.getInstance(player).getSpawnProtectionTicks() > 0;
    }
}
