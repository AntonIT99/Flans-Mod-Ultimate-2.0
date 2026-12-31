package com.flansmodultimate.client.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.content.WorldAdditionRegistry;
import com.flansmodultimate.platform.world.LevelFilePlatform;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Which {@linkplain WorldAddition additions} a world has, which its player still has to decide about, and how that is recorded.
 *
 * <p>
 * A world with an addition can no longer be opened once its mod is removed, because {@code level.dat} keeps the dimensions, so
 * players are asked first. The decision lives in the world's own data pack lists: the pack listed as enabled or as disabled.
 * Minecraft records every available pack a new world did not enable as disabled, so a new world is never asked about again.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorldAdditionChoices
{
    private static final String NBT_DATA = "Data";
    private static final String NBT_DATA_PACKS = "DataPacks";
    private static final String NBT_ENABLED = "Enabled";
    private static final String NBT_DISABLED = "Disabled";
    private static final String NBT_WORLD_GEN_SETTINGS = "WorldGenSettings";
    private static final String NBT_DIMENSIONS = "dimensions";

    /**
     * What a world about to be created can have, and whether it would have it as things stand.
     *
     * @param present
     *            the dimensions the world has in any case. Those of a copied world cannot be left out.
     */
    public static Map<WorldAddition, Boolean> offered(DataPackConfig dataPacks, Set<ResourceKey<Level>> present)
    {
        return offered(WorldAdditionRegistry.all(), dataPacks, present);
    }

    static Map<WorldAddition, Boolean> offered(List<WorldAddition> additions, DataPackConfig dataPacks, Set<ResourceKey<Level>> present)
    {
        List<String> enabled = dataPacks.getEnabled();
        Map<WorldAddition, Boolean> offered = new LinkedHashMap<>();
        for (WorldAddition addition : additions)
        {
            boolean isEnabled = enabled.contains(packOf(addition));
            boolean isKnown = isEnabled || dataPacks.getDisabled().contains(packOf(addition));
            if (isKnown && Collections.disjoint(addition.dimensions(), present))
                offered.put(addition, isEnabled);
        }
        return offered;
    }

    /** Whether a world created with these data packs has just what was chosen. */
    public static boolean isApplied(DataPackConfig dataPacks, Map<WorldAddition, Boolean> choices)
    {
        List<String> enabled = dataPacks.getEnabled();
        return choices.entrySet().stream().allMatch(choice -> enabled.contains(packOf(choice.getKey())) == choice.getValue());
    }

    /** The data packs to select for these choices, on top of what is selected. */
    public static List<String> select(Collection<String> selected, Map<WorldAddition, Boolean> choices)
    {
        List<String> packs = new ArrayList<>(selected);
        choices.forEach((addition, isChosen) ->
        {
            packs.remove(packOf(addition));
            if (Boolean.TRUE.equals(isChosen))
                packs.add(packOf(addition));
        });
        return packs;
    }

    /**
     * What the player still has to decide about for this saved world, with its default: the world has none of the dimensions,
     * and its data pack lists do not mention the pack.
     */
    public static Map<WorldAddition, Boolean> undecided(Minecraft minecraft, String levelId)
    {
        List<WorldAddition> additions = WorldAdditionRegistry.all();
        Path levelData = minecraft.getLevelSource().getBaseDir().resolve(levelId).resolve(LevelResource.LEVEL_DATA_FILE.getId());
        if (additions.isEmpty() || !Files.isRegularFile(levelData))
            return Map.of();
        try
        {
            return undecided(additions, LevelFilePlatform.readCompressed(levelData).getCompound(NBT_DATA));
        }
        catch (IOException | RuntimeException exception)
        {
            // Leave an unreadable world to Minecraft's own error handling rather than asking about it.
            FlansLog.log.warn("Could not read {} to check which dimensions the world has", levelData, exception);
            return Map.of();
        }
    }

    static Map<WorldAddition, Boolean> undecided(List<WorldAddition> additions, CompoundTag data)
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

    /**
     * Records the player's decisions in the world's data pack lists, so they take effect as the world loads. Written the way
     * Minecraft saves {@code level.dat}, keeping the previous one as {@code level.dat_old}.
     */
    public static void store(Minecraft minecraft, String levelId, Map<WorldAddition, Boolean> choices) throws IOException
    {
        try (LevelStorageSource.LevelStorageAccess access = minecraft.getLevelSource().createAccess(levelId))
        {
            Path levelData = access.getLevelPath(LevelResource.LEVEL_DATA_FILE);
            CompoundTag root = LevelFilePlatform.readCompressed(levelData);
            CompoundTag data = root.getCompound(NBT_DATA);
            store(data, choices);
            root.put(NBT_DATA, data);

            Path levelDirectory = access.getLevelPath(LevelResource.ROOT);
            Path written = Files.createTempFile(levelDirectory, "level", ".dat");
            LevelFilePlatform.writeCompressed(root, written);
            LevelFilePlatform.safeReplaceFile(levelData, written, access.getLevelPath(LevelResource.OLD_LEVEL_DATA_FILE));
        }
        choices.forEach((addition, isChosen) -> FlansLog.log.info("World '{}' {} {}", levelId, Boolean.TRUE.equals(isChosen) ? "now includes" : "keeps out", addition.id()));
    }

    static void store(CompoundTag data, Map<WorldAddition, Boolean> choices)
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

    private static String packOf(WorldAddition addition)
    {
        return addition.id().toString();
    }

    private static boolean contains(ListTag list, String value)
    {
        return list.stream().anyMatch(tag -> value.equals(tag.getAsString()));
    }
}
