package com.flansmodultimate.client.creative;

import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** A small button in the title row of the creative inventory. Its icon is lit while it changes what the tabs show, and its tooltip names the choice. */
abstract class CreativeTabButton extends AbstractButton
{
    protected static final int HOVERED_BACKGROUND = 0xFF7E88BF;
    protected static final int TEXT = 0xFFFFFFFF;
    protected static final int CHOSEN_TEXT = 0xFFFFFF55;

    private static final int SIZE = 12;
    private static final int TOP = 4;
    private static final int BORDER = 0xFF000000;
    private static final int BACKGROUND = 0xFF6E6E6E;

    protected final CreativeTabScreen screen;

    protected CreativeTabButton(CreativeTabScreen screen, int x, int windowTop, Component title)
    {
        super(x, windowTop + TOP, SIZE, SIZE, title);
        this.screen = screen;
    }

    /** Adapts the button to the selected tab. */
    public abstract void followTab();

    protected abstract Component getChoice();

    protected abstract boolean isLit();

    /** Draws the icon from the upper left corner of the button. */
    protected abstract void renderIcon(GuiGraphics graphics, int x, int y, int color);

    protected boolean isPressedDown()
    {
        return false;
    }

    protected void updateTooltip()
    {
        setTooltip(Tooltip.create(getMessage().copy().append(CommonComponents.NEW_LINE).append(getChoice().copy().withStyle(ChatFormatting.GRAY))));
    }

    @Override
    protected void renderWidget(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        graphics.fill(getX(), getY(), getX() + SIZE, getY() + SIZE, BORDER);
        graphics.fill(getX() + 1, getY() + 1, getX() + SIZE - 1, getY() + SIZE - 1, isHovered() || isPressedDown() ? HOVERED_BACKGROUND : BACKGROUND);
        renderIcon(graphics, getX(), getY(), isLit() ? CHOSEN_TEXT : TEXT);
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output)
    {
        defaultButtonNarrationText(output);
    }
}
