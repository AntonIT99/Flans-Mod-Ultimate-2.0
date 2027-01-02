package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/** The deflector shield that lies on the hull of a driveable, read from its {@code Deflector} keys. */
@Getter
public class HullDeflectorType
{
    private static final float TICKS_PER_SECOND = 20F;
    private static final int DEFAULT_COLOUR = 0x4D9BFF;

    /** Strength of the whole shield as a multiple of the hull's hit points */
    private float share;
    /** Strength of the whole shield in hit points, which counts instead of the share, or 0 */
    private float strength;
    /** Sides that hold a part of the strength each: 1 all round, 2 front and rear, 4 front, rear, left and right */
    private int regions = 1;
    /** Seconds from empty to full */
    private float rechargeTime = 60F;
    /** Share of the damage of solid rounds and explosions it takes; the rest reaches the hull */
    private float solidShare = 0.5F;
    /** Parts that carry the generators */
    private List<EnumDriveablePart> generators = List.of();
    /** Colour of its light at full strength */
    private int colour = DEFAULT_COLOUR;
    private String hitSound = "";
    private String breakSound = "";

    /** @return the shield of the driveable, or null when it has none */
    @Nullable
    static HullDeflectorType read(TypeFile file)
    {
        HullDeflectorType shield = new HullDeflectorType();
        shield.share = readPositive("DeflectorShare", 0F, file);
        shield.strength = readPositive("DeflectorStrength", 0F, file);
        if (shield.share <= 0F && shield.strength <= 0F)
            return null;
        int regions = readValue("DeflectorRegions", shield.regions, file);
        if (regions == 1 || regions == 2 || regions == 4)
            shield.regions = regions;
        else
            logError("DeflectorRegions must be 1, 2 or 4; using 1", file);
        shield.rechargeTime = Math.max(1F / TICKS_PER_SECOND, readPositive("DeflectorRechargeTime", shield.rechargeTime, file));
        shield.solidShare = Math.min(1F, readPositive("DeflectorSolidShare", shield.solidShare, file));
        shield.generators = readParts(file);
        float[] colour = readFloatValues("DeflectorColor", file, 3).orElse(null);
        if (colour != null && colour.length >= 3)
            shield.colour = channel(colour[0]) << 16 | channel(colour[1]) << 8 | channel(colour[2]);
        shield.hitSound = InfoType.readSound("DeflectorHitSound", shield.hitSound, file);
        shield.breakSound = InfoType.readSound("DeflectorBreakSound", shield.breakSound, file);
        return shield;
    }

    private static List<EnumDriveablePart> readParts(TypeFile file)
    {
        if (!file.hasConfigLine("DeflectorGenerators"))
            return List.of();
        List<EnumDriveablePart> parts = new ArrayList<>();
        for (String name : readValuesToList("DeflectorGenerators", file))
        {
            EnumDriveablePart part = EnumDriveablePart.getPart(name);
            // An unknown name reads as the core, which carries no generator of its own.
            if (part != EnumDriveablePart.CORE && !parts.contains(part))
                parts.add(part);
        }
        return List.copyOf(parts);
    }

    private static int channel(float share)
    {
        return Mth.clamp(Math.round(share * 255F), 0, 255);
    }

    private static float readPositive(String key, float fallback, TypeFile file)
    {
        float value = readValue(key, fallback, file);
        return Float.isFinite(value) ? Math.max(0F, value) : fallback;
    }

    /** @return hit points of one side on a hull with that many */
    public float regionStrength(float hullHealth)
    {
        return (strength > 0F ? strength : share * Math.max(0F, hullHealth)) / regions;
    }

    public float rechargeTicks()
    {
        return rechargeTime * TICKS_PER_SECOND;
    }
}
