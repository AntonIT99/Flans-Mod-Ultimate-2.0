package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.factions.FlansFactions;
import com.flansmodultimate.api.factions.IFlansFaction;
import com.wolffsmod.npcs.platform.world.NpcSavedData;
import noppes.npcs.controllers.FactionController;
import noppes.npcs.controllers.data.Faction;
import noppes.npcs.controllers.data.PlayerData;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.*;
import java.util.stream.Collectors;

/**
 * The Custom NPCs factions each player belongs to, any factions but those of Teams rounds, and when each player last left
 * each faction. A player may belong to several that are not at war with each other. A faction treats its members, and the
 * members of factions it is at war or allied with, by that rather than by faction points alone, in Teams rounds or not;
 * see {@link FactionStance}. Memberships of {@link PredefinedFactions} are the main mod's and only kept there; the static
 * methods cover both kinds. Saved with the world. Server thread.
 */
public final class FactionMembers extends NpcSavedData
{
    private static final String ID = "wolffsmodnpcs_faction_members";
    private static final String NBT_MEMBERS = "members";
    private static final String NBT_LEFT = "left";
    private static final String KEY = "faction.";
    /** How Custom NPCs factions stand toward each other. */
    @SuppressWarnings("unused") // Reached through FactionMixin, which IntelliJ does not see as an entry point.
    private static final FactionStance.Relations RELATIONS = new FactionStance.Relations()
    {
        @Override
        public boolean attacks(int faction, int other)
        {
            return BattleFactions.attacks(faction, other);
        }

        @Override
        public boolean allied(int faction, int other)
        {
            FactionController controller = FactionController.instance;
            return FactionRelations.allied(controller.getFaction(faction), controller.getFaction(other));
        }
    };

    private final Map<UUID, Set<Integer>> members = new HashMap<>();
    /** The game time each player last left each faction, by faction id. */
    private final Map<UUID, Map<Integer, Long>> left = new HashMap<>();

    public static FactionMembers get(MinecraftServer server)
    {
        return NpcSavedData.computeIfAbsent(server.overworld(), ID, () -> adopting(BattleFactions.get(server).takeLegacyMembers()), FactionMembers::load);
    }

    /** A new store with the members battle factions kept before membership moved here. */
    static FactionMembers adopting(Map<UUID, Integer> legacy)
    {
        FactionMembers data = new FactionMembers();
        legacy.forEach((player, faction) -> data.set(player, faction, true));
        if (!legacy.isEmpty())
            data.setDirty();
        return data;
    }

    /** The factions a player belongs to that are kept here. */
    Set<Integer> stored(UUID player)
    {
        return Collections.unmodifiableSet(members.getOrDefault(player, Set.of()));
    }

    /** Makes a player belong to a faction kept here or not. */
    void set(UUID player, int faction, boolean member)
    {
        if (member)
            members.computeIfAbsent(player, id -> new TreeSet<>()).add(faction);
        else if (members.containsKey(player))
        {
            members.get(player).remove(faction);
            if (members.get(player).isEmpty())
                members.remove(player);
        }
        setDirty();
    }

    int storedCount(int faction)
    {
        return (int) members.values().stream().filter(own -> own.contains(faction)).count();
    }

    /** Takes every member out of a faction, for another place to keep them. */
    List<UUID> release(int faction)
    {
        List<UUID> released = members.entrySet().stream().filter(entry -> entry.getValue().contains(faction)).map(Map.Entry::getKey).toList();
        released.forEach(player -> set(player, faction, false));
        return released;
    }

    // --- Belonging ---

    /** Every faction a player belongs to that still exists. */
    public static Set<Integer> factionsOf(MinecraftServer server, UUID player)
    {
        Set<Integer> own = new TreeSet<>();
        for (int faction : get(server).stored(player))
            if (FactionController.instance.getFaction(faction) != null)
                own.add(faction);
        for (ResourceLocation faction : FlansFactions.getMemberships(server, player))
            PredefinedFactions.customFaction(server, faction).ifPresent(shown -> own.add(shown.id));
        return own;
    }

