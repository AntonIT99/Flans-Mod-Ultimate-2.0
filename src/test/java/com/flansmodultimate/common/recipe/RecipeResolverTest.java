package com.flansmodultimate.common.recipe;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecipeResolverTest
{
    @BeforeAll
    static void registries() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void findsVanillaItemsWhoseNameLacksItsUnderscores()
    {
        assertEquals(Optional.of(ResourceLocation.tryParse("minecraft:iron_horse_armor")), RecipeResolver.resolveItemId("ironHorseArmor", null));
        assertEquals(Optional.of(ResourceLocation.tryParse("minecraft:iron_horse_armor")), RecipeResolver.resolveItemId("minecraft:iron_horsearmor", null));
    }

    @Test
    void leavesUnknownNamesUnresolved()
    {
        assertEquals(Optional.empty(), RecipeResolver.resolveItemId("27072_Part_Wheel_Car", null));
    }
}
