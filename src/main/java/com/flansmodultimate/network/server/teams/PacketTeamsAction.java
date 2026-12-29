package com.flansmodultimate.network.server.teams;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.network.client.teams.PacketLoadoutState;
import com.flansmodultimate.network.client.teams.PacketTeamsState;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

@NoArgsConstructor
public final class PacketTeamsAction implements IServerPacket
{
    public enum Action
    {
        SELECT_TEAM, SELECT_CLASS, CAST_VOTE, OPEN_TEAM, OPEN_CLASS, OPEN_SCOREBOARD, TOGGLE_READY, REMEMBER_UNIFORM
    }

    /** Room for a class with its uniform, a piece in every slot and attachments on every point of them. */
    private static final int MAX_VALUE = 8192;

    private Action action = Action.OPEN_SCOREBOARD;
    private String value = "";

    private PacketTeamsAction(Action action, String value)
    {
        this.action = action;
        this.value = value;
    }

    public static PacketTeamsAction selectTeam(String id)
    {
        return new PacketTeamsAction(Action.SELECT_TEAM, id);
    }

    public static PacketTeamsAction selectClass(String id)
    {
        return new PacketTeamsAction(Action.SELECT_CLASS, id);
    }

    /** Remembers the uniform of a class reference without choosing the class. */
    public static PacketTeamsAction rememberUniform(String id)
    {
        return new PacketTeamsAction(Action.REMEMBER_UNIFORM, id);
    }

    public static PacketTeamsAction castVote(int option)
    {
        return new PacketTeamsAction(Action.CAST_VOTE, Integer.toString(option));
    }

    public static PacketTeamsAction toggleReady()
    {
        return new PacketTeamsAction(Action.TOGGLE_READY, "");
    }

    public static PacketTeamsAction openTeamMenu()
    {
        return new PacketTeamsAction(Action.OPEN_TEAM, "");
    }

    public static PacketTeamsAction openClassMenu()
    {
        return new PacketTeamsAction(Action.OPEN_CLASS, "");
    }

    public static PacketTeamsAction openScoreboard()
    {
        return new PacketTeamsAction(Action.OPEN_SCOREBOARD, "");
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeByte(action.ordinal());
        data.writeUtf(value, MAX_VALUE);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        int actionId = data.readUnsignedByte();
        action = actionId < Action.values().length ? Action.values()[actionId] : Action.OPEN_SCOREBOARD;
        value = data.readUtf(MAX_VALUE);
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        TeamsManager manager = TeamsManager.getInstance();
        switch (action)
        {
            case TOGGLE_READY -> {
                if (!manager.getRoundRuleRuntime().ready(player, !manager.getRoundRuleRuntime().isReady(player)))
                    player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.ready_unavailable"));
                manager.syncPlayer(player, PacketTeamsState.OpenScreen.NONE);
            }
            case OPEN_TEAM -> {
                if (manager.getCurrentLoadoutPool().isPresent())
                    manager.syncLoadouts(player, PacketLoadoutState.OpenScreen.HUB, 0, "");
                else
                    manager.syncPlayer(player, PacketTeamsState.OpenScreen.TEAM_SELECT);
            }
            case OPEN_CLASS -> {
                PlayerData data = PlayerData.getInstance(player);
                if (data.getNewTeam() == null || data.getNewTeam() == Team.SPECTATORS || data.getNewTeam().getClasses().isEmpty())
                    player.sendSystemMessage(Component.literal("Select a playable team first"));
                else
                    manager.syncPlayer(player, PacketTeamsState.OpenScreen.CLASS_SELECT);
            }
            case OPEN_SCOREBOARD -> manager.syncPlayer(player, PacketTeamsState.OpenScreen.SCOREBOARD);
            case CAST_VOTE -> {
                int option;
                try
                {
                    option = Integer.parseInt(value);
                }
                catch (NumberFormatException ignored)
                {
                    return;
                }
                if (!manager.castVote(player, option))
                    player.sendSystemMessage(Component.literal("That voting option is not available"));
            }
            case SELECT_TEAM -> selectTeam(manager, player);
            case SELECT_CLASS -> selectClass(manager, player);
            case REMEMBER_UNIFORM -> manager.rememberUniform(player, PlayerClass.getPlayerClass(value), PlayerClass.uniformOf(value));
        }
    }

    private void selectTeam(TeamsManager manager, ServerPlayer player)
    {
        if ("$builder".equals(value))
        {
            if (!manager.selectBuilder(player))
                player.sendSystemMessage(Component.literal("Builder mode requires operator permission"));
            manager.syncPlayer(player, PacketTeamsState.OpenScreen.CLOSE);
            return;
        }

        Team team = Team.getTeam(value);
        if (team == null || !manager.selectTeam(player, team, false))
        {
            player.sendSystemMessage(Component.literal("That team is unavailable or would unbalance the round"));
            manager.syncPlayer(player, PacketTeamsState.OpenScreen.TEAM_SELECT);
            return;
        }

        if (team == Team.SPECTATORS || team.getClasses().isEmpty())
        {
            // No class menu follows to confirm the choice, so it is confirmed here on the same terms: picking one's own
            // team again is no resupply, and leaving the fight, for another side or to watch, costs a life. Otherwise a
            // fighter about to die could step out as a spectator and come back healed and resupplied.
            manager.confirmSelection(player);
            manager.syncPlayer(player, PacketTeamsState.OpenScreen.CLOSE);
        }
        else if (manager.getCurrentLoadoutPool().isPresent())
        {
            manager.syncLoadouts(player, PacketLoadoutState.OpenScreen.CHOOSE, 0, "");
        }
        else
        {
            manager.syncPlayer(player, PacketTeamsState.OpenScreen.CLASS_SELECT);
        }
    }

    private void selectClass(TeamsManager manager, ServerPlayer player)
    {
        PlayerClass playerClass = PlayerClass.getPlayerClass(value);
        Component refusal = manager.describeClassRefusal(player, playerClass);
        if (refusal != null || !manager.selectClass(player, playerClass, PlayerClass.uniformOf(value)))
        {
            player.sendSystemMessage(refusal == null ? Component.translatable("message.flansmodultimate.teams.class_unavailable") : refusal);
            manager.syncPlayer(player, PacketTeamsState.OpenScreen.CLASS_SELECT);
            return;
        }
        manager.confirmSelection(player);
        manager.syncPlayer(player, PacketTeamsState.OpenScreen.CLOSE);
    }
}
