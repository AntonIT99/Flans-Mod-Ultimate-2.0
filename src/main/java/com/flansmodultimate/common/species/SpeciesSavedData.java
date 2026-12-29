package com.flansmodultimate.common.species;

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

/** The species every player has chosen, kept with the overworld. A species that is not installed stays in here until it returns. */
public final class SpeciesSavedData extends FlanSavedData
{
    private static final String NAME = "flansmodultimate_species";
    private static final String NBT_PLAYERS = "players";
    private static final String NBT_SPECIES = "species";
    private static final String NBT_SKIN = "skin";

    private final Map<UUID, SpeciesChoice> players = new HashMap<>();

    public static SpeciesSavedData get(MinecraftServer server)
    {
        return SavedDataPlatform.computeIfAbsent(server.overworld(), NAME, SpeciesSavedData::new, (tag, registries) -> load(tag));
    }

    public static SpeciesSavedData load(CompoundTag tag)
    {
        SpeciesSavedData data = new SpeciesSavedData();
        CompoundTag playerTag = tag.getCompound(NBT_PLAYERS);
        for (String id : playerTag.getAllKeys())
        {
            try
            {
                CompoundTag choice = playerTag.getCompound(id);
                data.players.put(UUID.fromString(id), new SpeciesChoice(choice.getString(NBT_SPECIES), choice.getString(NBT_SKIN)));
            }
            catch (IllegalArgumentException exception)
            {
                FlansLog.log.warn("Dropping the saved species of the unreadable player id '{}'", id);
            }
        }
        return data;
    }

    public SpeciesChoice get(UUID player)
    {
        return players.getOrDefault(player, SpeciesChoice.HUMAN);
    }

    public void set(UUID player, SpeciesChoice choice)
    {
        if (choice.isHuman())
            players.remove(player);
        else
            players.put(player, choice);
        setDirty();
    }

    @Override
    @NotNull
    public CompoundTag save(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        CompoundTag playerTag = new CompoundTag();
        players.forEach((id, choice) ->
        {
            CompoundTag entry = new CompoundTag();
            entry.putString(NBT_SPECIES, choice.species());
            entry.putString(NBT_SKIN, choice.skin());
            playerTag.put(id.toString(), entry);
        });
        tag.put(NBT_PLAYERS, playerTag);
        return tag;
    }
}
