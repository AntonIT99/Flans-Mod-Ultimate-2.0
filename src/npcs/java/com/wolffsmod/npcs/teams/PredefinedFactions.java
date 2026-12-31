package com.wolffsmod.npcs.teams;

import com.flansmodultimate.api.factions.FactionRelation;
import com.flansmodultimate.api.factions.FlansFactions;
import com.flansmodultimate.api.factions.IFactionsListener;
import com.flansmodultimate.api.factions.IFlansFaction;
import com.wolffsmod.npcs.platform.world.NpcSavedData;
import noppes.npcs.CustomNpcs;
import noppes.npcs.controllers.FactionController;
import noppes.npcs.controllers.data.Faction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/**
 * The factions content packs bring, as Custom NPCs factions. The main mod decides which there are, how they stand toward
 * each other, their colours, their waiting times and who belongs to them; this class only remembers which Custom NPCs
 * faction shows each of them, and carries changes made on either side to the other. They keep their names, cannot be
 * deleted, and are made again when missing. Server thread.
 */
public final class PredefinedFactions extends NpcSavedData
{
    private static final String ID = "wolffsmodnpcs_predefined_factions";
    private static final String NBT_FACTIONS = "factions";
    /** The points leaving one costs until a builder says otherwise. */
    private static final int LEAVE_PENALTY = 200;
    /** Whether a change is being carried over, which must not come back as a change of its own. */
    private static boolean carrying;

    /** The Custom NPCs faction of each faction, by its id. */
    private final Map<String, Integer> factions = new HashMap<>();

    /** Hears of the main mod's factions, and answers for Custom NPCs when a player wants to join one. */
    private static final class Listener implements IFactionsListener
    {
        @Override
        public void factionsChanged(MinecraftServer server)
        {
            if (!carrying)
                carry(server);
        }

        @Override
        public Optional<Component> refuse(ServerPlayer player, IFlansFaction faction)
        {
            return customFaction(player.server, faction.getId()).flatMap(shown -> FactionMembers.refusal(player, shown).map(refusal -> FactionCommands.refused(refusal, player, shown)));
        }

        @Override
        public void left(ServerPlayer player, IFlansFaction faction)
        {
            customFaction(player.server, faction.getId()).ifPresent(shown -> FactionMembers.payForLeaving(player, shown));
        }
    }

    public static void register()
    {
        FlansFactions.addListener(new Listener());
    }

    static PredefinedFactions get(MinecraftServer server)
    {
        return NpcSavedData.computeIfAbsent(server.overworld(), ID, PredefinedFactions::new, PredefinedFactions::load);
    }

    // --- Which is which ---

    /** The predefined faction a Custom NPCs faction shows, or empty for any other. */
    static Optional<IFlansFaction> of(MinecraftServer server, int factionId)
    {
        for (Map.Entry<String, Integer> entry : get(server).factions.entrySet())
            if (entry.getValue() == factionId)
                return Optional.ofNullable(ResourceLocation.tryParse(entry.getKey())).flatMap(FlansFactions::getFaction);
        return Optional.empty();
    }

    /** The Custom NPCs faction that shows a predefined one. */
    static Optional<Faction> customFaction(MinecraftServer server, ResourceLocation id)
    {
        return Optional.ofNullable(get(server).factions.get(id.toString())).map(FactionController.instance::getFaction);
    }

    /** Whether a Custom NPCs faction shows a predefined one, which cannot be deleted. */
    public static boolean isPredefined(int factionId)
    {
        return running().flatMap(server -> of(server, factionId)).isPresent();
    }

    /** The server once the main mod has its factions, which is after Custom NPCs has loaded its own. */
    private static Optional<MinecraftServer> running()
    {
        return FlansFactions.getFactions().isEmpty() ? Optional.empty() : Optional.ofNullable(CustomNpcs.Server);
    }

    // --- From the main mod to Custom NPCs ---

    /** Makes the Custom NPCs factions show what the main mod says, creating those that are missing. */
    private static void carry(MinecraftServer server)
    {
        FactionController controller = FactionController.instance;
        if (controller == null)
            return;
        carrying = true;
        try
        {
            Map<ResourceLocation, Faction> shown = new LinkedHashMap<>();
            Set<Faction> changed = new LinkedHashSet<>();
            for (IFlansFaction faction : FlansFactions.getFactions())
                shown.put(faction.getId(), customFaction(server, faction.getId()).orElseGet(() ->
                {
                    Faction created = get(server).create(server, faction);
                    changed.add(created);
                    return created;
                }));
            for (IFlansFaction faction : FlansFactions.getFactions())
                if (show(faction, shown))
                    changed.add(shown.get(faction.getId()));
            changed.forEach(controller::saveFaction);
        }
        finally
        {
            carrying = false;
        }
    }

