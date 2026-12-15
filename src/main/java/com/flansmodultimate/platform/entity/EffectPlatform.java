package com.flansmodultimate.platform.entity;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;

/** Version boundary for looking up mob effects by their legacy numeric potion IDs. */
public final class EffectPlatform
{
    private EffectPlatform()
    {}

    /** An effect instance for the legacy 1-based potion ID, or null if no effect has that ID. */
    @Nullable
    public static MobEffectInstance legacyEffect(int legacyId, int duration, int amplifier, boolean ambient, boolean visible)
    {
        // The 1.21 built-in registry is indexed from zero, while legacy content uses 1-based IDs.
        return BuiltInRegistries.MOB_EFFECT.getHolder(legacyId - 1).map(effect -> new MobEffectInstance(effect, duration, amplifier, ambient, visible)).orElse(null);
    }

    /**
     * An effect instance for a registry name, with or without a namespace, or null when nothing is registered
     * under it. Definitions name effects the way the game shows them, so {@code NightVision} and
     * {@code night_vision} both resolve.
     */
    @Nullable
    public static MobEffectInstance namedEffect(String name, int duration, int amplifier, boolean ambient, boolean visible)
    {
        ResourceLocation id = ResourceLocation.tryParse(normalize(name));
        if (id == null)
            return null;
        // 1.21 effect instances hold a registry holder rather than the effect itself.
        return BuiltInRegistries.MOB_EFFECT.getHolder(id).map(effect -> new MobEffectInstance(effect, duration, amplifier, ambient, visible)).orElse(null);
    }

    /** Turns a display spelling such as {@code NightVision} or {@code Night Vision} into a registry path. */
    private static String normalize(String name)
    {
        String trimmed = name.trim().replace(' ', '_').replace('-', '_');
        StringBuilder path = new StringBuilder(trimmed.length() + 4);
        for (int i = 0; i < trimmed.length(); i++)
        {
            char character = trimmed.charAt(i);
            if (Character.isUpperCase(character) && i > 0 && trimmed.charAt(i - 1) != '_' && !Character.isUpperCase(trimmed.charAt(i - 1)))
                path.append('_');
            path.append(Character.toLowerCase(character));
        }
        return path.toString();
    }
}
