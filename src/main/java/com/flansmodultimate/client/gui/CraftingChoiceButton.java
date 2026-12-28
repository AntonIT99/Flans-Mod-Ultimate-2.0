package com.flansmodultimate.client.gui;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.item.IFlanItem;
import com.flansmodultimate.common.recipe.CraftingChoices;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.PacketCraftingChoice;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.recipe.CraftingPlatform;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Sits below the result of a crafting grid while the ingredients fit several recipes, and switches between their
 * results. It shows nothing for ordinary recipes.
 */
public final class CraftingChoiceButton extends AbstractButton
{
    private static final String KEY_PREFIX = "gui." + FlansMod.MOD_ID + ".crafting_choice.";
    private static final int WIDTH = 16;
    private static final int HEIGHT = 10;
    private static final int BELOW_RESULT = 24;
    private static final int LISTED = 9;
    private static final int TOOLTIP_WIDTH = 170;
    private static final int BORDER = 0xFF000000;
    private static final int BACKGROUND = 0xFF6E6E6E;
    private static final int HOVERED_BACKGROUND = 0xFF7E88BF;
    private static final int TEXT = 0xFFFFFFFF;

    private final AbstractContainerScreen<?> screen;
    private final Slot resultSlot;
    private final CraftingContainer grid;
    /** The ingredients the options were looked up for; going through all recipes every frame would be slow. */
    private List<ItemStack> shownIngredients = List.of();
    private ItemStack shownResult = ItemStack.EMPTY;
    private List<CraftingPlatform.Option> options = List.of();
    private List<FormattedCharSequence> tooltipLines = List.of();
    private boolean backwards;

    private CraftingChoiceButton(AbstractContainerScreen<?> screen, Slot resultSlot, CraftingContainer grid)
    {
        super(0, 0, WIDTH, HEIGHT, Component.translatable(KEY_PREFIX + "title"));
        this.screen = screen;
        this.resultSlot = resultSlot;
        this.grid = grid;
        active = false;
        followResultSlot();
    }

    /** The button for a screen with a crafting grid, or {@code null} for any other screen. */
    @Nullable
    public static CraftingChoiceButton create(AbstractContainerScreen<?> screen)
    {
        CraftingContainer grid = CraftingChoices.grid(screen.getMenu());
        if (grid == null || CraftingChoices.isHandledElsewhere())
            return null;
        return screen.getMenu().slots.stream().filter(ResultSlot.class::isInstance).findFirst().map(slot -> new CraftingChoiceButton(screen, slot, grid)).orElse(null);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        backwards = button == 1;
        boolean clicked = super.mouseClicked(mouseX, mouseY, button);
        backwards = false;
        return clicked;
    }

    @Override
    protected boolean isValidClickButton(int button)
    {
        return button == 0 || button == 1;
    }

    @Override
    public void onPress()
    {
        if (options.isEmpty())
            return;
        int current = currentOption();
        int next = backwards ? Math.max(current, 0) - 1 : current + 1;
        PacketHandler.sendToServer(new PacketCraftingChoice(screen.getMenu().containerId, options.get(Math.floorMod(next, options.size())).recipe()));
    }

    @Override
    protected void renderWidget(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        // The recipe book moves the whole window while the screen is open
        followResultSlot();
        refresh();
        if (!active)
            return;

        graphics.fill(getX(), getY(), getX() + WIDTH, getY() + HEIGHT, BORDER);
        graphics.fill(getX() + 1, getY() + 1, getX() + WIDTH - 1, getY() + HEIGHT - 1, isHoveredOrFocused() ? HOVERED_BACKGROUND : BACKGROUND);
        graphics.drawCenteredString(Minecraft.getInstance().font, "<>", getX() + WIDTH / 2, getY() + 1, TEXT);

        // A vanilla widget tooltip leaves the screen when it is higher than the space above or below the button
        if (isHovered() || isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard())
            screen.setTooltipForNextRenderPass(tooltipLines, (screenWidth, screenHeight, x, y, width, height) ->
                DefaultTooltipPositioner.INSTANCE.positionTooltip(screenWidth, screenHeight, getX() + WIDTH / 2, getY() + HEIGHT / 2, width, height), true);
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output)
    {
        defaultButtonNarrationText(output);
        int current = currentOption();
        if (current >= 0)
            output.add(NarratedElementType.HINT, describe(options.get(current).result(), true));
    }

