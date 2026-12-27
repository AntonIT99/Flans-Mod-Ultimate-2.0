package com.flansmodultimate.network.client.teams;

import com.flansmodultimate.client.teams.TeamsClientState;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.teams.*;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.PacketIO;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.stream.Stream;

/** Immutable, per-player view of the Teams runtime used by all legacy-style screens. */
@NoArgsConstructor
public final class PacketTeamsState implements IClientPacket
{
    public enum OpenScreen
    {
        NONE, TEAM_SELECT, CLASS_SELECT, SCOREBOARD, VOTING, CLOSE, DEPLOY
    }

    public record TeamChoice(String id, String name, int colour, Component displayName)
    {
        public TeamChoice(String id, String name, int colour)
        {
            this(id, name, colour, Component.literal(name));
        }
    }
    /**
     * A class of the selected team. {@code capacity} is the number of players of that team who may
     * use it at once, or {@link #UNLIMITED_CLASS} for a class without a limit, and {@code used} how
     * many of those slots other players have taken.
     */
    /** {@code eraBlocked} names the class's equipment an era window blocks for the viewer, empty when it has none. */
    @SuppressWarnings("java:S107") // One field per column of the class menu, decoded in wire order.
    public record ClassChoice(String id, String name, int unlockLevel, int requiredPrestige, int used, int capacity, List<ItemStack> loadout, Component displayName, Component eraBlocked,
        UniformChoices uniforms)
    {
        public boolean isFull()
        {
            return capacity != UNLIMITED_CLASS && used >= capacity;
        }

        public boolean isEraBlocked()
        {
            return !eraBlocked.getString().isEmpty();
        }
    }
    public record PlayerScore(String name, int score, int kills, int deaths, int zombieScore, String playerClass, Component displayName, Component classDisplayName)
    {}
    /**
     * A team of the round. Allied teams carry the same {@code sideId}, the round team id of the first
     * team of their side, and the same {@code score}, which belongs to the side as a whole.
     */
    public record TeamScore(String id, String name, int colour, int score, int sideId, List<PlayerScore> players, Component displayName)
    {}
    public record VoteOption(String mapName, String gameType, Component teams, int votes)
    {}
    /** Where the headquarters of a side lie, for the deployment map. */
    public record HeadquartersMarker(int sideId, double x, double z)
    {}
    /** Viewer-independent data, built once for each broadcast rather than once per player. */
    public record SharedScoreboard(List<TeamScore> teamScores, List<VoteOption> voteOptions, List<ObjectiveSnapshot> objectives)
    {}

    /** Written for {@link ClassChoice#capacity()} when a class has no limit. */
    public static final int UNLIMITED_CLASS = -1;

    private OpenScreen openScreen = OpenScreen.NONE;
    private boolean enabled;
    @Getter
    private boolean hideAllNameplates;
    @Getter
    private boolean showEnemyNameplates;
    @Getter
    private boolean hidePlayerNameplatesFromOutsiders;
    @Getter
    private boolean hideBotNameplatesFromOutsiders;
    @Getter
    private boolean requireReady;
    @Getter
    private boolean ready;
    @Getter
    private boolean staging;
    @Getter
    private boolean overtime;
    private boolean vehiclesCanZoom;
    /** Seconds ground blood stays during the round, by the Teams rule; 0 leaves it to each client. */
    @Getter
    private int bloodLife;
    private boolean roundRunning;
    private boolean sortedByTeam;
    private boolean showZombieScore;
    private String mapName = "";
    private String gameType = "";
    private int timeLeftTicks;
    private int intermissionTicks;
    private int scoreLimit;
    private int playerRank;
    private int playerVote;
    private String selectedTeam = "";
    private String selectedClass = "";
    private List<TeamChoice> teamChoices = List.of();
    private List<ClassChoice> classChoices = List.of();
    private List<TeamScore> teamScores = List.of();
    private List<VoteOption> voteOptions = List.of();
    private int playerPrestige;
    /** Round team id the viewer plays or is about to play for; 0 when they have none. */
    private int playerTeamId;
    /** Side id of that team: the id capture points are owned under and allies have in common. */
    private int playerSideId;
    private ObjectiveMode objectiveMode = ObjectiveMode.NONE;
    private int attackingTeamId;
    private int defendingTeamId;
    private int deployDelaySeconds;
    private boolean canEditDeployLayout;
    private String mapId = "";
    private String deployImage = "";
    private TeamsMap.ImageCrop deployImageCrop = TeamsMap.ImageCrop.FULL;
    private List<DeployLayoutEntry> deployLayout = List.of();
    @Getter
    private List<VehicleDeploySnapshot> vehicleDeployments = List.of();
    private List<ObjectiveSnapshot> objectives = List.of();
    @Getter
    private List<HeadquartersMarker> headquarters = List.of();
    /** Whether a round has just ended, which is what makes a blank {@link #winnerId} a draw. */
    private boolean roundDecided;
    private String winnerId = "";

