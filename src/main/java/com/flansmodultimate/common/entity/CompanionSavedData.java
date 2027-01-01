package com.flansmodultimate.common.entity;

import com.flansmodultimate.platform.world.FlanSavedData;
import com.flansmodultimate.platform.world.SavedDataPlatform;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Where the companion aircraft of all players were last seen, to find those whose chunks are not loaded. */
public class CompanionSavedData extends FlanSavedData
{
    private static final String DATA_NAME = "flansmodultimate_companions";
    private static final String NBT_COMPANIONS = "companions";
    private static final String NBT_ID = "id";
    private static final String NBT_OWNER = "owner";
    private static final String NBT_LEVEL = "level";
    private static final String NBT_POSITION = "position";
    /** Blocks a companion moves before its place is written down again. */
    private static final double MOVED = 8D;

    private final Map<UUID, Place> places = new HashMap<>();

    /** Where a companion is, and whose it is. */
    public record Place(UUID owner, ResourceKey<Level> level, BlockPos position)
    {}

    public static CompanionSavedData get(MinecraftServer server)
    {
        return SavedDataPlatform.computeIfAbsent(server.overworld(), DATA_NAME, CompanionSavedData::new, CompanionSavedData::load);
    }

    public static CompanionSavedData load(CompoundTag tag, @Nullable HolderLookup.Provider registries)
    {
        CompanionSavedData data = new CompanionSavedData();
        ListTag list = tag.getList(NBT_COMPANIONS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = list.getCompound(i);
            ResourceLocation level = ResourceLocation.tryParse(entry.getString(NBT_LEVEL));
            if (level != null && entry.hasUUID(NBT_ID) && entry.hasUUID(NBT_OWNER))
                data.places.put(entry.getUUID(NBT_ID), new Place(entry.getUUID(NBT_OWNER), ResourceKey.create(Registries.DIMENSION, level), BlockPos.of(entry.getLong(NBT_POSITION))));
        }
        return data;
    }

    /** Writes down where a companion is, unless it is still about there. */
    public void note(UUID companion, Place now)
    {
        Place known = places.get(companion);
        if (known != null && known.owner.equals(now.owner) && known.level.equals(now.level) && known.position.closerThan(now.position, MOVED))
            return;
        places.put(companion, now);
        setDirty();
    }

    public void forget(UUID companion)
    {
        if (places.remove(companion) != null)
            setDirty();
    }

    /** @return the companions of a player and where they are */
    public Map<UUID, Place> of(UUID owner)
    {
        Map<UUID, Place> theirs = new HashMap<>();
        places.forEach((companion, place) ->
        {
            if (place.owner.equals(owner))
                theirs.put(companion, place);
        });
        return theirs;
    }

    @NotNull
    @Override
    public CompoundTag save(@NotNull CompoundTag tag, @Nullable HolderLookup.Provider registries)
    {
        ListTag list = new ListTag();
        places.forEach((companion, place) ->
        {
            CompoundTag entry = new CompoundTag();
            entry.putUUID(NBT_ID, companion);
            entry.putUUID(NBT_OWNER, place.owner);
            entry.putString(NBT_LEVEL, place.level.location().toString());
            entry.putLong(NBT_POSITION, place.position.asLong());
            list.add(entry);
        });
        tag.put(NBT_COMPANIONS, list);
        return tag;
    }
}
