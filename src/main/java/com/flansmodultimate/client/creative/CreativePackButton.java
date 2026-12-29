package com.flansmodultimate.client.creative;

import com.flansmodultimate.FlansMod;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Limits the mod's creative tabs to one content pack. The button sits in the free corner above the scroll bar; a click lists the packs in place of the items,
 * where the search box searches the packs. The list has no scroll bar of its own: the screen holds as many empty slots as the list is long and scrolls those.
 */
public final class CreativePackButton extends AbstractButton
{
    private static final String KEY_PREFIX = "gui." + FlansMod.MOD_ID + ".creative_packs.";
    private static final int SIZE = 12;
    private static final int BUTTON_X = 175;
    private static final int BUTTON_Y = 4;

    private static final int LIST_X = 8;
    private static final int LIST_Y = 17;
    private static final int LIST_WIDTH = 162;
    private static final int LINE_HEIGHT = 9;
    private static final int LINES_PER_ROW = 2;
    private static final int VISIBLE_ROWS = 5;
    private static final int VISIBLE_LINES = VISIBLE_ROWS * LINES_PER_ROW;
    private static final int PADDING = 3;
    /** Above the slots and below the item on the cursor. */
    private static final int LIST_DEPTH = 200;

    private static final int BORDER = 0xFF000000;
    private static final int BACKGROUND = 0xFF6E6E6E;
    private static final int HOVERED_BACKGROUND = 0xFF7E88BF;
    private static final int LIST_BACKGROUND = 0xFF4A4A4A;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int CHOSEN_TEXT = 0xFFFFFF55;
    private static final int COUNT_TEXT = 0xFFB0B0B0;

    private final CreativeTabScreen screen;
    private final int left;
    private final int top;
    private boolean open;
    private List<Line> lines = List.of();

    /** A line of the list; without a pack it stands for all of them. */
    private record Line(@Nullable String pack, int count)
    {}

    public CreativePackButton(CreativeTabScreen screen, int left, int top)
    {
        super(left + BUTTON_X, top + BUTTON_Y, SIZE, SIZE, Component.translatable(KEY_PREFIX + "title"));
        this.screen = screen;
        this.left = left;
        this.top = top;
        followTab();
    }

    /** Shows the button only where there is something to choose. */
    public void followTab()
    {
        visible = CreativeTabContents.isOwnTab(screen.flansmodultimateSelectedTab())
            && (CreativeTabContents.getChosenPack() != null || CreativeTabContents.countItems(screen.flansmodultimateSelectedTab()).size() > 1);
        updateTooltip();
    }

    public void close()
    {
        open = false;
    }

    /** Lists the packs that match the search box, if the list is open, and makes the screen scroll through it. */
    public boolean fillList(List<ItemStack> items)
    {
        if (!open)
            return false;

        Map<String, Integer> packs = CreativeTabContents.countItems(screen.flansmodultimateSelectedTab());
        String search = screen.flansmodultimateSearchText().strip().toLowerCase(Locale.ROOT);
        List<Line> found = new ArrayList<>();
        found.add(new Line(null, packs.values().stream().mapToInt(Integer::intValue).sum()));
        packs.entrySet().stream().filter(pack -> pack.getKey().toLowerCase(Locale.ROOT).contains(search)).forEach(pack -> found.add(new Line(pack.getKey(), pack.getValue())));
        lines = List.copyOf(found);

        int rows = (lines.size() + LINES_PER_ROW - 1) / LINES_PER_ROW;
        CreativeTabContents.replace(items, Collections.nCopies(rows * ArmorTabLayout.COLUMNS, ItemStack.EMPTY));
        return true;
    }

