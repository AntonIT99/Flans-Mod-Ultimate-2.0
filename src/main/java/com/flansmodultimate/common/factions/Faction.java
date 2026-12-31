package com.flansmodultimate.common.factions;

import com.flansmodultimate.api.factions.IFlansFaction;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import java.util.Set;
import java.util.TreeSet;

/** What a faction is, either as its file says or with everything operators changed. Any thread. */
@Getter
@RequiredArgsConstructor
final class Faction implements IFlansFaction
{
    static final int DEFAULT_REJOIN_MINUTES = 20;
    private static final int WHITE = 0xFFFFFF;

    private final ResourceLocation id;
    private final String name;
    private final int colour;
    private final int rejoinMinutes;
    private final Set<ResourceLocation> enemies;
    private final Set<ResourceLocation> allies;

    /**
     * Reads a file such as
     * {@code {"name": "Galactic Empire", "colour": "606060", "enemies": ["rebel_alliance"], "allies": [], "rejoin_minutes": 20}}.
     * Only the name is needed. Factions of the same namespace may be named without it.
     */
    static Faction read(ResourceLocation id, JsonObject file)
    {
        String name = GsonHelper.getAsString(file, "name").strip();
        if (name.isEmpty())
            throw new JsonParseException("its name is empty");
        int minutes = GsonHelper.getAsInt(file, "rejoin_minutes", DEFAULT_REJOIN_MINUTES);
        return new Faction(id, name, colour(GsonHelper.getAsString(file, "colour", "")), Math.max(0, minutes), ids(id, file, "enemies"), ids(id, file, "allies"));
    }

    private static int colour(String text)
    {
        if (text.isEmpty())
            return WHITE;
        try
        {
            return Integer.parseInt(text, 16) & WHITE;
        }
        catch (NumberFormatException e)
        {
            throw new JsonParseException("its colour is not a hexadecimal number: " + text, e);
        }
    }

    private static Set<ResourceLocation> ids(ResourceLocation owner, JsonObject file, String key)
    {
        Set<ResourceLocation> ids = new TreeSet<>();
        for (JsonElement entry : GsonHelper.getAsJsonArray(file, key, new JsonArray()))
        {
            String text = GsonHelper.convertToString(entry, key);
            ResourceLocation id = ResourceLocation.tryParse(text.contains(":") ? text : owner.getNamespace() + ":" + text);
            if (id == null)
                throw new JsonParseException("no faction can be called " + text);
            ids.add(id);
        }
        return ids;
    }

    @Override
    public Component getNameComponent()
    {
        return Component.translatableWithFallback("faction." + id.getNamespace() + "." + id.getPath().replace('/', '.'), name);
    }

    @Override
    public String toString()
    {
        return id.toString();
    }
}
