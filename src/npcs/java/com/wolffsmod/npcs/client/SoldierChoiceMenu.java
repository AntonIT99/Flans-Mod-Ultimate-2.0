package com.wolffsmod.npcs.client;

import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiLabel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.function.IntConsumer;

/** Picks one of what a class comes in, such as its uniform or species, or leaves it to chance. */
final class SoldierChoiceMenu extends GuiBasic
{
    private static final int CANCEL = 0;
    private static final int RANDOM = 1;
    /** What the menu answers for the button that leaves the choice to chance. */
    static final int ANY = -1;
    private static final int FIRST_CHOICE = 2;
    private static final int MAX_ROWS = 6;
    private static final int MAX_COLUMNS = 4;
    private static final int COLUMN_WIDTH = 106;
    private static final int BUTTON_WIDTH = COLUMN_WIDTH - 8;
    private static final ResourceLocation PANEL = ResourceLocation.tryParse("customnpcs:textures/gui/menubg.png");
    private static final int PANEL_WIDTH = 256;
    private static final int PANEL_HEIGHT = 217;

    private final String key;
    private final Component current;
    private final List<String> choices;
    private final IntConsumer chosen;
    private final int columns;
    private final int pages;
    private int page;

    /**
     * @param key
     *            start of the translation keys of what is chosen
     * @param current
     *            what the NPC has now, for the heading
     * @param choices
     *            the names to pick from
     * @param chosen
     *            receives the index of the name picked, or {@link #ANY}
     */
    SoldierChoiceMenu(String key, Component current, List<String> choices, IntConsumer chosen)
    {
        this.key = key;
        this.current = current;
        this.choices = List.copyOf(choices);
        this.chosen = chosen;
        int fitting = Mth.clamp((Minecraft.getInstance().getWindow().getGuiScaledWidth() - 8) / COLUMN_WIDTH, 2, MAX_COLUMNS);
        columns = Mth.clamp(Mth.positiveCeilDiv(choices.size(), MAX_ROWS), 2, fitting);
        pages = Math.max(1, Mth.positiveCeilDiv(choices.size(), columns * MAX_ROWS));
        imageWidth = 8 + columns * COLUMN_WIDTH;
        imageHeight = 24 + 23 * (1 + Math.min(MAX_ROWS, Mth.positiveCeilDiv(choices.size(), columns))) + 31;
    }

    @Override
    public void init()
    {
        super.init();
        addLabel(new GuiLabel(0, shorten(Component.translatable(key + ".worn", current).getString(), imageWidth - 16), guiLeft + 8, guiTop + 8)
        {
            @Override
            public void drawBox(GuiGraphics graphics)
            {
                drawPanel(graphics);
            }
        });
        GuiButtonNop random = new GuiButtonNop(this, RANDOM, guiLeft + 8, guiTop + 24, columns * COLUMN_WIDTH - 8, 20, key + ".random.default");
        random.setTooltip(Tooltip.create(Component.translatable(key + ".random.help")));
        addButton(random);
        int first = page * columns * MAX_ROWS;
        for (int index = first; index < Math.min(choices.size(), first + columns * MAX_ROWS); index++)
            addChoice(index, index - first);
        int bottom = guiTop + imageHeight - 28;
        if (pages > 1)
        {
            addButton(new GuiButtonNop(this, previousId(), guiLeft + 8, bottom, 20, 20, "<"));
            addLabel(new GuiLabel(1, (page + 1) + "/" + pages, guiLeft + 34, bottom + 6));
            addButton(new GuiButtonNop(this, previousId() + 1, guiLeft + 62, bottom, 20, 20, ">"));
        }
        addButton(new GuiButtonNop(this, CANCEL, guiLeft + imageWidth - COLUMN_WIDTH, bottom, BUTTON_WIDTH, 20, "gui.cancel"));
    }

    private void addChoice(int index, int place)
    {
        String name = choices.get(index);
        String shown = shorten(name, BUTTON_WIDTH - 6);
        GuiButtonNop button = new GuiButtonNop(this, FIRST_CHOICE + index, guiLeft + 8 + place % columns * COLUMN_WIDTH, guiTop + 47 + place / columns * 23, BUTTON_WIDTH, 20, shown);
        if (!shown.equals(name))
            button.setTooltip(Tooltip.create(Component.literal(name)));
        addButton(button);
    }

    /** Cuts a text in the middle, as names of one kind start alike and differ at their end. */
    private static String shorten(String text, int width)
    {
        Font font = Minecraft.getInstance().font;
        if (font.width(text) <= width)
            return text;
        String start = font.plainSubstrByWidth(text, width / 3) + "...";
        return start + font.plainSubstrByWidth(text, width - font.width(start), true);
    }

    /** The id of the button to the page before; the next number is that to the page after. */
    private int previousId()
    {
        return FIRST_CHOICE + choices.size();
    }

    /** Custom NPCs cuts its panel off at the size of the menu, without the right and bottom edge. This joins its four corners instead. */
    private void drawPanel(GuiGraphics graphics)
    {
        int left = imageWidth / 2;
        int right = imageWidth - left;
        int top = imageHeight / 2;
        int bottom = imageHeight - top;
        graphics.blit(PANEL, guiLeft, guiTop, 0, 0, left, top);
        graphics.blit(PANEL, guiLeft + left, guiTop, PANEL_WIDTH - right, 0, right, top);
        graphics.blit(PANEL, guiLeft, guiTop + top, 0, PANEL_HEIGHT - bottom, left, bottom);
        graphics.blit(PANEL, guiLeft + left, guiTop + top, PANEL_WIDTH - right, PANEL_HEIGHT - bottom, right, bottom);
    }

    @Override
    public void buttonEvent(GuiButtonNop button)
    {
        if (button.id >= previousId())
        {
            page = Math.floorMod(page + (button.id == previousId() ? -1 : 1), pages);
            init();
            return;
        }
        close();
        if (button.id == RANDOM)
            chosen.accept(ANY);
        else if (button.id >= FIRST_CHOICE)
            chosen.accept(button.id - FIRST_CHOICE);
    }
}
