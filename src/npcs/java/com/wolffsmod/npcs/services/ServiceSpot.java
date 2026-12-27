package com.wolffsmod.npcs.services;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.Optional;

/** A marked place and the way something put there faces, in the NPC's own dimension. */
public record ServiceSpot(double x, double y, double z, float yaw)
{
    private static final double LIMIT = 3.0E7D;

    public Vec3 position()
    {
        return new Vec3(x, y, z);
    }

    CompoundTag save()
    {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("X", x);
        tag.putDouble("Y", y);
        tag.putDouble("Z", z);
        tag.putFloat("Yaw", yaw);
        return tag;
    }

    static ServiceSpot load(CompoundTag tag)
    {
        return new ServiceSpot(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"), tag.getFloat("Yaw"));
    }

    /** @return the spot as the editor shows it: x, y, z and the facing in degrees */
    public String text()
    {
        return String.format(Locale.ROOT, "%.1f %.1f %.1f %.0f", x, y, z, yaw);
    }

    /** Reads "x y z" with an optional facing behind it. */
    public static Optional<ServiceSpot> parse(@Nullable String text)
    {
        String[] parts = text == null ? new String[0] : text.trim().split("[\\s,;]+");
        if (parts.length < 3 || parts.length > 4)
            return Optional.empty();
        try
        {
            double x = Double.parseDouble(parts[0]);
            double y = Double.parseDouble(parts[1]);
            double z = Double.parseDouble(parts[2]);
            float yaw = parts.length == 4 ? Float.parseFloat(parts[3]) : 0F;
            // Written this way round so that a NaN fails too.
            if (!(Math.abs(x) <= LIMIT && Math.abs(y) <= LIMIT && Math.abs(z) <= LIMIT && Math.abs(yaw) <= 3600F))
                return Optional.empty();
            return Optional.of(new ServiceSpot(x, y, z, yaw));
        }
        catch (NumberFormatException exception)
        {
            return Optional.empty();
        }
    }
}
