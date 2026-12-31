package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.world.WorldAddition;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceLocation;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** What worlds can be created with or without. Mods are constructed in parallel and may register at the same time. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WorldAdditionRegistry
{
    private static final Comparator<WorldAddition> OWN_FIRST = Comparator.comparing(addition -> !FlansMod.MOD_ID.equals(addition.id().getNamespace()));

    private static final Map<ResourceLocation, WorldAddition> ADDITIONS = new ConcurrentHashMap<>();

    public static void register(WorldAddition addition)
    {
        if (ADDITIONS.putIfAbsent(addition.id(), addition) != null)
            throw new IllegalArgumentException("A world addition is already registered as " + addition.id());
    }

    /** In the order they are shown, which does not depend on the order mods load in. */
    public static List<WorldAddition> all()
    {
        return ADDITIONS.values().stream().sorted(OWN_FIRST.thenComparing(WorldAddition::id)).toList();
    }
}
