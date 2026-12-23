package com.flansmodultimate.client.gui;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.client.update.UpdateCheck;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * The line the title screen shows while a newer release of an installed module exists: the module, its new
 * version, and the release page behind a click. The notice stays hidden until the check comes back, so it can
 * appear on the menu the player is already looking at.
 */
public final class UpdateNoticeWidget extends AbstractButton
{
    private static final String KEY_PREFIX = "gui." + FlansMod.MOD_ID + ".update.";
    private static final int HEIGHT = 13;
    private static final int PADDING = 6;
    /** Clear of the version and copyright lines the game and the loader write along the bottom edge. */
    private static final int BOTTOM_MARGIN = 30;
    private static final int BACKGROUND = 0x70000000;
    private static final int TEXT = 0xFFFFE566;
    private static final int HOVERED = 0xFFFFFFFF;

    private final Screen screen;
    /** The answer this notice currently shows, so that a new one is picked up on the next frame. */
    private List<UpdateCheck.Outdated> shown = List.of();

    public UpdateNoticeWidget(Screen screen)
    {
        super(screen.width / 2, screen.height - BOTTOM_MARGIN, 0, HEIGHT, Component.empty());
        this.screen = screen;
        visible = false;
        active = false;
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        List<UpdateCheck.Outdated> outdated = UpdateCheck.outdated();
        if (outdated != shown)
            refresh(outdated);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onPress()
    {
        String url = UpdateCheck.pageUrl();
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new ConfirmLinkScreen(confirmed ->
        {
            if (confirmed)
                Util.getPlatform().openUri(url);
            minecraft.setScreen(screen);
        }, url, true));
    }

    @Override
    protected void renderWidget(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        boolean highlighted = isHoveredOrFocused();
        graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), BACKGROUND);
        graphics.drawCenteredString(Minecraft.getInstance().font, getMessage(), getX() + getWidth() / 2, getY() + 3, highlighted ? HOVERED : TEXT);
        if (highlighted)
            graphics.fill(getX() + PADDING, getY() + getHeight() - 2, getX() + getWidth() - PADDING, getY() + getHeight() - 1, HOVERED);
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output)
    {
        defaultButtonNarrationText(output);
    }

    /** Takes over a new answer: its line, its tooltip of one row per module, and its place on the screen. */
    private void refresh(List<UpdateCheck.Outdated> outdated)
    {
        shown = outdated;
        visible = !outdated.isEmpty();
        active = visible;
        if (!visible)
            return;

        UpdateCheck.Outdated first = outdated.get(0);
        setMessage(outdated.size() == 1
            ? Component.translatable(KEY_PREFIX + "available", first.displayName(), first.latest().toString())
            : Component.translatable(KEY_PREFIX + "available.several", outdated.size()));

        MutableComponent tooltip = Component.empty();
        for (UpdateCheck.Outdated entry : outdated)
            tooltip.append(Component.translatable(KEY_PREFIX + "entry", entry.displayName(), entry.installed().toString(), entry.latest().toString())).append("\n");
        setTooltip(Tooltip.create(tooltip.append(Component.translatable(KEY_PREFIX + "open").withStyle(ChatFormatting.GRAY))));

        setWidth(Minecraft.getInstance().font.width(getMessage()) + 2 * PADDING);
        setX(screen.width / 2 - getWidth() / 2);
        setY(screen.height - BOTTOM_MARGIN);
    }
}