    public static PacketTeamsState create(TeamsManager manager, ServerPlayer viewer, OpenScreen openScreen)
    {
        return create(manager, viewer, openScreen, createSharedScoreboard(manager));
    }

    public static PacketTeamsState create(TeamsManager manager, ServerPlayer viewer, OpenScreen openScreen, SharedScoreboard shared)
    {
        PacketTeamsState packet = new PacketTeamsState();
        packet.openScreen = openScreen;
        packet.enabled = manager.isEnabled();
        var roundRules = manager.getRoundRuleRuntime();
        packet.showEnemyNameplates = roundRules.rules().enabled(RoundRule.SHOW_ENEMY_NAMEPLATES);
        packet.hidePlayerNameplatesFromOutsiders = roundRules.rules().enabled(RoundRule.HIDE_PLAYER_NAMEPLATES_FROM_OUTSIDERS);
        packet.hideBotNameplatesFromOutsiders = roundRules.rules().enabled(RoundRule.HIDE_BOT_NAMEPLATES_FROM_OUTSIDERS);
        packet.hideAllNameplates = roundRules.rules().enabled(com.flansmodultimate.common.teams.RoundRule.HIDE_ALL_NAMEPLATES);
        packet.requireReady = roundRules.rules().enabled(com.flansmodultimate.common.teams.RoundRule.REQUIRE_READY);
        packet.ready = roundRules.isReady(viewer);
        packet.staging = roundRules.isStaging();
        packet.overtime = roundRules.isOvertime();
        packet.vehiclesCanZoom = manager.isVehiclesCanZoom();
        packet.bloodLife = manager.getBloodLife();
        packet.roundRunning = manager.isRoundRunning();
        packet.timeLeftTicks = manager.getRoundTimeLeftTicks();
        packet.intermissionTicks = manager.getIntermissionTicks();

        PlayerData viewerData = PlayerData.getInstance(viewer);
        packet.playerRank = manager.getStats(viewer).getRank();
        packet.playerPrestige = manager.getStats(viewer).getPrestige();
        packet.roundDecided = manager.isLastRoundDecided();
        packet.winnerId = manager.getLastWinnerId();
        packet.playerVote = viewerData.getVote();
        Team selectedTeam = viewerData.getNewTeam();
        PlayerClass selectedClass = viewerData.getNewPlayerClass();
        packet.selectedTeam = selectedTeam == null ? "" : selectedTeam.getShortName();
        packet.selectedClass = selectedClass == null ? "" : selectedClass.getShortName();

        TeamsRound round = manager.getCurrentRound().orElse(null);
        if (round == null)
            return packet;

        GameType gameType = round.getGametype();
        packet.gameType = gameType == null ? round.getGameTypeId() : gameType.getName();
        packet.mapName = manager.getMap(round.getMapId()).map(TeamsMap::getName).orElse(round.getMapId());
        packet.scoreLimit = round.getScoreLimit();
        packet.sortedByTeam = gameType == null || gameType.isScoreboardSortedByTeam();
        packet.showZombieScore = gameType != null && gameType.showZombieScore();
        packet.playerTeamId = round.getTeamId(selectedTeam);
        packet.playerSideId = round.getSideId(selectedTeam);
        if (gameType != null && gameType.getObjectiveMode() != ObjectiveMode.NONE)
            packet.describeObjectives(manager, viewer, round, gameType, shared);

        if (openScreen == OpenScreen.TEAM_SELECT)
            packet.teamChoices = teamChoices(manager, viewer, round);
        if (openScreen == OpenScreen.CLASS_SELECT && selectedTeam != null && selectedTeam != Team.SPECTATORS)
            packet.classChoices = selectedTeam.getClasses().stream().map(playerClass -> classChoice(manager, viewer, selectedTeam, playerClass)).toList();

        packet.teamScores = shared.teamScores();
        packet.voteOptions = shared.voteOptions();
        return packet;
    }

