package com.wolffsmod.npcs.client;

import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiLabel;
import noppes.npcs.shared.client.gui.components.GuiTextFieldNop;

import java.util.function.Consumer;

/** Asks the cloner's user for one line of text, a tab's name or a clone's tags, and hands it on only when they press Done. */
public final class CloneTextMenu extends GuiBasic
{
    private static final int DONE = 0;
    private static final int CANCEL = 1;
    private static final int FIELD = 0;

    private final String heading;
    private final String hint;
    private final String initial;
    private final int maxLength;
    private final Consumer<String> onDone;

    public CloneTextMenu(String title, String hint, String initial, int maxLength, Consumer<String> done)
    {
        this.heading = title;
        this.hint = hint;
        this.initial = initial;
        this.maxLength = maxLength;
        this.onDone = done;
        imageWidth = 220;
        imageHeight = 100;
        setBackground("menubg.png");
    }

    @Override
    public void init()
    {
        super.init();
        addLabel(new GuiLabel(0, heading, guiLeft + 8, guiTop + 8));
        addLabel(new GuiLabel(1, hint, guiLeft + 8, guiTop + 46));
        GuiTextFieldNop field = new GuiTextFieldNop(FIELD, this, guiLeft + 8, guiTop + 22, 204, 20, initial);
        field.setMaxLength(maxLength);
        addTextField(field);
        addButton(new GuiButtonNop(this, DONE, guiLeft + 8, guiTop + 72, 98, 20, "gui.done"));
        addButton(new GuiButtonNop(this, CANCEL, guiLeft + 114, guiTop + 72, 98, 20, "gui.cancel"));
    }

    @Override
    public void buttonEvent(GuiButtonNop button)
    {
        if (button.id == DONE)
        {
            String text = getTextField(FIELD).getValue();
            close();
            onDone.accept(text);
        }
        else if (button.id == CANCEL)
            close();
    }
}
