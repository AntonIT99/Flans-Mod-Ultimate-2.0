package com.flansmodultimate.common.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.platform.world.LevelFilePlatform;
import com.flansmodultimate.util.FlansLog;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.stream.Stream;

/**
 * Dimensions that operators add to or take out of a world while it is running. Minecraft sets up the dimensions of a world only as
 * it loads, and writes them back whenever it saves, so everything waits until the world is closed and saved for the last time.
 * Orders of a world that crashes hard are lost, which leaves it as it was. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorldAdditionChanges
{
    public enum Change
    {
        ADD,
        REMOVE,
        /** Removes the dimensions, if they are still there, and deletes their files. */
        DELETE
    }

    private static final Map<WorldAddition, Change> PENDING = new LinkedHashMap<>();

    @Nullable
    public static Change pending(WorldAddition addition)
    {
        return PENDING.get(addition);
    }

    /** @param change what happens once the world is closed, or null to leave it as it is */
    public static void order(WorldAddition addition, @Nullable Change change)
    {
        if (change == null)
            PENDING.remove(addition);
        else
            PENDING.put(addition, change);
    }

    /** Whether the world is loaded with any of the dimensions. */
    public static boolean isLoaded(MinecraftServer server, WorldAddition addition)
    {
        return WorldAdditionData.removable(addition).stream().anyMatch(dimension -> server.getLevel(dimension) != null);
    }

    /** Whether the world gets every dimension of the addition as it loads, also those a later version of the mod adds. */
    public static boolean isSwitchedOn(MinecraftServer server, WorldAddition addition)
    {
        return server.getPackRepository().getSelectedIds().contains(WorldAdditionData.packOf(addition));
    }

    /** Whether something was built or explored in the dimensions, now or before they were removed. */
    public static boolean hasFiles(MinecraftServer server, WorldAddition addition)
    {
        Path world = server.getWorldPath(LevelResource.ROOT);
        return WorldAdditionData.removable(addition).stream().anyMatch(dimension -> Files.isDirectory(folderOf(world, dimension)));
    }

    /** Carries out the orders. Call it after the world is saved and closed. */
    public static void apply(MinecraftServer server)
    {
        Map<WorldAddition, Change> changes = new LinkedHashMap<>(PENDING);
        PENDING.clear();
        if (changes.isEmpty())
            return;
        try
        {
            apply(server.getWorldPath(LevelResource.ROOT), changes);
        }
        catch (IOException | RuntimeException exception)
        {
            FlansLog.log.error("Could not change the dimensions of the world: {}", changes, exception);
        }
    }

    static void apply(Path world, Map<WorldAddition, Change> changes) throws IOException
    {
        Map<WorldAddition, Boolean> choices = new LinkedHashMap<>();
        Set<ResourceKey<Level>> removed = new LinkedHashSet<>();
        Set<ResourceKey<Level>> deleted = new LinkedHashSet<>();
        changes.forEach((addition, change) ->
        {
            choices.put(addition, change == Change.ADD);
            if (change != Change.ADD)
                removed.addAll(WorldAdditionData.removable(addition));
            if (change == Change.DELETE)
                deleted.addAll(WorldAdditionData.removable(addition));
        });

        CompoundTag root = WorldAdditionData.edit(world.resolve(LevelResource.LEVEL_DATA_FILE.getId()), world.resolve(LevelResource.OLD_LEVEL_DATA_FILE.getId()), tag ->
        {
            CompoundTag data = tag.getCompound(WorldAdditionData.NBT_DATA);
            WorldAdditionData.store(data, choices);
            WorldAdditionData.remove(data, removed);
            tag.put(WorldAdditionData.NBT_DATA, data);
        });
        changes.forEach((addition, change) -> FlansLog.log.info("{} {} as the world was closed", change == Change.ADD ? "Added" : "Removed", addition.id()));

        if (!removed.isEmpty())
            sendPlayersToSpawn(world.resolve(LevelResource.PLAYER_DATA_DIR.getId()), removed, root.getCompound(WorldAdditionData.NBT_DATA));
        for (ResourceKey<Level> dimension : deleted)
            deleteFiles(folderOf(world, dimension));
    }

    private static void sendPlayersToSpawn(Path folder, Set<ResourceKey<Level>> removed, CompoundTag data) throws IOException
    {
        if (!Files.isDirectory(folder))
            return;
        List<Path> players;
        try (Stream<Path> files = Files.list(folder))
        {
            players = files.filter(file -> file.getFileName().toString().endsWith(".dat")).toList();
        }
        for (Path file : players)
        {
            try
            {
                CompoundTag player = LevelFilePlatform.readCompressed(file);
                if (WorldAdditionData.sendToSpawn(player, removed, data))
                    WorldAdditionData.write(player, file, file.resolveSibling(file.getFileName() + "_old"));
            }
            catch (IOException | RuntimeException exception)
            {
                FlansLog.log.warn("Could not move the player in {} out of a removed dimension", file, exception);
            }
        }
    }

    /** Never the folder of the world itself: the dimensions of Minecraft are left out before. */
    private static Path folderOf(Path world, ResourceKey<Level> dimension)
    {
        return world.resolve("dimensions").resolve(dimension.location().getNamespace()).resolve(dimension.location().getPath());
    }

    private static void deleteFiles(Path folder) throws IOException
    {
        if (!Files.isDirectory(folder))
            return;
        Files.walkFileTree(folder, new SimpleFileVisitor<>()
        {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
            {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, @Nullable IOException exception) throws IOException
            {
                if (exception != null)
                    throw exception;
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
        FlansLog.log.info("Deleted {}", folder);
    }
}
