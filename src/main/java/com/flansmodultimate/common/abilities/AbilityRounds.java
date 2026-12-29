package com.flansmodultimate.common.abilities;

import com.flansmodultimate.api.teams.ClassAbility;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * The abilities of players in a round of Teams. The class decides over them, the player's own are set aside until the round is over
 * for them, and what they reach in the round lasts until they die. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityRounds
{
    /** A player takes the field: from now on they have what their class grants, which can be nothing at all. */
    public static void grant(ServerPlayer player, @Nullable PlayerClass playerClass)
    {
        AbilityState state = PlayerData.getInstance(player).getAbilities();
        AbilityProgress progress = new AbilityProgress();
        if (playerClass != null)
            for (ClassAbility granted : playerClass.getAbilities())
                AbilityType.find(granted.ability()).ifPresent(type ->
                {
                    progress.learn(type, AbilityRules.slotCount());
                    progress.setLevel(type, granted.level());
                });
        // A player who arranged their slots in this round does not have to do it again after each death.
        if (state.getRound() != null)
            progress.arrangeLike(state.getRound());
        AbilityHolds.stop(player);
        state.setRound(progress);
        AbilitySupport.changed(player);
    }

    /** Gives the player their own abilities back once they are in no round any more. */
    static void tick(ServerPlayer player)
    {
        AbilityState state = PlayerData.getInstance(player).getAbilities();
        if (state.getRound() == null || isPlaying(player))
            return;
        AbilityHolds.stop(player);
        state.setRound(null);
        AbilitySupport.changed(player);
    }

    /** Whether the player is in a round of Teams, where the class decides over them. */
    public static boolean isPlaying(ServerPlayer player)
    {
        Team team = PlayerData.getInstance(player).getTeam();
        return TeamsManager.getInstance().isRoundRunning() && team != null && team != Team.SPECTATORS;
    }

    /** An ability earned its next level by what it did. */
    static void reachedLevel(ServerPlayer player, AbilityProgress progress, AbilityType type)
    {
        AbilitySupport.changed(player);
        player.displayClientMessage(Component.translatable("message.flansmodultimate.ability.level_up", type.getNameComponent(), progress.getLevel(type)), true);
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.3F);
    }
}