    private static List<TeamChoice> teamChoices(TeamsManager manager, ServerPlayer viewer, TeamsRound round)
    {
        List<TeamChoice> choices = new ArrayList<>();
        for (String id : round.getTeamIds())
        {
            Team team = Team.getTeam(id);
            if (team != null && manager.canChooseTeam(viewer, team))
                choices.add(new TeamChoice(id, team.getName(), team.getTeamColour(), team.getNameComponent()));
        }
        choices.add(new TeamChoice(Team.SPECTATORS_ID, Team.SPECTATORS.getName(), Team.SPECTATORS.getTeamColour()));
        if (viewer.hasPermissions(2))
            choices.add(new TeamChoice("$builder", "No Team / Builder", 0xB0B0B0));
        return List.copyOf(choices);
    }

    private static ClassChoice classChoice(TeamsManager manager, ServerPlayer viewer, Team team, PlayerClass playerClass)
    {
        int capacity = manager.getClassCapacity(team, playerClass);
        List<InfoType> blocked = TeamsEraScope.blockedTypes(viewer, playerClass);
        return new ClassChoice(playerClass.getShortName(), playerClass.getName(), playerClass.getUnlockLevel(), playerClass.getRequiredPrestigeLevel(),
            manager.countPlayersUsingClass(team, playerClass, viewer), capacity == ClassLimits.UNLIMITED ? UNLIMITED_CLASS : capacity, playerClass.createStartingItemPreviews(),
            playerClass.getNameComponent(), blocked.isEmpty() ? Component.empty() : TeamsEraScope.names(blocked), UniformChoices.of(viewer, team, playerClass));
    }

    /** Adds what the objective HUD and the deployment map need to know about a round fought over capture points. */
    private void describeObjectives(TeamsManager manager, ServerPlayer viewer, TeamsRound round, GameType type, SharedScoreboard shared)
    {
        objectiveMode = type.getObjectiveMode();
        attackingTeamId = type.getAttackingTeamId(round);
        defendingTeamId = type.getDefendingTeamId(round);
        deployDelaySeconds = type.getDeployDelaySeconds(manager, playerTeamId);
        canEditDeployLayout = viewer.hasPermissions(2);
        objectives = shared.objectives();
        TeamsMap map = manager.getMap(round.getMapId()).orElse(null);
        if (map == null)
            return;
        mapId = map.getShortName();
        deployImage = map.getDeployImage();
        deployImageCrop = map.getDeployImageCrop();
        deployLayout = map.getDeployLayout();
        vehicleDeployments = manager.getVehicleDeployment().snapshots(viewer);
        headquarters = manager.getHeadquartersPositions().entrySet().stream().map(entry -> new HeadquartersMarker(entry.getKey(), entry.getValue().x, entry.getValue().z)).toList();
    }

