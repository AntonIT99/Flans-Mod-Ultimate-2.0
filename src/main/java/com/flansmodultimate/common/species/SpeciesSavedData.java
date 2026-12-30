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
import java.util.function.BiConsumer;

/**
 * The species every player has chosen and the changes they have made, kept with the overworld. A species that is not
 * installed stays in here until it returns.
 */
public final class SpeciesSavedData extends FlanSavedData
{
    /**
     * The changes a player made on their own, not counting those at a block or by an operator.
     *
     * @param used
     *            whether they made one
     * @param diedSince
     *            whether they have died since the last one, or died at all if there was none
     * @param asked
     *            whether the screen opened by itself when they joined
     */
    public record Uses(boolean used, boolean diedSince, boolean asked)
    {
        static final Uses NONE = new Uses(false, false, false);
    }

    private static final String NAME = "flansmodultimate_species";
    private static final String NBT_PLAYERS = "players";
    private static final String NBT_SPECIES = "species";
    private static final String NBT_SKIN = "skin";
    private static final String NBT_LOOK = "look";
    private static final String NBT_CHANGES = "changes";
    private static final String NBT_USED = "used";
    private static final String NBT_DIED = "died_since";
    private static final String NBT_ASKED = "asked";

    private final Map<UUID, SpeciesChoice> players = new HashMap<>();
    private final Map<UUID, Uses> changes = new HashMap<>();

    public static SpeciesSavedData get(MinecraftServer server)
    {
        return SavedDataPlatform.computeIfAbsent(server.overworld(), NAME, SpeciesSavedData::new, (tag, registries) -> load(tag));
    }

    public static SpeciesSavedData load(CompoundTag tag)
    {
        SpeciesSavedData data = new SpeciesSavedData();
        read(tag.getCompound(NBT_PLAYERS), (id, choice) -> data.players.put(id, new SpeciesChoice(choice.getString(NBT_SPECIES), choice.getString(NBT_SKIN), SpeciesLook.parse(choice.getString(NBT_LOOK)))));
        read(tag.getCompound(NBT_CHANGES), (id, uses) -> data.changes.put(id, new Uses(uses.getBoolean(NBT_USED), uses.getBoolean(NBT_DIED), uses.getBoolean(NBT_ASKED))));
        return data;
    }

    private static void read(CompoundTag entries, BiConsumer<UUID, CompoundTag> reader)
    {
        for (String id : entries.getAllKeys())
        {
            try
            {
                reader.accept(UUID.fromString(id), entries.getCompound(id));
            }
            catch (IllegalArgumentException exception)
            {
                FlansLog.log.warn("Dropping the saved species of the unreadable player id '{}'", id);
            }
        }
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

    public Uses uses(UUID player)
    {
        return changes.getOrDefault(player, Uses.NONE);
    }

    /** Uses up what the player had, however many deaths it was. */
    void addChange(UUID player)
    {
        put(player, new Uses(true, false, uses(player).asked()));
    }

    void addDeath(UUID player)
    {
        Uses before = uses(player);
        put(player, new Uses(before.used(), true, before.asked()));
    }

    void addAsked(UUID player)
    {
        Uses before = uses(player);
        put(player, new Uses(before.used(), before.diedSince(), true));
    }

    private void put(UUID player, Uses uses)
    {
        if (!uses.equals(changes.put(player, uses)))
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
            if (!choice.look().isDefault())
                entry.putString(NBT_LOOK, choice.look().text());
            playerTag.put(id.toString(), entry);
        });
        tag.put(NBT_PLAYERS, playerTag);
        CompoundTag changeTag = new CompoundTag();
        changes.forEach((id, uses) ->
        {
            CompoundTag entry = new CompoundTag();
            entry.putBoolean(NBT_USED, uses.used());
            entry.putBoolean(NBT_DIED, uses.diedSince());
            entry.putBoolean(NBT_ASKED, uses.asked());
            changeTag.put(id.toString(), entry);
        });
        tag.put(NBT_CHANGES, changeTag);
        return tag;
    }
}
