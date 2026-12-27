package com.flansmodultimate.platform.entity;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/** Version boundary for looking up mob effects by their legacy numeric potion IDs and applying the effects definitions list. */
public final class EffectPlatform
{
    private EffectPlatform()
    {}

    /**
     * Gives the target an effect a definition lists. An instant effect, such as Instant Health or Instant Damage, takes hold once,
     * the way a splash potion's does: added as a lasting effect, the game would repeat it every tick for its whole duration, where
     * 1.7.10 never fired it at all.
     *
     * @param direct
     *            the entity that brought the effect, such as a bullet or grenade, or null
     * @param owner
     *            the entity credited with it, such as the shooter, or null
     * @return whether the effect took hold
     */
    public static boolean apply(LivingEntity target, MobEffectInstance effect, @Nullable Entity direct, @Nullable Entity owner)
    {
        // 1.21 effect instances hold a registry holder rather than the effect itself.
        if (effect.getEffect().value().isInstantenous())
        {
            if (!target.isAlive() || !target.canBeAffected(effect))
                return false;
            effect.getEffect().value().applyInstantenousEffect(direct, owner, target, effect.getAmplifier(), 1D);
            return true;
        }
        return target.addEffect(new MobEffectInstance(effect), owner != null ? owner : direct);
    }

    /** Takes every harmful effect from the entity. @return whether it had any */
    public static boolean removeHarmful(LivingEntity target)
    {
        boolean removed = false;
        for (MobEffectInstance effect : List.copyOf(target.getActiveEffects()))
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                removed |= target.removeEffect(effect.getEffect());
        return removed;
    }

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
