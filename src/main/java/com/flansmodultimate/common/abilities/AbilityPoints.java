package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.types.AbilityType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The points players earn for what their abilities do to others. Each target only has so many to give, as many as it has health, and
 * needs a while without any of them being taken before it has more. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class AbilityPoints
{
    /** Ticks after which a target gives points again. */
    private static final long RECOVERY_TICKS = 5L * 60L * 20L;
    /** Points for each target that is thrown. */
    static final float THROW_POINTS = 3F;
    /** Ticks for which whoever attacked the player counts as hostile. */
    private static final int HOSTILE_TICKS = 200;
    /** Blocks around the caster within which an enemy makes it a fight. */
    private static final double FIGHT_RANGE = 24D;

    private static final Map<UUID, Ledger> ledgers = new HashMap<>();

    /** What the targets of one player have given lately. */
    static final class Ledger
    {
        private final Map<UUID, Share> shares = new HashMap<>();

        private record Share(float given, long time)
        {}

        /** @return how much of the amount the target still has to give, which is then gone */
        float take(UUID target, float amount, float most, long now)
        {
            shares.values().removeIf(share -> now - share.time >= RECOVERY_TICKS || now < share.time);
            Share share = shares.get(target);
            float given = share == null ? 0F : share.given;
            float taken = Math.max(0F, Math.min(amount, most - given));
            if (taken > 0F)
                shares.put(target, new Share(given + taken, now));
            return taken;
        }
    }

    /** Gives the caster points for a target that was hurt, healed or thrown by one of their abilities. */
    static void earn(LivingEntity caster, LivingEntity target, AbilityType type, float amount)
    {
        if (!(caster instanceof ServerPlayer player) || !(amount > 0F) || !type.getKind().isTrained())
            return;
        AbilityProgress progress = AbilitySupport.getProgress(player);
        if (!progress.knows(type))
            return;
        float taken = ledgers.computeIfAbsent(player.getUUID(), id -> new Ledger()).take(target.getUUID(), amount, target.getMaxHealth(), player.server.getTickCount());
        double points = taken * AbilityRules.pointsScale();
        if (points <= 0D)
            return;
        AbilityState state = PlayerData.getInstance(player).getAbilities();
        state.setPointsChanged(true);
        if (progress != state.getRound())
            progress.addPoints(side(type, target, player), points);
        else if (progress.earnLevels(type, points))
            AbilityRounds.reachedLevel(player, progress, type);
    }

    /** Gives the caster points for an ability that touches nobody, for the enemy closest by it was used against, if there is one. */
    static void earnInFight(LivingEntity caster, AbilityType type)
    {
        if (!(caster instanceof ServerPlayer player))
            return;
        boolean inRound = PlayerData.getInstance(player).getAbilities().getRound() != null;
        caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(FIGHT_RANGE), target -> AbilityTargets.canHarm(target, caster) && (inRound || isHostile(target, player)))
            .stream().min(Comparator.comparingDouble(caster::distanceToSqr)).ifPresent(target -> earn(caster, target, type, THROW_POINTS));
    }

    /** Neutral abilities serve the light side against enemies and the dark side against the peaceful. */
    private static AbilitySide side(AbilityType type, LivingEntity target, ServerPlayer player)
    {
        if (type.getSide() != AbilitySide.NEUTRAL)
            return type.getSide();
        return isHostile(target, player) ? AbilitySide.LIGHT : AbilitySide.DARK;
    }

    private static boolean isHostile(LivingEntity target, ServerPlayer player)
    {
        return target instanceof Enemy || target instanceof Mob mob && mob.getTarget() == player || player.getLastHurtByMob() == target && player.tickCount - player.getLastHurtByMobTimestamp() < HOSTILE_TICKS;
    }

    static void clear()
    {
        ledgers.clear();
    }
}
