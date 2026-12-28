package com.flansmodultimate.common.recipe;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.recipe.CraftingPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.GameRules;

import java.util.*;
import java.util.function.Predicate;

/**
 * Which item a player wants from a crafting grid that fits several recipes. Content packs often give different items
 * the same recipe, and the game alone would always make the first of them. The choices last until the player leaves.
 * Used on the server thread only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CraftingChoices
{
    private static final String POLYMORPH_ID = "polymorph";
    private static final int REMEMBERED = 64;
    /** The recipes each player asked for, the latest first. */
    private static final Map<UUID, Deque<ResourceLocation>> CHOICES = new HashMap<>();

    /** Polymorph offers the same choice for every recipe, so it replaces this one. */
    public static boolean isHandledElsewhere()
    {
        return PlatformEnvironment.isModLoaded(POLYMORPH_ID);
    }

    /** Whether the recipe comes from this mod or a content pack; conflicts between other recipes are left alone. */
    public static boolean isFlansRecipe(ResourceLocation recipe)
    {
        return recipe.getNamespace().equals(FlansMod.FLANSMOD_ID) || recipe.getNamespace().equals(FlansMod.MOD_ID);
    }

    public static void remember(UUID player, ResourceLocation recipe)
    {
        Deque<ResourceLocation> choices = CHOICES.computeIfAbsent(player, id -> new ArrayDeque<>());
        choices.remove(recipe);
        choices.addFirst(recipe);
        if (choices.size() > REMEMBERED)
            choices.removeLast();
    }

    public static void forget(UUID player)
    {
        CHOICES.remove(player);
    }

    /** The recipe to use instead of the one the game found: the latest choice that fits the grid as well. */
    public static Optional<ResourceLocation> replacement(UUID player, ResourceLocation found, Predicate<ResourceLocation> fits)
    {
        for (ResourceLocation choice : CHOICES.getOrDefault(player, new ArrayDeque<>()))
        {
            if (choice.equals(found))
                return Optional.empty();
            if ((isFlansRecipe(choice) || isFlansRecipe(found)) && fits.test(choice))
                return Optional.of(choice);
        }
        return Optional.empty();
    }

    /** The same for a real grid. Recipes the player may not use yet under limited crafting are passed over. */
    public static Optional<ResourceLocation> replacement(Player player, CraftingContainer grid, ResourceLocation found)
    {
        if (!(player instanceof ServerPlayer serverPlayer) || !CHOICES.containsKey(player.getUUID()) || isHandledElsewhere())
            return Optional.empty();
        return replacement(player.getUUID(), found, recipe -> mayUse(serverPlayer, recipe) && CraftingPlatform.matches(player.level(), grid, recipe));
    }

    private static boolean mayUse(ServerPlayer player, ResourceLocation recipe)
    {
        return !player.level().getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING) || player.getRecipeBook().contains(recipe);
    }

    /** The crafting grid of a menu, or {@code null} when it has none. */
    @Nullable
    public static CraftingContainer grid(AbstractContainerMenu menu)
    {
        for (Slot slot : menu.slots)
        {
            if (slot.container instanceof CraftingContainer grid)
                return grid;
        }
        return null;
    }

    /** The player picked another result for what lies in the grid. */
    public static void chooseResult(ServerPlayer player, int containerId, ResourceLocation recipe)
    {
        CraftingContainer grid = openGrid(player, containerId);
        if (grid != null && CraftingPlatform.matches(player.level(), grid, recipe))
            choose(player, grid, recipe);
    }

    /** The player clicked a recipe in the recipe book, which has already laid out its ingredients if they are there. */
    public static void chooseFromRecipeBook(ServerPlayer player, int containerId, ResourceLocation recipe)
    {
        CraftingContainer grid = openGrid(player, containerId);
        if (grid != null && CraftingPlatform.exists(player.level(), recipe))
            choose(player, grid, recipe);
    }

    @Nullable
    private static CraftingContainer openGrid(ServerPlayer player, int containerId)
    {
        AbstractContainerMenu menu = player.containerMenu;
        return menu.containerId == containerId && !player.isSpectator() && menu.stillValid(player) && !isHandledElsewhere() ? grid(menu) : null;
    }

    private static void choose(ServerPlayer player, CraftingContainer grid, ResourceLocation recipe)
    {
        remember(player.getUUID(), recipe);
        player.containerMenu.slotsChanged(grid);
    }
}
