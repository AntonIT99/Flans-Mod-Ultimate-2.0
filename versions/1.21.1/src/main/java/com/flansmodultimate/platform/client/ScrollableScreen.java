package com.flansmodultimate.platform.client;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that shared code can let react to the mouse wheel, whose callback differs between Minecraft versions. */
public abstract class ScrollableScreen extends Screen
{
    protected ScrollableScreen(Component title)
    {
        super(title);
    }

    /**
     * @param scroll
     *            positive when scrolling up
     */
    protected abstract boolean onScroll(double mouseX, double mouseY, double scroll);

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scroll)
    {
        return onScroll(mouseX, mouseY, scroll) || super.mouseScrolled(mouseX, mouseY, scrollX, scroll);
    }
}
