package com.flansmodultimate.common.types;

import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.util.ResourceUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * A small image that covers a rectangle of a garment's texture sheet and is drawn over whatever part of the model shows it.
 *
 * @param textureName
 *            the name of the image in textures/skins
 * @param area
 *            the rectangle of the sheet the image covers
 * @param texture
 *            the location of the image, or null on a dedicated server
 * @param paintjob
 *            the name of the only paintjob it is drawn on, or null when it belongs to every one
 */
public record ArmorPatch(String textureName, Area area, @Nullable ResourceLocation texture, @Nullable String paintjob)
{
    /** A rectangle in the pixels of a garment's texture sheet. */
    public record Area(float x, float y, float width, float height)
    {}

    /** Reads lines of {@code <key> <name> <texture> <x> <y> <width> <height> [paintjob]}, grouped by their name in lower case. */
    static Map<String, List<ArmorPatch>> read(String key, TypeFile file, InfoType type)
    {
        return read(key, file, type, 1);
    }

    /** Reads lines that start with several names instead of one, grouped by all of them with a space in between. */
    static Map<String, List<ArmorPatch>> read(String key, TypeFile file, InfoType type, int names)
    {
        Map<String, List<ArmorPatch>> patches = new LinkedHashMap<>();
        for (String[] line : readValuesInLines(key, file, names + 5).orElse(List.of()))
        {
            String[] values = Arrays.copyOfRange(line, names - 1, line.length);
            values[0] = String.join(" ", Arrays.copyOf(line, names));
            Area area = parseArea(values);
            if (area == null)
            {
                logError(key + " needs a name, a texture and the x, y, width and height of the area it covers; ignoring '" + String.join(" ", values) + "'", file);
                continue;
            }
            String texture = ResourceUtils.sanitize(values[1]);
            patches.computeIfAbsent(name(values[0]), unused -> new ArrayList<>()).add(new ArmorPatch(texture, area, PlatformEnvironment.isClient() ? InfoType.loadSkinTexture(texture, type) : null,
                values.length > 6 ? values[6] : null));
        }
        patches.replaceAll((name, list) -> List.copyOf(list));
        return patches;
    }

    @Nullable
    private static Area parseArea(String[] values)
    {
        try
        {
            Area area = new Area(Float.parseFloat(values[2]), Float.parseFloat(values[3]), Float.parseFloat(values[4]), Float.parseFloat(values[5]));
            boolean valid = Float.isFinite(area.x) && Float.isFinite(area.y) && Float.isFinite(area.width) && Float.isFinite(area.height) && area.width > 0F && area.height > 0F;
            return valid ? area : null;
        }
        catch (NumberFormatException ignored)
        {
            return null;
        }
    }

    /** Names of attachment points and layouts are the same however they are capitalised. */
    static String name(String raw)
    {
        return raw.trim().toLowerCase(Locale.ROOT);
    }
}
