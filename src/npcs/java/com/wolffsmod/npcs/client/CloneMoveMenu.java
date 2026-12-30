package com.wolffsmod.npcs.client;

import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiLabel;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.IntConsumer;

/** Picks the tab a clone moves to, by the tabs' names. */
public final class CloneMoveMenu extends GuiBasic
{
    private static final int CANCEL = 0;

    private final String clone;
    private final int current;
    private final List<String> tabs;
    private final IntConsumer chosen;

    /**
     * @param tabs
     *            the labels of the tabs, the first for tab 1
     */
    public CloneMoveMenu(String clone, int current, List<String> tabs, IntConsumer chosen)
    {
        this.clone = clone;
        this.current = current;
        this.tabs = List.copyOf(tabs);
        this.chosen = chosen;
        imageWidth = 220;
        imageHeight = 36 + (tabs.size() + 1) / 2 * 23 + 26;
        setBackground("menubg.png");
    }

    @Override
    public void init()
    {
        super.init();
        addLabel(new GuiLabel(0, Component.translatable("wolffsmodnpcs.clone_folders.move_to", clone).getString(), guiLeft + 8, guiTop + 8));
        for (int index = 0; index < tabs.size(); index++)
        {
            int tab = index + 1;
            GuiButtonNop button = new GuiButtonNop(this, tab, guiLeft + 8 + index % 2 * 106, guiTop + 24 + index / 2 * 23, 98, 20, "");
            // Names given by players are no translation keys.
            button.setMessage(Component.literal(tabs.get(index)));
            button.setEnabled(tab != current);
            addButton(button);
        }
        addButton(new GuiButtonNop(this, CANCEL, guiLeft + 114, guiTop + imageHeight - 28, 98, 20, "gui.cancel"));
    }

    @Override
    public void buttonEvent(GuiButtonNop button)
    {
        close();
        if (button.id >= 1 && button.id <= tabs.size() && button.id != current)
            chosen.accept(button.id);
    }
}