    public static SharedScoreboard createSharedScoreboard(TeamsManager manager)
    {
        TeamsRound round = manager.getCurrentRound().orElse(null);
        if (round == null)
            return new SharedScoreboard(List.of(), List.of(), List.of());

        List<TeamScore> scores = new ArrayList<>();
        for (String id : round.getTeamIds())
        {
            Team team = Team.getTeam(id);
            if (team == null)
                continue;
            // Rows addons add, such as bots, are ranked with the players.
            List<PlayerScore> players = Stream
                .concat(manager.getPlayersOnTeam(team).stream().map(PacketTeamsState::playerScore),
                    manager.getScoreboardEntries(team).stream()
                        .map(entry -> new PlayerScore(entry.name(), entry.score(), entry.kills(), entry.deaths(), 0, entry.label(), entry.displayName(), entry.displayLabel())))
                .sorted(Comparator.comparingInt(PlayerScore::score).reversed().thenComparing(PlayerScore::name, String.CASE_INSENSITIVE_ORDER)).toList();
            scores.add(new TeamScore(id, team.getName(), team.getTeamColour(), manager.getTeamScore(team), round.getSideId(team), players, team.getNameComponent()));
        }

        int[] votes = new int[manager.getVoteOptions().size()];
        for (ServerPlayer player : manager.getServer().getPlayerList().getPlayers())
        {
            int vote = PlayerData.getInstance(player).getVote();
            if (vote > 0 && vote <= votes.length)
                votes[vote - 1]++;
        }
        List<VoteOption> options = new ArrayList<>();
        for (int i = 0; i < manager.getVoteOptions().size(); i++)
        {
            TeamsRound option = manager.getVoteOptions().get(i);
            String map = manager.getMap(option.getMapId()).map(TeamsMap::getName).orElse(option.getMapId());
            GameType type = option.getGametype();
            options.add(new VoteOption(map, type == null ? option.getGameTypeId() : type.getName(), voteTeams(option), votes[i]));
        }
        GameType gameType = round.getGametype();
        return new SharedScoreboard(List.copyOf(scores), List.copyOf(options), gameType == null ? List.of() : gameType.createObjectives(manager));
    }

    private static Component voteTeams(TeamsRound option)
    {
        MutableComponent teams = Component.empty();
        for (int sideId : option.getSideIds())
        {
            if (!teams.getSiblings().isEmpty())
                teams.append(" vs ");
            teams.append(option.getSideDisplayComponent(sideId));
        }
        return teams;
    }