    public static boolean isMember(MinecraftServer server, UUID player, int faction)
    {
        return factionsOf(server, player).contains(faction);
    }

    /** The factions a player fights for: theirs, without those at war with another of theirs until they have chosen. */
    public static Set<Integer> standsFor(MinecraftServer server, UUID player)
    {
        Set<Integer> own = factionsOf(server, player);
        return own.stream().filter(faction -> enemies(faction, own).isEmpty()).collect(Collectors.toCollection(TreeSet::new));
    }

    public static int memberCount(MinecraftServer server, int faction)
    {
        return PredefinedFactions.of(server, faction).map(predefined -> FlansFactions.countMembers(server, predefined.getId())).orElseGet(() -> get(server).storedCount(faction));
    }

    /** Those of a player's factions that are at war with a faction. */
    private static List<Integer> enemies(int faction, Set<Integer> own)
    {
        return own.stream().filter(other -> other != faction && FactionStance.atWar(RELATIONS, faction, other)).toList();
    }

    /** Takes a player out of a faction, whatever its rules and without consequences. */
    public static void dismiss(MinecraftServer server, UUID player, int faction)
    {
        belong(server, player, faction, false);
    }

    /**
     * Makes a player a member of a faction, whatever its joining rules. They leave their factions at war with it, without a
     * penalty.
     *
     * @return the factions left
     */
    public static List<Faction> enlist(MinecraftServer server, UUID player, Faction faction)
    {
        List<Integer> enemies = enemies(faction.id, factionsOf(server, player));
        enemies.forEach(enemy -> dismiss(server, player, enemy));
        belong(server, player, faction.id, true);
        return enemies.stream().map(FactionController.instance::getFaction).toList();
    }

    private static void belong(MinecraftServer server, UUID player, int faction, boolean member)
    {
        Optional<IFlansFaction> predefined = PredefinedFactions.of(server, faction);
        if (predefined.isPresent())
            FlansFactions.setMember(server, player, predefined.get().getId(), member);
        else
            get(server).set(player, faction, member);
    }

    /** Notes that a player left a faction at the given game time. */
    void markLeft(UUID player, int faction, long gameTime)
    {
        left.computeIfAbsent(player, id -> new HashMap<>()).put(faction, gameTime);
        setDirty();
    }

    /** The game ticks since a player last left a faction, or empty if they never did. */
    public static OptionalLong ticksSinceLeft(ServerPlayer player, int faction)
    {
        return PredefinedFactions.of(player.server, faction).map(predefined -> FlansFactions.ticksSinceLeft(player.server, player.getUUID(), predefined.getId()))
            .orElseGet(() -> get(player.server).ticksSinceLeft(player.getUUID(), faction, player.server.overworld().getGameTime()));
    }

    OptionalLong ticksSinceLeft(UUID player, int faction, long gameTime)
    {
        Long time = left.getOrDefault(player, Map.of()).get(faction);
        return time == null ? OptionalLong.empty() : OptionalLong.of(Math.max(0, gameTime - time));
    }

    // --- Stance ---

    /**
     * How a faction treats a player, by the factions the player belongs to and the player's own points with it, in Teams
     * rounds or not. Empty to leave it to Custom NPCs' faction points, as for players of no faction unless a managed
     * faction is neutral to them, and on clients.
     */
    public static Optional<BotFactions.Stance> stance(int factionId, Player player)
    {
        MinecraftServer server = player.getServer();
        if (player.level().isClientSide || server == null)
            return Optional.empty();
        Faction faction = FactionController.instance.getFaction(factionId);
        if (faction == null)
            return Optional.empty();
        Optional<BattleFactions.Managed> managed = BattleFactions.get(server).managed(factionId);
        Set<Integer> own = factionsOf(server, player.getUUID());
        boolean grudge = !own.isEmpty() && points(player, faction) < faction.neutralPoints;
        FactionStance.Standing standing = new FactionStance.Standing(own, grudge, player.getAbilities().instabuild);
        BattleFactions.Outsiders outsiders = managed.map(BattleFactions.Managed::getOutsiders).orElse(BattleFactions.Outsiders.POINTS);
        return FactionStance.resolve(managed.isPresent() && BattleFactions.atRest(), factionId, standing, RELATIONS, outsiders);
    }

