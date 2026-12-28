package com.flansmodultimate.network.server;

import com.flansmodultimate.common.recipe.CraftingChoices;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import com.flansmodultimate.platform.recipe.CraftingPlatform;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;

import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerRecipeBook;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameRules;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Two packs give different items the same recipe; the player gets the one they ask for. */
class PacketCraftingChoiceTest
{
    private static final int CONTAINER = 7;
    private static final ResourceLocation FIRST = ResourceLocation.fromNamespaceAndPath("flansmod", "first_shapeless");
    private static final ResourceLocation SECOND = ResourceLocation.fromNamespaceAndPath("flansmod", "second_shapeless");
    private static final ResourceLocation UNRELATED = ResourceLocation.fromNamespaceAndPath("flansmod", "unrelated_shapeless");

    private final UUID uuid = UUID.randomUUID();
    private final ServerLevel level = mock(ServerLevel.class);
    private final ServerPlayer player = mock(ServerPlayer.class);
    private final GameRules rules = new GameRules();
    private final ServerRecipeBook book = mock(ServerRecipeBook.class);
    private MockedStatic<PlatformEnvironment> environment;
    private CraftingMenu menu;
    private CraftingContainer grid;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void openCraftingTable()
    {
        environment = mockStatic(PlatformEnvironment.class);
        RecipeManager recipes = new RecipeManager(RegistryAccess.EMPTY);
        recipes.replaceRecipes(List.of(recipe(FIRST, Items.IRON_INGOT, Items.BUCKET), recipe(SECOND, Items.IRON_INGOT, Items.CAULDRON), recipe(UNRELATED, Items.GOLD_INGOT, Items.CLOCK)));
        when(level.getRecipeManager()).thenReturn(recipes);
        when(level.registryAccess()).thenReturn(RegistryAccess.EMPTY);
        when(level.getGameRules()).thenReturn(rules);
        when(player.level()).thenReturn(level);
        when(player.getUUID()).thenReturn(uuid);
        when(player.getRecipeBook()).thenReturn(book);
        menu = spy(new CraftingMenu(CONTAINER, new Inventory(player)));
        doReturn(true).when(menu).stillValid(player);
        player.containerMenu = menu;
        grid = CraftingChoices.grid(menu);
        assertNotNull(grid);
        grid.setItem(4, new ItemStack(Items.IRON_INGOT));
        clearInvocations(menu);
    }

    @AfterEach
    void close()
    {
        CraftingChoices.forget(uuid);
        environment.close();
    }

    private static RecipeHolder<?> recipe(ResourceLocation id, Item ingredient, Item result)
    {
        NonNullList<Ingredient> ingredients = NonNullList.of(Ingredient.EMPTY, Ingredient.of(ingredient));
        return new RecipeHolder<>(id, new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(result), ingredients));
    }

    private ResourceLocation made()
    {
        var found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level);
        return CraftingPlatform.chosen(found, level, player, grid).orElseThrow().id();
    }

    private void choose(int container, ResourceLocation recipe)
    {
        PacketBuffer buffer = new PacketBuffer(TestPacketBuffers.buffer());
        new PacketCraftingChoice(container, recipe).encodeInto(buffer);
        PacketCraftingChoice received = new PacketCraftingChoice();
        received.decodeInto(buffer);
        received.handleServerSide(player, level);
    }

    @Test
    void everyItemWithTheSameRecipeIsOfferedAndCanBeMade()
    {
        List<ResourceLocation> offered = CraftingPlatform.options(level, grid).stream().map(CraftingPlatform.Option::recipe).toList();
        assertEquals(2, offered.size());
        for (ResourceLocation recipe : offered)
        {
            choose(CONTAINER, recipe);
            assertEquals(recipe, made());
        }
        verify(menu, times(2)).slotsChanged(grid);
    }

    @Test
    void requestsThatDoNotFitTheOpenGridAreIgnored()
    {
        ResourceLocation usual = made();
        ResourceLocation other = usual.equals(FIRST) ? SECOND : FIRST;
        choose(CONTAINER, UNRELATED);
        choose(CONTAINER, ResourceLocation.fromNamespaceAndPath("flansmod", "missing"));
        choose(CONTAINER + 1, other);
        when(player.isSpectator()).thenReturn(true);
        choose(CONTAINER, other);
        verify(menu, never()).slotsChanged(any());
        assertEquals(usual, made());
    }

    @Test
    void aClickInTheRecipeBookChoosesItsRecipe()
    {
        for (ResourceLocation recipe : List.of(FIRST, SECOND, FIRST))
        {
            CraftingChoices.chooseFromRecipeBook(player, CONTAINER, recipe);
            assertEquals(recipe, made());
        }
        // Clicked while the ingredients of another recipe are laid out
        CraftingChoices.chooseFromRecipeBook(player, CONTAINER, UNRELATED);
        assertEquals(FIRST, made());
    }

    @Test
    void limitedCraftingKeepsLockedRecipesOut()
    {
        ResourceLocation usual = made();
        ResourceLocation other = usual.equals(FIRST) ? SECOND : FIRST;
        rules.getRule(GameRules.RULE_LIMITED_CRAFTING).set(true, null);
        choose(CONTAINER, other);
        assertEquals(usual, made());
        when(book.contains(other)).thenReturn(true);
        assertEquals(other, made());
    }

    @Test
    void polymorphTakesOverWhenInstalled()
    {
        ResourceLocation usual = made();
        choose(CONTAINER, usual.equals(FIRST) ? SECOND : FIRST);
        environment.when(() -> PlatformEnvironment.isModLoaded("polymorph")).thenReturn(true);
        assertEquals(usual, made());
    }
}
