package com.flansmodultimate.common.types;

import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * How an armor looks on a species whose body its usual model does not fit.
 *
 * @param model
 *            the model as the definition names it
 * @param textureSuffix
 *            what the names of the armor's own textures get at the end for the ones this model takes, or an empty string for the
 *            same textures
 * @param layouts
 *            the texture layouts of the model, which tell the attachments that fit it, or an empty list for those of the armor
 */
public record ArmorSpeciesModel(String model, String textureSuffix, List<String> layouts)
{
    private static final String KEY = "SpeciesModel";
    private static final String TEXTURE_SUFFIX = "TextureSuffix=";
    private static final String LAYOUT = "Layout=";

    public ArmorSpeciesModel
    {
        layouts = List.copyOf(layouts);
    }

    /** Reads the {@code SpeciesModel} lines of a definition, by the lower case names of their species. */
    static Map<String, ArmorSpeciesModel> read(TypeFile file)
    {
        Map<String, ArmorSpeciesModel> models = new HashMap<>();
        for (String[] values : readValuesInLines(KEY, file, 2).orElse(List.of()))
        {
            String suffix = StringUtils.EMPTY;
            List<String> layouts = List.of();
            for (int i = 2; i < values.length; i++)
            {
                if (StringUtils.startsWithIgnoreCase(values[i], TEXTURE_SUFFIX))
                    suffix = values[i].substring(TEXTURE_SUFFIX.length());
                else if (StringUtils.startsWithIgnoreCase(values[i], LAYOUT))
                    layouts = Arrays.stream(StringUtils.split(values[i].substring(LAYOUT.length()), ',')).map(ArmorPatch::name).toList();
                else
                    logError("Unknown word '" + values[i] + "' in " + KEY, file);
            }
            ArmorSpeciesModel model = new ArmorSpeciesModel(values[1], suffix, layouts);
            for (String species : StringUtils.split(values[0], ','))
                models.put(species.toLowerCase(Locale.ROOT), model);
        }
        return Map.copyOf(models);
    }
}
