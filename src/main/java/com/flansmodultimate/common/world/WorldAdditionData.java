package com.flansmodultimate.common.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.platform.world.LevelFilePlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/**
 * What the files of a closed world say about its {@linkplain WorldAddition additions}. The choice lives in the data pack lists of
 * {@code level.dat}, but the file also keeps the dimensions themselves, whether their data pack is on or not. Only without
 * those entries can the world be opened without the mod.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorldAdditionData
{
    public static final String NBT_DATA = "Data";
    private static final String NBT_DATA_PACKS = "DataPacks";
    private static final String NBT_ENABLED = "Enabled";
    private static final String NBT_DISABLED = "Disabled";
    private static final String NBT_WORLD_GEN_SETTINGS = "WorldGenSettings";
    private static final String NBT_DIMENSIONS = "dimensions";
    private static final String NBT_PLAYER = "Player";
    private static final String NBT_DIMENSION = "Dimension";
    private static final String NBT_POS = "Pos";
    private static final String NBT_MOTION = "Motion";
    private static final String NBT_FALL_DISTANCE = "FallDistance";
    private static final String NBT_ROOT_VEHICLE = "RootVehicle";
    private static final String NBT_ENTITY = "Entity";

    /** No world works without these, and the folder of the overworld is that of the world. */
    private static final Set<ResourceKey<Level>> ALWAYS_THERE = Set.of(Level.OVERWORLD, Level.NETHER, Level.END);

    /** The dimensions of an addition that a world can do without. */
    public static List<ResourceKey<Level>> removable(WorldAddition addition)
    {
        return addition.dimensions().stream().filter(dimension -> !ALWAYS_THERE.contains(dimension)).toList();
    }

    /**
     * What still has to be decided about for a world, with its default: the world has none of the dimensions, and its data pack
     * lists do not mention the pack.
     *
     * @param data
     *            the {@code Data} of {@code level.dat}
     */
    public static Map<WorldAddition, Boolean> undecided(List<WorldAddition> additions, CompoundTag data)
    {
        CompoundTag dimensions = data.getCompound(NBT_WORLD_GEN_SETTINGS).getCompound(NBT_DIMENSIONS);
        CompoundTag dataPacks = data.getCompound(NBT_DATA_PACKS);
        Map<WorldAddition, Boolean> undecided = new LinkedHashMap<>();
        for (WorldAddition addition : additions)
        {
            boolean isListed = contains(dataPacks.getList(NBT_ENABLED, Tag.TAG_STRING), packOf(addition)) || contains(dataPacks.getList(NBT_DISABLED, Tag.TAG_STRING), packOf(addition));
            if (!isListed && addition.dimensions().stream().noneMatch(dimension -> dimensions.contains(dimension.location().toString())))
                undecided.put(addition, addition.enabledByDefault());
        }
        return undecided;
    }

    /** Records decisions in the data pack lists of the world, so they take effect as it loads. */
    public static void store(CompoundTag data, Map<WorldAddition, Boolean> choices)
    {
        boolean hadDataPacks = data.contains(NBT_DATA_PACKS, Tag.TAG_COMPOUND);
        CompoundTag dataPacks = data.getCompound(NBT_DATA_PACKS);
        ListTag enabled = dataPacks.getList(NBT_ENABLED, Tag.TAG_STRING);
        ListTag disabled = dataPacks.getList(NBT_DISABLED, Tag.TAG_STRING);
        // A world saved before data packs existed implicitly runs vanilla alone.
        if (!hadDataPacks && enabled.isEmpty())
            enabled.add(StringTag.valueOf("vanilla"));
        choices.forEach((addition, isChosen) ->
        {
            String pack = packOf(addition);
            enabled.removeIf(tag -> pack.equals(tag.getAsString()));
            disabled.removeIf(tag -> pack.equals(tag.getAsString()));
            (Boolean.TRUE.equals(isChosen) ? enabled : disabled).add(StringTag.valueOf(pack));
        });
        dataPacks.put(NBT_ENABLED, enabled);
        dataPacks.put(NBT_DISABLED, disabled);
        data.put(NBT_DATA_PACKS, dataPacks);
    }

    /** Takes dimensions out of the world, together with the player of a single player world if they are in one. */
    static void remove(CompoundTag data, Collection<ResourceKey<Level>> dimensions)
    {
        CompoundTag present = data.getCompound(NBT_WORLD_GEN_SETTINGS).getCompound(NBT_DIMENSIONS);
        dimensions.forEach(dimension -> present.remove(dimension.location().toString()));
        if (data.contains(NBT_PLAYER, Tag.TAG_COMPOUND))
            sendToSpawn(data.getCompound(NBT_PLAYER), dimensions, data);
    }

    /**
     * Moves a saved player out of dimensions that are removed. Minecraft would put them at the same coordinates of the overworld,
     * high in the air or inside the ground.
     *
     * @param data
     *            the {@code Data} of {@code level.dat}, which knows the spawn point
     * @return whether they were in one of the dimensions
     */
    static boolean sendToSpawn(CompoundTag player, Collection<ResourceKey<Level>> dimensions, CompoundTag data)
    {
        String current = player.getString(NBT_DIMENSION);
        if (dimensions.stream().noneMatch(dimension -> dimension.location().toString().equals(current)))
            return false;
        player.putString(NBT_DIMENSION, Level.OVERWORLD.location().toString());
        place(player, data);
        // What they ride is saved with them and nowhere else.
        if (player.contains(NBT_ROOT_VEHICLE, Tag.TAG_COMPOUND) && player.getCompound(NBT_ROOT_VEHICLE).contains(NBT_ENTITY, Tag.TAG_COMPOUND))
            place(player.getCompound(NBT_ROOT_VEHICLE).getCompound(NBT_ENTITY), data);
        return true;
    }

    private static void place(CompoundTag entity, CompoundTag data)
    {
        entity.put(NBT_POS, vector(data.getInt("SpawnX") + 0.5D, data.getInt("SpawnY"), data.getInt("SpawnZ") + 0.5D));
        entity.put(NBT_MOTION, vector(0D, 0D, 0D));
        entity.putFloat(NBT_FALL_DISTANCE, 0F);
    }

    private static ListTag vector(double x, double y, double z)
    {
        ListTag vector = new ListTag();
        vector.add(DoubleTag.valueOf(x));
        vector.add(DoubleTag.valueOf(y));
        vector.add(DoubleTag.valueOf(z));
        return vector;
    }

    /**
     * Changes a compressed NBT file the way Minecraft saves {@code level.dat}: never half written, with the previous one kept.
     *
     * @return the changed file
     */
    public static CompoundTag edit(Path file, Path backup, Consumer<CompoundTag> change) throws IOException
    {
        CompoundTag root = LevelFilePlatform.readCompressed(file);
        change.accept(root);
        write(root, file, backup);
        return root;
    }

    static void write(CompoundTag root, Path file, Path backup) throws IOException
    {
        Path written = Files.createTempFile(file.toAbsolutePath().getParent(), "level", ".dat");
        LevelFilePlatform.writeCompressed(root, written);
        LevelFilePlatform.safeReplaceFile(file, written, backup);
    }

    public static String packOf(WorldAddition addition)
    {
        return addition.id().toString();
    }

    private static boolean contains(ListTag list, String value)
    {
        return list.stream().anyMatch(tag -> value.equals(tag.getAsString()));
    }
}
