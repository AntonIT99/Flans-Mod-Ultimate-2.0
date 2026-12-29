package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.util.ResourceUtils;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * A named combination of parts: {@code Preset <name> <part>[@<paintjob>] ...}, with its title in {@code PresetName <name> <title>}.
 *
 * @param partReferences
 *            the parts as the definition writes them, looked up once every definition is loaded
 * @param title
 *            the English name of a weapon with these parts, empty for that of the weapon itself
 */
public record WeaponPreset(String name, List<String> partReferences, String title)
{
    static List<WeaponPreset> readAll(TypeFile file)
    {
        Map<String, String> titles = new HashMap<>();
        for (String[] values : readValuesInLines("PresetName", file, 2).orElse(List.of()))
            titles.put(ResourceUtils.sanitize(values[0]), String.join(StringUtils.SPACE, Arrays.asList(values).subList(1, values.length)));

        List<WeaponPreset> presets = new ArrayList<>();
        for (String[] values : readValuesInLines("Preset", file, 1).orElse(List.of()))
        {
            String name = ResourceUtils.sanitize(values[0]);
            if (presets.stream().anyMatch(other -> other.name.equals(name)))
                logError("The preset '" + name + "' is declared twice; ignoring the second line", file);
            else
                presets.add(new WeaponPreset(name, List.of(values).subList(1, values.length), titles.getOrDefault(name, StringUtils.EMPTY)));
        }
        return List.copyOf(presets);
    }

    /** The name in the player's language, under the key an item of this name would have. */
    Component getDisplayName(Component weaponName)
    {
        return Component.translatableWithFallback("item.flansmod." + name, title.isEmpty() ? weaponName.getString() : title);
    }
}
