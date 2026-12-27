package com.flansmodultimate.common.types;

import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readIntValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * Something worn on an armour piece that only changes its look, such as the piping of a branch or a badge. It goes to one named
 * point of the piece. A {@code Tint} colours what the piece marks there with a mask, and a {@code Patch} brings an image of its
 * own for every texture layout it fits.
 */
@NoArgsConstructor
public class ArmorAttachmentType extends InfoType
{
    /** The point of the armour piece it goes to, in lower case. */
    @Getter
    protected String point = StringUtils.EMPTY;
    /** The colour of the point's masks as {@code 0xRRGGBB}, or null when it colours nothing. */
    @Getter
    @Nullable
    protected Integer tint;
    /** Its images by the layout of the armour texture they are made for. */
    protected Map<String, List<ArmorPatch>> patches = Map.of();

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        point = ArmorPatch.name(readValue("Point", point, file));
        readIntValues("Tint", file, 3).ifPresent(rgb -> tint = channel(rgb[0]) << 16 | channel(rgb[1]) << 8 | channel(rgb[2]));
        patches = ArmorPatch.read("Patch", file, this);
        if (point.isEmpty())
            logError("An armour attachment needs the Point of the armour piece it goes to", file);
        if (tint == null && patches.isEmpty())
            logError("An armour attachment needs a Tint or a Patch to be seen", file);
    }

    private static int channel(int value)
    {
        return Math.max(0, Math.min(255, value));
    }

    /** @return its images for a layout of armour textures, empty for one it has none for */
    public List<ArmorPatch> getPatches(String layout)
    {
        return patches.getOrDefault(layout, List.of());
    }
}
