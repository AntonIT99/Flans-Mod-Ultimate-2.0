package com.flansmodultimate.common.factions;

import com.flansmodultimate.api.factions.FactionRelation;
import com.flansmodultimate.platform.world.FlanSavedData;
import com.flansmodultimate.platform.world.SavedDataPlatform;
import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.util.*;
import java.util.function.BiConsumer;

/**
 * Who belongs to which factions, when each player last left each of them, and what operators changed about them, kept with
 * the overworld. What concerns a faction whose pack is not installed stays in here until it returns. Server thread.
 */
final class FactionSavedData extends FlanSavedData
{
    private static final String NAME = "flansmodultimate_factions";
    private static final String NBT_MEMBERS = "members";
    private static final String NBT_LEFT = "left";
    private static final String NBT_RELATIONS = "relations";
    private static final String NBT_COLOURS = "colours";
    private static final String NBT_REJOIN = "rejoin_minutes";
    private static final String NBT_FIRST = "first";
    private static final String NBT_SECOND = "second";
    private static final String NBT_RELATION = "relation";

    private final Map<UUID, Set<ResourceLocation>> members = new HashMap<>();
    private final Map<UUID, Map<ResourceLocation, Long>> left = new HashMap<>();
    private final Map<FactionPair, FactionRelation> relations = new HashMap<>();
    private final Map<ResourceLocation, Integer> colours = new HashMap<>();
    private final Map<ResourceLocation, Integer> rejoinMinutes = new HashMap<>();

    static FactionSavedData get(MinecraftServer server)
    {
        return SavedDataPlatform.computeIfAbsent(server.overworld(), NAME, FactionSavedData::new, (tag, registries) -> load(tag));
    }

    /** Every faction a player belongs to, those not installed included. */
    Set<ResourceLocation> of(UUID player)
    {
        return Collections.unmodifiableSet(members.getOrDefault(player, Set.of()));
    }

    /** @return whether that changed anything */
    boolean set(UUID player, ResourceLocation faction, boolean member)
    {
        boolean changed = member ? members.computeIfAbsent(player, id -> new TreeSet<>()).add(faction) : members.getOrDefault(player, new TreeSet<>()).remove(faction);
        members.values().removeIf(Set::isEmpty);
        if (changed)
            setDirty();
        return changed;
    }

    int count(ResourceLocation faction)
    {
        return (int) members.values().stream().filter(own -> own.contains(faction)).count();
    }

    void markLeft(UUID player, ResourceLocation faction, long gameTime)
    {
        left.computeIfAbsent(player, id -> new HashMap<>()).put(faction, gameTime);
        setDirty();
    }

    OptionalLong ticksSinceLeft(UUID player, ResourceLocation faction, long gameTime)
    {
        Long time = left.getOrDefault(player, Map.of()).get(faction);
        return time == null ? OptionalLong.empty() : OptionalLong.of(Math.max(0, gameTime - time));
    }

    FactionRules.Changes changes()
    {
        return new FactionRules.Changes(Map.copyOf(relations), Map.copyOf(colours), Map.copyOf(rejoinMinutes));
    }

    /**
     * @param relation
     *            what operators want, or null for what the files say
     */
    void setRelation(FactionPair pair, @Nullable FactionRelation relation)
    {
        change(relations, pair, relation);
    }

    void setColour(ResourceLocation faction, @Nullable Integer colour)
    {
        change(colours, faction, colour);
    }

    void setRejoinMinutes(ResourceLocation faction, @Nullable Integer minutes)
    {
        change(rejoinMinutes, faction, minutes);
    }

    private <K, V> void change(Map<K, V> values, K key, @Nullable V value)
    {
        V before = value == null ? values.remove(key) : values.put(key, value);
        if (!Objects.equals(before, value))
            setDirty();
    }

    // --- Saving ---

