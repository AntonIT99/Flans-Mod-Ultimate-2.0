package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.block.IFlanBlock;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.platform.registry.RegistryEntry;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Minecraft block tags for the blocks of content packs: the tool that mines them, the tier it needs, and whether they can be climbed. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PackBlockTags
{
    /** The tags of all registered blocks, so call it after registration. */
    static Map<ResourceLocation, byte[]> ofRegisteredBlocks(String folder)
    {
        Map<ResourceLocation, PackBlockType> blocks = new HashMap<>();
        for (RegistryEntry<Block> entry : FlansMod.getBlocks().getOrDefault(EnumType.BLOCK, Map.of()).values())
        {
            if (entry.get() instanceof IFlanBlock<?> block && block.getConfigType() instanceof PackBlockType type)
                blocks.put(entry.getId(), type);
        }
        return create(folder, blocks);
    }

    /**
     * @param folder
     *            data pack folder of block tags, whose name depends on the Minecraft version
     * @param blocks
     *            block types by the ID of their block
     * @return the content of the tag files by their location
     */
    static Map<ResourceLocation, byte[]> create(String folder, Map<ResourceLocation, PackBlockType> blocks)
    {
        Map<String, JsonArray> tags = new TreeMap<>();
        new TreeMap<>(blocks).forEach((id, type) ->
        {
            if (type.getTool() != PackBlockType.Tool.NONE)
                add(tags, "mineable/" + lowerCase(type.getTool()), id);
            // Every tool reaches the wooden tier.
            if (type.getToolTier() != PackBlockType.ToolTier.WOOD)
                add(tags, "needs_" + lowerCase(type.getToolTier()) + "_tool", id);
            if (type.isClimbable())
                add(tags, "climbable", id);
        });

        Map<ResourceLocation, byte[]> files = new LinkedHashMap<>();
        tags.forEach((name, values) ->
        {
            JsonObject json = new JsonObject();
            json.add("values", values);
            files.put(ResourceLocation.fromNamespaceAndPath(ResourceLocation.DEFAULT_NAMESPACE, folder + "/" + name + ".json"), json.toString().getBytes(StandardCharsets.UTF_8));
        });
        return files;
    }

    private static void add(Map<String, JsonArray> tags, String tag, ResourceLocation block)
    {
        tags.computeIfAbsent(tag, name -> new JsonArray()).add(block.toString());
    }

    private static String lowerCase(Enum<?> value)
    {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
