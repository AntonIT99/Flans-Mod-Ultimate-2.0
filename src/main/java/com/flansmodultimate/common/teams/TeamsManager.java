package com.flansmodultimate.common.teams;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.teams.*;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.AbilityRounds;
import com.flansmodultimate.common.block.entity.TeamSpawnerBlockEntity;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.eras.EraRestrictions;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.IFlanItem;
import com.flansmodultimate.common.medicine.Bleeding;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesChoices;
import com.flansmodultimate.common.teams.centre.ArenaGuide;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.network.client.teams.*;
import com.flansmodultimate.platform.world.ChunkTicketPlatform;
import com.flansmodultimate.platform.world.SavedDataPlatform;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Authoritative Teams runtime. All mutation occurs on the logical server thread;
 * persisted data uses UUIDs and compact world SavedData rather than global files.
 */
public final class TeamsManager
{
    private static final String NBT_ENABLED = "enabled";
    private static final String NBT_ROUND_RUNNING = "round_running";
    private static final String NBT_CURRENT_ROUND = "current_round";
    private static final String NBT_ROTATION_INDEX = "rotation_index";
    private static final String NBT_TIME_LEFT = "time_left";
    private static final String NBT_ELAPSED = "elapsed";
    private static final String NBT_INTERMISSION = "intermission";
    private static final String NBT_INTERMISSION_VOTING_PHASE = "intermission_voting_phase";
    private static final String NBT_INTERMISSION_PHASE = "intermission_phase";
    private static final String NBT_SCORE_DISPLAY_TIME = "score_display_time";
    private static final String NBT_RANK_UPDATE_TIME = "rank_update_time";
    private static final String NBT_VOTING_TIME = "voting_time";
    private static final String NBT_MOTD = "motd";
    private static final String NBT_AUTO_BALANCE_INTERVAL = "auto_balance_interval";
    private static final String NBT_VOTE_OPTIONS = "vote_options";
    private static final String NBT_ID = "id";
    private static final String NBT_BODY_PART_DAMAGE = "body_part_damage_modifiers";
    private static final String NBT_PLAYER_HEALTH = "player_health";
    private static final String NBT_BOT_HEALTH = "bot_health";
    /** Largest health override accepted by commands and the command centre, in hit points. */
    public static final int MAX_HEALTH_OVERRIDE = 1024;
    private static final String NBT_EXPLOSIONS = "explosions";
    private static final String NBT_BREAK_GLASS = "break_glass";
    private static final String NBT_BREAK_GUNS = "break_guns";
    private static final String NBT_BREAK_AA_GUNS = "break_aa_guns";
    private static final String NBT_DRIVEABLES_BREAK_BLOCKS = "driveables_break_blocks";
    private static final String NBT_BOMBS = "bombs";
    private static final String NBT_SHELLS = "shells";
    private static final String NBT_BULLETS = "bullets";
    private static final String NBT_ADVENTURE = "adventure";
    private static final String NBT_ARMOUR_DROPS = "armour_drops";
    private static final String NBT_KEEP_BROKEN_ARMOR = "keep_broken_armor";
    private static final String NBT_FUEL = "fuel";
    private static final String NBT_VEHICLES_CAN_ZOOM = "vehicles_can_zoom";
    private static final String NBT_OVERRIDE_HUNGER = "override_hunger";
    private static final String NBT_REGENERATION = "regeneration";
    private static final String NBT_SPAWN_PROTECTION = "spawn_protection";
    private static final String NBT_BREAK_VEHICLES = "break_vehicles";
    private static final String NBT_PLACE_VEHICLES = "place_vehicles";
    private static final String NBT_WEAPON_DROPS = "weapon_drops";
    private static final String NBT_MG_LIFE = "mg_life";
    private static final String NBT_CORPSES = "corpses";
    private static final String NBT_CORPSE_LIFE = "corpse_life";
    private static final String NBT_BLOOD_LIFE = "blood_life";
    private static final String NBT_PLANE_LIFE = "plane_life";
    private static final String NBT_VEHICLE_LIFE = "vehicle_life";
    private static final String NBT_MECHA_LIFE = "mecha_life";
    private static final String NBT_AA_LIFE = "aa_life";
    private static final String NBT_VOTING = "voting";
    private static final String NBT_ROUNDS_GENERATOR = "rounds_generator";
    private static final String NBT_LOADOUT_POOL = "loadout_pool";
    private static final String NBT_EXPERIENCE_MULTIPLIER = "experience_multiplier";
    private static final String NBT_SCORES = "scores";
    private static final String NBT_QUEUED_ROUND = "queued_round";
    private static final String NBT_ROUND_INSTANCE = "round_instance";
    private static final String NBT_WRECK_ROUND = "flansmodultimate_wreck_round";
    private static final String NBT_DEVICE_ROUND = "flansmodultimate_device_round";
    private static final String NBT_PACIFISM = "pacifism";
    private static final String NBT_MOVIE_PROP = "movie_prop";
    private static final String NBT_BLOOD_EFFECTS = "blood_effects";
    private static final String NBT_BLEEDING = "bleeding";
    private static final String NBT_SEA_LEVEL = "sea_level";
    private static final String NBT_WINNER = "winner";
    private static final String NBT_ROUND_DECIDED = "round_decided";
    private static final String NBT_ALLIED_SPAWN_SHARING = "allied_spawn_sharing";
    /** Seconds a player may stay outside the bounds of the map before being killed, as in the Labjac fork. */
    private static final int OUT_OF_BOUNDS_GRACE_SECONDS = 20;
    /** Marks {@link #seaLevelOverride} as unset, leaving each dimension its own sea level. */
    private static final int NO_SEA_LEVEL_OVERRIDE = Integer.MIN_VALUE;
    private static final int DEFAULT_INTERMISSION_PHASE_TICKS = 200;
    private static final int DEFAULT_AUTO_BALANCE_INTERVAL_TICKS = 400;
    private static final int AUTO_BALANCE_WARNING_TICKS = 200;
    /** Delay between a Teams respawn and the automatic reload of the gun in the first hotbar slot. */
    private static final int RESPAWN_RELOAD_DELAY_TICKS = 5;
    /** Default seconds a player taking the field in a round cannot be hurt, unless they attack first. */
    public static final int DEFAULT_SPAWN_PROTECTION_SECONDS = 3;
    /** Upper bound of {@link #spawnProtectionSeconds}, so a typo cannot make a whole round invulnerable. */
    public static final int MAX_SPAWN_PROTECTION_SECONDS = 60;
    /** The longest a ground blood splatter may be kept, in seconds. */
    public static final int MAX_BLOOD_LIFE_SECONDS = 3600;
    public static final String DEFAULT_MOTD = "Welcome to the Teams server";

    public enum EnumWeaponDrop
    {
        NONE, DROPS, SMART_DROPS
    }

    /**
     * The stage the break between rounds is in.
     *
     * <p>
     * They run in order: the scoreboard, then the rank and reward screen where a loadout
     * pool is in play, then voting where it is enabled. Each stage has its own duration and
     * any of them can be turned off by setting that duration to zero.
     * </p>
     */
    public enum IntermissionPhase
    {
        NONE, SCORES, RANK_UPDATE, VOTING
    }

    private static TeamsManager instance;

    @Getter
    private RoundRules roundRuleDefaults = new RoundRules();
    /** Why the last {@link #startRound} refused under the era windows, for the command that asked; {@code null} otherwise. */
    @Nullable
    private String lastStartProblem;
    @Getter
    private final RoundRuleRuntime roundRuleRuntime = new RoundRuleRuntime(this);
    private final ScoreboardTeamBridge scoreboardTeams = new ScoreboardTeamBridge();
    @Getter
    private final TeamsVehicleDeployment vehicleDeployment = new TeamsVehicleDeployment(this);

    @Getter
    private boolean explosionsBreakBlocks = true;
    /** Global hit-zone multipliers, including outside Teams rounds. */
    @Getter @Setter
    private boolean bodyPartDamageModifiers = true;
    /** Global maximum-health overrides in hit points; zero preserves each entity's own maximum. */
    @Getter
    private int playerHealth;
    @Getter
    private int botHealth;
    @Getter @Setter
    private boolean canBreakGlass = true;
    @Getter @Setter
    private boolean restoreBlocks;
    @Getter @Setter
    private boolean canBreakGuns = false;
    @Getter @Setter
    private boolean canBreakAAGuns = true;
    @Getter @Setter
    private boolean driveablesBreakBlocks = true;
    @Getter @Setter
    private boolean bombsEnabled = true;
    @Getter @Setter
    private boolean shellsEnabled = true;
    @Getter @Setter
    private boolean bulletsEnabled = true;
    @Getter
    private boolean forceAdventureMode = true;
    @Getter @Setter
    private boolean armourDrops = true;
    @Getter @Setter
    private boolean keepBrokenArmor = true;
    private boolean vehiclesNeedFuel = true;
    @Getter
    private boolean vehiclesCanZoom;
    @Getter @Setter
    private boolean overrideHunger = true;
    @Getter @Setter
    private boolean regeneration = true;
    @Getter
    private int playerRegenSeconds = 5;
    @Getter
    private int botRegenSeconds = 5;
    /** Seconds a player who takes the field cannot be hurt, ending early when they attack; 0 turns it off. */
    @Getter
    private int spawnProtectionSeconds = DEFAULT_SPAWN_PROTECTION_SECONDS;
    @Getter @Setter
    private boolean survivalCanBreakVehicles = true;
    @Getter @Setter
    private boolean survivalCanPlaceVehicles = true;
    @Getter @Setter
    private EnumWeaponDrop weaponDrops = EnumWeaponDrop.DROPS;
    @Getter @Setter
    private int mgLife;
    @Getter @Setter
    private int planeLife;
    @Getter @Setter
    private int vehicleLife;
    @Getter @Setter
    private int mechaLife;
    @Getter @Setter
    private int aaLife;
    @Getter
    private boolean voting;
    @Getter @Setter
    private boolean roundsGenerator;
    @Getter
    private String currentLoadoutPoolId = "";
    @Getter
    private float experienceMultiplier = 1F;
    /** Labjac "pacifism" rule: while on, nobody can fire a weapon or throw a grenade and driveables stand still. */
    @Getter
    private boolean pacifism;
    /** Labjac "movie prop" rule: driveables run at full throttle on their own and need no fuel, for filming. */
    @Getter
    private boolean movieProp;
    /** Allows temporary blood splatters for players and entities that opt in, including NPC soldiers. */
    @Getter
    private boolean bloodEffects = true;
    /** Labjac bleeding: bullet wounds cost players blood until they are treated. Off by default. */
    @Getter
    private boolean bleeding;
    /** Whether the bodies of fallen bots stay after their death animation instead of vanishing. Off by default. */
    @Getter @Setter
    private boolean corpses;
    /** Seconds a corpse stays when {@link #corpses} is on; 0 keeps it until the round ends. */
    @Getter
    private int corpseLife;
    /** Seconds ground blood splatters stay on every client; 0 leaves it to each client's own setting. */
    @Getter
    private int bloodLife;
    /**
     * Whether allied teams come back at each other's bases. A team without a base of its own on the
     * map does so whatever this says.
     */
    @Getter @Setter
    private boolean alliedSpawnSharing = true;
    private int seaLevelOverride = NO_SEA_LEVEL_OVERRIDE;

    @Nullable
    private MinecraftServer server;
    @Nullable
    private TeamsSavedData savedData;
    /** The state before any world was loaded, which every world without a state of its own starts from. */
    @Nullable
    private CompoundTag initialRuntime;
    private final Map<UUID, ITeamBase> liveBases = new HashMap<>();
    private final Map<UUID, Integer> outOfBoundsSeconds = new HashMap<>();
    private Map<UUID, PlayerClassSkin> lastSyncedPlayerClassSkins = Map.of();
    private final Map<UUID, ITeamObject> liveObjects = new HashMap<>();
    private final Map<String, Integer> teamScores = new LinkedHashMap<>();
    @Getter
    private final RandomSource random = RandomSource.create();
    @Getter
    private boolean enabled = true;
    @Getter
    private boolean roundRunning;
    @Nullable
    private UUID currentRoundId;
    /** Identifies this playing of the round; a round of the rotation gets a new one every time it starts. */
    @Getter @Nullable
    private UUID roundInstanceId;
    /** Short name of the team that won the round that last ended, or blank for a draw. */
    @Getter
    private String lastWinnerId = "";
    /** Whether a round has ended and not been replaced yet, so that a blank winner means a draw. */
    @Getter
    private boolean lastRoundDecided;
    private int rotationIndex = -1;
    /** Round an operator picked to come next with {@code /teams admin setnext}; played once, then forgotten. */
    @Nullable
    private UUID queuedRoundId;
    @Getter
    private int roundTimeLeftTicks;
    @Getter
    private int roundElapsedTicks;
    @Getter
    private int intermissionTicks;
    @Getter
    private int scoreDisplayTimeTicks = DEFAULT_INTERMISSION_PHASE_TICKS;
    @Getter
    private int rankUpdateTimeTicks = DEFAULT_INTERMISSION_PHASE_TICKS;
    @Getter
    private int votingTimeTicks = DEFAULT_INTERMISSION_PHASE_TICKS;
    @Getter
    private int autoBalanceIntervalTicks = DEFAULT_AUTO_BALANCE_INTERVAL_TICKS;
    @Getter
    private IntermissionPhase intermissionPhase = IntermissionPhase.NONE;
    /** Greeting shown to players on the loadout landing page. */
    @Getter
    private String motd = DEFAULT_MOTD;
    private final List<UUID> voteOptionIds = new ArrayList<>();
    /** The API view of the playing in progress, made when first asked for. */
    @Nullable
    private TeamsLiveRound liveRound;
    /** Scoreboard rows addons show beside each team's players in the running round, by team short name. */
    private final Map<String, List<TeamsScoreEntry>> addonScoreEntries = new HashMap<>();

    // The manager registers itself as the server-wide instance when it is created.
    @SuppressWarnings("java:S3010")
    public TeamsManager()
    {
        instance = this;
        com.flansmodultimate.common.teams.GameType.bootstrap();
    }

    public static TeamsManager getInstance()
    {
        if (instance == null)
            instance = new TeamsManager();
        return instance;
    }

    public void attachServer(MinecraftServer server)
    {
        if (this.server == server && savedData != null)
            return;

        this.server = server;
        savedData = SavedDataPlatform.computeIfAbsent(server.overworld(), TeamsSavedData.ID, TeamsSavedData::new, TeamsSavedData::load);
        loadRuntime(savedData.runtime);
        if (roundRunning)
            updateActiveChunkTickets(true);
    }

    public void detachServer()
    {
        vehicleDeployment.clear();
        saveRuntime();
        liveBases.clear();
        liveObjects.clear();
        roundRuleRuntime.clear();
        scoreboardTeams.clear();
        server = null;
        savedData = null;
    }

    public MinecraftServer getServer()
    {
        if (server == null)
            throw new IllegalStateException("TeamsManager is not attached to a server");
        return server;
    }

    /** Whether a server is attached and this is its thread, the only place the API may use the manager. */
    public boolean isServerThread()
    {
        return server != null && savedData != null && server.isSameThread();
    }

    /** The API view of the playing in progress, or empty when no round runs. */
    public Optional<TeamsLiveRound> getLiveRound()
    {
        TeamsRound round = getCurrentRound().orElse(null);
        TeamsMap map = round == null ? null : getMap(round.getMapId()).orElse(null);
        if (!roundRunning || round == null || map == null || roundInstanceId == null)
            return Optional.empty();
        if (liveRound == null || !liveRound.getInstanceId().equals(roundInstanceId) || liveRound.getRound() != round)
            liveRound = new TeamsLiveRound(this, round, roundInstanceId, map.getDimension());
        return Optional.of(liveRound);
    }

    /** Tells the addons that the playing in progress is over, before the manager moves on from it. */
    private void announceRoundEnded(@Nullable Team winner)
    {
        TeamsLiveRound ended = getLiveRound().orElse(null);
        if (ended == null)
            return;
        ended.markEnded();
        TeamsListeners.roundEnded(ended, winner);
    }

    /** Sets the scoreboard rows an addon shows beside a team's players in the running round. */
    public boolean setScoreboardEntries(Team team, List<TeamsScoreEntry> entries)
    {
        if (!roundRunning || getRoundTeamIndex(team) < 0)
            return false;
        if (entries.isEmpty())
            addonScoreEntries.remove(team.getShortName());
        else
            addonScoreEntries.put(team.getShortName(), List.copyOf(entries));
        return true;
    }

    /** The scoreboard rows addons show beside a team's players. */
    public List<TeamsScoreEntry> getScoreboardEntries(Team team)
    {
        return addonScoreEntries.getOrDefault(team.getShortName(), List.of());
    }

    /** Saves an addon's data with a round of the rotation. */
    public boolean setRoundExtensionData(ITeamsRound round, ResourceLocation key, CompoundTag data)
    {
        if (savedData == null || !(round instanceof TeamsRound internal) || !savedData.rounds.contains(internal))
            return false;
        internal.setExtensionData(key, data);
        markDirty();
        return true;
    }