    private static PlayerScore playerScore(ServerPlayer player)
    {
        PlayerData data = PlayerData.getInstance(player);
        return new PlayerScore(player.getScoreboardName(), data.getScore(), data.getKills(), data.getDeaths(), data.getZombieScore(),
            data.getPlayerClass() == null ? "" : data.getPlayerClass().getName(), Component.literal(player.getScoreboardName()),
            data.getPlayerClass() == null ? Component.empty() : data.getPlayerClass().getNameComponent());
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeByte(openScreen.ordinal());
        data.writeBoolean(enabled);
        data.writeBoolean(hideAllNameplates);
        data.writeBoolean(showEnemyNameplates);
        data.writeBoolean(hidePlayerNameplatesFromOutsiders);
        data.writeBoolean(hideBotNameplatesFromOutsiders);
        data.writeBoolean(requireReady);
        data.writeBoolean(ready);
        data.writeBoolean(staging);
        data.writeBoolean(overtime);
        data.writeBoolean(vehiclesCanZoom);
        data.writeVarInt(bloodLife);
        data.writeBoolean(roundRunning);
        data.writeBoolean(sortedByTeam);
        data.writeBoolean(showZombieScore);
        data.writeUtf(mapName);
        data.writeUtf(gameType);
        data.writeVarInt(timeLeftTicks);
        data.writeVarInt(intermissionTicks);
        data.writeVarInt(scoreLimit);
        data.writeVarInt(playerRank);
        data.writeVarInt(playerVote);
        data.writeUtf(selectedTeam);
        data.writeUtf(selectedClass);

        data.writeVarInt(teamChoices.size());
        for (TeamChoice choice : teamChoices)
        {
            data.writeUtf(choice.id());
            data.writeUtf(choice.name());
            data.writeInt(choice.colour());
            PacketIO.writeComponent(data, choice.displayName());
        }
        data.writeVarInt(classChoices.size());
        for (ClassChoice choice : classChoices)
        {
            data.writeUtf(choice.id());
            data.writeUtf(choice.name());
            data.writeVarInt(choice.unlockLevel());
            data.writeVarInt(choice.requiredPrestige());
            data.writeVarInt(choice.used());
            data.writeVarInt(choice.capacity() + 1);
            PacketIO.writeItems(data, choice.loadout());
            PacketIO.writeComponent(data, choice.displayName());
            PacketIO.writeComponent(data, choice.eraBlocked());
            choice.uniforms().write(data);
        }
        data.writeVarInt(teamScores.size());
        for (TeamScore team : teamScores)
        {
            data.writeUtf(team.id());
            data.writeUtf(team.name());
            data.writeInt(team.colour());
            data.writeVarInt(team.score());
            data.writeVarInt(team.sideId());
            data.writeVarInt(team.players().size());
            for (PlayerScore player : team.players())
                writePlayer(data, player);
            PacketIO.writeComponent(data, team.displayName());
        }
        data.writeVarInt(voteOptions.size());
        for (VoteOption option : voteOptions)
        {
            data.writeUtf(option.mapName());
            data.writeUtf(option.gameType());
            PacketIO.writeComponent(data, option.teams());
            data.writeVarInt(option.votes());
        }
        data.writeVarInt(playerPrestige);
        data.writeVarInt(playerTeamId);
        data.writeVarInt(playerSideId);
        data.writeBoolean(roundDecided);
        data.writeUtf(winnerId);
        data.writeByte(objectiveMode.ordinal());
        if (objectiveMode == ObjectiveMode.NONE)
            return;
        data.writeVarInt(attackingTeamId);
        data.writeVarInt(defendingTeamId);
        data.writeVarInt(deployDelaySeconds);
        data.writeBoolean(canEditDeployLayout);
        data.writeUtf(mapId);
        data.writeUtf(deployImage);
        data.writeFloat(deployImageCrop.minU());
        data.writeFloat(deployImageCrop.minV());
        data.writeFloat(deployImageCrop.maxU());
        data.writeFloat(deployImageCrop.maxV());
        data.writeCollection(deployLayout, (buf, entry) ->
        {
            buf.writeUtf(entry.key(), DeployLayoutEntry.MAX_KEY_LENGTH);
            buf.writeFloat(entry.x());
            buf.writeFloat(entry.y());
        });
        data.writeCollection(objectives, (buf, objective) -> objective.write(buf));
        data.writeCollection(headquarters, (buf, marker) ->
        {
            buf.writeVarInt(marker.sideId());
            buf.writeDouble(marker.x());
            buf.writeDouble(marker.z());
        });
        data.writeCollection(vehicleDeployments, (buf, point) -> point.write(new PacketBuffer((RegistryFriendlyByteBuf) buf)));
    }

