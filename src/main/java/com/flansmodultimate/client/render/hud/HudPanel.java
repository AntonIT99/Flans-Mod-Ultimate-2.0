package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.common.driveables.damage.HullDeflector;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** One block of the vehicle readouts: lines, bars and lamps on a faint dark panel. Everything in here counts in font pixels. */
final class HudPanel
{
    static final int LINE_HEIGHT = 10;
    static final int BACKGROUND = 0x58101418;

    /** Widest a line at the right edge of the screen gets before it goes on below. */
    static final int NARROW = 130;

    private static final int PADDING = 3;
    /** Clear space between the backgrounds of two blocks below each other. */
    private static final int BLOCK_GAP = 2;
    /** How far the rest of a broken line is moved in, to tell it from the next one. */
    private static final int INDENT = 6;
    private static final int GAP = 4;
    private static final int BAR_WIDTH = 50;
    private static final int BAR_HEIGHT = 5;
    private static final int BAR_TROUGH = 0xA0000000;
    private static final int LAMP_GAP = 3;
    private static final int LAMP_ROW_WIDTH = 170;
    private static final int LAMP_HEIGHT = 11;
    private static final int LAMP_OFF = 0xFF9A9A9A;
    private static final int LAMP_OFF_BACKGROUND = 0x40000000;
    private static final int LAMP_ON_ALPHA = 0x60000000;
    private static final int OPAQUE = 0xFF000000;
    /** Text with less alpha than this would be drawn opaque by Minecraft. */
    private static final int LEAST_ALPHA = 4;

    record Lamp(Component label, boolean lit, int colour)
    {}

    private interface Row
    {
        int width(Font font);

        int height(Font font);

        void draw(GuiGraphics g, Font font, int y);
    }

    private final List<Row> rows = new ArrayList<>();
    private final List<Component> barLabels = new ArrayList<>();
    private final int lineLimit;

    HudPanel()
    {
        this(Integer.MAX_VALUE);
    }

    /**
     * @param lineLimit
     *            width from which on a line of text is broken
     */
    HudPanel(int lineLimit)
    {
        this.lineLimit = lineLimit;
    }

    HudPanel line(Component text, int colour)
    {
        return line(text, colour, 1F);
    }

    /** A line that is left out once it has faded away. */
    HudPanel line(Component text, int colour, float alpha)
    {
        int opacity = Math.round(alpha * 255F);
        if (opacity < LEAST_ALPHA)
            return this;
        Font font = Minecraft.getInstance().font;
        int argb = opacity << 24 | colour & 0xFFFFFF;
        if (font.width(text) <= lineLimit)
        {
            rows.add(new TextRow(text.getVisualOrderText(), 0, argb));
            return this;
        }
        List<FormattedCharSequence> parts = font.split(text, lineLimit - INDENT);
        for (int i = 0; i < parts.size(); i++)
            rows.add(new TextRow(parts.get(i), i == 0 ? 0 : INDENT, argb));
        return this;
    }

    HudPanel lines(List<VehicleStatusLines.Line> lines)
    {
        lines.forEach(line -> line(line.text(), line.colour()));
        return this;
    }

    /**
     * @param value
     *            what stands behind the bar, or an empty text
     */
    HudPanel bar(Component label, float share, Component value, int colour)
    {
        barLabels.add(label);
        rows.add(new BarRow(label, Mth.clamp(share, 0F, 1F), value, OPAQUE | colour));
        return this;
    }

    /** The sides of a deflector shield around a small outline of the craft. */
    HudPanel shield(Component label, HullDeflector shield, int colour)
    {
        barLabels.add(label);
        rows.add(new ShieldRow(label, shield, colour));
        return this;
    }

    HudPanel lamps(List<Lamp> lamps)
    {
        if (!lamps.isEmpty())
            rows.add(new LampRow(lamps));
        return this;
    }

    boolean isEmpty()
    {
        return rows.isEmpty();
    }

    int width()
    {
        Font font = Minecraft.getInstance().font;
        return rows.stream().mapToInt(row -> row.width(font)).max().orElse(0);
    }

    int height()
    {
        Font font = Minecraft.getInstance().font;
        return rows.stream().mapToInt(row -> row.height(font)).sum();
    }

    /** From the top of this block's text to that of a block right below it. */
    int pitch()
    {
        return height() + 2 * PADDING - 1 + BLOCK_GAP;
    }

    /**
     * Draws the block with the upper left corner of its text at the given place of the screen. Each line darkens only as much
     * of the view as it needs itself.
     */
    void render(GuiGraphics g, float x, float y, float scale)
    {
        if (isEmpty())
            return;
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(x, y, 0F);
        g.pose().scale(scale, scale, 1F);
        int[] widths = VehicleHudLayout.backgroundWidths(rows.stream().mapToInt(row -> row.width(font)).toArray());
        int top = 0;
        int backgroundTop = -PADDING;
        for (int i = 0; i < widths.length; i++)
        {
            Row row = rows.get(i);
            int bottom = top + row.height(font);
            int backgroundBottom = i == widths.length - 1 ? bottom + PADDING - 1 : bottom - 1;
            g.fill(-PADDING, backgroundTop, widths[i] + PADDING, backgroundBottom, BACKGROUND);
            row.draw(g, font, top);
            top = bottom;
            backgroundTop = backgroundBottom;
        }
        g.pose().popPose();
    }

    private record TextRow(FormattedCharSequence text, int left, int colour) implements Row
    {
        @Override
        public int width(Font font)
        {
            return left + font.width(text);
        }

        @Override
        public int height(Font font)
        {
            return LINE_HEIGHT;
        }

        @Override
        public void draw(GuiGraphics g, Font font, int y)
        {
            g.drawString(font, text, left, y, colour, true);
        }
    }

