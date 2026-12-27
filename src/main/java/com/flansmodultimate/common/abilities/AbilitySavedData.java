package com.flansmodultimate.common.abilities;

import com.flansmodultimate.platform.world.FlanSavedData;
import com.flansmodultimate.platform.world.SavedDataPlatform;
import com.flansmodultimate.util.FlansLog;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The abilities of every player who ever learned one, kept with the overworld. */
public final class AbilitySavedData extends FlanSavedData
{
    private static final String NAME = "flansmodultimate_abilities";
    private static final String NBT_PLAYERS = "players";

    private final Map<UUID, AbilityProgress> players = new HashMap<>();

    public static AbilitySavedData get(MinecraftServer server)
    {
        return SavedDataPlatform.computeIfAbsent(server.overworld(), NAME, AbilitySavedData::new, (tag, registries) -> load(tag));
    }

    public static AbilitySavedData load(CompoundTag tag)
    {
        AbilitySavedData data = new AbilitySavedData();
        CompoundTag playerTag = tag.getCompound(NBT_PLAYERS);
        for (String id : playerTag.getAllKeys())
        {
            try
            {
                data.players.put(UUID.fromString(id), AbilityProgress.load(playerTag.getCompound(id)));
            }
            catch (IllegalArgumentException exception)
            {
                FlansLog.log.warn("Dropping saved abilities of the unreadable player id '{}'", id);
            }
        }
        return data;
    }

    /** The player's abilities; changes to them need {@link #setDirty()}. */
    public AbilityProgress get(UUID player)
    {
        return players.computeIfAbsent(player, id -> new AbilityProgress());
    }

    @Override
    @NotNull
    public CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        CompoundTag playerTag = new CompoundTag();
        players.forEach((id, progress) ->
        {
            if (!progress.isEmpty())
                playerTag.put(id.toString(), progress.save());
        });
        tag.put(NBT_PLAYERS, playerTag);
        return tag;
    }
}
