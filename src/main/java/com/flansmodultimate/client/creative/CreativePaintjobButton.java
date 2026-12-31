package com.flansmodultimate.client.creative;

import com.flansmodultimate.FlansMod;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Shows or hides the painted versions of items in the mod's creative tabs. Like the sort button, it takes its room from the search box. */
public final class CreativePaintjobButton extends CreativeTabButton
{
    /** How much narrower the search box is beside the button. */
    public static final int ROOM = 14;

    private static final String KEY_PREFIX = "gui." + FlansMod.MOD_ID + ".creative_paintjobs.";
    private static final int BUTTON_X = 147;

    public CreativePaintjobButton(CreativeTabScreen screen, int left, int top)
    {
        super(screen, left + BUTTON_X, top, Component.translatable(KEY_PREFIX + "title"));
        followTab();
    }

    /** Shows the button only in tabs with painted items. */
    @Override
    public void followTab()
    {
        visible = CreativeTabContents.isOwnTab(screen.flansmodultimateSelectedTab()) && CreativeTabContents.hasPaintjobs(screen.flansmodultimateSelectedTab());
        updateTooltip();
    }

    @Override
    public void onPress()
    {
        CreativeTabContents.setPaintjobsShown(!CreativeTabContents.isPaintjobsShown());
        updateTooltip();
        screen.flansmodultimateRefreshItems();
    }

    @Override
    protected Component getChoice()
    {
        return Component.translatable(KEY_PREFIX + (CreativeTabContents.isPaintjobsShown() ? "shown" : "hidden"));
    }

    @Override
    protected boolean isLit()
    {
        return !CreativeTabContents.isPaintjobsShown();
    }

    /** Four colour swatches, or the only one left. */
    @Override
    protected void renderIcon(GuiGraphics graphics, int x, int y, int color)
    {
        graphics.fill(x + 2, y + 2, x + 5, y + 5, color);
        if (CreativeTabContents.isPaintjobsShown())
        {
            graphics.fill(x + 7, y + 2, x + 10, y + 5, color);
            graphics.fill(x + 2, y + 7, x + 5, y + 10, color);
            graphics.fill(x + 7, y + 7, x + 10, y + 10, color);
        }
    }
}
