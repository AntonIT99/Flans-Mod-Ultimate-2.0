package com.flansmodultimate.common.teams.editor;

import com.flansmodultimate.common.species.ClassSpecies;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The species of a class as the Teams editor stores them: a list of species, each with its weight, the looks it is drawn with and the chances of its option sets. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesFields
{
    public static final String SPECIES = "species";
    public static final String NAME = "name";
    public static final String WEIGHT = "weight";
    public static final String LOOKS = "looks";
    public static final String CHANCES = "chances";

    public static JsonArray write(ClassSpecies species)
    {
        JsonArray list = new JsonArray();
        species.describe().forEach(entry -> list.add(write(entry)));
        return list;
    }

    public static JsonObject write(ClassSpecies.Entry entry)
    {
        JsonObject json = new JsonObject();
        json.addProperty(NAME, entry.species());
        json.addProperty(WEIGHT, entry.weight());
        JsonArray looks = new JsonArray();
        entry.looks().forEach(looks::add);
        json.add(LOOKS, looks);
        if (!entry.chances().isEmpty())
        {
            JsonObject chances = new JsonObject();
            entry.chances().forEach(chances::addProperty);
            json.add(CHANCES, chances);
        }
        return json;
    }

    /** The species of a list that is valid for {@link EditorSchema}. */
    public static ClassSpecies read(JsonArray list, String owner)
    {
        List<ClassSpecies.Entry> entries = new ArrayList<>();
        for (JsonElement element : list)
        {
            JsonObject json = element.getAsJsonObject();
            List<String> looks = new ArrayList<>();
            if (json.has(LOOKS))
                json.getAsJsonArray(LOOKS).forEach(look -> looks.add(look.getAsString()));
            Map<String, Integer> chances = new HashMap<>();
            if (json.has(CHANCES))
                json.getAsJsonObject(CHANCES).entrySet().forEach(chance -> chances.put(chance.getKey(), chance.getValue().getAsInt()));
            entries.add(new ClassSpecies.Entry(json.get(NAME).getAsString(), json.has(WEIGHT) ? json.get(WEIGHT).getAsInt() : ClassSpecies.DEFAULT_WEIGHT, List.copyOf(looks), chances));
        }
        return entries.isEmpty() ? ClassSpecies.NONE : new ClassSpecies(entries, null, owner);
    }
}
