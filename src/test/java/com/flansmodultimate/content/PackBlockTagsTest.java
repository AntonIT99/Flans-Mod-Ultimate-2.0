package com.flansmodultimate.content;

import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PackBlockTagsTest
{
    private static final Map<ResourceLocation, byte[]> TAGS = new HashMap<>();

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        TAGS.putAll(PackBlockTags.create("tags/block", Map.of(id("flansmod:bricks"), type("Material Stone"), id("flansmod:plate"), type("Material Metal", "ToolTier Iron"), id("flansmod:net"),
            type("Material Cloth", "Climbable True"))));
    }

    @Test
    void sortsTheBlocksByToolTierAndClimbing()
    {
        Map<String, String> content = TAGS.entrySet().stream().collect(Collectors.toMap(entry -> entry.getKey().toString(), entry -> new String(entry.getValue(), StandardCharsets.UTF_8)));

        assertEquals(Map.of("minecraft:tags/block/mineable/pickaxe.json", "{\"values\":[\"flansmod:bricks\",\"flansmod:plate\"]}", "minecraft:tags/block/needs_iron_tool.json",
            "{\"values\":[\"flansmod:plate\"]}", "minecraft:tags/block/climbable.json", "{\"values\":[\"flansmod:net\"]}"), content);
    }

    @Test
    void theDataPackListsTheTags()
    {
        List<ResourceLocation> found = new ArrayList<>();
        GeneratedDataPack pack = mockPack();

        pack.listResources(PackType.SERVER_DATA, "minecraft", "tags/block", (location, data) -> found.add(location));
        assertEquals(TAGS.keySet(), Set.copyOf(found));
        assertEquals(Set.of("minecraft"), pack.getNamespaces(PackType.SERVER_DATA));
        assertTrue(pack.getNamespaces(PackType.CLIENT_RESOURCES).isEmpty());
        assertNotNull(pack.getResource(PackType.SERVER_DATA, id("minecraft:tags/block/climbable.json")));
        assertNull(pack.getResource(PackType.SERVER_DATA, id("minecraft:tags/block/wool.json")));
    }

    @NotNull
    private static GeneratedDataPack mockPack()
    {
        return mock(GeneratedDataPack.class, withSettings().useConstructor(TAGS).defaultAnswer(CALLS_REAL_METHODS));
    }

    private static ResourceLocation id(String id)
    {
        return ResourceLocation.tryParse(id);
    }

    private static PackBlockType type(String... lines)
    {
        List<String> definition = new ArrayList<>(List.of("ShortName testblock"));
        definition.addAll(List.of(lines));
        PackBlockType type = new PackBlockType();
        type.load(new TypeFile("block", EnumType.BLOCK, new ContentPack("test", Path.of("build", "test-packs", "blocks")), definition));
        return type;
    }
}