    private void followResultSlot()
    {
        setX(screen.getGuiLeft() + resultSlot.x);
        setY(screen.getGuiTop() + resultSlot.y + BELOW_RESULT);
    }

    private void refresh()
    {
        boolean gridChanged = !sameIngredients();
        if (gridChanged)
        {
            shownIngredients = ingredients();
            options = findOptions();
        }
        ItemStack result = resultSlot.getItem();
        if (!gridChanged && ItemStack.matches(result, shownResult))
            return;

        shownResult = result.copy();
        active = !options.isEmpty() && !result.isEmpty();
        tooltipLines = active ? describeOptions() : List.of();
    }

    private List<ItemStack> ingredients()
    {
        List<ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < grid.getContainerSize(); i++)
            stacks.add(grid.getItem(i).copy());
        return stacks;
    }

    private boolean sameIngredients()
    {
        if (shownIngredients.size() != grid.getContainerSize())
            return false;
        for (int i = 0; i < shownIngredients.size(); i++)
        {
            if (!ItemStackData.isSameItemSameData(shownIngredients.get(i), grid.getItem(i)))
                return false;
        }
        return true;
    }

    /** The different results of the grid, or nothing when there is no choice or no content pack is involved. */
    private List<CraftingPlatform.Option> findOptions()
    {
        Level level = Minecraft.getInstance().level;
        if (level == null || grid.isEmpty())
            return List.of();

        List<CraftingPlatform.Option> found = new ArrayList<>();
        boolean flans = false;
        for (CraftingPlatform.Option option : CraftingPlatform.options(level, grid))
        {
            flans |= CraftingChoices.isFlansRecipe(option.recipe());
            if (!option.result().isEmpty() && found.stream().noneMatch(other -> ItemStack.matches(other.result(), option.result())))
                found.add(option);
        }
        return flans && found.size() > 1 ? List.copyOf(found) : List.of();
    }

    private int currentOption()
    {
        for (int i = 0; i < options.size(); i++)
        {
            if (ItemStack.matches(options.get(i).result(), resultSlot.getItem()))
                return i;
        }
        return -1;
    }

    /** Spells out the current option and gives the others one line each, so that the list fits on small screens. */
    private List<FormattedCharSequence> describeOptions()
    {
        Font font = Minecraft.getInstance().font;
        int current = currentOption();
        int first = Math.max(0, Math.min(current - LISTED / 2, options.size() - LISTED));
        int end = Math.min(options.size(), first + LISTED);
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(Component.translatable(KEY_PREFIX + "title").append(" (" + (current + 1) + "/" + options.size() + ")"), TOOLTIP_WIDTH));
        if (first > 0)
            lines.add(CommonComponents.ELLIPSIS.getVisualOrderText());
        for (int i = first; i < end; i++)
        {
            Component option = describe(options.get(i).result(), i == current);
            if (i == current)
                lines.addAll(font.split(option, TOOLTIP_WIDTH));
            else
                lines.add(shorten(font, option));
        }
        if (end < options.size())
            lines.add(CommonComponents.ELLIPSIS.getVisualOrderText());
        lines.addAll(font.split(Component.translatable(KEY_PREFIX + "hint").withStyle(ChatFormatting.GRAY), TOOLTIP_WIDTH));
        return List.copyOf(lines);
    }

    private static FormattedCharSequence shorten(Font font, Component text)
    {
        if (font.width(text) <= TOOLTIP_WIDTH)
            return text.getVisualOrderText();
        FormattedText start = font.substrByWidth(text, TOOLTIP_WIDTH - font.width(CommonComponents.ELLIPSIS));
        return Language.getInstance().getVisualOrder(FormattedText.composite(start, CommonComponents.ELLIPSIS));
    }

    private static Component describe(ItemStack stack, boolean current)
    {
        MutableComponent line = Component.literal(current ? "> " : "").append(stack.getHoverName()).withStyle(current ? ChatFormatting.YELLOW : ChatFormatting.WHITE);
        if (stack.getCount() > 1)
            line.append(" x" + stack.getCount());
        // Items of different packs often share their name as well
        if (stack.getItem() instanceof IFlanItem<?> item && !item.getContentPack().isBlank())
            line.append(Component.literal(" - " + item.getContentPack()).withStyle(ChatFormatting.DARK_GRAY));
        return line;
    }
}
