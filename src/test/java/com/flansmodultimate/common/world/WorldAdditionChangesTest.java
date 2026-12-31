package com.flansmodultimate.common.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.common.world.WorldAdditionChanges.Change;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.world.LevelFilePlatform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WorldAdditionChangesTest
{
    private static final ResourceLocation PLANETS = ResourceLocation.fromNamespaceAndPath("test", "planets");

    @TempDir
    private Path world;
    private final WorldAddition planets = new WorldAddition(PLANETS, Component.empty(), Component.empty(),
        Set.of(ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("test", "ilum"))), true);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void saveWorld() throws IOException
    {
        CompoundTag dimensions = new CompoundTag();
        dimensions.put("minecraft:overworld", new CompoundTag());
        dimensions.put("test:ilum", new CompoundTag());
        CompoundTag settings = new CompoundTag();
        settings.put("dimensions", dimensions);
        CompoundTag data = new CompoundTag();
        data.put("WorldGenSettings", settings);
        data.putInt("SpawnY", 70);
        CompoundTag root = new CompoundTag();
        root.put("Data", data);
        LevelFilePlatform.writeCompressed(root, world.resolve("level.dat"));

        Files.createDirectories(world.resolve("playerdata"));
        savePlayer("there", "test:ilum");
        savePlayer("elsewhere", "minecraft:the_nether");
        for (String folder : List.of("region", "dimensions/test/ilum/region", "dimensions/test/other/region"))
        {
            Files.createDirectories(world.resolve(folder));
            Files.writeString(world.resolve(folder).resolve("r.0.0.mca"), "chunks");
        }
    }

    @Test
    void keepsTheFilesOfRemovedDimensionsUnlessTold() throws IOException
    {
        WorldAdditionChanges.apply(world, Map.of(planets, Change.REMOVE));
        assertEquals(Set.of("minecraft:overworld"), dimensions("level.dat"));
        assertEquals(Set.of("minecraft:overworld", "test:ilum"), dimensions("level.dat_old"));
        assertTrue(packs("Disabled").contains(PLANETS.toString()));
        assertEquals("minecraft:overworld", dimensionOf("there"));
        assertEquals("minecraft:the_nether", dimensionOf("elsewhere"));
        assertTrue(Files.exists(world.resolve("dimensions/test/ilum/region/r.0.0.mca")));

        WorldAdditionChanges.apply(world, Map.of(planets, Change.ADD));
        assertTrue(packs("Enabled").contains(PLANETS.toString()));
        assertFalse(packs("Disabled").contains(PLANETS.toString()));
    }

    @Test
    void deletesOnlyTheFilesOfItsOwnDimensions() throws IOException
    {
        WorldAdditionChanges.apply(world, Map.of(planets, Change.DELETE));
        assertEquals(Set.of("minecraft:overworld"), dimensions("level.dat"));
        assertFalse(Files.exists(world.resolve("dimensions/test/ilum")));
        assertTrue(Files.exists(world.resolve("dimensions/test/other/region/r.0.0.mca")));
        assertTrue(Files.exists(world.resolve("region/r.0.0.mca")));
    }

    private void savePlayer(String name, String dimension) throws IOException
    {
        CompoundTag player = new CompoundTag();
        player.putString("Dimension", dimension);
        LevelFilePlatform.writeCompressed(player, world.resolve("playerdata").resolve(name + ".dat"));
    }

    private String dimensionOf(String player) throws IOException
    {
        return LevelFilePlatform.readCompressed(world.resolve("playerdata").resolve(player + ".dat")).getString("Dimension");
    }

    private Set<String> dimensions(String file) throws IOException
    {
        return LevelFilePlatform.readCompressed(world.resolve(file)).getCompound("Data").getCompound("WorldGenSettings").getCompound("dimensions").getAllKeys();
    }

    private List<String> packs(String list) throws IOException
    {
        return LevelFilePlatform.readCompressed(world.resolve("level.dat")).getCompound("Data").getCompound("DataPacks").getList(list, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }
}
