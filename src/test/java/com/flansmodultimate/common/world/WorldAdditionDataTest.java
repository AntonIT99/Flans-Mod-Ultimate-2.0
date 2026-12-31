package com.flansmodultimate.common.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class WorldAdditionDataTest
{
    private final WorldAddition ruins = addition("ruins", false, "wasteland");
    private final WorldAddition planets = addition("planets", true, "orbit", "ilum");
    private final List<WorldAddition> both = List.of(ruins, planets);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void asksAboutBothWithTheirDefaultsInAWorldThatKnowsNeither()
    {
        assertEquals(Map.of(ruins, false, planets, true), WorldAdditionData.undecided(both, world(List.of("vanilla"), List.of(), "minecraft:overworld")));
        assertEquals(Map.of(ruins, false, planets, true), WorldAdditionData.undecided(both, new CompoundTag()));
    }

    @Test
    void doesNotAskAboutWhatTheWorldHasOrWasDecided()
    {
        // One of the planets is enough: the world is from before the others were added.
        assertEquals(Set.of(ruins), WorldAdditionData.undecided(both, world(List.of("vanilla"), List.of(), "test:ilum")).keySet());
        assertEquals(Set.of(ruins), WorldAdditionData.undecided(both, world(List.of("vanilla"), List.of("test:planets"))).keySet());
        assertEquals(Set.of(planets), WorldAdditionData.undecided(both, world(List.of("vanilla", "test:ruins"), List.of())).keySet());
    }

    @Test
    void isNotAskedAgainOnceStored()
    {
        CompoundTag world = world(List.of("vanilla", "file/other"), List.of("test:planets"));
        WorldAdditionData.store(world, Map.of(ruins, false, planets, true));
        assertEquals(List.of("vanilla", "file/other", "test:planets"), packs(world, "Enabled"));
        assertEquals(List.of("test:ruins"), packs(world, "Disabled"));
        assertTrue(WorldAdditionData.undecided(both, world).isEmpty());
    }

    @Test
    void keepsVanillaInAWorldFromBeforeDataPacks()
    {
        CompoundTag world = new CompoundTag();
        WorldAdditionData.store(world, Map.of(ruins, true));
        assertEquals(List.of("vanilla", "test:ruins"), packs(world, "Enabled"));
    }

    @Test
    void takesTheDimensionsOutAndMovesWhoIsThereToTheSpawn()
    {
        CompoundTag world = world(List.of("vanilla", "test:planets"), List.of(), "minecraft:overworld", "test:ilum", "test:orbit", "test:wasteland");
        CompoundTag player = player("test:orbit");
        CompoundTag boat = player("");
        CompoundTag vehicle = new CompoundTag();
        vehicle.put("Entity", boat);
        player.put("RootVehicle", vehicle);
        world.put("Player", player);
        world.putInt("SpawnX", 100);
        world.putInt("SpawnY", 70);
        world.putInt("SpawnZ", -20);

        WorldAdditionData.remove(world, WorldAdditionData.removable(planets));
        assertEquals(Set.of("minecraft:overworld", "test:wasteland"), world.getCompound("WorldGenSettings").getCompound("dimensions").getAllKeys());
        assertEquals("minecraft:overworld", player.getString("Dimension"));
        for (CompoundTag moved : List.of(player, boat))
        {
            assertEquals(List.of(100.5D, 70D, -19.5D), moved.getList("Pos", Tag.TAG_DOUBLE).stream().map(tag -> ((DoubleTag) tag).getAsDouble()).toList());
            assertEquals(0F, moved.getFloat("FallDistance"));
        }
        assertFalse(WorldAdditionData.sendToSpawn(player("test:wasteland"), WorldAdditionData.removable(planets), world));
    }

    @Test
    void neverRemovesTheDimensionsOfMinecraft()
    {
        WorldAddition greedy = new WorldAddition(id("greedy"), Component.empty(), Component.empty(), Set.of(Level.OVERWORLD, Level.NETHER, Level.END, dimension("ilum")), true);
        assertEquals(List.of(dimension("ilum")), WorldAdditionData.removable(greedy));
    }

    private static WorldAddition addition(String name, boolean enabledByDefault, String... dimensions)
    {
        return new WorldAddition(id(name), Component.literal(name), Component.empty(), Stream.of(dimensions).map(WorldAdditionDataTest::dimension).collect(Collectors.toSet()), enabledByDefault);
    }

    private static ResourceKey<Level> dimension(String name)
    {
        return ResourceKey.create(Registries.DIMENSION, id(name));
    }

    private static ResourceLocation id(String name)
    {
        return ResourceLocation.fromNamespaceAndPath("test", name);
    }

    private static CompoundTag world(List<String> enabled, List<String> disabled, String... dimensions)
    {
        CompoundTag stems = new CompoundTag();
        for (String dimension : dimensions)
            stems.put(dimension, new CompoundTag());
        CompoundTag settings = new CompoundTag();
        settings.put("dimensions", stems);
        CompoundTag packs = new CompoundTag();
        packs.put("Enabled", list(enabled));
        packs.put("Disabled", list(disabled));
        CompoundTag world = new CompoundTag();
        world.put("WorldGenSettings", settings);
        world.put("DataPacks", packs);
        return world;
    }

    private static ListTag list(List<String> values)
    {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(StringTag.valueOf(value)));
        return list;
    }

    private static List<String> packs(CompoundTag world, String key)
    {
        return world.getCompound("DataPacks").getList(key, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }

    private static CompoundTag player(String dimension)
    {
        CompoundTag player = new CompoundTag();
        player.putString("Dimension", dimension);
        player.putFloat("FallDistance", 12F);
        return player;
    }
}
