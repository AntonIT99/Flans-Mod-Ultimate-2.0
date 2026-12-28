package com.flansmodultimate.common.recipe;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.minecraft.resources.ResourceLocation;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CraftingChoicesTest
{
    private static final UUID PLAYER = new UUID(1, 2);
    private static final ResourceLocation TAP = ResourceLocation.fromNamespaceAndPath("flansmod", "taphip_barrel_shaped");
    private static final ResourceLocation PARTS = ResourceLocation.fromNamespaceAndPath("flansmod", "smp_barrel_shaped");
    private static final ResourceLocation THIRD = ResourceLocation.fromNamespaceAndPath("flansmod", "monolith_barrel_shaped");
    private static final ResourceLocation VANILLA = ResourceLocation.fromNamespaceAndPath("minecraft", "barrel");
    private static final ResourceLocation OTHER_MOD = ResourceLocation.fromNamespaceAndPath("othermod", "barrel");

    @AfterEach
    void forget()
    {
        CraftingChoices.forget(PLAYER);
    }

    @Test
    void withoutAChoiceTheFoundRecipeStays()
    {
        assertEquals(Optional.empty(), CraftingChoices.replacement(PLAYER, TAP, recipe -> true));
    }

    @Test
    void theLatestFittingChoiceWins()
    {
        CraftingChoices.remember(PLAYER, PARTS);
        CraftingChoices.remember(PLAYER, THIRD);
        Set<ResourceLocation> all = Set.of(TAP, PARTS, THIRD);
        assertEquals(Optional.of(THIRD), CraftingChoices.replacement(PLAYER, TAP, all::contains));
        // A recipe for other ingredients does not get in the way of an older choice.
        assertEquals(Optional.of(PARTS), CraftingChoices.replacement(PLAYER, TAP, Set.of(TAP, PARTS)::contains));

        CraftingChoices.remember(PLAYER, TAP);
        assertEquals(Optional.empty(), CraftingChoices.replacement(PLAYER, TAP, all::contains));
        CraftingChoices.remember(PLAYER, PARTS);
        assertEquals(Optional.of(PARTS), CraftingChoices.replacement(PLAYER, TAP, all::contains));
    }

    @Test
    void choicesBelongToOnePlayerAndEndWithTheSession()
    {
        CraftingChoices.remember(PLAYER, PARTS);
        assertEquals(Optional.empty(), CraftingChoices.replacement(new UUID(3, 4), TAP, recipe -> true));
        CraftingChoices.forget(PLAYER);
        assertEquals(Optional.empty(), CraftingChoices.replacement(PLAYER, TAP, recipe -> true));
    }

    @Test
    void conflictsWithoutAContentPackAreLeftAlone()
    {
        CraftingChoices.remember(PLAYER, OTHER_MOD);
        assertEquals(Optional.empty(), CraftingChoices.replacement(PLAYER, VANILLA, recipe -> true));
        assertEquals(Optional.of(OTHER_MOD), CraftingChoices.replacement(PLAYER, TAP, recipe -> true));
    }

    @Test
    void onlyTheLatestChoicesAreKept()
    {
        CraftingChoices.remember(PLAYER, PARTS);
        for (int i = 0; i < 64; i++)
            CraftingChoices.remember(PLAYER, ResourceLocation.fromNamespaceAndPath("flansmod", "recipe_" + i));
        assertEquals(Optional.empty(), CraftingChoices.replacement(PLAYER, TAP, PARTS::equals));
    }
}
