package com.flansmodultimate.client.render;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;

/** Lets dimensions of content packs colour Minecraft's clouds. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CloudTints
{
    private static final List<BiFunction<ClientLevel, Vec3, Vec3>> TINTS = new CopyOnWriteArrayList<>();

    /** @param tint makes the colour of the clouds in a world from what Minecraft has worked out for the time and weather */
    public static void register(BiFunction<ClientLevel, Vec3, Vec3> tint)
    {
        TINTS.add(Objects.requireNonNull(tint));
    }

    /** Render thread. */
    public static Vec3 apply(Vec3 color)
    {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null)
            return color;
        Vec3 tinted = color;
        for (BiFunction<ClientLevel, Vec3, Vec3> tint : TINTS)
            tinted = tint.apply(level, tinted);
        return tinted;
    }
}
