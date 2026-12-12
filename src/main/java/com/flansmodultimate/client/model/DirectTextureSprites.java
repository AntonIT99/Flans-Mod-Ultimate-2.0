package com.flansmodultimate.client.model;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.content.ContentPackPaths;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.sources.SourceFilter;
import net.minecraft.util.ResourceLocationPattern;

import java.util.ArrayList;
import java.util.List;

/**
 * Flan textures under {@code gui/}, {@code skins/} and {@code armor/} (scope overlays, model skins, armour layers) are
 * bound as plain textures and never sampled from an atlas. Some resource packs and mods add a directory source such as
 * {@code {"source": "gui", "prefix": "gui/"}} to an atlas, which lists that folder in every namespace. Content-pack
 * scope overlays reach 8192 x 2048 pixels and then push the atlas past the graphics card's texture size limit, so the
 * resource reload fails. Every atlas therefore ends with a filter that drops these sprites, after the atlas definitions
 * of all packs in whatever order they load.
 */
public final class DirectTextureSprites
{
    private static final SpriteSource FILTER = createFilter();

    private DirectTextureSprites()
    {}

    /** The atlas's sprite sources with the direct-texture filter appended last. */
    public static List<SpriteSource> withFilter(List<SpriteSource> sources)
    {
        List<SpriteSource> filtered = new ArrayList<>(sources.size() + 1);
        filtered.addAll(sources);
        filtered.add(FILTER);
        return filtered;
    }

    // ResourceLocationPattern has only a private constructor, so the filter goes through the codec atlas files use.
    private static SpriteSource createFilter()
    {
        JsonObject pattern = new JsonObject();
        pattern.addProperty("namespace", "^" + FlansMod.FLANSMOD_ID + "$");
        pattern.addProperty("path",
            "^(" + ContentPackPaths.FOLDER_TEXTURES_GUI + "|" + ContentPackPaths.FOLDER_TEXTURES_SKINS + "|" + ContentPackPaths.FOLDER_TEXTURES_ARMOR + ")/");
        return new SourceFilter(ResourceLocationPattern.CODEC.parse(JsonOps.INSTANCE, pattern).result().orElseThrow());
    }
}
