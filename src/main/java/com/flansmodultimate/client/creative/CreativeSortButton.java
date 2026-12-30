package com.flansmodultimate.client.creative;

import com.flansmodultimate.FlansMod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Switches the mod's creative tabs to the next {@link CreativeSortOrder}. The button takes the end of the search box, which is narrower in these tabs. */
public final class CreativeSortButton extends CreativeTabButton
{
    /** Where the search box starts and how wide it can be beside the button. */
    public static final int SEARCH_X = 82;
    public static final int SEARCH_WIDTH = 77;

    private static final int BUTTON_X = 161;

    public CreativeSortButton(CreativeTabScreen screen, int left, int top)
    {
        super(screen, left + BUTTON_X, top, Component.translatable("gui." + FlansMod.MOD_ID + ".creative_sort.title"));
        followTab();
    }

    @Override
    public void followTab()
    {
        visible = CreativeTabContents.isOwnTab(screen.flansmodultimateSelectedTab());
        updateTooltip();
    }

    @Override
    public void onPress()
    {
        // An order that makes no difference in this tab would look like a button that does not work
        CreativeSortOrder order = CreativeTabContents.getSortOrder().next();
        while (order != CreativeSortOrder.SETS && !CreativeTabContents.hasSets(screen.flansmodultimateSelectedTab()) && !CreativeTabSorter.changes(screen.flansmodultimateSelectedTab(), order))
            order = order.next();
        CreativeTabContents.setSortOrder(order);
        updateTooltip();
        screen.flansmodultimateRefreshItems();
    }

    @Override
    protected Component getChoice()
    {
        return CreativeTabContents.getSortOrder().getName();
    }

    @Override
    protected boolean isLit()
    {
        return CreativeTabContents.getSortOrder() != CreativeSortOrder.SETS;
    }

    /** Bars that become shorter. */
    @Override
    protected void renderIcon(GuiGraphics graphics, int x, int y, int color)
    {
        graphics.fill(x + 2, y + 3, x + 10, y + 4, color);
        graphics.fill(x + 2, y + 5, x + 8, y + 6, color);
        graphics.fill(x + 2, y + 7, x + 6, y + 8, color);
        graphics.fill(x + 2, y + 9, x + 4, y + 10, color);
    }
}