    public List<TeamsRound> getVoteOptions()
    {
        if (savedData == null)
            return List.of();
        return voteOptionIds.stream().map(id -> savedData.rounds.stream().filter(round -> round.getId().equals(id)).findFirst().orElse(null)).filter(java.util.Objects::nonNull).toList();
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
        if (!enabled)
            stopRound();
        saveRuntime();
    }

    public void setVoting(boolean voting)
    {
        this.voting = voting;
        saveRuntime();
    }

    public void setScoreDisplayTimeSeconds(int seconds)
    {
        scoreDisplayTimeTicks = secondsToTicks(seconds);
        saveRuntime();
    }

    public void setRankUpdateTimeSeconds(int seconds)
    {
        rankUpdateTimeTicks = secondsToTicks(seconds);
        saveRuntime();
    }

    public void setVotingTimeSeconds(int seconds)
    {
        votingTimeTicks = secondsToTicks(seconds);
        saveRuntime();
    }

    /** Sets the greeting; a blank value restores the default rather than clearing it. */
    public void setMotd(@Nullable String value)
    {
        motd = value == null || value.isBlank() ? DEFAULT_MOTD : value.strip();
        saveRuntime();
        if (server == null)
            return;
        server.getPlayerList().getPlayers().forEach(player -> syncLoadouts(player, PacketLoadoutState.OpenScreen.NONE, 0, ""));
    }

    public void setAutoBalanceIntervalSeconds(int seconds)
    {
        autoBalanceIntervalTicks = secondsToTicks(seconds);
        saveRuntime();
    }

    private static int secondsToTicks(int seconds)
    {
        return Math.multiplyExact(seconds, 20);
    }

    public void setExplosionsBreakBlocks(boolean explosionsBreakBlocks)
    {
        this.explosionsBreakBlocks = explosionsBreakBlocks;
        saveRuntime();
    }

    public void setSpawnProtectionSeconds(int seconds)
    {
        spawnProtectionSeconds = Mth.clamp(seconds, 0, MAX_SPAWN_PROTECTION_SECONDS);
    }

    public void setForceAdventureMode(boolean forceAdventureMode)
    {
        this.forceAdventureMode = forceAdventureMode;
        saveRuntime();
    }

    public void setVehiclesNeedFuel(boolean vehiclesNeedFuel)
    {
        this.vehiclesNeedFuel = vehiclesNeedFuel;
        saveRuntime();
    }

    /** Movie prop mode lifts the fuel requirement along with driving the vehicles. */
    public boolean isVehiclesNeedFuel()
    {
        return vehiclesNeedFuel && !movieProp;
    }

    /** The fuel rule as it is set, before movie prop mode lifts it. */
    public boolean isVehiclesNeedFuelSetting()
    {
        return vehiclesNeedFuel;
    }

    public void setPacifism(boolean pacifism)
    {
        this.pacifism = pacifism;
        saveRuntime();
    }

    public void setBloodEffects(boolean bloodEffects)
    {
        this.bloodEffects = bloodEffects;
        saveRuntime();
    }

    public void setBleeding(boolean bleeding)
    {
        this.bleeding = bleeding;
        saveRuntime();
    }

    public void setCorpseLife(int seconds)
    {
        corpseLife = Math.max(0, seconds);
    }

    public void setBloodLife(int seconds)
    {
        bloodLife = Mth.clamp(seconds, 0, MAX_BLOOD_LIFE_SECONDS);
    }

    public void setMovieProp(boolean movieProp)
    {
        this.movieProp = movieProp;
        saveRuntime();
    }

    /** Overrides the sea level depth charges measure their depth from; null restores that of each dimension. */
    public void setSeaLevelOverride(@Nullable Integer seaLevel)
    {
        seaLevelOverride = seaLevel == null ? NO_SEA_LEVEL_OVERRIDE : seaLevel;
        saveRuntime();
    }

    /** The sea level an operator set with {@code /teams seaLevel}, or empty when each dimension keeps its own. */
    public OptionalInt getSeaLevelOverride()
    {
        return seaLevelOverride == NO_SEA_LEVEL_OVERRIDE ? OptionalInt.empty() : OptionalInt.of(seaLevelOverride);
    }

    /** The sea level of a dimension, unless an operator set one with {@code /teams seaLevel}. */
    public int getSeaLevel(Level level)
    {
        return seaLevelOverride == NO_SEA_LEVEL_OVERRIDE ? level.getSeaLevel() : seaLevelOverride;
    }

    public void setVehiclesCanZoom(boolean vehiclesCanZoom)
    {
        this.vehiclesCanZoom = vehiclesCanZoom;
        saveRuntime();
        syncAll(PacketTeamsState.OpenScreen.NONE);
    }

    public Optional<TeamsRound> getCurrentRound()
    {
        if (savedData == null || currentRoundId == null)
            return Optional.empty();
        return savedData.rounds.stream().filter(round -> currentRoundId.equals(round.getId())).findFirst();
    }

    /** @return whether armor that runs out of durability now stays worn, which the {@code keepBrokenArmor} rule asks only of a Teams round */
    public boolean keepsBrokenArmor()
    {
        return keepBrokenArmor && enabled && getCurrentRound().isPresent();
    }

    public Optional<com.flansmodultimate.common.teams.GameType> getCurrentGameType()
    {
        return getCurrentRound().map(TeamsRound::getGametype);
    }

    public Optional<LoadoutPool> getCurrentLoadoutPool()
    {
        return Optional.ofNullable(LoadoutPool.get(currentLoadoutPoolId));
    }

    public boolean setCurrentLoadoutPool(@Nullable String id)
    {
        if (id == null || id.isBlank() || "none".equalsIgnoreCase(id))
        {
            currentLoadoutPoolId = "";
            saveRuntime();
            return true;
        }
        LoadoutPool pool = LoadoutPool.get(id);
        if (pool == null)
            return false;
        currentLoadoutPoolId = pool.getShortName();
        saveRuntime();
        return true;
    }

    public void setExperienceMultiplier(float multiplier)
    {
        experienceMultiplier = Math.max(0F, Math.min(100F, multiplier));
        saveRuntime();
    }

    public Collection<TeamsMap> getMaps()
    {
        return savedData == null ? List.of() : java.util.Collections.unmodifiableCollection(savedData.maps.values());
    }

    public List<TeamsRound> getRounds()
    {
        return savedData == null ? List.of() : java.util.Collections.unmodifiableList(savedData.rounds);
    }

    public Optional<TeamsMap> getMap(String id)
    {
        return savedData == null || id == null ? Optional.empty() : Optional.ofNullable(savedData.maps.get(id.toLowerCase(java.util.Locale.ROOT)));
    }

    public TeamsMap addMap(String id, String name, ServerLevel level)
    {
        return addMap(id, name, level, null);
    }

    /** Adds a map, optionally with the playing area its players have to stay inside. */
    public TeamsMap addMap(String id, String name, ServerLevel level, @Nullable TeamsMap.Bounds bounds)
    {
        ensureData();
        TeamsMap map = new TeamsMap(id, name, level.dimension());
        map.setBounds(bounds);

        if (savedData != null && savedData.maps.putIfAbsent(map.getShortName(), map) != null)
            throw new IllegalArgumentException("A map named '" + map.getShortName() + "' already exists");

        markDirty();
        return map;
    }

    public boolean renameMap(String id, String name)
    {
        Optional<TeamsMap> map = getMap(id);
        map.ifPresent(found -> found.setName(name));
        return afterMapChange(map.isPresent());
    }

    /** Sets or, with null, removes the playing area of a map. */
    public boolean setMapBounds(String id, @Nullable TeamsMap.Bounds bounds)
    {
        Optional<TeamsMap> map = getMap(id);
        map.ifPresent(found -> found.setBounds(bounds));
        return afterMapChange(map.isPresent());
    }

    /** Sets the deployment image of a map by resource name. Fails for an unknown map or an unsafe name. */
    public boolean setMapImage(String id, @Nullable String image)
    {
        return afterMapChange(getMap(id).map(map -> map.setDeployImage(image)).orElse(false));
    }

    public void setPlayerRegenSeconds(int seconds)
    {
        playerRegenSeconds = Math.max(0, seconds);
    }

    public void setBotRegenSeconds(int seconds)
    {
        botRegenSeconds = Math.max(0, seconds);
    }

    public void setPlayerHealth(int health)
    {
        playerHealth = Mth.clamp(health, 0, MAX_HEALTH_OVERRIDE);
    }

    public void setBotHealth(int health)
    {
        botHealth = Mth.clamp(health, 0, MAX_HEALTH_OVERRIDE);
    }

    /**
     * Stores the deployment layout an operator arranged for a map.
     *
     * @return whether the map exists
     */
    public boolean saveDeployLayout(String mapId, Collection<DeployLayoutEntry> entries, TeamsMap.ImageCrop crop)
    {
        Optional<TeamsMap> map = getMap(mapId);
        map.ifPresent(found ->
        {
            found.replaceDeployLayout(entries);
            found.setDeployImageCrop(crop.minU(), crop.minV(), crop.maxU(), crop.maxV());
        });
        return afterMapChange(map.isPresent());
    }

    private boolean afterMapChange(boolean changed)
    {
        if (changed)
        {
            markDirty();
            syncAll(PacketTeamsState.OpenScreen.NONE);
        }
        return changed;
    }

    public boolean removeMap(String id)
    {
        ensureData();
        String normalizedId = id.toLowerCase(java.util.Locale.ROOT);
        if (getCurrentRound().map(round -> round.getMapId().equals(normalizedId)).orElse(false))
            stopRound();

        TeamsMap removed = Objects.requireNonNull(savedData).maps.remove(normalizedId);
        if (removed == null)
            return false;

        // The rotation goes on after the last round it kept up to the one last started, as when a round is removed.
        Predicate<TeamsRound> onMap = round -> round.getMapId().equals(removed.getShortName());
        int keptBefore = 0;
        for (int i = 0; i <= Math.min(rotationIndex, savedData.rounds.size() - 1); i++)
            if (!onMap.test(savedData.rounds.get(i)))
                keptBefore++;
        savedData.rounds.removeIf(onMap);
        rotationIndex = keptBefore - 1;
        markDirty();
        return true;
    }

    /**
     * Adds a round to the rotation.
     *
     * @param sides
     *            the side of each team, parallel to {@code teamIds}; teams given the same number are allied.
     *            Empty for a round without alliances.
     */
    public TeamsRound addRound(String mapId, String gameTypeId, List<String> teamIds, List<Integer> sides, int minutes, int scoreLimit)
    {
        ensureData();
        TeamsMap map = getMap(mapId).orElseThrow(() -> new IllegalArgumentException("Unknown map: " + mapId));
        com.flansmodultimate.common.teams.GameType type = Optional.ofNullable(com.flansmodultimate.common.teams.GameType.get(gameTypeId))
            .orElseThrow(() -> new IllegalArgumentException("Unknown game type: " + gameTypeId));

        String refusal = describeLineupRefusal(type, teamIds, sides);
        if (refusal != null)
            throw new IllegalArgumentException(refusal);

        TeamsRound round = new TeamsRound(map.getShortName(), type.getId(), teamIds, sides, minutes, scoreLimit);
        Objects.requireNonNull(savedData).rounds.add(round);
        markDirty();

        return round;
    }

    /**
     * Changes a round of the rotation: the map it is played on, its game type and its teams, keeping the round itself,
     * which is to say its id, and with it its rules, its place in the rotation and its history. The round being played
     * is refused, so that a round cannot change under the players fighting it.
     *
     * @param sides
     *            the side of each team, parallel to {@code teamIds}; teams given the same number are allied. Empty for
     *            a round without alliances.
     * @return why the round cannot be played so, or null once it is changed
     */
    @Nullable
    public String setRound(int index, String mapId, String gameTypeId, List<String> teamIds, List<Integer> sides)
    {
        ensureData();
        List<TeamsRound> rounds = Objects.requireNonNull(savedData).rounds;
        if (index < 0 || index >= rounds.size())
            return "Invalid round index";
        TeamsRound round = rounds.get(index);
        if (round.getId().equals(currentRoundId))
            return "The round being played cannot be changed; stop it or start another round first";
        TeamsMap map = getMap(mapId).orElse(null);
        if (map == null)
            return "Unknown map: " + mapId;
        com.flansmodultimate.common.teams.GameType type = com.flansmodultimate.common.teams.GameType.get(gameTypeId);
        if (type == null)
            return "Unknown game type: " + gameTypeId;
        String refusal = describeLineupRefusal(type, teamIds, sides);
        if (refusal != null)
            return refusal;
        round.setDefinition(map.getShortName(), type.getId(), teamIds, sides);
        markDirty();
        syncAll(PacketTeamsState.OpenScreen.NONE);
        return null;
    }

    /**
     * Why these teams cannot play a game type, or null when they can: an unknown or repeated team, a side missing from
     * a team, or more or fewer teams or sides than the game type takes. A team listed twice could end up fighting
     * itself, or on two sides at once.
     */
    @Nullable
    private static String describeLineupRefusal(com.flansmodultimate.common.teams.GameType type, List<String> teamIds, List<Integer> sides)
    {
        if (!sides.isEmpty() && sides.size() != teamIds.size())
            return "Every team needs a side";

        Set<String> seen = new HashSet<>();
        for (String teamId : teamIds)
        {
            Team team = Team.getTeam(teamId);
            if (team == null || team == Team.SPECTATORS)
                return "Unknown team: " + teamId;
            if (!seen.add(team.getShortName()))
                return "Team listed twice: " + teamId;
        }

        int sideCount = (int) TeamsRound.normaliseSides(sides, teamIds.size()).stream().distinct().count();
        String refusal = type.getTeamLimits().describeRefusal(teamIds.size(), sideCount);
        return refusal == null ? null : type.getName() + " " + refusal;
    }

    /**
     * Makes a Domination or Conquest round of the rotation one of attackers against defenders, or one every side captures
     * in again.
     *
     * @param side
     *            the attacking side by its position in round order, from 0, or -1 for none
     * @return why the round cannot be played so, or null once it is set
     */
    @Nullable
    public String setRoundAttackingSide(int index, int side)
    {
        ensureData();
        List<TeamsRound> rounds = Objects.requireNonNull(savedData).rounds;
        if (index < 0 || index >= rounds.size())
            return "Invalid round index";
        TeamsRound round = rounds.get(index);
        if (side >= 0 && !round.canBeAttack())
            return "Only Domination and Conquest rounds can be played attacker against defender";
        if (side >= round.getSideCount())
            return "The round has " + round.getSideCount() + " sides";
        round.setAttackingSide(side);
        markDirty();
        return null;
    }

    public boolean removeRound(int index)
    {
        ensureData();
        if (index < 0 || index >= Objects.requireNonNull(savedData).rounds.size())
            return false;
        TeamsRound removed = Objects.requireNonNull(savedData).rounds.remove(index);
        if (removed.getId().equals(currentRoundId))
            stopRound();
        // The rotation goes on from where it was: the rounds after the removed one moved up a place, and the round that
        // took the place of a removed round last started is the one to play next.
        if (index <= rotationIndex)
            rotationIndex--;
        rotationIndex = Math.min(rotationIndex, savedData.rounds.size() - 1);
        markDirty();
        return true;
    }

    /**
     * Moves a round of the rotation to another place in it. The rotation goes on from the round last started wherever
     * that round now stands, and a queued round stays queued.
     *
     * @return whether both places are in the rotation
     */
    public boolean moveRound(int from, int to)
    {
        ensureData();
        List<TeamsRound> rounds = Objects.requireNonNull(savedData).rounds;
        if (from < 0 || from >= rounds.size() || to < 0 || to >= rounds.size())
            return false;
        TeamsRound last = rotationIndex >= 0 && rotationIndex < rounds.size() ? rounds.get(rotationIndex) : null;
        rounds.add(to, rounds.remove(from));
        if (last != null)
            rotationIndex = rounds.indexOf(last);
        markDirty();
        return true;
    }

    /** Changes a saved override or server default. A running match keeps the snapshot it started with. */
    public boolean setRoundRule(int index, RoundRule rule, @Nullable String value)
    {
        if (index < -1 || index >= getRounds().size())
            return false;
        RoundRules target = index < 0 ? roundRuleDefaults : getRounds().get(index).getRules();
        if (value == null)
            target.inherit(rule);
        else
            target.set(rule, value);
        saveRuntime();
        return true;
    }

    /**
     * Changes the length and score limit of a round of the rotation. A round being played takes the new score limit at
     * once and keeps its clock; the new length counts from the next time it starts.
     *
     * @return whether the round is in the rotation
     */
    public boolean setRoundLimits(int index, int minutes, int scoreLimit)
    {
        ensureData();
        List<TeamsRound> rounds = Objects.requireNonNull(savedData).rounds;
        if (index < 0 || index >= rounds.size() || minutes < 1 || scoreLimit < 1)
            return false;
        TeamsRound round = rounds.get(index);
        round.setTimeLimitMinutes(minutes);
        round.setScoreLimit(scoreLimit);
        markDirty();
        if (round.getId().equals(currentRoundId))
            syncAll(PacketTeamsState.OpenScreen.NONE);
        return true;
    }

