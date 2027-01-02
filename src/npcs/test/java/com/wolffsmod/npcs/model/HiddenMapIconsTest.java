package com.wolffsmod.npcs.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HiddenMapIconsTest
{
    private final List<ResourceLocation> types = new ArrayList<>();
    private final HiddenMapIcons icons = mock(HiddenMapIcons.class, withSettings().useConstructor((java.util.function.Supplier<?>) () -> types).defaultAnswer(CALLS_REAL_METHODS));

    @Test
    void listsTypesRegisteredAfterThePackWasOpened() throws IOException
    {
        Map<ResourceLocation, IoSupplier<InputStream>> files = new HashMap<>();
        icons.listResources(PackType.CLIENT_RESOURCES, "wolffsmodnpcs", "textures/server_map/entities", files::put);
        assertEquals(1, files.size());

        types.add(ResourceLocation.tryBuild("wolffsmodnpcs", "model/tiger"));
        try (Reader reader = new InputStreamReader(files.values().iterator().next().get(), StandardCharsets.UTF_8))
        {
            JsonArray hidden = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("hidden");
            assertEquals(1, hidden.size());
            assertEquals("wolffsmodnpcs:model/tiger", hidden.get(0).getAsString());
        }
    }

    @Test
    void staysOutOfOtherFoldersAndDataPacks()
    {
        Map<ResourceLocation, IoSupplier<InputStream>> files = new HashMap<>();
        icons.listResources(PackType.CLIENT_RESOURCES, "wolffsmodnpcs", "textures/item", files::put);
        icons.listResources(PackType.SERVER_DATA, "wolffsmodnpcs", "textures/server_map/entities", files::put);
        assertTrue(files.isEmpty());
        assertNull(icons.getResource(PackType.SERVER_DATA, HiddenMapIcons.FILE));
        assertNotNull(icons.getResource(PackType.CLIENT_RESOURCES, HiddenMapIcons.FILE));
    }
}
