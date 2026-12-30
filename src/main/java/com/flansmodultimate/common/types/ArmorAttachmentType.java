package com.flansmodultimate.common.types;

import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readIntValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * Something worn on an armour piece that only changes its look, such as the piping of a branch or a badge. It goes to one named
 * point of the piece. A {@code Tint} colours what the piece marks there with a mask, a {@code Patch} brings an image of its own
 * for every texture layout it fits, and a {@code Model} is worn on top of the piece.
 */
@NoArgsConstructor
public class ArmorAttachmentType extends InfoType
{
    /** The point of the armour piece it goes to, in lower case. */
    @Getter
    protected String point = StringUtils.EMPTY;
    /** What it adds to the displayed name of the piece that wears it, such as a rank; empty when it leaves the name alone. */
    @Getter
    protected String nameSuffix = StringUtils.EMPTY;
    /** Leaves the name of a piece alone while it wears this attachment by default. */
    @Getter
    protected boolean hideDefaultNameSuffix;
    /** The colour of the point's masks as {@code 0xRRGGBB}, or null when it colours nothing. */
    @Getter
    @Nullable
    protected Integer tint;
    /** Its images by the layout of the armour texture they are made for. */
    protected Map<String, List<ArmorPatch>> patches = Map.of();
    /** Masks that take the place of the piece's own ones on the same area, by point and layout, such as those of a rank whose cords have another outline. */
    protected Map<String, List<ArmorPatch>> tintMasks = Map.of();
    /** Where its model sits by layout, in pixels from where it was built; empty for a model that sits right on every piece. */
    protected Map<String, Vector3f> modelOffsets = Map.of();
    /** Names of the models it has instead of the usual one, by layout. */
    protected Map<String, String> layoutModelNames = Map.of();
    /** The classes of those models. Client only. */
    private Map<String, String> layoutModelClassNames = Map.of();

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        point = ArmorPatch.name(readValue("Point", point, file));
        nameSuffix = readValues("NameSuffix", nameSuffix, file).trim();
        hideDefaultNameSuffix = readValue("HideDefaultNameSuffix", hideDefaultNameSuffix, file);
        readIntValues("Tint", file, 3).ifPresent(rgb -> tint = colour(rgb[0], rgb[1], rgb[2]));
        patches = ArmorPatch.read("Patch", file, this);
        tintMasks = ArmorPatch.read("TintMask", file, this, 2);
        if (point.isEmpty())
            logError("An armour attachment needs the Point of the armour piece it goes to", file);
        modelOffsets = readModelOffsets(file);
        Map<String, String> layoutModels = new HashMap<>();
        for (String[] values : readValuesInLines("ModelOnLayout", file, 2).orElse(List.of()))
            layoutModels.put(ArmorPatch.name(values[0]), values[1]);
        layoutModelNames = Map.copyOf(layoutModels);
        if (tint == null && patches.isEmpty() && !hasModel())
            logError("An armour attachment needs a Tint, a Patch or a Model to be seen", file);
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        Map<String, String> classNames = new HashMap<>();
        layoutModelNames.forEach((layout, name) -> classNames.put(layout, findModelClass(name, contentPack)));
        layoutModelClassNames = Map.copyOf(classNames);
    }

    private static Map<String, Vector3f> readModelOffsets(TypeFile file)
    {
        Map<String, Vector3f> offsets = new HashMap<>();
        for (String[] values : readValuesInLines("ModelOffset", file, 4).orElse(List.of()))
        {
            try
            {
                Vector3f offset = new Vector3f(Float.parseFloat(values[1]), Float.parseFloat(values[2]), Float.parseFloat(values[3]));
                if (!offset.isFinite())
                    throw new NumberFormatException("not finite");
                offsets.put(ArmorPatch.name(values[0]), offset);
            }
            catch (NumberFormatException ignored)
            {
                logError("ModelOffset needs a layout and three numbers, x y z; ignoring '" + String.join(" ", values) + "'", file);
            }
        }
        return Map.copyOf(offsets);
    }

    /** @return the colour as one number; a part outside 0 to 255 takes the nearest value */
    static int colour(int red, int green, int blue)
    {
        return channel(red) << 16 | channel(green) << 8 | channel(blue);
    }

    private static int channel(int value)
    {
        return Math.max(0, Math.min(255, value));
    }

    /** @return its images for the first of the layouts of an armour texture it has any for, empty when there is none */
    public List<ArmorPatch> getPatches(List<String> layouts)
    {
        for (String layout : layouts)
        {
            List<ArmorPatch> images = patches.get(layout);
            if (images != null)
                return images;
        }
        return List.of();
    }

    /** @return the masks it brings for a point on the first of the layouts of an armour texture it has any for, empty when there is none */
    public List<ArmorPatch> getTintMasks(String point, List<String> layouts)
    {
        if (tintMasks.isEmpty())
            return List.of();
        for (String layout : layouts)
        {
            List<ArmorPatch> masks = tintMasks.get(point + ' ' + layout);
            if (masks != null)
                return masks;
        }
        return List.of();
    }

    public boolean hasModel()
    {
        return StringUtils.isNotBlank(modelName);
    }

    /** @return where its model sits on the first of the layouts of an armour texture it has a place for, or null for the place it was built at */
    @Nullable
    public Vector3f getModelOffset(List<String> layouts)
    {
        for (String layout : layouts)
        {
            Vector3f offset = modelOffsets.get(layout);
            if (offset != null)
                return offset;
        }
        return null;
    }

    /** @return the first of the layouts it has a model of its own for, null if it has none for them */
    @Nullable
    public String findModelLayout(List<String> layouts)
    {
        return layouts.stream().filter(layoutModelNames::containsKey).findFirst().orElse(null);
    }

    /** @return the class of the model it has for the first of the layouts that has one of its own, or of the usual model. Client only. */
    public String getModelClassName(List<String> layouts)
    {
        String layout = findModelLayout(layouts);
        return layout == null ? getModelClassName() : layoutModelClassNames.get(layout);
    }

    /** @return the classes of all its models for single layouts. Client only. */
    public Collection<String> getLayoutModelClassNames()
    {
        return layoutModelClassNames.values();
    }

    /** @return whether its model can be worn on an armour texture of these layouts; one without offsets sits right on all of them */
    public boolean showsModel(List<String> layouts)
    {
        return hasModel() && (modelOffsets.isEmpty() || getModelOffset(layouts) != null || findModelLayout(layouts) != null);
    }

    /** @return whether it brings something of its own for one of the layouts of an armour texture */
    public boolean fitsLayout(List<String> layouts)
    {
        return !getPatches(layouts).isEmpty() || showsModel(layouts);
    }
}
