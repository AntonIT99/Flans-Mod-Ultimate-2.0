package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketImpactSparks;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import static com.flansmodultimate.util.TypeReaderUtils.readFloatValues;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * Glowing sparks in a chosen colour that spray from whatever a round strikes, such as a blaster bolt's.
 * Colours are fractions from 0 to 1; the size scales how thick, fast and far the sparks are. Purely cosmetic.
 */
public record ImpactSparks(int count, float red, float green, float blue, float size)
{
    /** No sparks; the colour is that of hot metal. */
    public static final ImpactSparks DEFAULT = new ImpactSparks(0, 1F, 0.75F, 0.35F, 1F);

    public static final int MAX_COUNT = 64;
    public static final float MAX_SIZE = 4F;

    public ImpactSparks
    {
        count = Mth.clamp(count, 0, MAX_COUNT);
        red = finite(red, 0F, 1F);
        green = finite(green, 0F, 1F);
        blue = finite(blue, 0F, 1F);
        size = finite(size, 0F, MAX_SIZE);
    }

    public static ImpactSparks read(TypeFile file)
    {
        return read(file, "ImpactSpark");
    }

    /** Reads the keys {@code <key>s}, {@code <key>Color} and {@code <key>Size}. */
    public static ImpactSparks read(TypeFile file, String key)
    {
        int count = readValue(key + "s", DEFAULT.count, file);
        float[] colour = readFloatValues(key + "Color", file, 3).orElse(null);
        if (colour == null || colour.length < 3)
            colour = new float[]{DEFAULT.red, DEFAULT.green, DEFAULT.blue};
        return new ImpactSparks(count, colour[0], colour[1], colour[2], readValue(key + "Size", DEFAULT.size, file));
    }

    public boolean visible()
    {
        return count > 0 && size > 0F;
    }

    /** Shows the sparks of a contact to nearby players. Server side; the normal points out of the struck surface. */
    public void send(Level level, Vec3 position, Vec3 incoming, Vec3 outwardNormal)
    {
        if (level.isClientSide || !visible() || incoming.lengthSqr() < 1.0E-12D || outwardNormal.lengthSqr() < 1.0E-12D)
            return;
        PacketHandler.sendToAllAround(new PacketImpactSparks(position, sprayDirection(incoming, outwardNormal), outwardNormal.normalize(), this), position, ModCommonConfig.blockHitParticleRange(),
            level.dimension());
    }

    /** Between the surface normal and the ricochet direction, so sparks lean away from the shooter on glancing hits. */
    static Vec3 sprayDirection(Vec3 incoming, Vec3 outwardNormal)
    {
        return ArmourImpactEffects.reflectedDirection(incoming, outwardNormal).add(outwardNormal.normalize()).normalize();
    }

    private static float finite(float value, float min, float max)
    {
        return Float.isFinite(value) ? Mth.clamp(value, min, max) : min;
    }
}
