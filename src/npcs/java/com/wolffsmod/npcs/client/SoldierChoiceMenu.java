package com.wolffsmod.npcs.client;

import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiLabel;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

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
    private static final int COLUMN_WIDTH = 106;
    private static final ResourceLocation PANEL = ResourceLocation.tryParse("customnpcs:textures/gui/menubg.png");
    private static final int PANEL_WIDTH = 256;
    private static final int PANEL_HEIGHT = 217;

    private final String key;
    private final Component current;
    private final List<String> choices;
    private final IntConsumer chosen;
    private final int columns;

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
        columns = Math.max(2, (choices.size() + MAX_ROWS - 1) / MAX_ROWS);
        imageWidth = 8 + columns * COLUMN_WIDTH;
        imageHeight = 24 + 23 * (1 + (choices.size() + columns - 1) / columns) + 31;
    }

    @Override
    public void init()
    {
        super.init();
        addLabel(new GuiLabel(0, Component.translatable(key + ".worn", current).getString(), guiLeft + 8, guiTop + 8)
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
        for (int index = 0; index < choices.size(); index++)
            addButton(new GuiButtonNop(this, FIRST_CHOICE + index, guiLeft + 8 + index % columns * COLUMN_WIDTH, guiTop + 47 + index / columns * 23, COLUMN_WIDTH - 8, 20,
                choices.get(index)));
        addButton(new GuiButtonNop(this, CANCEL, guiLeft + imageWidth - COLUMN_WIDTH, guiTop + imageHeight - 28, COLUMN_WIDTH - 8, 20, "gui.cancel"));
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
        close();
        if (button.id == RANDOM)
            chosen.accept(ANY);
        else if (button.id >= FIRST_CHOICE && button.id < FIRST_CHOICE + choices.size())
            chosen.accept(button.id - FIRST_CHOICE);
    }
}
