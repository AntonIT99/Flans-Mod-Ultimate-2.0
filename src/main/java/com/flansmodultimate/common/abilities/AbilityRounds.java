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
 * for them, and what they reach in the round lasts until they die. Trying a class outside of a round lends its abilities the same way.
 * Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityRounds
{
    /** A player takes the field: from now on they have what their class grants, which can be nothing at all. */
    public static void grant(ServerPlayer player, @Nullable PlayerClass playerClass)
    {
        lend(player, granted(playerClass), null);
    }

    /**
     * A player tries a class outside of a round: they have its abilities instead of their own until they try another or none. Their own
     * stay with a class that grants nothing. In a round it is the class they fight with.
     *
     * @return how many abilities the class gave them
     */
    public static int tryOut(ServerPlayer player, @Nullable PlayerClass playerClass)
    {
        AbilityProgress progress = granted(playerClass);
        if (isPlaying(player))
            lend(player, progress, null);
        else if (!progress.isEmpty())
            lend(player, progress, playerClass);
        else if (PlayerData.getInstance(player).getAbilities().getRound() != null)
            giveBack(player);
        return progress.getAbilities().size();
    }

    private static AbilityProgress granted(@Nullable PlayerClass playerClass)
    {
        AbilityProgress progress = new AbilityProgress();
        if (playerClass != null)
            for (ClassAbility granted : playerClass.getAbilities())
                AbilityType.find(granted.ability()).ifPresent(type ->
                {
                    progress.learn(type, AbilityRules.slotCount());
                    progress.setLevel(type, granted.level());
                });
        return progress;
    }

    private static void lend(ServerPlayer player, AbilityProgress progress, @Nullable PlayerClass triedClass)
    {
        AbilityState state = PlayerData.getInstance(player).getAbilities();
        // A player who arranged their slots in this round does not have to do it again after each death.
        if (state.getRound() != null)
            progress.arrangeLike(state.getRound());
        AbilityHolds.stop(player);
        state.setRound(progress);
        state.setTriedClass(triedClass);
        AbilitySupport.changed(player);
    }

    private static void giveBack(ServerPlayer player)
    {
        AbilityState state = PlayerData.getInstance(player).getAbilities();
        AbilityHolds.stop(player);
        state.setRound(null);
        state.setTriedClass(null);
        AbilitySupport.changed(player);
    }

    /** Gives the player their own abilities back once they are in no round and try no class any more. */
    static void tick(ServerPlayer player)
    {
        if (PlayerData.getInstance(player).getAbilities().getRound() != null && !isTrying(player) && !isPlaying(player))
            giveBack(player);
    }

    /** Whether the player has the abilities of a class they only try. Whatever else changes their class ends that. */
    private static boolean isTrying(ServerPlayer player)
    {
        PlayerData data = PlayerData.getInstance(player);
        PlayerClass tried = data.getAbilities().getTriedClass();
        return tried != null && tried == data.getPlayerClass();
    }

    /** Tells the player why they cannot learn anything while a class decides over their abilities. */
    static void refuseLearning(ServerPlayer player)
    {
        player.displayClientMessage(Component.translatable(isTrying(player) ? "message.flansmodultimate.ability.not_while_trying" : "message.flansmodultimate.ability.not_in_round"), true);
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