    /** Left end of the bars, which start below each other behind the longest of their labels. */
    private int barLeft(Font font)
    {
        return barLabels.stream().mapToInt(font::width).max().orElse(0) + GAP;
    }

    private final class BarRow implements Row
    {
        private final Component label;
        private final float share;
        private final Component value;
        private final int colour;

        private BarRow(Component label, float share, Component value, int colour)
        {
            this.label = label;
            this.share = share;
            this.value = value;
            this.colour = colour;
        }

        @Override
        public int width(Font font)
        {
            int text = font.width(value);
            return barLeft(font) + BAR_WIDTH + (text > 0 ? GAP + text : 0);
        }

        @Override
        public int height(Font font)
        {
            return LINE_HEIGHT;
        }

        @Override
        public void draw(GuiGraphics g, Font font, int y)
        {
            int left = barLeft(font);
            int top = y + (font.lineHeight - 1 - BAR_HEIGHT + 1) / 2;
            g.drawString(font, label, 0, y, OPAQUE | 0xFFFFFF, true);
            g.fill(left - 1, top - 1, left + BAR_WIDTH + 1, top + BAR_HEIGHT + 1, BAR_TROUGH);
            // Something that is left always shows, however little it is.
            int filled = share > 0F ? Math.max(1, Math.round(share * BAR_WIDTH)) : 0;
            g.fill(left, top, left + filled, top + BAR_HEIGHT, colour);
            g.drawString(font, value, left + BAR_WIDTH + GAP, y, colour, true);
        }
    }

    private final class ShieldRow implements Row
    {
        private static final int SIZE = 23;
        private static final int MIDDLE = SIZE / 2;
        private static final int DOTS = 28;
        private static final int CRAFT = 0xFFB8C0C8;
        /** Half the width of the outline in each of its lines, from the bow to the stern. */
        private static final int[] OUTLINE = {0, 0, 1, 1, 1, 2, 3, 3, 1, 1};

        private final Component label;
        private final HullDeflector shield;
        private final int colour;

        private ShieldRow(Component label, HullDeflector shield, int colour)
        {
            this.label = label;
            this.shield = shield;
            this.colour = colour;
        }

        @Override
        public int width(Font font)
        {
            return barLeft(font) + SIZE;
        }

        @Override
        public int height(Font font)
        {
            return SIZE + 2;
        }

        @Override
        public void draw(GuiGraphics g, Font font, int y)
        {
            g.drawString(font, label, 0, y + (SIZE - font.lineHeight) / 2 + 1, OPAQUE | 0xFFFFFF, true);
            int left = barLeft(font);
            for (int line = 0; line < OUTLINE.length; line++)
                g.fill(left + MIDDLE - OUTLINE[line], y + MIDDLE - OUTLINE.length / 2 + line, left + MIDDLE + OUTLINE[line] + 1, y + MIDDLE - OUTLINE.length / 2 + line + 1, CRAFT);
            for (int dot = 0; dot < DOTS; dot++)
            {
                double angle = 2D * Math.PI * (dot + 0.5D) / DOTS;
                int region = HullDeflector.region(shield.regions(), ShieldColours.CRAFT, new Vec3(Math.sin(angle), 0D, -Math.cos(angle)), false);
                int x = left + MIDDLE + (int) Math.round(Math.sin(angle) * (MIDDLE - 1));
                int top = y + MIDDLE - (int) Math.round(Math.cos(angle) * (MIDDLE - 1));
                g.fill(x - 1, top - 1, x + 1, top + 1, ShieldColours.of(shield, region, colour, Util.getMillis()));
            }
        }
    }

    private record LampRow(List<Lamp> lamps) implements Row
    {
        private int lampWidth(Font font, int index)
        {
            return font.width(lamps.get(index).label()) + 3;
        }

        private int[] widths(Font font)
        {
            int[] widths = new int[lamps.size()];
            for (int i = 0; i < widths.length; i++)
                widths[i] = lampWidth(font, i);
            return widths;
        }

        @Override
        public int width(Font font)
        {
            int[] widths = widths(font);
            int[] rows = VehicleHudLayout.rows(widths, LAMP_GAP, LAMP_ROW_WIDTH);
            int widest = 0;
            int used = 0;
            for (int i = 0; i < widths.length; i++)
            {
                used = i > 0 && rows[i] == rows[i - 1] ? used + LAMP_GAP + widths[i] : widths[i];
                widest = Math.max(widest, used);
            }
            return widest;
        }

        @Override
        public int height(Font font)
        {
            return (VehicleHudLayout.rows(widths(font), LAMP_GAP, LAMP_ROW_WIDTH)[lamps.size() - 1] + 1) * LAMP_HEIGHT + 1;
        }

        @Override
        public void draw(GuiGraphics g, Font font, int y)
        {
            int[] widths = widths(font);
            int[] rows = VehicleHudLayout.rows(widths, LAMP_GAP, LAMP_ROW_WIDTH);
            int x = 0;
            for (int i = 0; i < widths.length; i++)
            {
                if (i > 0 && rows[i] != rows[i - 1])
                    x = 0;
                Lamp lamp = lamps.get(i);
                int top = y + rows[i] * LAMP_HEIGHT;
                g.fill(x, top, x + widths[i], top + LAMP_HEIGHT - 1, lamp.lit() ? LAMP_ON_ALPHA | lamp.colour() & 0xFFFFFF : LAMP_OFF_BACKGROUND);
                g.drawString(font, lamp.label(), x + 2, top + 1, lamp.lit() ? OPAQUE | lamp.colour() : LAMP_OFF, lamp.lit());
                x += widths[i] + LAMP_GAP;
            }
        }
    }
}
