package com.wolffsmod.npcs.client;

import com.flansmodultimate.api.teams.ArmourVariant;
import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiLabel;

import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

/** Picks the uniform of a class from all it comes in, or leaves it to chance. */
final class SoldierArmourMenu extends GuiBasic
{
    private static final int CANCEL = 0;
    private static final int RANDOM = 1;
    private static final int FIRST_VARIANT = 2;
    private static final int MAX_ROWS = 6;
    private static final int COLUMN_WIDTH = 106;

    private final Component worn;
    private final List<ArmourVariant> variants;
    private final Consumer<ArmourVariant> chosen;
    private final int columns;

    /**
     * @param worn
     *            what the NPC wears now, for the heading
     * @param chosen
     *            receives the variant picked, or null for a random one
     */
    SoldierArmourMenu(Component worn, List<ArmourVariant> variants, Consumer<ArmourVariant> chosen)
    {
        this.worn = worn;
        this.variants = List.copyOf(variants);
        this.chosen = chosen;
        columns = Math.max(2, (variants.size() + MAX_ROWS - 1) / MAX_ROWS);
        imageWidth = 8 + columns * COLUMN_WIDTH;
        imageHeight = 24 + 23 * (1 + (variants.size() + columns - 1) / columns) + 31;
        setBackground("menubg.png");
    }

    @Override
    public void init()
    {
        super.init();
        addLabel(new GuiLabel(0, Component.translatable("wolffsmodnpcs.soldier.uniform.worn", worn).getString(), guiLeft + 8, guiTop + 8));
        GuiButtonNop random = new GuiButtonNop(this, RANDOM, guiLeft + 8, guiTop + 24, columns * COLUMN_WIDTH - 8, 20, "wolffsmodnpcs.soldier.uniform.random.default");
        random.setTooltip(Tooltip.create(Component.translatable("wolffsmodnpcs.soldier.uniform.random.help")));
        addButton(random);
        for (int index = 0; index < variants.size(); index++)
            addButton(new GuiButtonNop(this, FIRST_VARIANT + index, guiLeft + 8 + index % columns * COLUMN_WIDTH, guiTop + 47 + index / columns * 23, COLUMN_WIDTH - 8, 20,
                variants.get(index).displayName().getString()));
        addButton(new GuiButtonNop(this, CANCEL, guiLeft + imageWidth - COLUMN_WIDTH, guiTop + imageHeight - 28, COLUMN_WIDTH - 8, 20, "gui.cancel"));
    }

    @Override
    public void buttonEvent(GuiButtonNop button)
    {
        close();
        if (button.id == RANDOM)
            chosen.accept(null);
        else if (button.id >= FIRST_VARIANT && button.id < FIRST_VARIANT + variants.size())
            chosen.accept(variants.get(button.id - FIRST_VARIANT));
    }
}