    // --- Joining and leaving ---

    /** Why a faction refuses to take a player who asks to join it by themselves, or empty when it takes them. */
    public static Optional<FactionJoining.Refusal> refusal(ServerPlayer player, Faction faction)
    {
        FactionJoining joining = FactionJoining.of(faction);
        OptionalLong since = ticksSinceLeft(player, faction.id);
        return FactionJoining.refusal(joining.wolffsmodnpcsJoinRule(), faction.hideFaction, points(player, faction), faction.neutralPoints, faction.friendlyPoints,
            joining.wolffsmodnpcsRejoinCooldown(), since.orElse(Long.MAX_VALUE), !enemiesOf(player, faction).isEmpty());
    }

    /** The names of a player's factions that are at war with a faction, which they have to leave before they may join it. */
    static List<String> enemiesOf(ServerPlayer player, Faction faction)
    {
        return enemies(faction.id, factionsOf(player.server, player.getUUID())).stream().map(id -> FactionController.instance.getFaction(id).name).toList();
    }

    /**
     * Makes a player a member of a faction by their own choice, once {@link #refusal} has let them.
     *
     * @return why the main mod refuses a predefined faction after all, or empty when the player belongs to it now
     */
    public static Optional<Component> join(ServerPlayer player, Faction faction)
    {
        Optional<IFlansFaction> predefined = PredefinedFactions.of(player.server, faction.id);
        if (predefined.isPresent())
            return FlansFactions.join(player, predefined.get().getId());
        get(player.server).set(player.getUUID(), faction.id, true);
        return Optional.empty();
    }

    /**
     * Takes a player out of a faction by their own choice: they lose the faction's leave penalty in points with it and may
     * join it again only after its rejoin cooldown.
     *
     * @return whether they belonged to it
     */
    public static boolean leave(ServerPlayer player, Faction faction)
    {
        if (!isMember(player.server, player.getUUID(), faction.id))
            return false;
        Optional<IFlansFaction> predefined = PredefinedFactions.of(player.server, faction.id);
        if (predefined.isPresent())
            return FlansFactions.leave(player, predefined.get().getId());
        depart(player.server, player.getUUID(), faction.id);
        payForLeaving(player, faction);
        return true;
    }

    private static void depart(MinecraftServer server, UUID player, int faction)
    {
        FactionMembers data = get(server);
        data.set(player, faction, false);
        data.markLeft(player, faction, server.overworld().getGameTime());
    }

    /** Takes the leave penalty of a faction from a player who left it, and tells them. */
    static void payForLeaving(ServerPlayer player, Faction faction)
    {
        int penalty = leavePenalty(faction);
        if (penalty <= 0)
            return;
        addPoints(player, faction, -penalty);
        player.sendSystemMessage(BotCommands.text(KEY + "leave_cost", faction.name, penalty));
    }

    /** The points leaving a faction by choice costs. */
    public static int leavePenalty(Faction faction)
    {
        return Math.max(0, FactionJoining.of(faction).wolffsmodnpcsLeavePenalty());
    }

    /** Throws a player out of a faction once their points with it fall below its neutral points. */
    public static void expelIfHated(Player player, int factionId)
    {
        MinecraftServer server = player.getServer();
        if (!(player instanceof ServerPlayer serverPlayer) || server == null)
            return;
        Faction faction = FactionController.instance.getFaction(factionId);
        if (faction == null || !isMember(server, player.getUUID(), factionId) || points(player, faction) >= faction.neutralPoints)
            return;
        PredefinedFactions.of(server, factionId).ifPresentOrElse(predefined -> FlansFactions.expel(server, player.getUUID(), predefined.getId()), () -> depart(server, player.getUUID(), factionId));
        serverPlayer.sendSystemMessage(BotCommands.text(KEY + "expelled", faction.name));
    }

