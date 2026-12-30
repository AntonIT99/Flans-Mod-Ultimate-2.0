package com.flansmodultimate.client.gui;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** A short notice above a container screen that says why an item was refused. It goes away by itself or with the next click. */
final class RefusalMessage
{
    private static final long DURATION_MS = 4000L;
    private static final int LINE_HEIGHT = 10;
    private static final int PADDING = 3;
    private static final int BACKGROUND = 0xE0200808;
    private static final int REASON_COLOUR = 0xFFFF7060;
    private static final int HINT_COLOUR = 0xFFE0E0E0;

    private List<Component> lines = List.of();
    private long shownAt;

    void show(List<Component> newLines)
    {
        lines = newLines;
        shownAt = Util.getMillis();
    }

    /** Draws the notice centred on {@code centreX}, right above {@code bottom} or as far down as the top of the window makes it. Lines too long for the window are broken. */
    void render(GuiGraphics graphics, Font font, int centreX, int bottom)
    {
        if (lines.isEmpty() || Util.getMillis() - shownAt > DURATION_MS)
            return;
        int maxWidth = graphics.guiWidth() - 2 * PADDING;
        List<FormattedCharSequence> rows = new ArrayList<>(font.split(lines.get(0), maxWidth));
        int reasonRows = rows.size();
        for (Component hint : lines.subList(1, lines.size()))
            rows.addAll(font.split(hint, maxWidth));
        int width = rows.stream().mapToInt(font::width).max().orElse(0);
        int height = rows.size() * LINE_HEIGHT;
        int left = Math.max(PADDING, Math.min(centreX - width / 2, graphics.guiWidth() - width - PADDING));
        int top = Math.max(PADDING, bottom - height - 2 * PADDING);
        graphics.pose().pushPose();
        // Above the items, which are drawn far in front of the window.
        graphics.pose().translate(0F, 0F, 400F);
        graphics.fill(left - PADDING, top - PADDING, left + width + PADDING, top + height + PADDING - 1, BACKGROUND);
        for (int i = 0; i < rows.size(); i++)
            graphics.drawString(font, rows.get(i), left + (width - font.width(rows.get(i))) / 2, top + i * LINE_HEIGHT, i < reasonRows ? REASON_COLOUR : HINT_COLOUR);
        graphics.pose().popPose();
    }
}