    @Override
    @NotNull
    public CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        CompoundTag memberTag = new CompoundTag();
        members.forEach((player, factions) ->
        {
            ListTag list = new ListTag();
            factions.forEach(faction -> list.add(StringTag.valueOf(faction.toString())));
            memberTag.put(player.toString(), list);
        });
        tag.put(NBT_MEMBERS, memberTag);
        CompoundTag leftTag = new CompoundTag();
        left.forEach((player, times) ->
        {
            CompoundTag timeTag = new CompoundTag();
            times.forEach((faction, time) -> timeTag.putLong(faction.toString(), time));
            leftTag.put(player.toString(), timeTag);
        });
        tag.put(NBT_LEFT, leftTag);
        ListTag relationTag = new ListTag();
        relations.forEach((pair, relation) ->
        {
            CompoundTag entry = new CompoundTag();
            entry.putString(NBT_FIRST, pair.first().toString());
            entry.putString(NBT_SECOND, pair.second().toString());
            entry.putString(NBT_RELATION, relation.name());
            relationTag.add(entry);
        });
        tag.put(NBT_RELATIONS, relationTag);
        tag.put(NBT_COLOURS, numbers(colours));
        tag.put(NBT_REJOIN, numbers(rejoinMinutes));
        return tag;
    }

    private static CompoundTag numbers(Map<ResourceLocation, Integer> values)
    {
        CompoundTag tag = new CompoundTag();
        values.forEach((faction, value) -> tag.putInt(faction.toString(), value));
        return tag;
    }

    static FactionSavedData load(CompoundTag tag)
    {
        FactionSavedData data = new FactionSavedData();
        CompoundTag memberTag = tag.getCompound(NBT_MEMBERS);
        for (String player : memberTag.getAllKeys())
            player(player).ifPresent(id ->
            {
                Set<ResourceLocation> own = new TreeSet<>();
                memberTag.getList(player, Tag.TAG_STRING).forEach(entry -> faction(entry.getAsString()).ifPresent(own::add));
                if (!own.isEmpty())
                    data.members.put(id, own);
            });
        CompoundTag leftTag = tag.getCompound(NBT_LEFT);
        for (String player : leftTag.getAllKeys())
            player(player).ifPresent(id -> each(leftTag.getCompound(player), (faction, times) -> data.left.computeIfAbsent(id, key -> new HashMap<>()).put(faction, times.getLong(faction.toString()))));
        for (Tag entry : tag.getList(NBT_RELATIONS, Tag.TAG_COMPOUND))
        {
            CompoundTag relation = (CompoundTag) entry;
            Optional<ResourceLocation> first = faction(relation.getString(NBT_FIRST));
            Optional<ResourceLocation> second = faction(relation.getString(NBT_SECOND));
            Optional<FactionRelation> kind = Arrays.stream(FactionRelation.values()).filter(value -> value.name().equals(relation.getString(NBT_RELATION))).findFirst();
            if (first.isPresent() && second.isPresent() && kind.isPresent())
                data.relations.put(FactionPair.of(first.get(), second.get()), kind.get());
        }
        each(tag.getCompound(NBT_COLOURS), (faction, values) -> data.colours.put(faction, values.getInt(faction.toString())));
        each(tag.getCompound(NBT_REJOIN), (faction, values) -> data.rejoinMinutes.put(faction, values.getInt(faction.toString())));
        return data;
    }

    private static void each(CompoundTag tag, BiConsumer<ResourceLocation, CompoundTag> reader)
    {
        for (String key : tag.getAllKeys())
            faction(key).ifPresent(faction -> reader.accept(faction, tag));
    }

    private static Optional<UUID> player(String id)
    {
        try
        {
            return Optional.of(UUID.fromString(id));
        }
        catch (IllegalArgumentException exception)
        {
            FlansLog.log.warn("Dropping the saved factions of the unreadable player id '{}'", id);
            return Optional.empty();
        }
    }

    private static Optional<ResourceLocation> faction(String id)
    {
        return id.isEmpty() ? Optional.empty() : Optional.ofNullable(ResourceLocation.tryParse(id));
    }
}
