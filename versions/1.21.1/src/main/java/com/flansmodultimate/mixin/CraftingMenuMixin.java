package com.flansmodultimate.mixin;

import com.flansmodultimate.platform.recipe.CraftingPlatform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

import java.util.Optional;

/** Lets the player choose the result when the grid of a crafting table or the inventory fits several recipes. */
@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin
{
    // Changes the found recipe instead of the call that finds it, which other mods may redirect.
    @SuppressWarnings("OptionalUsedAsFieldOrParameterType") // The type of the vanilla variable.
    @ModifyVariable(method = "slotChangedCraftingGrid", at = @At("STORE"))
    private static Optional<RecipeHolder<CraftingRecipe>> flansmodultimateUseChosenRecipe(Optional<RecipeHolder<CraftingRecipe>> found, AbstractContainerMenu pMenu, Level pLevel, Player pPlayer,
        CraftingContainer pContainer, ResultContainer pResult, RecipeHolder<CraftingRecipe> pRecipe)
    {
        return CraftingPlatform.chosen(found, pLevel, pPlayer, pContainer);
    }
}
