package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.util.ResourceUtils;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * A place for one part of a weapon that is put together from parts: {@code PartSlot <name> [Top|Bottom] [Required|Optional]}. Packs choose the names, and
 * only a part that names the same slot fits.
 *
 * @param required
 *            whether the weapon stays switched off without a part here
 * @param optional
 *            whether the weapon is complete without a part here
 */
public record PartSlot(String name, Position position, boolean required, boolean optional)
{
    static final String KEY = "PartSlot";

    /** Where a part sits: in the middle, where the hand holds the weapon, or at the upper or lower end of the part that is there. */
    public enum Position
    {
        MIDDLE,
        TOP,
        BOTTOM
    }

    static List<PartSlot> readAll(TypeFile file)
    {
        List<PartSlot> slots = new ArrayList<>();
        for (String[] values : readValuesInLines(KEY, file, 1).orElse(List.of()))
        {
            PartSlot slot = read(values, file);
            if (slots.stream().anyMatch(other -> other.name.equals(slot.name)))
                logError("The part slot '" + slot.name + "' is declared twice; ignoring the second line", file);
            else
                slots.add(slot);
        }
        return List.copyOf(slots);
    }

    private static PartSlot read(String[] values, TypeFile file)
    {
        Position position = Position.MIDDLE;
        boolean required = false;
        boolean optional = false;
        for (int i = 1; i < values.length; i++)
        {
            switch (values[i].toLowerCase(Locale.ROOT))
            {
                case "top" -> position = Position.TOP;
                case "bottom" -> position = Position.BOTTOM;
                case "required" -> required = true;
                case "optional" -> optional = true;
                default -> logError("Unknown word '" + values[i] + "' for the part slot '" + values[0] + "'; expected Top, Bottom, Required or Optional", file);
            }
        }
        return new PartSlot(ResourceUtils.sanitize(values[0]), position, required, optional && !required);
    }

    public Component getDisplayName()
    {
        return getDisplayName(name);
    }

    public static Component getDisplayName(String name)
    {
        return Component.translatableWithFallback("part_slot.flansmod." + name, StringUtils.capitalize(name.replace('_', ' ')));
    }
}