    // --- Players between two fronts ---

    /** Tells the members of both factions who are online that the two are at war and that they have to choose. */
    public static void warnOfWar(MinecraftServer server, Faction faction, Faction other)
    {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (factionsOf(server, player.getUUID()).containsAll(List.of(faction.id, other.id)))
                warnOfWar(player, faction, other);
    }

    /** Tells a player who arrives which of their factions are at war with each other. */
    public static void warnOfWars(ServerPlayer player)
    {
        Set<Integer> own = factionsOf(player.server, player.getUUID());
        for (int faction : own)
            for (int enemy : enemies(faction, own))
                if (faction < enemy)
                    warnOfWar(player, FactionController.instance.getFaction(faction), FactionController.instance.getFaction(enemy));
    }

    private static void warnOfWar(ServerPlayer player, Faction faction, Faction other)
    {
        // The main mod speaks for two of its own.
        if (!PredefinedFactions.isPredefined(faction.id) || !PredefinedFactions.isPredefined(other.id))
            player.sendSystemMessage(BotCommands.text(KEY + "divided", faction.name, other.name).copy().withStyle(ChatFormatting.YELLOW));
    }

    private static int points(Player player, Faction faction)
    {
        return PlayerData.get(player).factionData.getFactionPoints(player, faction.id);
    }

    private static void addPoints(Player player, Faction faction, int points)
    {
        PlayerData data = PlayerData.get(player);
        data.factionData.increasePoints(player, faction.id, points);
        data.updateClient = true;
    }

    // --- Saving ---

    @Override
    @NotNull
    public CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        CompoundTag memberTag = new CompoundTag();
        members.forEach((player, factions) -> memberTag.putIntArray(player.toString(), factions.stream().mapToInt(Integer::intValue).toArray()));
        tag.put(NBT_MEMBERS, memberTag);
        CompoundTag leftTag = new CompoundTag();
        left.forEach((player, factions) ->
        {
            CompoundTag times = new CompoundTag();
            factions.forEach((faction, time) -> times.putLong(Integer.toString(faction), time));
            leftTag.put(player.toString(), times);
        });
        tag.put(NBT_LEFT, leftTag);
        return tag;
    }

    // NpcSavedData passes the registries; this store holds no registry data.
    @SuppressWarnings("unused")
    static FactionMembers load(CompoundTag tag, HolderLookup.Provider registries)
    {
        FactionMembers data = new FactionMembers();
        CompoundTag memberTag = tag.getCompound(NBT_MEMBERS);
        for (String player : memberTag.getAllKeys())
        {
            // One number is from when a player could only belong to one faction.
            int[] factions = memberTag.contains(player, Tag.TAG_INT) ? new int[]{memberTag.getInt(player)} : memberTag.getIntArray(player);
            BattleFactions.parseUuid(player).ifPresent(id -> Arrays.stream(factions).forEach(faction -> data.members.computeIfAbsent(id, key -> new TreeSet<>()).add(faction)));
        }
        CompoundTag leftTag = tag.getCompound(NBT_LEFT);
        for (String player : leftTag.getAllKeys())
        {
            CompoundTag times = leftTag.getCompound(player);
            BattleFactions.parseUuid(player).ifPresent(id ->
            {
                for (String faction : times.getAllKeys())
                    parseInt(faction).ifPresent(factionId -> data.left.computeIfAbsent(id, key -> new HashMap<>()).put(factionId, times.getLong(faction)));
            });
        }
        return data;
    }

    private static OptionalInt parseInt(String value)
    {
        try
        {
            return OptionalInt.of(Integer.parseInt(value));
        }
        catch (NumberFormatException e)
        {
            return OptionalInt.empty();
        }
    }
}