    /** Number of rounds the generator keeps queued up, as in 1.7.10. */
    private static final int GENERATED_ROUND_TARGET = 4;

    /**
     * Tops the rotation back up to {@link #GENERATED_ROUND_TARGET} rounds by
     * picking random maps, game types and teams. Only teams declaring
     * {@code AllowedForRoundsGenerator True} and game types that opt in are
     * eligible. Does nothing unless the generator is switched on.
     */
    private void generateRounds()
    {
        ensureData();
        if (!roundsGenerator || Objects.requireNonNull(savedData).rounds.size() >= GENERATED_ROUND_TARGET)
            return;

        List<Team> allowedTeams = Team.values().stream().filter(Team::isAllowedForRoundsGenerator).filter(team -> team != Team.SPECTATORS).toList();
        List<com.flansmodultimate.common.teams.GameType> allowedGameTypes = com.flansmodultimate.common.teams.GameType.values().stream()
            .filter(com.flansmodultimate.common.teams.GameType::isAllowedForRoundsGenerator).toList();
        List<TeamsMap> maps = List.copyOf(getMaps());
        if (allowedTeams.isEmpty() || allowedGameTypes.isEmpty() || maps.isEmpty())
            return;

        int missing = GENERATED_ROUND_TARGET - savedData.rounds.size();
        for (int i = 0; i < missing; i++)
        {
            TeamsMap map = maps.get(random.nextInt(maps.size()));
            // A game type is left out when it needs more distinct teams than the generator may use.
            List<com.flansmodultimate.common.teams.GameType> playable = allowedGameTypes.stream().filter(type -> type.isPlayableOn(map) && type.getTeamLimits().minTeams() <= allowedTeams.size())
                .toList();
            if (playable.isEmpty())
                continue;
            com.flansmodultimate.common.teams.GameType gameType = playable.get(random.nextInt(playable.size()));
            // Generated rounds stay at the fewest teams the game type takes, each on its own side.
            int teamCount = gameType.getTeamLimits().minTeams();
            List<Team> candidates = new ArrayList<>(allowedTeams);
            List<String> teamIds = new ArrayList<>();
            for (int team = 0; team < teamCount; team++)
                teamIds.add(candidates.remove(random.nextInt(candidates.size())).getShortName());

            addRound(map.getShortName(), gameType.getId(), teamIds, List.of(), 10 + random.nextInt(10), defaultScoreLimit(gameType));
        }
    }

    /** The score limit a round of a game type gets when it is not given one, as the rounds generator gives it. */
    public static int defaultScoreLimit(com.flansmodultimate.common.teams.GameType gameType)
    {
        // Tickets in the objective modes: reinforcements for the attackers of an Assault, score to reach otherwise.
        if (gameType.getObjectiveMode() != ObjectiveMode.NONE)
            return gameType.getObjectiveMode() == ObjectiveMode.ASSAULT ? 100 : 60;
        if (gameType instanceof GameTypeCTF)
            return 5;
        if (gameType instanceof GameTypeTDM)
            return 30;
        if (gameType instanceof GameTypeDM)
            return 20;
        return 10;
    }

    public boolean startRound(int index)
    {
        return startRound(index, false);
    }

    /**
     * Starts the round at {@code index}. Unless forced, a round one of whose teams has no class to play under the era
     * windows is refused, and {@link #getLastStartProblem} says why.
     */
    public boolean startRound(int index, boolean force)
    {
        lastStartProblem = null;
        ensureData();
        generateRounds();
        if (!enabled || index < 0 || index >= Objects.requireNonNull(savedData).rounds.size())
            return false;
        TeamsRound next = Objects.requireNonNull(savedData).rounds.get(index);
        if (next.getGametype() == null || getMap(next.getMapId()).isEmpty())
            return false;
        if (!force)
        {
            lastStartProblem = TeamsEraScope.startProblem(this, next, roundRuleDefaults).orElse(null);
            if (lastStartProblem != null)
            {
                FlansLog.log.warn("Round {} was not started: {}", index, lastStartProblem);
                return false;
            }
        }

        announceRoundEnded(null);
        getCurrentGameType().ifPresent(type -> type.roundEnded(this));
        restoreRoundBlocks();
        restoreRoundEntities();
        updateActiveChunkTickets(false);
        liveBases.values().forEach(ITeamBase::roundCleanup);
        getCurrentGameType().ifPresent(type -> type.roundCleanup(this));
        // The wrecks of the round that was played last do not carry over into this one.
        clearMapWrecks();
        clearRoundDevices();
        rotationIndex = index;
        currentRoundId = next.getId();
        roundInstanceId = UUID.randomUUID();
        vehicleDeployment.clear();
        lastWinnerId = "";
        lastRoundDecided = false;
        outOfBoundsSeconds.clear();
        roundTimeLeftTicks = next.getTimeLimitTicks();
        roundElapsedTicks = 0;
        intermissionTicks = 0;
        intermissionPhase = IntermissionPhase.NONE;
        roundRunning = true;
        voteOptionIds.clear();
        resetScores();
        addonScoreEntries.clear();
        savedData.rounds.forEach(round ->
        {
            if (round == next)
                round.markPlayed();
            else
                round.markSkipped();
        });
        liveBases.values().stream().filter(this::isBaseInCurrentMap).forEach(ITeamBase::startRound);
        roundRuleRuntime.start(next, roundRuleDefaults);
        updateActiveChunkTickets(true);
        captureRoundEntities();

        for (ServerPlayer player : getServer().getPlayerList().getPlayers())
        {
            PlayerData data = PlayerData.getInstance(player);
            data.setScore(0);
            data.setKills(0);
            data.setDeaths(0);
            data.setZombieScore(0);
            data.setVote(0);
            Team selected = data.getNewTeam();
            if (getRoundTeamIndex(selected) < 0 && selected != Team.SPECTATORS)
                selectTeam(player, Team.SPECTATORS, true);
            respawnPlayer(player, false);
        }
        forgetAbsentSelections(savedData.getStats(), getServer().getPlayerList().getPlayers().stream().map(ServerPlayer::getUUID).collect(Collectors.toSet()));
        next.getGametype().roundStarted(this);
        getLiveRound().ifPresent(TeamsListeners::roundStarted);
        broadcast(Component.literal("Starting " + next.getGametype().getName() + " on " + getMap(next.getMapId()).orElseThrow().getName()));
        saveRuntime();
        getServer().getPlayerList().getPlayers().forEach(player ->
        {
            // The break's own screens belong to the break: take down anything still showing
            // results before the new round's team selection goes up.
            syncLoadouts(player, PacketLoadoutState.OpenScreen.CLOSE, 0, "");
            syncPlayer(player, getPlayerTeam(player) == null || getPlayerTeam(player) == Team.SPECTATORS ? PacketTeamsState.OpenScreen.TEAM_SELECT : PacketTeamsState.OpenScreen.CLOSE);
        });
        // The round's era window now covers its participants.
        EraRestrictions.restrictionsChanged(getServer());
        return true;
    }

    /**
     * Makes everyone who is away choose their team again when they come back. Only those present are placed for the new
     * round, so a player returning on the team saved for them would stand where they left, on another map perhaps, with
     * the kit of a round that is over.
     */
    static void forgetAbsentSelections(Collection<PlayerStats> stats, Set<UUID> present)
    {
        for (PlayerStats absent : stats)
        {
            if (!present.contains(absent.getPlayerId()))
                absent.setSelection("", "");
        }
    }

    @Nullable
    public String getLastStartProblem()
    {
        return lastStartProblem;
    }

    public boolean startNextRound()
    {
        ensureData();
        generateRounds();
        if (Objects.requireNonNull(savedData).rounds.isEmpty())
            return false;
        int queued = queuedRoundIndex();
        queuedRoundId = null;
        int size = savedData.rounds.size();
        int first = queued >= 0 ? queued : (rotationIndex + 1) % size;
        // A round the era windows leave a team without a class is skipped rather than stalling the rotation.
        for (int offset = 0; offset < size; offset++)
        {
            if (startRound((first + offset) % size))
                return true;
            if (lastStartProblem == null)
                return false;
        }
        return false;
    }

    /**
     * Makes the round at {@code index} the next one played, whether the current round ends on its own,
     * an operator skips to the next one, or a vote would otherwise have picked another.
     */
    public boolean queueNextRound(int index)
    {
        ensureData();
        if (index < 0 || index >= Objects.requireNonNull(savedData).rounds.size())
            return false;
        queuedRoundId = savedData.rounds.get(index).getId();
        saveRuntime();
        return true;
    }

    /** The rotation index of the queued round, or -1 when none is queued or it no longer exists. */
    public int queuedRoundIndex()
    {
        if (queuedRoundId == null || savedData == null)
            return -1;
        for (int i = 0; i < savedData.rounds.size(); i++)
            if (savedData.rounds.get(i).getId().equals(queuedRoundId))
                return i;
        return -1;
    }

    /**
     * The rotation index of the round {@link #startNextRound} would start: the queued round, otherwise the one after the
     * round last started. A vote at the end of a round may still pick another. -1 for an empty rotation.
     */
    public int nextRoundIndex()
    {
        int queued = queuedRoundIndex();
        if (queued >= 0)
            return queued;
        List<TeamsRound> rounds = getRounds();
        return rounds.isEmpty() ? -1 : (rotationIndex + 1) % rounds.size();
    }

    /** Changes the score limit of the round being played, as the legacy {@code scorelimit} game type variable did. */
    public boolean setCurrentScoreLimit(int scoreLimit)
    {
        Optional<TeamsRound> round = getCurrentRound();
        if (round.isEmpty() || scoreLimit < 1)
            return false;
        round.get().setScoreLimit(scoreLimit);
        markDirty();
        syncAll(PacketTeamsState.OpenScreen.NONE);
        return true;
    }

    /** Persists the Teams rules after a caller changed some of them through their setters. */
    public void saveSettings()
    {
        saveRuntime();
        syncAll(PacketTeamsState.OpenScreen.NONE);
    }

    /** Lag compensation, configured in the common config so the legacy BltSS settings survive restarts. */
    public int getBulletSnapshotMin()
    {
        return ModCommonConfig.bulletSnapshotMin();
    }

    public int getBulletSnapshotDivisor()
    {
        return ModCommonConfig.bulletSnapshotDivisor();
    }

    /** Records the first state of a position, including secondary changes such as fire. */
    public void recordRoundBlock(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState replacement)
    {
        if (server != level.getServer() || savedData == null || !restoreBlocks || (!roundRunning && intermissionPhase == IntermissionPhase.NONE))
            return;
        TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
        if (map == null || !map.getDimension().equals(level.dimension()) || map.getBounds() != null && !map.getBounds().contains(new Vec3(pos.getX(), pos.getY(), pos.getZ())))
            return;
        savedData.blockJournal.capture(level, pos, replacement);
        savedData.setDirty();
    }

    private void restoreRoundBlocks()
    {
        if (savedData != null && server != null)
        {
            savedData.blockJournal.restore(server);
            savedData.setDirty();
        }
    }

    /** Ends Teams play: players leave their team and class, which also gives them their own skin back. */
    public void stopRound()
    {
        stopRound(true);
    }

    /** Replays from the next round with everyone keeping their team and class, unless no round can start. */
    public boolean restartRound()
    {
        stopRound(false);
        if (startNextRound())
            return true;
        releasePlayersFromTeams();
        return false;
    }

