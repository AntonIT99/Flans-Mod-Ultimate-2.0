package com.flansmodultimate.client.world;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class WorldAdditionChoicesTest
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
        assertEquals(Map.of(ruins, false, planets, true), WorldAdditionChoices.undecided(both, world(List.of("vanilla"), List.of(), "minecraft:overworld")));
        assertEquals(Map.of(ruins, false, planets, true), WorldAdditionChoices.undecided(both, new CompoundTag()));
    }

    @Test
    void doesNotAskAboutWhatTheWorldHasOrWasDecided()
    {
        // One of the planets is enough: the world is from before the others were added.
        assertEquals(Set.of(ruins), WorldAdditionChoices.undecided(both, world(List.of("vanilla"), List.of(), "test:ilum")).keySet());
        assertEquals(Set.of(ruins), WorldAdditionChoices.undecided(both, world(List.of("vanilla"), List.of("test:planets"))).keySet());
        assertEquals(Set.of(planets), WorldAdditionChoices.undecided(both, world(List.of("vanilla", "test:ruins"), List.of())).keySet());
    }

    @Test
    void isNotAskedAgainOnceStored()
    {
        CompoundTag world = world(List.of("vanilla", "file/other"), List.of("test:planets"));
        WorldAdditionChoices.store(world, Map.of(ruins, false, planets, true));
        assertEquals(List.of("vanilla", "file/other", "test:planets"), packs(world, "Enabled"));
        assertEquals(List.of("test:ruins"), packs(world, "Disabled"));
        assertTrue(WorldAdditionChoices.undecided(both, world).isEmpty());
    }

    @Test
    void keepsVanillaInAWorldFromBeforeDataPacks()
    {
        CompoundTag world = new CompoundTag();
        WorldAdditionChoices.store(world, Map.of(ruins, true));
        assertEquals(List.of("vanilla", "test:ruins"), packs(world, "Enabled"));
    }

    @Test
    void offersANewWorldWhatIsAvailableAsItIsSelected()
    {
        assertEquals(Map.of(ruins, false, planets, true), WorldAdditionChoices.offered(both, new DataPackConfig(List.of("vanilla", "test:planets"), List.of("test:ruins")), Set.of(dimension("overworld"))));
        // Its data pack could not be read, or the world is a copy of one with these dimensions.
        assertEquals(Map.of(planets, true), WorldAdditionChoices.offered(both, new DataPackConfig(List.of("vanilla", "test:planets"), List.of()), Set.of()));
        assertEquals(Map.of(ruins, false), WorldAdditionChoices.offered(both, new DataPackConfig(List.of("test:planets"), List.of("test:ruins")), Set.of(dimension("orbit"))));
    }

    @Test
    void selectsThePacksThatWereChosen()
    {
        Map<WorldAddition, Boolean> choices = Map.of(ruins, true, planets, false);
        assertFalse(WorldAdditionChoices.isApplied(new DataPackConfig(List.of("vanilla", "test:planets"), List.of("test:ruins")), choices));
        List<String> selected = WorldAdditionChoices.select(List.of("vanilla", "test:planets"), choices);
        assertEquals(List.of("vanilla", "test:ruins"), selected);
        assertTrue(WorldAdditionChoices.isApplied(new DataPackConfig(selected, List.of("test:planets")), choices));
    }

    private static WorldAddition addition(String name, boolean enabledByDefault, String... dimensions)
    {
        return new WorldAddition(id(name), Component.literal(name), Component.empty(), Stream.of(dimensions).map(WorldAdditionChoicesTest::dimension).collect(Collectors.toSet()), enabledByDefault);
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
}
