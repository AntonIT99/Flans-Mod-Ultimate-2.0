package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.render.hud.KillMessageData;
import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.teams.RoundRule;
import com.flansmodultimate.common.teams.TeamsCombatants;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.teams.PacketKillMessage;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.UUID;

/**
 * Remembers who last damaged a driveable and who crewed it, and announces its destruction to the kill feed, as in the Labjac
 * fork. Players and NPCs count on both sides. Server side, one per driveable.
 */
public final class DriveableKillFeed
{
    /**
     * Ticks an attacker and a crew are remembered for. It outlasts a fire or a cook-off, but a scratch long ago does not claim a
     * driveable that is lost to something else.
     */
    static final int MEMORY_TICKS = 1200;

    /** Someone named in the feed, as they were at the time: they may be dead or gone when the driveable is. */
    record Party(UUID id, String name, ChatFormatting colour, boolean player, boolean inRound)
    {
        static Party of(LivingEntity entity)
        {
            Team team = TeamsCombatants.getTeam(entity);
            boolean player = entity instanceof ServerPlayer;
            String name = entity instanceof ServerPlayer known ? known.getGameProfile().getName() : entity.getName().getString();
            return new Party(entity.getUUID(), name, team == null ? ChatFormatting.WHITE : team.getTextColour(), player, TeamsCombatants.getPlayingTeam(FlansMod.teamsManager, entity) != null);
        }
    }

    @Nullable
    private Party attacker;
    private String weapon = "";
    private long attackedAt;
    @Nullable
    private Party crew;
    private long crewedAt;

    /** Notes damage to the driveable. Damage by nobody, or by its own crew, leaves the last attacker as they were. */
    public void hurtBy(Driveable driveable, DamageSource source)
    {
        long now = driveable.level().getGameTime();
        rememberCrew(driveable, now);
        if (source.getEntity() instanceof LivingEntity living && living != driveable.getOperator() && !driveable.isAboard(living))
            noteAttack(Party.of(living), FlanDamageSources.getWeaponType(source).map(InfoType::getOriginalShortName).orElse(""), now);
    }

    /** Announces the destroyed driveable if someone else destroyed it with its crew aboard or only just gone. */
    public void announce(Driveable driveable)
    {
        InfoType type = driveable.getConfigType();
        if (type == null || !ModCommonConfig.enableKillMessages())
            return;
        long now = driveable.level().getGameTime();
        rememberCrew(driveable, now);
        KillMessageData message = message(type.getOriginalShortName(), now, ModCommonConfig.showBotKillsInKillFeed());
        if (message == null || crew.inRound() && FlansMod.teamsManager.getRoundRuleRuntime().rules().enabled(RoundRule.HIDE_KILL_MESSAGES))
            return;
        PacketHandler.sendToDimension(driveable.level().dimension(), new PacketKillMessage(message));
    }

    /** Keeps the weapon already known when the same attacker does damage without one, as a fire they started does. */
    void noteAttack(Party by, String weaponShortName, long now)
    {
        if (attacker == null || !attacker.id().equals(by.id()) || !weaponShortName.isEmpty())
            weapon = weaponShortName;
        attacker = by;
        attackedAt = now;
    }

    void noteCrew(Party aboard, long now)
    {
        crew = aboard;
        crewedAt = now;
    }

    /** @return the line to show, or null when the loss is nobody's kill or concerns no player and bots are left out */
    @Nullable
    KillMessageData message(String driveableShortName, long now, boolean showBotKills)
    {
        if (!isRemembered(attacker, attackedAt, now) || !isRemembered(crew, crewedAt, now) || attacker.id().equals(crew.id()))
            return null;
        if (!showBotKills && !attacker.player() && !crew.player())
            return null;
        return new KillMessageData(false, weapon, attacker.name(), attacker.colour(), crew.name(), crew.colour(), driveableShortName);
    }

    /** The driver answers for the driveable; whoever else is aboard only when it had no driver lately. */
    private void rememberCrew(Driveable driveable, long now)
    {
        LivingEntity driver = driveable.getOperator();
        if (driver == null && !isRemembered(crew, crewedAt, now))
            driver = anyoneAboard(driveable);
        if (driver != null)
            noteCrew(Party.of(driver), now);
    }

    @Nullable
    private static LivingEntity anyoneAboard(Driveable driveable)
    {
        for (Seat seat : driveable.getSeats())
        {
            Entity rider = seat == null ? null : seat.getRiddenByEntity();
            if (rider instanceof LivingEntity living)
                return living;
        }
        return null;
    }

    private static boolean isRemembered(@Nullable Party party, long since, long now)
    {
        return party != null && now - since <= MEMORY_TICKS;
    }
}