    private void releasePlayersFromTeams()
    {
        if (server == null)
            return;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            PlayerData data = PlayerData.getInstance(player);
            data.setTeam(null);
            data.setNewTeam(null);
            // The pending class too: respawning applies it even with no round running.
            data.setPlayerClass(null);
            data.setNewPlayerClass(null);
            getStats(player).setSelection("", "");
        }
        syncPlayerClassSkins(false);
        markDirty();
    }

    private void stopRound(boolean releasePlayers)
    {
        vehicleDeployment.clear();
        announceRoundEnded(null);
        getCurrentGameType().ifPresent(type -> type.roundEnded(this));
        restoreRoundBlocks();
        restoreRoundEntities();
        updateActiveChunkTickets(false);
        liveBases.values().forEach(ITeamBase::roundCleanup);
        getCurrentGameType().ifPresent(type -> type.roundCleanup(this));
        clearMapWrecks();
        clearRoundDevices();
        roundRunning = false;
        roundRuleRuntime.clear();
        EraRestrictions.restrictionsChanged(getServer());
        currentRoundId = null;
        roundInstanceId = null;
        lastWinnerId = "";
        lastRoundDecided = false;
        outOfBoundsSeconds.clear();
        roundTimeLeftTicks = 0;
        roundElapsedTicks = 0;
        intermissionTicks = 0;
        intermissionPhase = IntermissionPhase.NONE;
        voteOptionIds.clear();
        resetScores();
        addonScoreEntries.clear();
        saveRuntime();
        if (releasePlayers)
            releasePlayersFromTeams();
        syncAll(PacketTeamsState.OpenScreen.CLOSE);
    }

    private void clearMapWrecks()
    {
        TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
        if (server == null || map == null)
            return;
        ServerLevel level = server.getLevel(map.getDimension());
        if (level == null)
            return;
        List<Entity> wrecks = new ArrayList<>();
        for (Entity entity : level.getAllEntities())
        {
            if ((entity instanceof Driveable driveable && driveable.isWreck() || entity instanceof AAGun aaGun && aaGun.isWreck())
                && (map.getBounds() == null || map.getBounds().contains(entity.position())))
                wrecks.add(entity);
        }
        wrecks.forEach(Entity::discard);
    }

    /**
     * Takes away the grenade devices placed while the round that is ending ran: its mines, bags and remote charges go
     * with it, while anything the map already carried stays where it was.
     */
    private void clearRoundDevices()
    {
        TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
        if (server == null || map == null || roundInstanceId == null)
            return;
        ServerLevel level = server.getLevel(map.getDimension());
        if (level == null)
            return;
        List<Entity> placed = new ArrayList<>();
        for (Entity entity : level.getAllEntities())
        {
            if (entity instanceof Grenade && roundInstanceId.equals(roundOf(entity)) && (map.getBounds() == null || map.getBounds().contains(entity.position())))
                placed.add(entity);
        }
        placed.forEach(Entity::discard);
    }

    /**
     * Remembers the grenade devices, vehicles and AA guns the map already carried, so the round can give back
     * whatever it uses up, destroys, damages or moves. Wrecks and the vehicles a team spawner owns are left out:
     * neither is part of the map, and the spawners keep their own.
     */
    private void captureRoundEntities()
    {
        TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
        if (server == null || savedData == null || map == null)
            return;
        ServerLevel level = server.getLevel(map.getDimension());
        if (level == null)
            return;
        for (Entity entity : level.getAllEntities())
        {
            if (map.getBounds() == null ? belongsToMap(entity, false) : map.getBounds().contains(entity.position()) && belongsToMap(entity, true))
                savedData.entityJournal.capture(level, entity);
        }
        savedData.setDirty();
    }

    /**
     * Whether an entity is part of the map itself, rather than something a round or a team spawner brought in.
     *
     * @param bounded
     *            whether the map says where it ends, in which case every other creature and object standing inside it,
     *            vanilla or modded, counts as the map's too; a map without bounds keeps to its own equipment, so that
     *            a round cannot adopt a whole dimension
     */
    private static boolean belongsToMap(Entity entity, boolean bounded)
    {
        if (roundOf(entity) != null || entity.getPersistentData().hasUUID(SpawnerVehicles.SPAWNER) || isPassingThrough(entity))
            return false;
        if (entity instanceof Driveable driveable)
            return !driveable.isWreck();
        if (entity instanceof AAGun aaGun)
            return !aaGun.isWreck();
        if (entity instanceof Shootable)
            return GrenadeDeviceSupport.properties(entity).isPresent();
        return bounded;
    }

    /**
     * Whether an entity is one no round is expected to hand back: the objects the map's own teams play with, and
     * anything that is there for a moment, such as drops, projectiles or falling blocks. Players, riders and the
     * entities a level never saves drop out on their own, since there is nothing to snapshot them with.
     */
    private static boolean isPassingThrough(Entity entity)
    {
        return ClassHorses.isClassHorse(entity) || ClassMounts.isClassMount(entity) || entity instanceof ITeamObject || entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof Projectile || entity instanceof FallingBlockEntity
            || entity instanceof PrimedTnt || entity instanceof Parachute;
    }

    /** Puts what was there before the round back as the map had it, touched during the round or not. */
    private void restoreRoundEntities()
    {
        if (savedData == null || server == null)
            return;
        savedData.entityJournal.restore(server);
        savedData.setDirty();
    }

    /** The round a grenade device was placed in, or null when it was not placed during a round. */
    @Nullable
    private static UUID roundOf(Entity device)
    {
        CompoundTag data = device.getPersistentData();
        return data.hasUUID(NBT_DEVICE_ROUND) ? data.getUUID(NBT_DEVICE_ROUND) : null;
    }

    /** Marks a grenade device with the round it is placed in, so that round can take it away once it is over. */
    public void stampRoundDevice(Entity device)
    {
        if (server != null && roundRunning && roundInstanceId != null && device.level() == getCurrentLevel())
            device.getPersistentData().putUUID(NBT_DEVICE_ROUND, roundInstanceId);
    }

    /**
     * Whether a grenade device belongs to a round that is over: it was placed in one, and the round now running (if
     * any) is another. Used for devices that sat in unloaded chunks while the round was cleared.
     */
    public boolean isStaleRoundDevice(Entity device)
    {
        UUID round = roundOf(device);
        return savedData != null && round != null && !round.equals(roundInstanceId);
    }

    /** Marks a vehicle that has just become a wreck with the round it belongs to, so it can be removed once that round is over. */
    public void stampWreck(Entity wreck)
    {
        if (server != null && roundRunning && roundInstanceId != null && wreck.level() == getCurrentLevel())
            wreck.getPersistentData().putUUID(NBT_WRECK_ROUND, roundInstanceId);
    }

    /**
     * Whether a wreck belongs to a round that is over: it was stamped by one, and the round now running (if any) is another.
     * Used for wrecks that were in unloaded chunks while {@link #stopRound} cleared the map.
     */
    public boolean isStaleWreck(Entity wreck)
    {
        CompoundTag data = wreck.getPersistentData();
        return savedData != null && data.hasUUID(NBT_WRECK_ROUND) && !data.getUUID(NBT_WRECK_ROUND).equals(roundInstanceId);
    }

    public void tick()
    {
        if (server == null || savedData == null)
            return;
        if (server.getTickCount() % 40 == 0)
            syncAll(PacketTeamsState.OpenScreen.NONE);
        if (server.getTickCount() % 20 == 0)
        {
            server.getPlayerList().getPlayers().forEach(player -> getStats(player).addPlayTime(20));
            syncPlayerClassSkins(false);
            scoreboardTeams.sync(server.getScoreboard(), scoreboardSides());
            markDirty();
        }
        if (server.getTickCount() % ArenaGuide.INTERVAL == 0)
            ArenaGuide.tick(this, server.getPlayerList().getPlayers());
        if (!enabled)
            return;
        if (intermissionTicks > 0)
        {
            if (--intermissionTicks == 0)
                advanceIntermission();
            else if (intermissionTicks % 20 == 0)
                saveRuntime();
            return;
        }
        if (!roundRunning)
            return;

        tickRound();
    }

    /** Every online player with the side the scoreboard should show them on, or null outside a round fought in teams. */
    private Map<String, ScoreboardTeamBridge.Side> scoreboardSides()
    {
        TeamsRound round = enabled && roundRunning && ModCommonConfig.mirrorTeamsToScoreboard() ? getCurrentRound().orElse(null) : null;
        com.flansmodultimate.common.teams.GameType type = round == null ? null : round.getGametype();
        Map<String, ScoreboardTeamBridge.Side> sides = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            sides.put(player.getScoreboardName(), type == null || !type.isScoreboardSortedByTeam() ? null : scoreboardSide(round, type, getPlayerTeam(player)));
        return sides;
    }

    @Nullable
    private static ScoreboardTeamBridge.Side scoreboardSide(TeamsRound round, com.flansmodultimate.common.teams.GameType type, @Nullable Team team)
    {
        int sideId = round.getSideId(team);
        Team leader = sideId < TeamsRound.FIRST_TEAM_ID ? null : round.getSideLeader(sideId);
        return leader == null ? null : ScoreboardTeamBridge.Side.of(leader.getShortName(), round.getSideDisplayComponent(sideId), type.isFriendlyFireEnabled());
    }

    private void tickRound()
    {
        roundRuleRuntime.tick();
        if (roundRuleRuntime.tickWarmup())
        {
            if (server.getTickCount() % 20 == 0)
                saveRuntime();
            return;
        }
        Optional<Team> eliminatedWinner = roundRuleRuntime.eliminationWinner();
        if (eliminatedWinner.isPresent())
        {
            finishRound(eliminatedWinner.get());
            return;
        }
        roundElapsedTicks++;
        roundTimeLeftTicks = Math.max(0, roundTimeLeftTicks - 1);
        getCurrentGameType().ifPresent(type -> type.tick(this));
        enforceMapBounds();
        int autoBalancePhase = roundElapsedTicks % autoBalanceIntervalTicks;
        if (autoBalancePhase == autoBalanceIntervalTicks - AUTO_BALANCE_WARNING_TICKS && needsAutoBalance())
            broadcast(Component.literal("Autobalancing teams in 10 seconds..."));
        if (autoBalancePhase == 0)
            autoBalanceIfNeeded();

        boolean winner = getCurrentRound().stream().flatMap(round -> round.getTeamIds().stream()).map(Team::getTeam).filter(java.util.Objects::nonNull)
            .anyMatch(team -> getCurrentGameType().map(type -> type.hasWinnerBeforeTimeLimit(this, team)).orElse(false));
        if (winner || roundTimeLeftTicks <= 0 && !roundRuleRuntime.extendAtTimeLimit())
            finishRound();
        else if (roundElapsedTicks % 20 == 0)
            saveRuntime();
    }

    /** Lets a game type restart the clock, as Assault does each time an objective falls. */
    public void setRoundTimeLeftTicks(int ticks)
    {
        roundTimeLeftTicks = Math.max(0, ticks);
        if (roundTimeLeftTicks > 0)
            roundRuleRuntime.resumeClock();
        saveRuntime();
        syncAll(PacketTeamsState.OpenScreen.NONE);
    }

    /**
     * Warns the players of the round who are outside the playing area of the map, once a second,
     * and kills the ones who stayed out for the whole grace period.
     */
    private void enforceMapBounds()
    {
        if (roundElapsedTicks % 20 != 0)
            return;
        TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
        TeamsMap.Bounds bounds = map == null ? null : map.getBounds();
        if (bounds == null)
        {
            outOfBoundsSeconds.clear();
            return;
        }
        for (ServerPlayer player : getServer().getPlayerList().getPlayers())
        {
            boolean playing = getRoundTeamIndex(getPlayerTeam(player)) >= 0 && player.isAlive() && !player.getAbilities().instabuild && !player.isSpectator();
            boolean inside = player.level().dimension().equals(map.getDimension()) && bounds.contains(player.position());
            if (playing && !inside)
                countOutOfBounds(player);
            else
                outOfBoundsSeconds.remove(player.getUUID());
        }
    }

    /** Counts one more second outside the playing area for a player, warning them until the grace period is spent. */
    private void countOutOfBounds(ServerPlayer player)
    {
        int seconds = outOfBoundsSeconds.merge(player.getUUID(), 1, Integer::sum);
        if (seconds <= OUT_OF_BOUNDS_GRACE_SECONDS)
        {
            player.displayClientMessage(Component.translatable("message.flansmodultimate.teams.out_of_bounds", OUT_OF_BOUNDS_GRACE_SECONDS - seconds), true);
            return;
        }
        outOfBoundsSeconds.remove(player.getUUID());
        player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.out_of_bounds_killed"));
        // A rider is put out of their seat first, because damage to anyone in a driveable is suppressed.
        player.stopRiding();
        player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
    }

    /** Ends the running round at once with the side of {@code winner} as the winner, as an addon decided. */
    public boolean declareWinner(Team winner)
    {
        if (!roundRunning || getRoundTeamIndex(winner) < 0)
            return false;
        finishRound(winner);
        return true;
    }

    private void finishRound()
    {
        finishRound(null);
    }

    /**
     * @param declaredWinner
     *            the winner an addon declared, or null for the game type to decide
     */
    private void finishRound(@Nullable Team declaredWinner)
    {
        if (!roundRunning)
            return;
        vehicleDeployment.clear();
        // Decided before anything is cleaned up, while the scores and capture points still tell who won.
        Team winner = declaredWinner == null ? getCurrentGameType().map(type -> type.getWinner(this)).orElse(null) : declaredWinner;
        lastWinnerId = winner == null ? "" : winner.getShortName();
        lastRoundDecided = true;
        // Announced while the round is still set up, so listeners can read how it ended.
        announceRoundEnded(lastWinnerId.isEmpty() ? null : Team.getTeam(lastWinnerId));
        outOfBoundsSeconds.clear();
        roundRunning = false;
        getCurrentGameType().ifPresent(type -> type.roundEnded(this));
        restoreRoundBlocks();
        restoreRoundEntities();
        // The battlefield is cleared as the round ends, as it is when an operator stops it.
        clearMapWrecks();
        clearRoundDevices();
        awardRoundStats();
        voteOptionIds.clear();
        intermissionPhase = IntermissionPhase.NONE;
        broadcast(Component.literal("Round over. " + nextRoundNotice()));
        beginScoreDisplay();
    }

    /** Says when play resumes, counting every stage of the break that is switched on. */
    private String nextRoundNotice()
    {
        int beforeVoting = scoreDisplayTimeTicks + rankUpdateTicksForRound();
        if (voting)
            return "Voting begins in " + beforeVoting / 20 + " seconds.";
        return "Next round starts in " + beforeVoting / 20 + " seconds.";
    }

    /** The rank stage only applies while a loadout pool is giving out ranks and rewards. */
    private int rankUpdateTicksForRound()
    {
        return getCurrentLoadoutPool().isPresent() ? rankUpdateTimeTicks : 0;
    }

    private void beginScoreDisplay()
    {
        intermissionPhase = IntermissionPhase.SCORES;
        intermissionTicks = scoreDisplayTimeTicks;
        saveRuntime();
        if (intermissionTicks == 0)
        {
            advanceIntermission();
            return;
        }
        syncAll(PacketTeamsState.OpenScreen.SCOREBOARD);
    }

    private void beginRankUpdate()
    {
        intermissionPhase = IntermissionPhase.RANK_UPDATE;
        intermissionTicks = rankUpdateTicksForRound();
        saveRuntime();
        if (intermissionTicks == 0)
        {
            advanceIntermission();
            return;
        }
        getServer().getPlayerList().getPlayers().forEach(player -> syncLoadouts(player, PacketLoadoutState.OpenScreen.MISSION_RESULTS, 0, ""));
    }

    /** Steps to the next stage of the break, skipping any that is switched off. */
    private void advanceIntermission()
    {
        switch (intermissionPhase)
        {
            case NONE, SCORES -> {
                if (rankUpdateTicksForRound() > 0)
                    beginRankUpdate();
                else if (voting)
                    beginVoting();
                else
                    startNextRound();
            }
            case RANK_UPDATE -> {
                if (voting)
                    beginVoting();
                else
                    startNextRound();
            }
            case VOTING -> startVotedRound();
        }
    }

    private void beginVoting()
    {
        intermissionPhase = IntermissionPhase.VOTING;
        pickVoteOptions();
        intermissionTicks = votingTimeTicks;
        broadcast(Component.literal("Vote for the next round with /teams vote <number>."));
        List<TeamsRound> options = getVoteOptions();
        for (int i = 0; i < options.size(); i++)
        {
            TeamsRound option = options.get(i);
            broadcast(Component.literal((i + 1) + ". " + option.getGameTypeId() + " @ " + option.getMapId()));
        }
        saveRuntime();
        if (intermissionTicks == 0)
            startVotedRound();
        else
            syncAll(PacketTeamsState.OpenScreen.VOTING);
    }

    private void pickVoteOptions()
    {
        voteOptionIds.clear();
        if (savedData == null)
            return;
        savedData.rounds.stream().filter(round -> !round.getId().equals(currentRoundId)).sorted().limit(5).map(TeamsRound::getId).forEach(voteOptionIds::add);
        if (voteOptionIds.isEmpty() && currentRoundId != null)
            voteOptionIds.add(currentRoundId);
        getServer().getPlayerList().getPlayers().forEach(player -> PlayerData.getInstance(player).setVote(0));
    }

    public boolean castVote(ServerPlayer player, int option)
    {
        if (intermissionPhase != IntermissionPhase.VOTING || intermissionTicks <= 0 || option < 1 || option > voteOptionIds.size())
            return false;
        PlayerData.getInstance(player).setVote(option);
        syncAll(PacketTeamsState.OpenScreen.NONE);
        return true;
    }

    private void startVotedRound()
    {
        if (queuedRoundIndex() >= 0)
        {
            voteOptionIds.clear();
            startNextRound();
            return;
        }
        int[] votes = new int[voteOptionIds.size()];
        for (ServerPlayer player : getServer().getPlayerList().getPlayers())
        {
            int vote = PlayerData.getInstance(player).getVote();
            if (vote > 0 && vote <= votes.length)
                votes[vote - 1]++;
        }
        int winner = 0;
        for (int i = 1; i < votes.length; i++)
            if (votes[i] > votes[winner])
                winner = i;
        UUID chosen = voteOptionIds.get(winner);
        voteOptionIds.clear();
        for (int i = 0; i < Objects.requireNonNull(savedData).rounds.size(); i++)
        {
            if (savedData.rounds.get(i).getId().equals(chosen))
            {
                if (startRound(i))
                    return;
                break;
            }
        }
        startNextRound();
    }

    private void awardRoundStats()
    {
        for (ServerPlayer player : getServer().getPlayerList().getPlayers())
            if (getPlayerTeam(player) != Team.SPECTATORS)
                getStats(player).recordRound();
        if (getCurrentGameType().map(com.flansmodultimate.common.teams.GameType::hasMvpPerTeam).orElse(true))
        {
            getCurrentRound().ifPresent(round ->
            {
                for (String id : round.getTeamIds())
                    getPlayersOnTeam(Team.getTeam(id)).stream().max(Comparator.comparingInt(player -> PlayerData.getInstance(player).getScore())).ifPresent(this::awardMvp);
            });
        }
        else
        {
            awardFieldMvp();
        }
        markDirty();
    }

    /** Names the single best player of the round, if one outscored everyone else with a positive score. */
    private void awardFieldMvp()
    {
        ServerPlayer best = null;
        boolean tied = false;
        for (ServerPlayer player : getServer().getPlayerList().getPlayers())
        {
            if (getPlayerTeam(player) == Team.SPECTATORS)
                continue;
            int score = PlayerData.getInstance(player).getScore();
            int bestScore = best == null ? 0 : PlayerData.getInstance(best).getScore();
            if (score > bestScore)
            {
                best = player;
                tied = false;
            }
            else if (best != null && score == bestScore)
            {
                tied = true;
            }
        }
        if (best != null && !tied)
            awardMvp(best);
    }

    private void awardMvp(ServerPlayer player)
    {
        getStats(player).recordMvp();
        awardExperience(player, 250);
    }

    public boolean selectTeam(ServerPlayer player, @Nullable Team team, boolean force)
    {
        if (team == null)
            team = Team.SPECTATORS;
        if (team != Team.SPECTATORS && getRoundTeamIndex(team) < 0)
            return false;
        if (!force && team != Team.SPECTATORS && wouldUnbalance(player, team))
            return false;
        if (!force && team != Team.SPECTATORS && !canChooseTeam(player, team))
            return false;
        PlayerData data = PlayerData.getInstance(player);
        if (!force)
        {
            Team chosen = team;
            getCurrentGameType().ifPresent(type -> type.playerChoseTeam(this, player, data.getTeam(), chosen));
        }
        data.setBuilder(false);
        data.setNewTeam(team);
        roundRuleRuntime.teamChosen(player, team);
        if (force || !player.isAlive())
            data.setTeam(team);
        if (team == Team.SPECTATORS)
        {
            data.setNewPlayerClass(null);
            data.setPlayerClass(null);
        }
        getStats(player).setSelection(team.getShortName(), data.getNewPlayerClass() == null ? "" : data.getNewPlayerClass().getReference(data.getNewUniform()));
        markDirty();
        // Joining or leaving a team decides whether the round's era window covers the player.
        EraRestrictions.sync(player);
        return true;
    }

    /** Whether the running game type lets this player pick {@code team} from the team menu. */
    public boolean canChooseTeam(ServerPlayer player, Team team)
    {
        Optional<TeamsRound> round = getCurrentRound();
        Optional<com.flansmodultimate.common.teams.GameType> type = getCurrentGameType();
        return roundRuleRuntime.mayChooseTeam(player, team) && (round.isEmpty() || type.isEmpty() || type.get().getTeamsCanSpawnAs(this, round.get(), player).contains(team));
    }

    public boolean selectBuilder(ServerPlayer player)
    {
        if (!player.hasPermissions(2))
            return false;
        PlayerData data = PlayerData.getInstance(player);
        data.setBuilder(true);
        data.setTeam(null);
        data.setNewTeam(null);
        data.setPlayerClass(null);
        data.setNewPlayerClass(null);
        player.setGameMode(GameType.CREATIVE);
        getStats(player).setSelection("", "");
        markDirty();
        return true;
    }

    /** Queues a class for the player's next spawn in the uniform the player last chose for it. */
    public boolean selectClass(ServerPlayer player, @Nullable PlayerClass playerClass)
    {
        return selectClass(player, playerClass, playerClass == null ? "" : getStats(player).getUniform(playerClass.getShortName()));
    }

    /**
     * Queues a class for the player's next spawn.
     *
     * @param uniform
     *            a variant or set of the class the player wants to wear, or an empty string for the team's
     */
    public boolean selectClass(ServerPlayer player, @Nullable PlayerClass playerClass, String uniform)
    {
        PlayerData data = PlayerData.getInstance(player);
        Team team = data.getNewTeam();
        if (playerClass == null || team == null || describeClassRefusal(player, playerClass) != null)
            return false;
        data.choosePlayerClass(playerClass, uniform);
        getStats(player).setUniform(playerClass.getShortName(), uniform);
        getStats(player).setSelection(team.getShortName(), playerClass.getReference(uniform));
        markDirty();
        return true;
    }

    /**
     * Remembers what a player wants to wear as a class without choosing the class. If it is their class already, they wear
     * it from their next spawn. The team does not matter: the end of a round takes it away before a choice still open in
     * the menu arrives. What is not allowed is left out when the player spawns.
     */
    public void rememberUniform(ServerPlayer player, @Nullable PlayerClass playerClass, String uniform)
    {
        if (playerClass == null)
            return;
        getStats(player).setUniform(playerClass.getShortName(), uniform);
        PlayerData data = PlayerData.getInstance(player);
        Team team = data.getNewTeam();
        if (team != null && data.getNewPlayerClass() == playerClass)
        {
            data.choosePlayerClass(playerClass, uniform);
            getStats(player).setSelection(team.getShortName(), playerClass.getReference(uniform));
        }
        markDirty();
    }

    /**
     * Why a player may not take a class on the team they picked, or null when they may.
     *
     * <p>
     * A class can be closed by the unlock rank, by the prestige level it requires, or because
     * its {@code ClassLimit} / {@code ClassLimitPercent} slots on that team are all taken.
     * </p>
     */
    @Nullable
    public Component describeClassRefusal(ServerPlayer player, @Nullable PlayerClass playerClass)
    {
        Team team = PlayerData.getInstance(player).getNewTeam();
        if (playerClass == null || team == null || team == Team.SPECTATORS || !team.getClasses().contains(playerClass))
            return Component.translatable("message.flansmodultimate.teams.class_unavailable");
        PlayerStats stats = getStats(player);
        if (stats.getRank() < playerClass.getUnlockLevel())
            return Component.translatable("message.flansmodultimate.teams.class_rank", playerClass.getNameComponent(), playerClass.getUnlockLevel());
        if (stats.getPrestige() < playerClass.getRequiredPrestigeLevel())
            return Component.translatable("message.flansmodultimate.teams.class_prestige", playerClass.getNameComponent(), playerClass.getRequiredPrestigeLevel());
        int capacity = getClassCapacity(team, playerClass);
        int used = countPlayersUsingClass(team, playerClass, player);
        if (!ClassLimits.hasSlot(capacity, used))
            return Component.translatable("message.flansmodultimate.teams.class_full", playerClass.getNameComponent(), used, capacity);
        List<InfoType> blocked = TeamsEraScope.blockedTypes(player, playerClass);
        if (!blocked.isEmpty())
            return Component.translatable("message.flansmodultimate.teams.class_era_blocked", playerClass.getNameComponent(), TeamsEraScope.names(blocked));
        return null;
    }

    /** Tells the player their class is blocked by an era window; {@code true} when it is. */
    private boolean describeEraRefusal(ServerPlayer player, PlayerClass playerClass)
    {
        List<InfoType> blocked = TeamsEraScope.blockedTypes(player, playerClass);
        if (blocked.isEmpty())
            return false;
        player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.class_era_blocked", playerClass.getNameComponent(), TeamsEraScope.names(blocked)));
        return true;
    }

    /** Slots a limited class has on a team at its present size; {@link ClassLimits#UNLIMITED} when it has no limit. */
    public int getClassCapacity(Team team, PlayerClass playerClass)
    {
        if (roundRuleRuntime.rules().enabled(RoundRule.DISABLE_CLASS_LIMITS))
            return ClassLimits.UNLIMITED;
        return ClassLimits.capacity(playerClass.getClassLimit(), playerClass.getClassLimitPercent(), getPlayersChoosing(team).size());
    }

    /** Slots a limited class leaves an addon's combatants on a team they strengthen, once its players have taken theirs; empty without a limit. */
    public OptionalInt getFreeClassSlots(Team team, PlayerClass playerClass, int combatants)
    {
        if (roundRuleRuntime.rules().enabled(RoundRule.DISABLE_CLASS_LIMITS))
            return OptionalInt.empty();
        OptionalInt slots = playerClass.getClassSlots(getPlayersChoosing(team).size() + Math.max(0, combatants));
        return slots.isEmpty() ? slots : OptionalInt.of(Math.max(0, slots.getAsInt() - countPlayersUsingClass(team, playerClass, null)));
    }

    /**
     * Players of a team using a class, or waiting to respawn with it. Counting the pending choice
     * keeps repeated selections from getting past a limit; {@code except} is left out so that a
     * player keeping their own class does not count against themselves.
     */
    public int countPlayersUsingClass(Team team, PlayerClass playerClass, @Nullable ServerPlayer except)
    {
        int count = 0;
        for (ServerPlayer member : getPlayersChoosing(team))
        {
            PlayerData data = PlayerData.getInstance(member);
            PlayerClass effective = data.getNewPlayerClass() != null ? data.getNewPlayerClass() : data.getPlayerClass();
            if (member != except && effective == playerClass)
                count++;
        }
        return count;
    }

    /** Everyone on a team or about to join it, which is the team size class limits are measured against. */
    private List<ServerPlayer> getPlayersChoosing(Team team)
    {
        return server == null ? List.of() : server.getPlayerList().getPlayers().stream().filter(player -> team.equals(PlayerData.getInstance(player).getNewTeam())).toList();
    }

    /** The rank at which a player may trade their progress for a prestige level. */
    public int getPrestigeRank()
    {
        return getCurrentLoadoutPool().map(LoadoutPool::getMaxLevel).orElse(PlayerStats.DEFAULT_PRESTIGE_RANK);
    }

    public boolean gainPrestige(ServerPlayer player)
    {
        if (!getStats(player).gainPrestige(getPrestigeRank()))
            return false;
        markDirty();
        syncPlayer(player, PacketTeamsState.OpenScreen.NONE);
        return true;
    }

    /**
     * Records where a dead player asked to come back on the deployment map.
     *
     * @param capturePointId
     *            the capture point, or null for headquarters
     * @return whether the running game type lets players choose
     */
    public boolean selectSpawn(ServerPlayer player, @Nullable UUID capturePointId)
    {
        vehicleDeployment.forget(player);
        return roundRunning && getCurrentGameType().map(type -> type.selectSpawn(this, player, capturePointId)).orElse(false);
    }

    /** Selects a template vehicle spawner without moving the player; live availability is checked again on respawn. */
    public boolean selectVehicleSpawn(ServerPlayer player, UUID spawner)
    {
        // A stale vehicle choice falls back to headquarters, rather than retaining an old objective choice.
        if (!selectSpawn(player, null))
            return false;
        return vehicleDeployment.select(player, spawner);
    }

    /**
     * Puts a player's pending team and class choice into effect.
     *
     * <p>
     * What that costs depends on what changed. A player who has not taken the field yet
     * simply spawns. Someone changing class on the team they are already fighting for keeps
     * playing and gets the new kit at their next spawn, so the class menu cannot be used as a
     * free resupply. Changing sides mid-round is a defection: it is announced and the player
     * dies where they stand, coming back on their new team.
     * </p>
     */
    public void confirmSelection(ServerPlayer player)
    {
        PlayerData data = PlayerData.getInstance(player);
        Team current = data.getTeam();
        Team next = data.getNewTeam();

        // Waiting to respawn already: the respawn hook applies the choice when they come back.
        if (!player.isAlive())
            return;

        // Not in play yet, so there is nothing to interrupt: take the field.
        if (!roundRunning || current == null || next == null || current == Team.SPECTATORS)
        {
            respawnPlayer(player, true, ITeamsRespawnRule.Reason.JOINED);
            Team entered = data.getTeam();
            if (roundRunning && entered != null && entered != Team.SPECTATORS)
                getCurrentGameType().ifPresent(type -> type.playerEnteredTheGame(this, player, entered, data.getPlayerClass()));
            return;
        }

        if (current == next)
        {
            announcePendingKit(player, data);
            return;
        }

        broadcast(Component.translatable("message.flansmodultimate.teams.switched_team", player.getScoreboardName(), next.getNameComponent()));
        getCurrentGameType().ifPresent(type -> type.playerDefected(this, player, current, next));

        // Dying is what makes the change take hold: the respawn hook then applies the pending
        // selection and places the player at their new team's spawn. A rider is put out of
        // their seat first, because damage to anyone in a driveable is suppressed.
        player.stopRiding();
        if (!player.getAbilities().instabuild)
            player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
        // Creative players, and anyone a game type shields from damage, change over directly.
        if (player.isAlive())
            respawnPlayer(player, true, ITeamsRespawnRule.Reason.CHANGED_TEAM);
    }

    /**
     * Tells a player still fighting for the same team that their new kit is queued.
     *
     * <p>
     * It deliberately does not take effect now: applying it here would turn the class and
     * loadout menus into a full heal and resupply in the middle of a firefight.
     * </p>
     */
    private void announcePendingKit(ServerPlayer player, PlayerData data)
    {
        PlayerClass playerClass = data.getNewPlayerClass();
        if (playerClass != null && (playerClass != data.getPlayerClass() || !data.getNewUniform().equals(data.getUniform())))
        {
            getCurrentGameType().ifPresent(type -> type.playerChoseNewClass(this, player, playerClass));
            player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.class_on_respawn", playerClass.getName()));
            return;
        }
        if (getCurrentLoadoutPool().isPresent())
            player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.loadout_on_respawn"));
    }

    /**
     * Whether joining {@code requested} would leave the sides of the round uneven. Balance is kept
     * between sides only, so a player is always free to move to another team of their own side.
     */
    private boolean wouldUnbalance(ServerPlayer player, Team requested)
    {
        Optional<com.flansmodultimate.common.teams.GameType> type = getCurrentGameType();
        TeamsRound round = getCurrentRound().orElse(null);
        if (round == null || type.isEmpty() || !type.get().isAutoBalanceEnabled())
            return false;
        PlayerData data = PlayerData.getInstance(player);
        if (round.areAllied(requested, data.getTeam()) || round.areAllied(requested, data.getNewTeam()))
            return false;
        int minimum = round.getSideIds().stream().mapToInt(sideId -> getPlayersOnSide(round, sideId).size()).min().orElse(0);
        return getPlayersOnSide(round, round.getSideId(requested)).size() > minimum;
    }

    /** Moves the lowest scoring player of the largest side to the smallest team of the smallest side. */
    private void autoBalanceIfNeeded()
    {
        TeamsRound round = getCurrentRound().orElse(null);
        if (round == null || !needsAutoBalance())
            return;

        List<Integer> sideIds = round.getSideIds();
        int largest = sideIds.stream().max(Comparator.comparingInt(sideId -> getPlayersOnSide(round, sideId).size())).orElseThrow();
        int smallest = sideIds.stream().min(Comparator.comparingInt(sideId -> getPlayersOnSide(round, sideId).size())).orElseThrow();
        Team destination = round.getTeamsOnSide(smallest).stream().min(Comparator.comparingInt(team -> getPlayersOnTeam(team).size())).orElse(null);
        if (destination == null)
            return;

        getPlayersOnSide(round, largest).stream().min(Comparator.comparingInt(player -> PlayerData.getInstance(player).getScore())).ifPresent(player ->
        {
            selectTeam(player, destination, true);
            PlayerData.getInstance(player).setPlayerMovedByAutobalancer(true);
            respawnPlayer(player, false);
            player.sendSystemMessage(Component.literal("You were moved to balance the teams"));
        });
    }

    private boolean needsAutoBalance()
    {
        TeamsRound round = getCurrentRound().orElse(null);
        if (round == null || getCurrentGameType().map(type -> !type.isAutoBalanceEnabled()).orElse(true))
            return false;
        List<Integer> sideIds = round.getSideIds();
        if (sideIds.size() < 2)
            return false;
        int largest = sideIds.stream().mapToInt(sideId -> getPlayersOnSide(round, sideId).size()).max().orElse(0);
        int smallest = sideIds.stream().mapToInt(sideId -> getPlayersOnSide(round, sideId).size()).min().orElse(0);
        return largest - smallest > 1;
    }

    /** Everyone playing for any team of a side. */
    private List<ServerPlayer> getPlayersOnSide(TeamsRound round, int sideId)
    {
        return round.getTeamsOnSide(sideId).stream().flatMap(team -> getPlayersOnTeam(team).stream()).toList();
    }

    public void playerLoggedIn(ServerPlayer player)
    {
        PlayerStats stats = getStats(player);
        // A selection saved by someone offline when Teams play stopped must not bring its class and skin back.
        Team team = roundRunning || intermissionPhase != IntermissionPhase.NONE ? Team.getTeam(stats.getSelectedTeam()) : null;
        // Nor one for a team the round being played does not field, after its teams were changed.
        if (team != null && team != Team.SPECTATORS && getCurrentRound().isPresent() && getRoundTeamIndex(team) < 0)
            team = null;
        PlayerClass playerClass = PlayerClass.getPlayerClass(stats.getSelectedClass());
        PlayerData data = PlayerData.getInstance(player);
        data.setTeam(team == null ? Team.SPECTATORS : team);
        data.setNewTeam(data.getTeam());
        if (playerClass != null && data.getTeam().getClasses().contains(playerClass))
        {
            data.choosePlayerClass(playerClass, PlayerClass.uniformOf(stats.getSelectedClass()));
            data.applyPendingTeamSelection();
        }
        roundRuleRuntime.loggedIn(player);
        // The joining client starts with no assignments at all, so resend them in full
        syncPlayerClassSkins(true);
        // A stale running flag without a playable round (no rotation, missing map) must not open an empty team screen
        boolean needsTeam = getLiveRound().isPresent() && (data.getTeam() == null || data.getTeam() == Team.SPECTATORS);
        if (needsTeam && getCurrentLoadoutPool().isPresent())
            syncLoadouts(player, PacketLoadoutState.OpenScreen.HUB, 0, "");
        else
            syncPlayer(player, needsTeam ? PacketTeamsState.OpenScreen.TEAM_SELECT : PacketTeamsState.OpenScreen.NONE);
        if (roundRunning)
            getCurrentGameType().ifPresent(type -> type.playerJoined(this, player));
    }

    public void playerLoggedOut(ServerPlayer player)
    {
        vehicleDeployment.forget(player);
        roundRuleRuntime.loggedOut(player);
        if (roundRunning)
            getCurrentGameType().ifPresent(type -> type.playerQuit(this, player));
        dropFlag(player);
        PlayerData.removeServerData(player.getUUID());
        markDirty();
    }

    public void playerDied(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source)
    {
        roundRuleRuntime.died(player);
        getCurrentGameType().ifPresent(type -> type.playerKilled(this, player, source));
        dropFlag(player);
        announceCombatantKilled(player, source);
    }

    public void respawnPlayer(ServerPlayer player, boolean immediate)
    {
        respawnPlayer(player, immediate, null);
    }

    /**
     * Places a player for the round: in the field with their loadout at a spawn point of their team, or as a spectator.
     *
     * @param reason
     *            why the player takes the field, for the respawn rules of addons to decide on; null places the player
     *            without asking them, as when a round starts or the auto-balancer moves someone
     */
    public void respawnPlayer(ServerPlayer player, boolean immediate, @Nullable ITeamsRespawnRule.Reason reason)
    {
        PlayerData data = PlayerData.getInstance(player);
        data.applyPendingTeamSelection();
        if (!roundRunning || data.getTeam() == null)
            return;
        if (roundRuleRuntime.holdRespawn(player, reason))
            return;
        if (reason != null && data.getTeam() != Team.SPECTATORS && !mayRespawn(player, data.getTeam(), reason))
        {
            // Held back by an addon's rule: the player stays on their team, watching until the round ends.
            player.setGameMode(GameType.SPECTATOR);
            player.sendSystemMessage(Component.translatable("message.flansmodultimate.teams.respawn_denied"));
            return;
        }
        ClassHorses.remove(player);
        ClassMounts.remove(player);
        if (forceAdventureMode)
            player.setGameMode(data.getTeam() == Team.SPECTATORS ? GameType.SPECTATOR : GameType.ADVENTURE);
        else if (player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR && data.getTeam() != Team.SPECTATORS)
            player.setGameMode(GameType.SURVIVAL);
        if (data.getTeam() != Team.SPECTATORS)
        {
            applyLoadout(player);
            // As in 1.7.10, respawned players hold their first hotbar slot and have that gun reloaded
            player.getInventory().selected = 0;
            player.connection.send(new ClientboundSetCarriedItemPacket(0));
            data.setRespawnReloadTicks(RESPAWN_RELOAD_DELAY_TICKS);
            TeamsSpawnProtection.grant(player, data, spawnProtectionSeconds);
        }
        else
            data.setSpawnProtectionTicks(0);
        teleportToRoundSpawn(player, data.getTeam(), reason);
        if (immediate)
        {
            player.setHealth(player.getMaxHealth());
            Bleeding.reset(player);
        }
        getCurrentGameType().ifPresent(type -> type.playerRespawned(this, player));
        roundRuleRuntime.spawned(player);
        mountClassHorse(player);
    }

    /** Gives a player in the field the horse or the vehicle of their class. During the warm-up nobody rides; the round going live makes up for it. */
    void mountClassHorse(ServerPlayer player)
    {
        PlayerClass playerClass = PlayerData.getInstance(player).getPlayerClass();
        if (playerClass == null || roundRuleRuntime.isStaging() || !player.isAlive() || player.isSpectator() || player.isPassenger() || TeamsCombatants.getPlayingTeam(this, player) == null
            || !TeamsEraScope.blockedTypes(player, playerClass).isEmpty())
            return;
        playerClass.getHorse().ifPresent(horse -> ClassHorses.give(player, horse));
        playerClass.getMountType().ifPresent(mount -> ClassMounts.give(player, mount));
    }

    private void teleportToRoundSpawn(ServerPlayer player, Team team, @Nullable ITeamsRespawnRule.Reason reason)
    {
        if (reason != null && team != Team.SPECTATORS && vehicleDeployment.deploy(player))
            return;
        spawnPosition(player, team, reason).ifPresent(position ->
        {
            TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
            ServerLevel level = map == null ? null : getServer().getLevel(map.getDimension());
            if (level != null)
            {
                // A spawner on a moving structure names a point in that structure's grid.
                Vec3 arrival = EmplacementFrame.worldPoint(level, position);
                player.teleportTo(level, arrival.x, arrival.y, arrival.z, player.getYRot(), player.getXRot());
            }
        });
    }

    /** Where a player appears: where an addon's spawn provider puts them, or at the game type's spawn point. */
    private Optional<Vec3> spawnPosition(ServerPlayer player, Team team, @Nullable ITeamsRespawnRule.Reason reason)
    {
        if (reason != null && team != Team.SPECTATORS)
        {
            Optional<Vec3> offered = getLiveRound().flatMap(round -> TeamsListeners.spawnPosition(round, player, team, reason));
            if (offered.isPresent())
                return offered;
        }
        return getCurrentGameType().map(type -> type.getSpawnPoint(this, player));
    }

    private boolean mayRespawn(ServerPlayer player, Team team, ITeamsRespawnRule.Reason reason)
    {
        return getLiveRound().map(round -> TeamsListeners.mayRespawn(round, player, team, reason)).orElse(true);
    }

    /**
     * Reports a non-player death to the running game type, as the 1.12.2 death handler did. A combatant of the round
     * dies as a fighter of its team; any other entity is only reported.
     */
    public void entityDied(Entity entity, net.minecraft.world.damagesource.DamageSource source)
    {
        if (!roundRunning)
            return;
        Team team = TeamsCombatants.getCombatantTeam(this, entity);
        if (team != null && entity instanceof LivingEntity combatant)
        {
            getCurrentGameType().ifPresent(type -> type.combatantKilled(this, combatant, team, source));
            dropFlag(combatant);
            announceCombatantKilled(combatant, source);
        }
        else
            getCurrentGameType().ifPresent(type -> type.entityKilled(this, entity, source));
    }

    private void announceCombatantKilled(LivingEntity victim, net.minecraft.world.damagesource.DamageSource source)
    {
        if (TeamsCombatants.getPlayingTeam(this, victim) == null)
            return;
        LivingEntity killer = TeamsCombatants.getAttacker(source);
        getLiveRound().ifPresent(round -> TeamsListeners.combatantKilled(round, victim, killer == victim ? null : killer, source));
    }

    /** Reports an attempt to damage an invulnerable base or team object to the running game type. */
    public void teamEntityAttacked(Object target, net.minecraft.world.damagesource.DamageSource source)
    {
        if (!roundRunning)
            return;
        getCurrentGameType().ifPresent(type ->
        {
            if (target instanceof ITeamBase base && isBaseInCurrentMap(base))
                type.baseAttacked(this, base, source);
            else if (target instanceof ITeamObject object)
                type.objectAttacked(this, object, source);
        });
    }

    private void applyLoadout(ServerPlayer player)
    {
        PlayerData data = PlayerData.getInstance(player);
        Team team = data.getTeam();
        PlayerClass playerClass = data.getPlayerClass();
        // A class chosen before an era window began gives no equipment the window blocks: the player respawns without it.
        if (playerClass != null && describeEraRefusal(player, playerClass))
            playerClass = null;
        AbilityRounds.grant(player, playerClass);
        data.setReloadedAfterRespawn(false);
        player.getInventory().clearContent();
        String uniform = playerClass == null ? "" : chooseUniform(player, playerClass, team, data.getUniform());
        data.setClassSpecies(playerClass == null ? SpeciesChoice.HUMAN : SpeciesChoices.withClass(player, playerClass, uniform, data.getUniform()));
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))
        {
            ItemStack stack = playerClass == null ? ItemStack.EMPTY : playerClass.getArmour(slot, uniform);
            if (stack.isEmpty() && (playerClass == null || playerClass.usesTeamArmour(slot, uniform)))
                stack = playerClass == null ? team.getArmour(slot) : playerClass.wearAttachments(team.getArmour(slot).copy(), uniform);
            player.setItemSlot(slot, stack.copy());
        }
        LoadoutPool pool = getCurrentLoadoutPool().orElse(null);
        if (pool != null)
        {
            PlayerLoadout loadout = getStats(player).getSelectedLoadout(pool);
            ItemStack armour = loadout.get(LoadoutSlot.ARMOUR);
            if (!armour.isEmpty())
                player.setItemSlot(EquipmentSlot.CHEST, armour.copy());
            for (LoadoutSlot loadoutSlot : LoadoutSlot.values())
            {
                if (loadoutSlot == LoadoutSlot.ARMOUR)
                    continue;
                ItemStack stack = loadout.get(loadoutSlot);
                if (!EraEnforcement.permits(player, stack))
                    continue;
                if (!stack.isEmpty() && !player.getInventory().add(stack.copy()))
                    player.drop(stack.copy(), false);
                if (stack.getItem() instanceof IFlanItem<?> flanItem)
                {
                    for (ItemStack extra : pool.createExtraItems(loadoutSlot, flanItem.getConfigType()))
                        if (!player.getInventory().add(extra.copy()))
                            player.drop(extra.copy(), false);
                }
            }
        }
        else if (playerClass != null)
        {
            Map<Integer, ItemStack> layout = playerClass.createStartingInventory();
            if (!layout.isEmpty())
                layout.forEach((slot, stack) -> player.getInventory().setItem(slot, stack.copy()));
            else
                for (ItemStack stack : playerClass.createStartingItems())
                    if (!player.getInventory().add(stack.copy()))
                        player.drop(stack.copy(), false);
        }
        if (pool != null || playerClass == null || playerClass.createStartingInventory().isEmpty())
            equipMeleeOnlyLoadout(player);
        player.getInventory().setChanged();
    }

    /** What a player wears for a life: what they asked for as far as the server lets them, and a species of the class. */
    private static String chooseUniform(ServerPlayer player, PlayerClass playerClass, Team team, String wish)
    {
        Predicate<InfoType> allowed = type -> EraRestrictions.isAllowed(player, type);
        String permitted = UniformChoices.permitted(wish);
        return playerClass.drawSpecies(playerClass.chooseUniform(permitted, team.getUniform(), allowed, null), permitted, allowed, player.getRandom());
    }

    /** Places a melee gun in the main slot when the kit has no non-melee gun. */
    private void equipMeleeOnlyLoadout(ServerPlayer player)
    {
        var inventory = player.getInventory();
        int meleeSlot = -1;
        for (int slot = 0; slot < inventory.items.size(); slot++)
        {
            ItemStack stack = inventory.items.get(slot);
            if (!(stack.getItem() instanceof GunItem gun))
                continue;
            if (!gun.getConfigType().getPrimaryFunction().isMelee() || gun.getConfigType().isDrawn())
                return;
            if (meleeSlot < 0)
                meleeSlot = slot;
        }
        if (meleeSlot > 0)
        {
            ItemStack melee = inventory.items.get(meleeSlot);
            inventory.items.set(meleeSlot, inventory.items.get(0));
            inventory.items.set(0, melee);
        }
    }

    public void awardExperience(ServerPlayer player, int baseAmount)
    {
        if (baseAmount <= 0)
            return;

        PlayerStats stats = getStats(player);
        LoadoutPool pool = getCurrentLoadoutPool().orElse(null);
        int amount = Math.round(baseAmount * experienceMultiplier);
        int rankBefore = stats.getRank();
        if (pool == null)
            stats.addExperience(amount);
        else
        {
            for (int rank : stats.addExperience(amount, pool))
            {
                for (String boxId : pool.getRewardsForRank(rank))
                    stats.addRewardBox(boxId, RewardBoxInstance.Origin.LEVEL_UP);
                player.sendSystemMessage(Component.literal("Rank up! You reached rank " + rank));
            }
        }
        if (stats.getRank() > rankBefore)
            PacketHandler.sendTo(new PacketRankUp(rankBefore, stats.getRank(), stats.getPrestige()), player);
        markDirty();
    }

    public boolean grantRewardBox(ServerPlayer player, String boxId, RewardBoxInstance.Origin origin)
    {
        RewardBox box = RewardBox.get(boxId);
        if (box == null)
            return false;
        getStats(player).addRewardBox(box.getShortName(), origin);
        markDirty();
        return true;
    }

    @Nullable
    public RewardBox.Reward openRewardBox(ServerPlayer player, UUID instanceId)
    {
        PlayerStats stats = getStats(player);

        RewardBoxInstance rewardBoxInstance = stats.getRewardBox(instanceId).orElse(null);
        if (rewardBoxInstance == null || rewardBoxInstance.isOpened())
            return null;

        RewardBox box = RewardBox.get(rewardBoxInstance.boxId());
        if (box == null)
            return null;

        RewardBox.Reward reward = box.choose(random, stats::ownsReward);
        if (reward == null || !stats.markRewardBoxOpened(instanceId, reward.key()))
            return null;

        markDirty();
        return reward;
    }

    public Optional<Vec3> findSpawnPoint(ServerPlayer player, boolean anyTeam)
    {
        int teamId = getCurrentRound().map(round -> round.getTeamId(PlayerData.getInstance(player).getNewTeam())).orElse(0);
        List<Vec3> choices = getSpawnPositions(teamId, anyTeam);
        return choices.isEmpty() ? Optional.empty() : Optional.of(choices.get(random.nextInt(choices.size())));
    }

    /**
     * Every place a member of a round team may come back: the player spawners of the bases it may use or, when the map
     * has none of those, the bases themselves.
     *
     * @param anyTeam
     *            whether the bases of every team count
     */
    public List<Vec3> getSpawnPositions(int teamId, boolean anyTeam)
    {
        TeamsRound round = getCurrentRound().orElse(null);
        TeamsMap map = round == null ? null : getMap(round.getMapId()).orElse(null);
        if (map == null)
            return List.of();

        Predicate<ITeamBase> usable = anyTeam ? base -> true : spawnBases(round, map, teamId);

        List<Vec3> choices = liveObjects.values().stream().filter(ITeamObject::isSpawnPoint).filter(object -> object.getDimension().equals(map.getDimension())).filter(object ->
        {
            ITeamBase base = object.getBaseId() == null ? null : liveBases.get(object.getBaseId());
            return base != null && base.getMapId().equals(map.getShortName()) && usable.test(base);
        }).map(object -> object.getTeamObjectPosition().add(0D, 0.1D, 0D)).toList();

        if (!choices.isEmpty())
            return choices;

        return liveBases.values().stream().filter(base -> base.getMapId().equals(map.getShortName())).filter(usable).map(base -> base.getTeamObjectPosition().add(0D, 1D, 0D)).toList();
    }

    /** Loaded template vehicle plates at bases the player's selected team may use in the current map. */
    public List<TeamSpawnerBlockEntity> getVehicleDeploymentSpawners(ServerPlayer player)
    {
        TeamsRound round = getCurrentRound().orElse(null);
        TeamsMap map = round == null ? null : getMap(round.getMapId()).orElse(null);
        int teamId = round == null ? 0 : round.getTeamId(PlayerData.getInstance(player).getNewTeam());
        if (!roundRunning || map == null || teamId < TeamsRound.FIRST_TEAM_ID)
            return List.of();
        Predicate<ITeamBase> usable = spawnBases(round, map, teamId);
        return liveObjects.values().stream().filter(TeamSpawnerBlockEntity.class::isInstance).map(TeamSpawnerBlockEntity.class::cast)
            .filter(spawner -> !spawner.isRemoved() && spawner.hasVehicleTemplate() && spawner.getDimension().equals(map.getDimension())).filter(spawner ->
            {
                ITeamBase base = spawner.getBaseId() == null ? null : liveBases.get(spawner.getBaseId());
                return base != null && base.getMapId().equals(map.getShortName()) && usable.test(base);
            }).sorted(Comparator.comparing(TeamSpawnerBlockEntity::getObjectId)).toList();
    }

    /** The loaded spawners connected to the bases of the map being played, as the API reports them. */
    public List<TeamsSpawner> getSpawners()
    {
        return getCurrentRound().isPresent() ? getSpawners(base -> true) : List.of();
    }

    /**
     * The loaded spawners connected to the bases of the map being played that a team may use, as players of the team
     * may: those of its own bases and, with {@link #alliedSpawnSharing} on, those of its allies.
     */
    public List<TeamsSpawner> getSpawners(int teamId)
    {
        TeamsRound round = getCurrentRound().orElse(null);
        TeamsMap map = round == null ? null : getMap(round.getMapId()).orElse(null);
        if (map == null || teamId < TeamsRound.FIRST_TEAM_ID)
            return List.of();
        return getSpawners(spawnBases(round, map, teamId));
    }

    private List<TeamsSpawner> getSpawners(Predicate<ITeamBase> usable)
    {
        List<TeamsSpawner> spawners = new ArrayList<>();
        for (ITeamObject object : liveObjects.values())
        {
            ITeamBase base = object.getBaseId() == null ? null : liveBases.get(object.getBaseId());
            if (!(object instanceof TeamSpawnerBlockEntity spawner) || base == null || !isBaseInCurrentMap(base) || !usable.test(base))
                continue;
            TeamsSpawner.Kind kind = switch (spawner.getMode())
            {
                case PLAYER -> TeamsSpawner.Kind.PLAYER;
                case ITEM -> TeamsSpawner.Kind.ITEM;
                case VEHICLE -> TeamsSpawner.Kind.VEHICLE;
            };
            spawners.add(new TeamsSpawner(spawner.getObjectId(), kind, spawner.getDimension(), spawner.getBlockPos(), base.getObjectId(), getTeamForBase(base), spawner.getNpcPolicy(),
                spawner.isNpcSpawnAll()));
        }
        return List.copyOf(spawners);
    }

    /**
     * The bases of a map a team may come back at.
     *
     * <p>
     * Those are its own, and the capture points its side holds, since allies take those together.
     * With {@link #alliedSpawnSharing} on, the bases of its allies count as well. A team that was
     * given no base of its own on the map shares those of its allies whatever the setting, so an
     * alliance can be played on a map that only has one headquarters per side.
     * </p>
     */
    private Predicate<ITeamBase> spawnBases(TeamsRound round, TeamsMap map, int teamId)
    {
        int sideId = round.getSideId(teamId);
        boolean hasOwnBase = liveBases.values().stream().anyMatch(base -> !(base instanceof ITeamCapturePoint) && base.getMapId().equals(map.getShortName()) && base.getOwnerId() == teamId);
        if (alliedSpawnSharing || !hasOwnBase)
            return base -> base.getOwnerId() >= TeamsRound.FIRST_TEAM_ID && round.getSideId(base.getOwnerId()) == sideId;
        return base -> base.getOwnerId() == teamId || base instanceof ITeamCapturePoint && base.getOwnerId() == sideId;
    }

    /** Where the player spawners connected to a base put players. Empty for a base without any. */
    public List<Vec3> getSpawnPositions(ITeamBase base)
    {
        return liveObjects.values().stream().filter(ITeamObject::isSpawnPoint).filter(object -> base.getObjectId().equals(object.getBaseId()))
            .filter(object -> object.getDimension().equals(base.getDimension())).map(object -> object.getTeamObjectPosition().add(0D, 0.1D, 0D)).toList();
    }

    /**
     * A spawn at one of the bases a team holds that is not a capture point: its headquarters in
     * the objective game types. Falls back to the base itself when it has no player spawner.
     */
    public Optional<Vec3> findHeadquartersSpawn(int teamId)
    {
        TeamsRound round = getCurrentRound().orElse(null);
        TeamsMap map = round == null ? null : getMap(round.getMapId()).orElse(null);
        if (map == null)
            return Optional.empty();
        List<ITeamBase> bases = liveBases.values().stream().filter(base -> !(base instanceof ITeamCapturePoint)).filter(base -> base.getMapId().equals(map.getShortName()))
            .filter(spawnBases(round, map, teamId)).toList();
        List<Vec3> spawns = bases.stream().flatMap(base -> getSpawnPositions(base).stream()).toList();
        if (!spawns.isEmpty())
            return Optional.of(spawns.get(random.nextInt(spawns.size())));
        return bases.isEmpty() ? Optional.empty() : Optional.of(bases.get(random.nextInt(bases.size())).getTeamObjectPosition().add(0D, 1D, 0D));
    }

    /**
     * Where the headquarters of each side of the round lie, for the deployment map: the middle of the bases its teams own
     * that are no capture point, by side id. A side without any is left out.
     */
    public Map<Integer, Vec3> getHeadquartersPositions()
    {
        TeamsRound round = getCurrentRound().orElse(null);
        if (round == null)
            return Map.of();
        Map<Integer, List<Vec3>> bySide = new TreeMap<>();
        liveBases.values().stream().filter(base -> !(base instanceof ITeamCapturePoint)).filter(base -> base.getMapId().equals(round.getMapId()))
            .filter(base -> base.getOwnerId() >= TeamsRound.FIRST_TEAM_ID)
            .forEach(base -> bySide.computeIfAbsent(round.getSideId(base.getOwnerId()), ignored -> new ArrayList<>()).add(base.getTeamObjectPosition()));
        Map<Integer, Vec3> positions = new TreeMap<>();
        bySide.forEach((side, bases) -> positions.put(side, bases.stream().reduce(Vec3.ZERO, Vec3::add).scale(1D / bases.size())));
        return positions;
    }

    /** The loaded capture points of the map being played, in play order: by letter, then by id. */
    public List<ITeamCapturePoint> getCapturePoints()
    {
        String mapId = getCurrentRound().map(TeamsRound::getMapId).orElse(null);
        if (mapId == null)
            return List.of();
        return liveBases.values().stream().filter(ITeamCapturePoint.class::isInstance).map(ITeamCapturePoint.class::cast).filter(point -> mapId.equals(point.getMapId()))
            .sorted(Comparator.comparingInt(ITeamCapturePoint::getSymbol).thenComparing(ITeamCapturePoint::getObjectId)).toList();
    }

    /** The level the map being played is in, or null when no round is set up or its dimension is gone. */
    @Nullable
    public ServerLevel getCurrentLevel()
    {
        TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
        return map == null || server == null ? null : server.getLevel(map.getDimension());
    }

    /** Plays a content-pack sound at a team object for everyone in range; silent when no pack provides it. */
    public void playSoundAt(ITeamObject object, String sound, double range)
    {
        String name = ResourceUtils.sanitize(sound);
        if (FlansMod.getSoundEvent(name).isEmpty())
            return;
        Vec3 position = object.getTeamObjectPosition();
        PacketHandler.sendToAllAround(new PacketPlaySound(position, range, name, false, false, null), position, range, object.getDimension());
    }

    /** Sends the capture points of the running round to everyone, between the full state updates. */
    public void syncObjectives()
    {
        if (server == null || server.getPlayerList().getPlayers().isEmpty())
            return;
        getCurrentGameType().ifPresent(type -> PacketHandler.sendToAll(new PacketTeamsObjectives(type.createObjectives(this))));
    }

    public Team getPlayerTeam(Player player)
    {
        return PlayerData.getInstance(player).getTeam();
    }

    public int getRoundTeamIndex(@Nullable Team team)
    {
        return getCurrentRound().map(round -> round.getTeamIds().indexOf(team == null ? "" : team.getShortName())).orElse(-1);
    }

    public List<ServerPlayer> getPlayersOnRoundTeam(int index)
    {
        return getCurrentRound().map(round -> getPlayersOnTeam(round.getTeam(index))).orElse(List.of());
    }

    public int countPlayersOnRoundTeam(int index)
    {
        return getPlayersOnRoundTeam(index).size();
    }

    public List<ServerPlayer> getPlayersOnTeam(@Nullable Team team)
    {
        return server == null || team == null ? List.of() : server.getPlayerList().getPlayers().stream().filter(player -> team.equals(getPlayerTeam(player))).toList();
    }

    /**
     * Whether two teams are on the same side: the same team, or allies in the round being played.
     * Spectators and players without a team are on nobody's side.
     */
    public boolean areAllied(@Nullable Team first, @Nullable Team second)
    {
        if (first == null || second == null || first == Team.SPECTATORS || second == Team.SPECTATORS)
            return false;
        return first == second || getCurrentRound().map(round -> round.areAllied(first, second)).orElse(false);
    }

    /** The score of the side a team fights for, which all its allies share. */
    public int getTeamScore(@Nullable Team team)
    {
        return team == null ? 0 : teamScores.getOrDefault(scoreKey(team), 0);
    }

    /** Adds to the score of the side a team fights for. */
    public void addTeamScore(Team team, int amount)
    {
        teamScores.merge(scoreKey(team), amount, Integer::sum);
        saveRuntime();
    }

    /** Allies share one score, kept under the first team of their side. */
    private String scoreKey(Team team)
    {
        return getCurrentRound().map(round -> round.getSideLeader(round.getSideId(team))).orElse(team).getShortName();
    }

    public void resetScores()
    {
        teamScores.clear();
        getCurrentRound().ifPresent(round -> round.getTeamIds().forEach(id -> teamScores.put(id, 0)));
    }

    public PlayerStats getStats(ServerPlayer player)
    {
        ensureData();
        PlayerStats stats = Objects.requireNonNull(savedData).stats.computeIfAbsent(player.getUUID(), id -> new PlayerStats(id, player.getScoreboardName()));
        stats.setLastKnownName(player.getScoreboardName());
        return stats;
    }

    public Collection<PlayerStats> getAllStats()
    {
        return savedData == null ? List.of() : savedData.getStats();
    }

    public void registerBase(ITeamBase base)
    {
        liveBases.put(base.getObjectId(), base);
        liveObjects.put(base.getObjectId(), base);
        getMap(base.getMapId()).ifPresent(map ->
        {
            map.addBase(base.getObjectId(), BlockPos.containing(base.getTeamObjectPosition()));
            map.markCapturePoint(base.getObjectId(), base instanceof ITeamCapturePoint);
            markDirty();
        });
        if (roundRunning && isBaseInCurrentMap(base))
            base.startRound();
    }

    public void unregisterBase(UUID id)
    {
        liveBases.remove(id);
        liveObjects.remove(id);
    }

    public void registerObject(ITeamObject object)
    {
        liveObjects.put(object.getObjectId(), object);
    }

    public void unregisterObject(UUID id)
    {
        liveObjects.remove(id);
    }

    public Optional<ITeamBase> getBase(UUID id)
    {
        return Optional.ofNullable(liveBases.get(id));
    }

    public List<ITeamBase> getBases(ResourceKey<Level> dimension)
    {
        return liveBases.values().stream().filter(base -> base.getDimension().equals(dimension))
            .sorted(Comparator.comparing(ITeamBase::getMapId).thenComparing(ITeamBase::getBaseName).thenComparing(ITeamBase::getObjectId)).toList();
    }

    public void disconnectObject(ITeamObject object)
    {
        UUID previous = object.getBaseId();
        if (previous != null)
            getBase(previous).ifPresent(base -> base.removeObject(object.getObjectId()));
        object.setBaseId(null);
        markDirty();
    }

    public Optional<ITeamObject> getObject(UUID id)
    {
        return Optional.ofNullable(liveObjects.get(id));
    }

    /** Every loaded base, flag and spawner, connected or not. */
    public List<ITeamObject> getObjects()
    {
        return List.copyOf(liveObjects.values());
    }

    public void assignBaseToMap(ITeamBase base, TeamsMap map)
    {
        getMap(base.getMapId()).ifPresent(old -> old.removeBase(base.getObjectId()));
        base.setMapId(map.getShortName());
        map.addBase(base.getObjectId(), BlockPos.containing(base.getTeamObjectPosition()));
        map.markCapturePoint(base.getObjectId(), base instanceof ITeamCapturePoint);
        markDirty();
    }

    public void connectObject(ITeamBase base, ITeamObject object)
    {
        UUID oldBase = object.getBaseId();
        if (oldBase != null)
            getBase(oldBase).ifPresent(previous -> previous.removeObject(object.getObjectId()));
        object.setBaseId(base.getObjectId());
        base.addObject(object.getObjectId());
        markDirty();
    }

    public void destroyObject(ITeamObject object)
    {
        if (object instanceof ITeamBase base)
            releaseBase(base);
        else
        {
            UUID baseId = object.getBaseId();
            if (baseId != null)
                getBase(baseId).ifPresent(base -> base.removeObject(object.getObjectId()));
            unregisterObject(object.getObjectId());
        }
        if (object instanceof net.minecraft.world.level.block.entity.BlockEntity blockEntity && blockEntity.getLevel() != null)
            TeamsObjectProtection.removeDirectly(blockEntity.getLevel(), blockEntity.getBlockPos(), () ->
            {
                object.destroyTeamObject();
                return true;
            });
        else
            object.destroyTeamObject();
        markDirty();
    }

    /**
     * Forgets a base that is going away for good: its map drops it, its chunk ticket is released
     * and the objects connected to it are left without a base. Does nothing for a base already
     * released, so removing the block or entity afterwards is harmless.
     */
    public void releaseBase(ITeamBase base)
    {
        if (!liveBases.containsKey(base.getObjectId()))
            return;
        TeamsMap map = getMap(base.getMapId()).orElse(null);
        if (map != null)
        {
            if (isBaseInCurrentMap(base) && server != null)
            {
                ServerLevel level = server.getLevel(map.getDimension());
                if (level != null)
                {
                    ChunkPos chunk = new ChunkPos(BlockPos.containing(base.getTeamObjectPosition()));
                    ChunkTicketPlatform.force(level, base.getObjectId(), chunk.x, chunk.z, false, true);
                }
            }
            map.removeBase(base.getObjectId());
        }
        for (UUID childId : List.copyOf(base.getObjectIds()))
            getObject(childId).ifPresent(child -> child.setBaseId(null));
        unregisterBase(base.getObjectId());
        markDirty();
    }

    public boolean isBaseInCurrentMap(ITeamBase base)
    {
        return getCurrentRound().map(round -> round.getMapId().equals(base.getMapId())).orElse(false);
    }

    @Nullable
    public Team getTeamForBase(@Nullable ITeamBase base)
    {
        return base == null ? null : getCurrentRound().map(round -> round.getTeam(base.getOwnerId() - 2)).orElse(null);
    }

    /** Resolves a flag's appearance outside a round only when the map's configured rounds agree on its owner. */
    @Nullable
    public Team getDisplayTeamForBase(@Nullable ITeamBase base)
    {
        if (base == null || base.getOwnerId() < TeamsRound.FIRST_TEAM_ID)
            return null;
        TeamsRound current = getCurrentRound().filter(round -> round.getMapId().equals(base.getMapId())).orElse(null);
        if (current != null)
            return current.getTeam(base.getOwnerId() - TeamsRound.FIRST_TEAM_ID);
        Team owner = null;
        for (TeamsRound round : getRounds())
        {
            if (!round.getMapId().equals(base.getMapId()))
                continue;
            Team candidate = round.getTeam(base.getOwnerId() - TeamsRound.FIRST_TEAM_ID);
            if (candidate == null || owner != null && !owner.equals(candidate))
                return null;
            owner = candidate;
        }
        return owner;
    }

    @Nullable
    public Flag getFlagCarriedBy(Entity carrier)
    {
        return liveBases.values().stream().map(ITeamBase::getFlag).filter(java.util.Objects::nonNull).filter(flag -> flag.isCarriedBy(carrier)).findFirst().orElse(null);
    }

    /** Whether the player carries a flag in a round whose carriers may not fly or glide. */
    public boolean isFlagFlightRestricted(Entity carrier)
    {
        return isRoundRunning() && getRoundRuleRuntime().rules().enabled(RoundRule.FLAG_NO_FLIGHT) && getFlagCarriedBy(carrier) != null;
    }

    /** The flags of the bases of the map being played. */
    public List<Flag> getFlags()
    {
        return liveBases.values().stream().filter(this::isBaseInCurrentMap).map(ITeamBase::getFlag).filter(java.util.Objects::nonNull).toList();
    }

    private void dropFlag(Entity carrier)
    {
        Flag flag = getFlagCarriedBy(carrier);
        if (flag != null)
        {
            int returnTicks = getCurrentGameType().filter(GameTypeCTF.class::isInstance).map(GameTypeCTF.class::cast).map(GameTypeCTF::getFlagReturnTimeSeconds).orElse(30) * 20;
            flag.drop(returnTicks);
        }
    }

    public void broadcast(Component message)
    {
        if (server != null)
            server.getPlayerList().broadcastSystemMessage(message, false);
    }

    /**
     * Tells every client which player class each player wears, so that classes with a
     * SkinOverride can be drawn on them. Players who prefer their own skin are left out.
     * Only sent when the assignment actually changed.
     */
    public void syncPlayerClassSkins(boolean force)
    {
        if (server == null)
            return;
        Map<UUID, PlayerClassSkin> current = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            PlayerData data = PlayerData.getInstance(player);
            PlayerClass playerClass = data.getPlayerClass();
            if (data.wearsClassSkin())
            {
                var variant = playerClass.getSkinOverrideVariants().get(data.getPlayerClassSkin());
                var texture = variant.texture() == null ? InfoType.loadSkinTexture(variant.name(), playerClass) : variant.texture();
                current.put(player.getUUID(), new PlayerClassSkin(playerClass.getShortName(), data.getPlayerClassSkin(), texture.toString()));
            }
        }
        if (!force && current.equals(lastSyncedPlayerClassSkins))
            return;
        lastSyncedPlayerClassSkins = current;
        PacketHandler.sendToAll(new PacketPlayerClassSkins(current));
    }

    public void syncPlayer(ServerPlayer player, PacketTeamsState.OpenScreen openScreen)
    {
        if (server != null && savedData != null)
            PacketHandler.sendTo(PacketTeamsState.create(this, player, openScreen), player);
    }

    public void syncLoadouts(ServerPlayer player, PacketLoadoutState.OpenScreen openScreen, int editLoadout, String revealedReward)
    {
        if (server != null && savedData != null)
        {
            PacketHandler.sendTo(PacketLoadoutState.create(this, player, openScreen, editLoadout, revealedReward), player);
            markDirty();
        }
    }

    public void markPlayerDataDirty()
    {
        markDirty();
    }

    public void syncAll(PacketTeamsState.OpenScreen openScreen)
    {
        if (server == null || savedData == null || server.getPlayerList().getPlayers().isEmpty())
            return;
        PacketTeamsState.SharedScoreboard shared = PacketTeamsState.createSharedScoreboard(this);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            PacketHandler.sendTo(PacketTeamsState.create(this, player, openScreen, shared), player);
    }

    private void updateActiveChunkTickets(boolean add)
    {
        if (server == null)
            return;
        TeamsMap map = getCurrentRound().flatMap(round -> getMap(round.getMapId())).orElse(null);
        if (map == null)
            return;
        ServerLevel level = server.getLevel(map.getDimension());
        if (level == null)
            return;
        map.getBasePositions().forEach((owner, position) ->
        {
            ChunkPos chunk = new ChunkPos(position);
            ChunkTicketPlatform.force(level, owner, chunk.x, chunk.z, add, true);
        });
    }

    public void applyArenaPreset()
    {
        explosionsBreakBlocks = driveablesBreakBlocks = vehiclesNeedFuel = armourDrops = false;
        bombsEnabled = shellsEnabled = bulletsEnabled = forceAdventureMode = overrideHunger = canBreakGuns = canBreakAAGuns = true;
        canBreakGlass = false;
        weaponDrops = EnumWeaponDrop.SMART_DROPS;
        mgLife = planeLife = vehicleLife = mechaLife = aaLife = 120;
        saveRuntime();
    }

    public void applySurvivalPreset()
    {
        explosionsBreakBlocks = driveablesBreakBlocks = bombsEnabled = shellsEnabled = bulletsEnabled = canBreakGuns = canBreakAAGuns = canBreakGlass = true;
        survivalCanBreakVehicles = survivalCanPlaceVehicles = armourDrops = vehiclesNeedFuel = true;
        forceAdventureMode = overrideHunger = false;
        weaponDrops = EnumWeaponDrop.DROPS;
        mgLife = planeLife = vehicleLife = mechaLife = aaLife = 0;
        saveRuntime();
    }

    private void ensureData()
    {
        if (savedData == null)
            throw new IllegalStateException("Teams data is unavailable before server start");
    }

    private void markDirty()
    {
        if (savedData != null)
            savedData.setDirty();
    }

    /** Takes over the state of a world. One manager serves every world a player opens, so nothing of the last one may stay. */
    private void loadRuntime(CompoundTag tag)
    {
        if (initialRuntime == null)
        {
            initialRuntime = new CompoundTag();
            writeRuntime(initialRuntime);
        }
        readRuntime(initialRuntime);
        if (!tag.isEmpty())
            readRuntime(tag);
    }

    private void readRuntime(CompoundTag tag)
    {
        bloodEffects = !tag.contains(NBT_BLOOD_EFFECTS) || tag.getBoolean(NBT_BLOOD_EFFECTS);
        bleeding = tag.getBoolean(NBT_BLEEDING);
        roundRuleDefaults = RoundRules.load(tag.getCompound("round_rule_defaults"));
        roundRuleRuntime.load(tag.getCompound("round_rule_state"));
        queuedRoundId = tag.hasUUID(NBT_QUEUED_ROUND) ? tag.getUUID(NBT_QUEUED_ROUND) : null;
        roundInstanceId = tag.hasUUID(NBT_ROUND_INSTANCE) ? tag.getUUID(NBT_ROUND_INSTANCE) : null;
        lastWinnerId = tag.getString(NBT_WINNER);
        lastRoundDecided = tag.getBoolean(NBT_ROUND_DECIDED);
        pacifism = tag.getBoolean(NBT_PACIFISM);
        movieProp = tag.getBoolean(NBT_MOVIE_PROP);
        alliedSpawnSharing = !tag.contains(NBT_ALLIED_SPAWN_SHARING) || tag.getBoolean(NBT_ALLIED_SPAWN_SHARING);
        seaLevelOverride = tag.contains(NBT_SEA_LEVEL) ? tag.getInt(NBT_SEA_LEVEL) : NO_SEA_LEVEL_OVERRIDE;
        enabled = !tag.contains(NBT_ENABLED) || tag.getBoolean(NBT_ENABLED);
        roundRunning = tag.getBoolean(NBT_ROUND_RUNNING);
        currentRoundId = tag.hasUUID(NBT_CURRENT_ROUND) ? tag.getUUID(NBT_CURRENT_ROUND) : null;
        rotationIndex = tag.getInt(NBT_ROTATION_INDEX);
        roundTimeLeftTicks = tag.getInt(NBT_TIME_LEFT);
        roundElapsedTicks = tag.getInt(NBT_ELAPSED);
        intermissionTicks = tag.getInt(NBT_INTERMISSION);
        intermissionPhase = readIntermissionPhase(tag);
        scoreDisplayTimeTicks = tag.contains(NBT_SCORE_DISPLAY_TIME) ? Math.max(0, tag.getInt(NBT_SCORE_DISPLAY_TIME)) : DEFAULT_INTERMISSION_PHASE_TICKS;
        rankUpdateTimeTicks = tag.contains(NBT_RANK_UPDATE_TIME) ? Math.max(0, tag.getInt(NBT_RANK_UPDATE_TIME)) : DEFAULT_INTERMISSION_PHASE_TICKS;
        votingTimeTicks = tag.contains(NBT_VOTING_TIME) ? Math.max(0, tag.getInt(NBT_VOTING_TIME)) : DEFAULT_INTERMISSION_PHASE_TICKS;
        motd = tag.contains(NBT_MOTD) ? tag.getString(NBT_MOTD) : DEFAULT_MOTD;
        autoBalanceIntervalTicks = tag.contains(NBT_AUTO_BALANCE_INTERVAL) ? Math.max(AUTO_BALANCE_WARNING_TICKS + 20, tag.getInt(NBT_AUTO_BALANCE_INTERVAL)) : DEFAULT_AUTO_BALANCE_INTERVAL_TICKS;
        voteOptionIds.clear();

        for (Tag value : tag.getList(NBT_VOTE_OPTIONS, Tag.TAG_COMPOUND))
        {
            CompoundTag option = (CompoundTag) value;
            if (option.hasUUID(NBT_ID))
                voteOptionIds.add(option.getUUID(NBT_ID));
        }

        restoreBlocks = tag.getBoolean("restore_blocks");
        bodyPartDamageModifiers = !tag.contains(NBT_BODY_PART_DAMAGE) || tag.getBoolean(NBT_BODY_PART_DAMAGE);
        setPlayerHealth(tag.getInt(NBT_PLAYER_HEALTH));
        setBotHealth(tag.getInt(NBT_BOT_HEALTH));
        if (tag.contains(NBT_EXPLOSIONS))
            explosionsBreakBlocks = tag.getBoolean(NBT_EXPLOSIONS);
        if (tag.contains(NBT_BREAK_GLASS))
            canBreakGlass = tag.getBoolean(NBT_BREAK_GLASS);
        if (tag.contains(NBT_BREAK_GUNS))
            canBreakGuns = canBreakAAGuns = tag.getBoolean(NBT_BREAK_GUNS);
        if (tag.contains(NBT_BREAK_AA_GUNS))
            canBreakAAGuns = tag.getBoolean(NBT_BREAK_AA_GUNS);
        if (tag.contains(NBT_DRIVEABLES_BREAK_BLOCKS))
            driveablesBreakBlocks = tag.getBoolean(NBT_DRIVEABLES_BREAK_BLOCKS);
        if (tag.contains(NBT_BOMBS))
            bombsEnabled = tag.getBoolean(NBT_BOMBS);
        if (tag.contains(NBT_SHELLS))
            shellsEnabled = tag.getBoolean(NBT_SHELLS);
        if (tag.contains(NBT_BULLETS))
            bulletsEnabled = tag.getBoolean(NBT_BULLETS);
        if (tag.contains(NBT_ADVENTURE))
            forceAdventureMode = tag.getBoolean(NBT_ADVENTURE);
        if (tag.contains(NBT_ARMOUR_DROPS))
            armourDrops = tag.getBoolean(NBT_ARMOUR_DROPS);
        if (tag.contains(NBT_KEEP_BROKEN_ARMOR))
            keepBrokenArmor = tag.getBoolean(NBT_KEEP_BROKEN_ARMOR);
        if (tag.contains(NBT_FUEL))
            vehiclesNeedFuel = tag.getBoolean(NBT_FUEL);
        vehiclesCanZoom = tag.contains(NBT_VEHICLES_CAN_ZOOM) && tag.getBoolean(NBT_VEHICLES_CAN_ZOOM);
        regeneration = !tag.contains(NBT_REGENERATION) || tag.getBoolean(NBT_REGENERATION);
        setPlayerRegenSeconds(tag.contains("playerRegenSeconds") ? tag.getInt("playerRegenSeconds") : 5);
        setBotRegenSeconds(tag.contains("botRegenSeconds") ? tag.getInt("botRegenSeconds") : 5);
        spawnProtectionSeconds = tag.contains(NBT_SPAWN_PROTECTION) ? Mth.clamp(tag.getInt(NBT_SPAWN_PROTECTION), 0, MAX_SPAWN_PROTECTION_SECONDS) : DEFAULT_SPAWN_PROTECTION_SECONDS;
        if (tag.contains(NBT_OVERRIDE_HUNGER))
            overrideHunger = tag.getBoolean(NBT_OVERRIDE_HUNGER);
        if (tag.contains(NBT_BREAK_VEHICLES))
            survivalCanBreakVehicles = tag.getBoolean(NBT_BREAK_VEHICLES);
        if (tag.contains(NBT_PLACE_VEHICLES))
            survivalCanPlaceVehicles = tag.getBoolean(NBT_PLACE_VEHICLES);
        if (tag.contains(NBT_WEAPON_DROPS))
        {
            int ordinal = tag.getInt(NBT_WEAPON_DROPS);
            weaponDrops = EnumWeaponDrop.values()[Math.max(0, Math.min(EnumWeaponDrop.values().length - 1, ordinal))];
        }

        mgLife = tag.contains(NBT_MG_LIFE) ? tag.getInt(NBT_MG_LIFE) : mgLife;
        planeLife = tag.contains(NBT_PLANE_LIFE) ? tag.getInt(NBT_PLANE_LIFE) : planeLife;
        vehicleLife = tag.contains(NBT_VEHICLE_LIFE) ? tag.getInt(NBT_VEHICLE_LIFE) : vehicleLife;
        mechaLife = tag.contains(NBT_MECHA_LIFE) ? tag.getInt(NBT_MECHA_LIFE) : mechaLife;
        aaLife = tag.contains(NBT_AA_LIFE) ? tag.getInt(NBT_AA_LIFE) : aaLife;
        corpses = tag.getBoolean(NBT_CORPSES);
        setCorpseLife(tag.getInt(NBT_CORPSE_LIFE));
        setBloodLife(tag.getInt(NBT_BLOOD_LIFE));
        voting = tag.contains(NBT_VOTING) && tag.getBoolean(NBT_VOTING);
        roundsGenerator = tag.contains(NBT_ROUNDS_GENERATOR) && tag.getBoolean(NBT_ROUNDS_GENERATOR);
        currentLoadoutPoolId = tag.getString(NBT_LOADOUT_POOL);
        experienceMultiplier = tag.contains(NBT_EXPERIENCE_MULTIPLIER) ? Math.max(0F, tag.getFloat(NBT_EXPERIENCE_MULTIPLIER)) : 1F;

        teamScores.clear();
        for (String key : tag.getCompound(NBT_SCORES).getAllKeys())
            teamScores.put(key, tag.getCompound(NBT_SCORES).getInt(key));

        for (com.flansmodultimate.common.teams.GameType type : com.flansmodultimate.common.teams.GameType.values())
            type.loadSettings(tag);
    }

    /**
     * Reads the intermission stage, understanding worlds saved before the stage was split.
     *
     * <p>
     * Those only recorded whether voting had started, so a break in progress resumes at
     * voting or at the scoreboard rather than restarting the whole sequence.
     * </p>
     */
    private static IntermissionPhase readIntermissionPhase(CompoundTag tag)
    {
        if (tag.contains(NBT_INTERMISSION_PHASE, Tag.TAG_STRING))
        {
            String name = tag.getString(NBT_INTERMISSION_PHASE);
            for (IntermissionPhase phase : IntermissionPhase.values())
                if (phase.name().equals(name))
                    return phase;
        }
        boolean legacyVoting = tag.contains(NBT_INTERMISSION_VOTING_PHASE) ? tag.getBoolean(NBT_INTERMISSION_VOTING_PHASE) : !tag.getList(NBT_VOTE_OPTIONS, Tag.TAG_COMPOUND).isEmpty();
        if (legacyVoting)
            return IntermissionPhase.VOTING;
        return tag.getInt(NBT_INTERMISSION) > 0 ? IntermissionPhase.SCORES : IntermissionPhase.NONE;
    }

    private void saveRuntime()
    {
        if (savedData == null)
            return;

        writeRuntime(savedData.runtime);
        markDirty();
    }

    private void writeRuntime(CompoundTag tag)
    {
        tag.put("round_rule_defaults", roundRuleDefaults.save());
        tag.put("round_rule_state", roundRuleRuntime.save());
        tag.putBoolean(NBT_ENABLED, enabled);
        tag.putBoolean(NBT_ROUND_RUNNING, roundRunning);

        if (currentRoundId == null)
            tag.remove(NBT_CURRENT_ROUND);
        else
            tag.putUUID(NBT_CURRENT_ROUND, currentRoundId);

        tag.putInt(NBT_ROTATION_INDEX, rotationIndex);
        if (queuedRoundId == null)
            tag.remove(NBT_QUEUED_ROUND);
        else
            tag.putUUID(NBT_QUEUED_ROUND, queuedRoundId);
        if (roundInstanceId == null)
            tag.remove(NBT_ROUND_INSTANCE);
        else
            tag.putUUID(NBT_ROUND_INSTANCE, roundInstanceId);
        tag.putString(NBT_WINNER, lastWinnerId);
        tag.putBoolean(NBT_ROUND_DECIDED, lastRoundDecided);
        tag.putBoolean(NBT_PACIFISM, pacifism);
        tag.putBoolean(NBT_MOVIE_PROP, movieProp);
        tag.putBoolean(NBT_BLOOD_EFFECTS, bloodEffects);
        tag.putBoolean(NBT_BLEEDING, bleeding);
        tag.putBoolean(NBT_ALLIED_SPAWN_SHARING, alliedSpawnSharing);
        if (seaLevelOverride == NO_SEA_LEVEL_OVERRIDE)
            tag.remove(NBT_SEA_LEVEL);
        else
            tag.putInt(NBT_SEA_LEVEL, seaLevelOverride);
        tag.putInt(NBT_TIME_LEFT, roundTimeLeftTicks);
        tag.putInt(NBT_ELAPSED, roundElapsedTicks);
        tag.putInt(NBT_INTERMISSION, intermissionTicks);
        tag.putString(NBT_INTERMISSION_PHASE, intermissionPhase.name());
        tag.putInt(NBT_SCORE_DISPLAY_TIME, scoreDisplayTimeTicks);
        tag.putInt(NBT_RANK_UPDATE_TIME, rankUpdateTimeTicks);
        tag.putInt(NBT_VOTING_TIME, votingTimeTicks);
        tag.putString(NBT_MOTD, motd);
        tag.putInt(NBT_AUTO_BALANCE_INTERVAL, autoBalanceIntervalTicks);
        ListTag voteOptions = new ListTag();

        for (UUID id : voteOptionIds)
        {
            CompoundTag option = new CompoundTag();
            option.putUUID(NBT_ID, id);
            voteOptions.add(option);
        }

        tag.put(NBT_VOTE_OPTIONS, voteOptions);
        tag.putBoolean("restore_blocks", restoreBlocks);
        tag.putBoolean(NBT_BODY_PART_DAMAGE, bodyPartDamageModifiers);
        tag.putInt(NBT_PLAYER_HEALTH, playerHealth);
        tag.putInt(NBT_BOT_HEALTH, botHealth);
        tag.putBoolean(NBT_EXPLOSIONS, explosionsBreakBlocks);
        tag.putBoolean(NBT_BREAK_GLASS, canBreakGlass);
        tag.putBoolean(NBT_BREAK_GUNS, canBreakGuns);
        tag.putBoolean(NBT_BREAK_AA_GUNS, canBreakAAGuns);
        tag.putBoolean(NBT_DRIVEABLES_BREAK_BLOCKS, driveablesBreakBlocks);
        tag.putBoolean(NBT_BOMBS, bombsEnabled);
        tag.putBoolean(NBT_SHELLS, shellsEnabled);
        tag.putBoolean(NBT_BULLETS, bulletsEnabled);
        tag.putBoolean(NBT_ADVENTURE, forceAdventureMode);
        tag.putBoolean(NBT_ARMOUR_DROPS, armourDrops);
        tag.putBoolean(NBT_KEEP_BROKEN_ARMOR, keepBrokenArmor);
        tag.putBoolean(NBT_FUEL, vehiclesNeedFuel);
        tag.putBoolean(NBT_VEHICLES_CAN_ZOOM, vehiclesCanZoom);
        tag.putBoolean(NBT_OVERRIDE_HUNGER, overrideHunger);
        tag.putBoolean(NBT_REGENERATION, regeneration);
        tag.putInt("playerRegenSeconds", playerRegenSeconds);
        tag.putInt("botRegenSeconds", botRegenSeconds);
        tag.putInt(NBT_SPAWN_PROTECTION, spawnProtectionSeconds);
        tag.putBoolean(NBT_BREAK_VEHICLES, survivalCanBreakVehicles);
        tag.putBoolean(NBT_PLACE_VEHICLES, survivalCanPlaceVehicles);
        tag.putInt(NBT_WEAPON_DROPS, weaponDrops.ordinal());
        tag.putInt(NBT_MG_LIFE, mgLife);
        tag.putInt(NBT_PLANE_LIFE, planeLife);
        tag.putInt(NBT_VEHICLE_LIFE, vehicleLife);
        tag.putInt(NBT_MECHA_LIFE, mechaLife);
        tag.putInt(NBT_AA_LIFE, aaLife);
        tag.putBoolean(NBT_CORPSES, corpses);
        tag.putInt(NBT_CORPSE_LIFE, corpseLife);
        tag.putInt(NBT_BLOOD_LIFE, bloodLife);
        tag.putBoolean(NBT_VOTING, voting);
        tag.putBoolean(NBT_ROUNDS_GENERATOR, roundsGenerator);
        tag.putString(NBT_LOADOUT_POOL, currentLoadoutPoolId);
        tag.putFloat(NBT_EXPERIENCE_MULTIPLIER, experienceMultiplier);

        CompoundTag scores = new CompoundTag();
        teamScores.forEach(scores::putInt);
        tag.put(NBT_SCORES, scores);

        for (com.flansmodultimate.common.teams.GameType type : com.flansmodultimate.common.teams.GameType.values())
            type.saveSettings(tag);
    }
}