    /** Draws the list over the slots, in the coordinates of the window. */
    public void renderList(GuiGraphics graphics, int mouseX, int mouseY)
    {
        if (!open || !visible)
            return;

        graphics.pose().pushPose();
        graphics.pose().translate(0F, 0F, LIST_DEPTH);
        graphics.fill(LIST_X, LIST_Y, LIST_X + LIST_WIDTH, LIST_Y + VISIBLE_LINES * LINE_HEIGHT, LIST_BACKGROUND);
        Font font = Minecraft.getInstance().font;
        int first = firstLine();
        int hovered = lineAt((double) mouseX + left, (double) mouseY + top);
        for (int i = first; i < Math.min(lines.size(), first + VISIBLE_LINES); i++)
        {
            Line line = lines.get(i);
            int y = LIST_Y + (i - first) * LINE_HEIGHT;
            if (i == hovered)
                graphics.fill(LIST_X, y, LIST_X + LIST_WIDTH, y + LINE_HEIGHT, HOVERED_BACKGROUND);

            String count = Integer.toString(line.count());
            int countX = LIST_X + LIST_WIDTH - PADDING - font.width(count);
            graphics.drawString(font, count, countX, y + 1, COUNT_TEXT, false);
            graphics.drawString(font, shorten(font, nameOf(line.pack()).getString(), countX - LIST_X - 2 * PADDING), LIST_X + PADDING, y + 1, isChosen(line) ? CHOSEN_TEXT : TEXT, false);
        }
        graphics.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        if (!open || !visible || !isOverList(mouseX, mouseY))
            return super.mouseClicked(mouseX, mouseY, button);

        int line = lineAt(mouseX, mouseY);
        if (line >= 0 && isValidClickButton(button))
        {
            playDownSound(Minecraft.getInstance().getSoundManager());
            CreativeTabContents.setChosenPack(lines.get(line).pack());
            toggle();
        }
        // A click beside the lines must not reach the empty slots below the list
        return true;
    }

    @Override
    public void onPress()
    {
        toggle();
    }

    private void toggle()
    {
        open = !open;
        updateTooltip();
        screen.flansmodultimateResetItems();
    }

    @Override
    protected void renderWidget(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        graphics.fill(getX(), getY(), getX() + SIZE, getY() + SIZE, BORDER);
        graphics.fill(getX() + 1, getY() + 1, getX() + SIZE - 1, getY() + SIZE - 1, isHovered() || open ? HOVERED_BACKGROUND : BACKGROUND);
        // A funnel, lit while only one pack is shown
        int color = CreativeTabContents.getChosenPack() == null ? TEXT : CHOSEN_TEXT;
        graphics.fill(getX() + 2, getY() + 3, getX() + 10, getY() + 4, color);
        graphics.fill(getX() + 3, getY() + 5, getX() + 9, getY() + 6, color);
        graphics.fill(getX() + 5, getY() + 7, getX() + 7, getY() + 9, color);
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output)
    {
        defaultButtonNarrationText(output);
    }

    private void updateTooltip()
    {
        setTooltip(Tooltip.create(getMessage().copy().append(CommonComponents.NEW_LINE).append(nameOf(CreativeTabContents.getChosenPack()).copy().withStyle(ChatFormatting.GRAY))));
    }

    private int firstLine()
    {
        int hiddenRows = Math.max(0, (lines.size() + LINES_PER_ROW - 1) / LINES_PER_ROW - VISIBLE_ROWS);
        return Math.round(screen.flansmodultimateScroll() * hiddenRows) * LINES_PER_ROW;
    }

    /** @return the line below the cursor, or -1 */
    private int lineAt(double mouseX, double mouseY)
    {
        if (!isOverList(mouseX, mouseY))
            return -1;
        int line = firstLine() + (int) (mouseY - top - LIST_Y) / LINE_HEIGHT;
        return line < lines.size() ? line : -1;
    }

    private boolean isOverList(double mouseX, double mouseY)
    {
        double x = mouseX - left - LIST_X;
        double y = mouseY - top - LIST_Y;
        return x >= 0 && x < LIST_WIDTH && y >= 0 && y < VISIBLE_LINES * LINE_HEIGHT;
    }

    private static boolean isChosen(Line line)
    {
        String chosen = CreativeTabContents.getChosenPack();
        return chosen == null ? line.pack() == null : chosen.equalsIgnoreCase(line.pack());
    }

    private static Component nameOf(@Nullable String pack)
    {
        return pack == null ? Component.translatable(KEY_PREFIX + "all") : Component.literal(pack);
    }

    private static String shorten(Font font, String text, int width)
    {
        if (font.width(text) <= width)
            return text;
        String ellipsis = CommonComponents.ELLIPSIS.getString();
        return font.plainSubstrByWidth(text, width - font.width(ellipsis)) + ellipsis;
    }
}