    private static void writePlayer(PacketBuffer data, PlayerScore player)
    {
        data.writeUtf(player.name());
        data.writeInt(player.score());
        data.writeVarInt(player.kills());
        data.writeVarInt(player.deaths());
        data.writeVarInt(player.zombieScore());
        data.writeUtf(player.playerClass());
        PacketIO.writeComponent(data, player.displayName());
        PacketIO.writeComponent(data, player.classDisplayName());
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        int screen = data.readUnsignedByte();
        openScreen = screen < OpenScreen.values().length ? OpenScreen.values()[screen] : OpenScreen.NONE;
        enabled = data.readBoolean();
        hideAllNameplates = data.readBoolean();
        showEnemyNameplates = data.readBoolean();
        hidePlayerNameplatesFromOutsiders = data.readBoolean();
        hideBotNameplatesFromOutsiders = data.readBoolean();
        requireReady = data.readBoolean();
        ready = data.readBoolean();
        staging = data.readBoolean();
        overtime = data.readBoolean();
        vehiclesCanZoom = data.readBoolean();
        bloodLife = data.readVarInt();
        roundRunning = data.readBoolean();
        sortedByTeam = data.readBoolean();
        showZombieScore = data.readBoolean();
        mapName = data.readUtf();
        gameType = data.readUtf();
        timeLeftTicks = data.readVarInt();
        intermissionTicks = data.readVarInt();
        scoreLimit = data.readVarInt();
        playerRank = data.readVarInt();
        playerVote = data.readVarInt();
        selectedTeam = data.readUtf();
        selectedClass = data.readUtf();
        int teamCount = data.readVarInt();
        teamChoices = new ArrayList<>(teamCount);
        for (int i = 0; i < teamCount; i++)
            teamChoices.add(new TeamChoice(data.readUtf(), data.readUtf(), data.readInt(), PacketIO.readComponent(data)));
        int classCount = data.readVarInt();
        classChoices = new ArrayList<>(classCount);
        for (int i = 0; i < classCount; i++)
            classChoices.add(new ClassChoice(data.readUtf(), data.readUtf(), data.readVarInt(), data.readVarInt(), data.readVarInt(), data.readVarInt() - 1, PacketIO.readItems(data),
                PacketIO.readComponent(data), PacketIO.readComponent(data), UniformChoices.read(data)));
        int scoreCount = data.readVarInt();
        teamScores = new ArrayList<>(scoreCount);
        for (int i = 0; i < scoreCount; i++)
            teamScores.add(readTeamScore(data));
        int voteCount = data.readVarInt();
        voteOptions = new ArrayList<>(voteCount);
        for (int i = 0; i < voteCount; i++)
            voteOptions.add(new VoteOption(data.readUtf(), data.readUtf(), PacketIO.readComponent(data), data.readVarInt()));
        playerPrestige = data.readVarInt();
        playerTeamId = data.readVarInt();
        playerSideId = data.readVarInt();
        roundDecided = data.readBoolean();
        winnerId = data.readUtf();
        objectiveMode = ObjectiveMode.byOrdinal(data.readUnsignedByte());
        if (objectiveMode == ObjectiveMode.NONE)
            return;
        attackingTeamId = data.readVarInt();
        defendingTeamId = data.readVarInt();
        deployDelaySeconds = data.readVarInt();
        canEditDeployLayout = data.readBoolean();
        mapId = data.readUtf();
        deployImage = data.readUtf();
        deployImageCrop = TeamsMap.ImageCrop.normalised(data.readFloat(), data.readFloat(), data.readFloat(), data.readFloat());
        deployLayout = data.readList(buf -> new DeployLayoutEntry(buf.readUtf(DeployLayoutEntry.MAX_KEY_LENGTH), buf.readFloat(), buf.readFloat()));
        objectives = data.readList(ObjectiveSnapshot::read);
        headquarters = data.readList(buf -> new HeadquartersMarker(buf.readVarInt(), buf.readDouble(), buf.readDouble()));
        vehicleDeployments = data.readList(buf -> VehicleDeploySnapshot.read(new PacketBuffer((RegistryFriendlyByteBuf) buf)));
    }

    private static TeamScore readTeamScore(PacketBuffer data)
    {
        String id = data.readUtf();
        String name = data.readUtf();
        int colour = data.readInt();
        int score = data.readVarInt();
        int sideId = data.readVarInt();
        int playerCount = data.readVarInt();
        List<PlayerScore> players = new ArrayList<>(playerCount);
        for (int i = 0; i < playerCount; i++)
            players.add(readPlayer(data));
        return new TeamScore(id, name, colour, score, sideId, players, PacketIO.readComponent(data));
    }

    private static PlayerScore readPlayer(PacketBuffer data)
    {
        return new PlayerScore(data.readUtf(), data.readInt(), data.readVarInt(), data.readVarInt(), data.readVarInt(), data.readUtf(), PacketIO.readComponent(data), PacketIO.readComponent(data));
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        TeamsClientState.accept(this);
    }

    public OpenScreen getOpenScreen()
    {
        return openScreen;
    }

    public boolean isEnabled()
    {
        return enabled;
    }

    public boolean isVehiclesCanZoom()
    {
        return vehiclesCanZoom;
    }

