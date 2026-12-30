package com.flansmodultimate.common.teams.editor;

import com.flansmodultimate.common.species.ClassSpecies;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** The species of a class as the Teams editor stores them: a list of species, each with its weight and the looks it is drawn with. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesFields
{
    public static final String SPECIES = "species";
    public static final String NAME = "name";
    public static final String WEIGHT = "weight";
    public static final String LOOKS = "looks";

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
            entries.add(new ClassSpecies.Entry(json.get(NAME).getAsString(), json.has(WEIGHT) ? json.get(WEIGHT).getAsInt() : ClassSpecies.DEFAULT_WEIGHT, List.copyOf(looks)));
        }
        return entries.isEmpty() ? ClassSpecies.NONE : new ClassSpecies(entries, null, owner);
    }
}
