package com.flansmodultimate.common.species;

import com.flansmodultimate.common.types.TypeFile;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * What a definition says about a body. It changes the body it is applied to only where the definition has a key for it.
 *
 * @param height
 *            height in blocks, or zero when not given
 * @param eyeHeight
 *            height of the eyes in blocks, or zero when not given
 * @param realHeight
 *            whether a tall body collides at its full height, or null when not given
 * @param hitboxes
 *            hit boxes of its own, or an empty list when there are none
 */
public record SpeciesBodyKeys(float height, float eyeHeight, @Nullable Boolean realHeight, List<SpeciesHitbox> hitboxes)
{
    public static SpeciesBodyKeys read(TypeFile file, String heightKey, String eyeHeightKey)
    {
        Boolean realHeight = file.hasConfigLine("RealHeight") ? readValue("RealHeight", false, file) : null;
        return new SpeciesBodyKeys(readHeight(heightKey, file), readHeight(eyeHeightKey, file), realHeight, SpeciesHitbox.read(file));
    }

    private static float readHeight(String key, TypeFile file)
    {
        if (!file.hasConfigLine(key))
            return 0F;
        float value = readValue(key, 0F, file);
        if (Float.isFinite(value) && value > 0F && value <= SpeciesBody.MAX_HEIGHT)
            return value;
        logError(key + " must be above zero and at most " + SpeciesBody.MAX_HEIGHT + " blocks; ignoring it", file);
        return 0F;
    }

    public SpeciesBody applyTo(SpeciesBody base)
    {
        boolean resized = height > 0F && height != base.height();
        float newHeight = resized ? height : base.height();
        // Eyes that are not placed keep their place in a body of another height.
        float eyes = eyeHeight > 0F ? eyeHeight : base.eyeHeight() * newHeight / base.height();
        // Hit boxes that belong to another height would no longer lie on the body.
        List<SpeciesHitbox> boxes = hitboxes.isEmpty() && !resized ? base.hitboxes() : hitboxes;
        SpeciesBody body = new SpeciesBody(newHeight, eyes, realHeight == null ? base.realHeight() : realHeight, boxes, base.proportions());
        if (body.isStandard())
            return SpeciesBody.STANDARD;
        body.register();
        return body;
    }
}