    public boolean isRoundRunning()
    {
        return roundRunning;
    }

    public boolean isSortedByTeam()
    {
        return sortedByTeam;
    }

    public boolean isShowZombieScore()
    {
        return showZombieScore;
    }

    public String getMapName()
    {
        return mapName;
    }

    public String getGameType()
    {
        return gameType;
    }

    public int getTimeLeftTicks()
    {
        return timeLeftTicks;
    }

    public int getIntermissionTicks()
    {
        return intermissionTicks;
    }

    public int getScoreLimit()
    {
        return scoreLimit;
    }

    public int getPlayerRank()
    {
        return playerRank;
    }

    public int getPlayerVote()
    {
        return playerVote;
    }

    public String getSelectedTeam()
    {
        return selectedTeam;
    }

    public String getSelectedClass()
    {
        return selectedClass;
    }

    public List<TeamChoice> getTeamChoices()
    {
        return teamChoices;
    }

    public List<ClassChoice> getClassChoices()
    {
        return classChoices;
    }

    public List<TeamScore> getTeamScores()
    {
        return teamScores;
    }

    public List<VoteOption> getVoteOptions()
    {
        return voteOptions;
    }

    public int getPlayerPrestige()
    {
        return playerPrestige;
    }

    public int getPlayerTeamId()
    {
        return playerTeamId;
    }

    public ObjectiveMode getObjectiveMode()
    {
        return objectiveMode;
    }

    public int getAttackingTeamId()
    {
        return attackingTeamId;
    }

    public int getDefendingTeamId()
    {
        return defendingTeamId;
    }

    public int getDeployDelaySeconds()
    {
        return deployDelaySeconds;
    }

    public boolean canEditDeployLayout()
    {
        return canEditDeployLayout;
    }

    public String getMapId()
    {
        return mapId;
    }

    public String getDeployImage()
    {
        return deployImage;
    }

    public TeamsMap.ImageCrop getDeployImageCrop()
    {
        return deployImageCrop;
    }

    public List<DeployLayoutEntry> getDeployLayout()
    {
        return deployLayout;
    }

    public List<ObjectiveSnapshot> getObjectives()
    {
        return objectives;
    }

    public boolean isRoundDecided()
    {
        return roundDecided;
    }

    public String getWinnerId()
    {
        return winnerId;
    }

    public int getPlayerSideId()
    {
        return playerSideId;
    }

    /**
     * The team score of a round team id, or null when the round has no such team. Given a side id
     * it is the first team of that side, whose colour and score stand for the whole side.
     */
    @Nullable
    public TeamScore getTeamScore(int teamId)
    {
        int index = teamId - TeamsRound.FIRST_TEAM_ID;
        return index >= 0 && index < teamScores.size() ? teamScores.get(index) : null;
    }

    /** The side ids of the round in order, one for each group of allied teams. */
    public List<Integer> getSideIds()
    {
        return teamScores.stream().map(TeamScore::sideId).distinct().toList();
    }

    /** The teams fighting on a side, in round order. */
    public List<TeamScore> getTeamsOnSide(int sideId)
    {
        return teamScores.stream().filter(team -> team.sideId() == sideId).toList();
    }

    /** The names of the teams of a side, joined with ampersands. */
    public String getSideName(int sideId)
    {
        return getTeamsOnSide(sideId).stream().map(team -> team.displayName().getString()).reduce((left, right) -> left + " & " + right).orElse("");
    }

    /** The side id of a team by short name, or 0 for one that is not playing this round. */
    public int getSideId(String teamId)
    {
        return teamScores.stream().filter(team -> team.id().equals(teamId)).mapToInt(TeamScore::sideId).findFirst().orElse(0);
    }

    /** Whether two teams, by short name, fight on the same side of the round. */
    public boolean areAllied(String firstTeamId, String secondTeamId)
    {
        int side = getSideId(firstTeamId);
        return side >= TeamsRound.FIRST_TEAM_ID && side == getSideId(secondTeamId);
    }
}
