package com.flansmodultimate.client.model;

import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** A pack that lists every namespace's {@code gui} folder in an atlas must not pull in Flan scope overlays. */
class DirectTextureSpritesTest
{
    @Test
    void dropsFlanDirectTexturesAndKeepsOtherSprites()
    {
        Set<ResourceLocation> sprites = new HashSet<>(Set.of(sprite("flansmod", "gui/official_tiger"), sprite("flansmod", "skins/tiger"), sprite("flansmod", "armor/helmet_1"),
            sprite("flansmod", "item/tiger"), sprite("flansmod", "blocks/workbench"), sprite("minecraft", "gui/title"), sprite("flansmodultimate", "gui/icon")));

        List<SpriteSource> sources = DirectTextureSprites.withFilter(List.of());
        assertEquals(1, sources.size());
        sources.get(0).run(null, new SpriteSource.Output()
        {
            @Override
            public void add(ResourceLocation id, SpriteSource.SpriteSupplier supplier)
            {
                sprites.add(id);
            }

            @Override
            public void removeAll(Predicate<ResourceLocation> predicate)
            {
                sprites.removeIf(predicate);
            }
        });

        assertEquals(Set.of(sprite("flansmod", "item/tiger"), sprite("flansmod", "blocks/workbench"), sprite("minecraft", "gui/title"), sprite("flansmodultimate", "gui/icon")), sprites);
    }

    private static ResourceLocation sprite(String namespace, String path)
    {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }
}
