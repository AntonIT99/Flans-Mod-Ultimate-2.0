package com.flansmodultimate.platform.recipe;

import com.flansmodultimate.common.recipe.CraftingChoices;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/** Looks up crafting recipes, which carry their own ID in this version. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CraftingPlatform
{
    /** A recipe that fits a grid, and what it makes. */
    public record Option(ResourceLocation recipe, ItemStack result)
    {}

    public static List<Option> options(Level level, CraftingContainer grid)
    {
        return level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, level).stream().map(recipe -> new Option(recipe.getId(), recipe.assemble(grid, level.registryAccess()))).toList();
    }

    public static boolean exists(Level level, ResourceLocation recipe)
    {
        return find(level, recipe).isPresent();
    }

    public static boolean matches(Level level, CraftingContainer grid, ResourceLocation recipe)
    {
        return find(level, recipe).filter(found -> found.matches(grid, level)).isPresent();
    }

    /** The recipe the player chose for the grid, or else the one the game found. */
    public static Optional<CraftingRecipe> chosen(Optional<CraftingRecipe> found, Level level, Player player, CraftingContainer grid)
    {
        return found.flatMap(recipe -> CraftingChoices.replacement(player, grid, recipe.getId())).flatMap(recipe -> find(level, recipe)).or(() -> found);
    }

    private static Optional<CraftingRecipe> find(Level level, ResourceLocation recipe)
    {
        return level.getRecipeManager().byKey(recipe).filter(CraftingRecipe.class::isInstance).map(CraftingRecipe.class::cast);
    }
}
