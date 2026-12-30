package com.flansmodultimate.client.teams;

import com.flansmodultimate.client.gui.*;
import com.flansmodultimate.common.teams.GameType;
import com.flansmodultimate.common.teams.ObjectiveSnapshot;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.network.client.teams.PacketTeamsState;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.*;

/** Client-only snapshot store. Server snapshots remain the sole source of truth. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TeamsClientState
{
    private static PacketTeamsState snapshot;
    private static long snapshotReceivedMillis;
    /** Capture points of the running round; refreshed more often than the full snapshot. */
    private static List<ObjectiveSnapshot> objectives = List.of();
    /** Whether the round that just ended still has its result banner to show when the scoreboard comes up. */
    private static boolean resultBannerPending;

    public static PacketTeamsState get()
    {
        return snapshot;
    }

    public static long snapshotAgeMillis()
    {
        return Math.max(0L, net.minecraft.Util.getMillis() - snapshotReceivedMillis);
    }

    /** The round clock also names the optional phases whose match clock is stopped. */
    public static String clock(PacketTeamsState state)
    {
        if (state.isRoundRunning() && (state.isStaging() || state.isOvertime()))
            return Component.translatable(state.isStaging() ? "gui.flansmodultimate.teams.warmup" : "gui.flansmodultimate.teams.overtime").getString();
        int seconds = Math.max(0, state.getTimeLeftTicks() / 20);
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    public static boolean vehiclesCanZoom()
    {
        return snapshot != null && snapshot.isVehiclesCanZoom();
    }

    /** @return the seconds the round being played keeps ground blood for, or empty when each client keeps its own */
    public static java.util.OptionalInt roundBloodLife()
    {
        return hasActiveRound() && snapshot.getBloodLife() > 0 ? java.util.OptionalInt.of(snapshot.getBloodLife()) : java.util.OptionalInt.empty();
    }

    /** Matches legacy Teams visibility: active players cannot see spectator models. */
    public static boolean shouldHidePlayer(Player renderedPlayer)
    {
        Minecraft minecraft = Minecraft.getInstance();
        Player viewer = minecraft.player;
        return hasActiveRound() && viewer != null && renderedPlayer != viewer && !isTeamsSpectator(viewer) && isTeamsSpectator(renderedPlayer);
    }

    /** Enemy tags are hidden in team modes, those of allied teams stay; every active-player tag is hidden in FFA. */
    public static boolean shouldHideNameTag(Player renderedPlayer)
    {
        Minecraft minecraft = Minecraft.getInstance();
        Player viewer = minecraft.player;
        if (!hasActiveRound() || viewer == null || renderedPlayer == viewer)
            return false;
        if (snapshot.isHidePlayerNameplatesFromOutsiders() && isOutsider(viewer))
            return true;
        if (isTeamsSpectator(viewer))
            return false;
        if (snapshot.isHideAllNameplates() || isTeamsSpectator(renderedPlayer))
            return true;
        if (snapshot.isShowEnemyNameplates())
            return false;
        if (!snapshot.isSortedByTeam())
            return true;

        Optional<String> viewerTeam = findTeam(viewer);
        Optional<String> renderedTeam = findTeam(renderedPlayer);
        return viewerTeam.isPresent() && renderedTeam.isPresent() && !snapshot.areAllied(viewerTeam.get(), renderedTeam.get());
    }

    /**
     * Whether another player is on the local player's side in the running Teams round. Rounds whose scores
     * are not sorted by team fall back to the vanilla scoreboard team, as the Labjac Edition's thermal strobe did.
     */
    public static boolean isTeamMate(Player other)
    {
        Player viewer = Minecraft.getInstance().player;
        if (!hasActiveRound() || viewer == null || other == viewer || isTeamsSpectator(viewer) || isTeamsSpectator(other))
            return false;
        if (!snapshot.isSortedByTeam())
            return viewer.getTeam() != null && viewer.isAlliedTo(other);
        Optional<String> viewerTeam = findTeam(viewer);
        Optional<String> otherTeam = findTeam(other);
        return viewerTeam.isPresent() && otherTeam.isPresent() && snapshot.areAllied(viewerTeam.get(), otherTeam.get());
    }

    /**
     * Whether a team plays on the local player's side in the running Teams round. False between rounds, for a
     * spectating local player and for a team outside the round.
     */
    public static boolean isAllyOfLocalPlayer(String team)
    {
        Player viewer = Minecraft.getInstance().player;
        if (!hasActiveRound() || viewer == null || isTeamsSpectator(viewer))
            return false;
        return findTeam(viewer).map(viewerTeam -> snapshot.areAllied(viewerTeam, team)).orElse(false);
    }

    /** Whether the local player takes part in a running Teams round on a team, rather than watching or waiting. */
    public static boolean isLocalPlayerPlaying()
    {
        Player viewer = Minecraft.getInstance().player;
        return hasActiveRound() && viewer != null && !isTeamsSpectator(viewer) && findTeam(viewer).filter(team -> !isWithoutTeam(team)).isPresent();
    }

    /** Whether a round is being played that the local player has not chosen a team for yet. */
    public static boolean isTeamChoicePending()
    {
        Player viewer = Minecraft.getInstance().player;
        // The server keeps those without a team as spectators. Builders are kept the same way, but are no vanilla spectators.
        return hasActiveRound() && viewer != null && viewer.isSpectator() && isWithoutTeam(snapshot.getSelectedTeam());
    }

    private static boolean isWithoutTeam(String team)
    {
        return team.isBlank() || Team.SPECTATORS_ID.equals(team);
    }

    /** The game type of the round being played, by its ID. */
    public static Optional<String> gameTypeId()
    {
        return hasActiveRound() ? GameType.values().stream().filter(type -> type.getName().equals(snapshot.getGameType())).map(GameType::getId).findFirst() : Optional.empty();
    }

    /** Whether the running round hides the name tags of bots and other mobs from the local player, who watches it or plays on no team. */
    public static boolean shouldHideBotNameTags()
    {
        Player viewer = Minecraft.getInstance().player;
        return hasActiveRound() && viewer != null && snapshot.isHideBotNameplatesFromOutsiders() && isOutsider(viewer);
    }

    /** Whether the local player watches the running round or builds outside it, on no team. */
    private static boolean isOutsider(Player viewer)
    {
        return viewer.isSpectator() || findTeam(viewer).map("spectators"::equals).orElse(true);
    }

    private static boolean hasActiveRound()
    {
        return snapshot != null && snapshot.isEnabled() && snapshot.isRoundRunning();
    }

    private static boolean isTeamsSpectator(Player player)
    {
        if (player.isSpectator())
            return true;
        // The selected team is an intent until the server applies it. For the local player,
        // the synchronized vanilla spectator state is therefore the authoritative value.
        if (Minecraft.getInstance().player == player)
            return false;
        return findTeam(player).map("spectators"::equals).orElse(false);
    }

    private static Optional<String> findTeam(Player player)
    {
        if (snapshot == null)
            return Optional.empty();
        String name = player.getGameProfile().getName();
        for (PacketTeamsState.TeamScore team : snapshot.getTeamScores())
            if (team.players().stream().anyMatch(entry -> entry.name().equalsIgnoreCase(name)))
                return Optional.of(team.id());
        if (Minecraft.getInstance().player == player && !snapshot.getSelectedTeam().isBlank())
            return Optional.of(snapshot.getSelectedTeam());
        return Optional.empty();
    }

    /** Prestige level of the local player, which picks the row of the rank sheet their badges come from. */
    public static int playerPrestige()
    {
        return snapshot == null ? 0 : snapshot.getPlayerPrestige();
    }

    /** The capture points of the running round in play order, or nothing when its game type has none. */
    public static List<ObjectiveSnapshot> objectives()
    {
        return objectives;
    }

    public static void acceptObjectives(List<ObjectiveSnapshot> update)
    {
        objectives = List.copyOf(update);
    }

    /** Whether the running game type sends the dead to the deployment map instead of the death screen. */
    public static boolean usesDeployment()
    {
        return hasActiveRound() && snapshot.getObjectiveMode().usesDeployment() && !objectives.isEmpty();
    }

    public static void accept(PacketTeamsState update)
    {
        Minecraft minecraft = Minecraft.getInstance();
        boolean roundJustDecided = update.isRoundDecided() && (snapshot == null || !snapshot.isRoundDecided());
        snapshot = update;
        snapshotReceivedMillis = net.minecraft.Util.getMillis();
        objectives = update.getObjectives();
        if (roundJustDecided)
            TeamsRoundResult.announce(update);
        resultBannerPending = update.isRoundDecided() && (roundJustDecided || resultBannerPending);
        if (update.getOpenScreen() == PacketTeamsState.OpenScreen.NONE && minecraft.screen instanceof TeamsSelectScreen)
            return;
        switch (update.getOpenScreen())
        {
            case TEAM_SELECT -> minecraft.setScreen(new TeamsSelectScreen(false));
            case CLASS_SELECT -> minecraft.setScreen(new TeamsSelectScreen(true));
            case SCOREBOARD -> showScoreboard(minecraft);
            case VOTING -> minecraft.setScreen(new TeamsVotingScreen());
            case DEPLOY -> minecraft.setScreen(new TeamsDeployScreen(true));
            case CLOSE -> {
                if (minecraft.screen instanceof TeamsSelectScreen || minecraft.screen instanceof TeamsScoreScreen || minecraft.screen instanceof TeamsVotingScreen
                    || minecraft.screen instanceof TeamsRoundEndScreen || minecraft.screen instanceof TeamsDeployScreen deploy && deploy.isManuallyOpened())
                    minecraft.setScreen(null);
            }
            case NONE -> {
                if (minecraft.screen instanceof TeamsVotingScreen && update.getVoteOptions().isEmpty())
                    minecraft.setScreen(null);
            }
        }
    }

    /** Shows the result of a round that just ended first, which gives way to the scoreboard by itself. */
    private static void showScoreboard(Minecraft minecraft)
    {
        if (minecraft.screen instanceof TeamsRoundEndScreen)
            return;
        minecraft.setScreen(resultBannerPending ? new TeamsRoundEndScreen() : new TeamsScoreScreen());
        resultBannerPending = false;
    }

    public static void clear()
    {
        snapshot = null;
        resultBannerPending = false;
        objectives = List.of();
        TeamsDeployScreen.resetDeath();
    }
}