    /** Takes over a Custom NPCs faction of that name, with its members, or makes a new one that anybody may join. */
    private Faction create(MinecraftServer server, IFlansFaction faction)
    {
        Faction shown = FactionController.instance.getFactionFromName(faction.getName());
        if (shown == null)
            shown = (Faction) FactionController.instance.create(faction.getName(), faction.getColour());
        shown.hideFaction = false;
        FactionJoining joining = FactionJoining.of(shown);
        joining.wolffsmodnpcsSetJoinRule(FactionJoining.Rule.OPEN);
        joining.wolffsmodnpcsSetLeavePenalty(LEAVE_PENALTY);
        FactionMembers.get(server).release(shown.id).forEach(player -> FlansFactions.setMember(server, player, faction.getId(), true));
        factions.put(faction.getId().toString(), shown.id);
        setDirty();
        return shown;
    }

    /** @return whether anything about the Custom NPCs faction had to change */
    private static boolean show(IFlansFaction faction, Map<ResourceLocation, Faction> all)
    {
        Faction shown = all.get(faction.getId());
        boolean changed = !shown.name.equals(faction.getName()) || shown.color != faction.getColour();
        shown.name = faction.getName();
        shown.color = faction.getColour();
        FactionJoining joining = FactionJoining.of(shown);
        if (joining.wolffsmodnpcsRejoinCooldown() != faction.getRejoinMinutes())
        {
            joining.wolffsmodnpcsSetRejoinCooldown(faction.getRejoinMinutes());
            changed = true;
        }
        for (Map.Entry<ResourceLocation, Faction> other : all.entrySet())
        {
            if (other.getKey().equals(faction.getId()))
                continue;
            FactionRelation relation = faction.getRelation(other.getKey());
            changed |= include(shown.attackFactions, other.getValue().id, relation == FactionRelation.ENEMY);
            changed |= include(FactionAllies.of(shown), other.getValue().id, relation == FactionRelation.ALLIED);
        }
        return changed;
    }

    private static boolean include(Set<Integer> ids, int id, boolean included)
    {
        return included ? ids.add(id) : ids.remove(id);
    }

    // --- From Custom NPCs to the main mod ---

    /** Before Custom NPCs saves a faction: a predefined one keeps its name, whatever a builder typed. */
    public static void saving(Faction faction)
    {
        if (!carrying)
            running().flatMap(server -> of(server, faction.id)).ifPresent(predefined -> faction.name = predefined.getName());
    }

    /** After Custom NPCs saved a faction: hands a builder's changes to a predefined one to the main mod. */
    public static void saved(Faction faction)
    {
        if (carrying)
            return;
        running().ifPresent(server -> of(server, faction.id).ifPresent(predefined -> hand(server, faction, predefined)));
    }

    private static void hand(MinecraftServer server, Faction faction, IFlansFaction predefined)
    {
        // Read first: every change handed over could otherwise reset the ones still to come.
        Map<ResourceLocation, FactionRelation> relations = new LinkedHashMap<>();
        for (IFlansFaction other : FlansFactions.getFactions())
            if (!other.getId().equals(predefined.getId()))
                customFaction(server, other.getId()).ifPresent(shown -> relations.put(other.getId(), relation(faction, shown.id)));
        int colour = faction.color & 0xFFFFFF;
        int minutes = FactionJoining.of(faction).wolffsmodnpcsRejoinCooldown();
        carrying = true;
        try
        {
            relations.forEach((other, relation) -> FlansFactions.setRelation(server, predefined.getId(), other, relation));
            FlansFactions.setColour(server, predefined.getId(), colour);
            FlansFactions.setRejoinMinutes(server, predefined.getId(), minutes);
        }
        finally
        {
            carrying = false;
        }
        carry(server);
    }

    private static FactionRelation relation(Faction faction, int other)
    {
        if (faction.attackFactions.contains(other))
            return FactionRelation.ENEMY;
        return FactionAllies.of(faction).contains(other) ? FactionRelation.ALLIED : FactionRelation.NEUTRAL;
    }

    // --- Saving ---

    @Override
    @NotNull
    public CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        CompoundTag saved = new CompoundTag();
        factions.forEach(saved::putInt);
        tag.put(NBT_FACTIONS, saved);
        return tag;
    }

    // NpcSavedData passes the registries; this store holds only ids.
    @SuppressWarnings("unused")
    static PredefinedFactions load(CompoundTag tag, @Nullable HolderLookup.Provider registries)
    {
        PredefinedFactions data = new PredefinedFactions();
        CompoundTag saved = tag.getCompound(NBT_FACTIONS);
        for (String id : saved.getAllKeys())
            if (saved.contains(id, Tag.TAG_INT))
                data.factions.put(id, saved.getInt(id));
        return data;
    }
}
