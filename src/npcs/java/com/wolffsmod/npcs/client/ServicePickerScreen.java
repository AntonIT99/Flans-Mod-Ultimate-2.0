package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.platform.client.NpcClientPlatform;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** Picks one entry of a long list, by searching for it. Choosing goes back to the screen it was opened from. */
final class ServicePickerScreen extends Screen
{
    private static final int COLUMN = 190;
    private static final int ROW = 22;
    private static final int TOP = 60;

    /**
     * @param id
     *            what is written into the setting; searched too, and shown on hovering
     * @param name
     *            what the button says
     * @param icon
     *            drawn beside it, may be empty
     * @param choose
     *            what choosing it does
     */
    record Entry(String id, Component name, ItemStack icon, Runnable choose)
    {
        private boolean matches(String search)
        {
            return id.toLowerCase(Locale.ROOT).contains(search) || name.getString().toLowerCase(Locale.ROOT).contains(search);
        }
    }

    private final Screen parent;
    private final List<Entry> entries;
    private List<Entry> shown;
    private String search = "";
    private int page;

    ServicePickerScreen(Screen parent, Component title, List<Entry> entries)
    {
        super(title);
        this.parent = parent;
        this.entries = entries;
        shown = entries;
    }

    private int rowsPerColumn()
    {
        return Math.max(1, (height - TOP - 58) / ROW);
    }

    private int perPage()
    {
        return rowsPerColumn() * 2;
    }

    private int pages()
    {
        return Math.max(1, Mth.positiveCeilDiv(shown.size(), perPage()));
    }

    @Override
    protected void init()
    {
        EditBox box = new EditBox(font, width / 2 - COLUMN, 32, COLUMN * 2, 20, Component.translatable("wolffsmodnpcs.picker.search"));
        box.setHint(Component.translatable("wolffsmodnpcs.picker.search"));
        box.setTooltip(Tooltip.create(Component.translatable("wolffsmodnpcs.picker.search.tip")));
        box.setValue(search);
        box.setResponder(this::search);
        addRenderableWidget(box);
        setInitialFocus(box);
        page = Mth.clamp(page, 0, pages() - 1);
        for (int index = 0; index < perPage() && page * perPage() + index < shown.size(); index++)
        {
            Entry entry = shown.get(page * perPage() + index);
            addRenderableWidget(Button.builder(entry.name(), pressed ->
            {
                entry.choose().run();
                onClose();
            }).bounds(x(index), y(index), COLUMN - 26, 20).tooltip(Tooltip.create(Component.literal(entry.id()))).build());
        }
        addRenderableWidget(Button.builder(Component.literal("<"), pressed -> turn(-1)).bounds(width / 2 - 60, height - 52, 20, 20).build()).active = page > 0;
        addRenderableWidget(Button.builder(Component.literal(">"), pressed -> turn(1)).bounds(width / 2 + 40, height - 52, 20, 20).build()).active = page < pages() - 1;
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, pressed -> onClose()).bounds(width / 2 - 75, height - 28, 150, 20).build());
    }

    private int x(int index)
    {
        return width / 2 - COLUMN + index / rowsPerColumn() * COLUMN + 22;
    }

    private int y(int index)
    {
        return TOP + index % rowsPerColumn() * ROW;
    }

    private void search(String text)
    {
        if (text.equals(search))
            return;
        search = text;
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        shown = entries.stream().filter(entry -> entry.matches(wanted)).toList();
        page = 0;
        rebuildWidgets();
    }

    private void turn(int pagesOn)
    {
        page = Mth.clamp(page + pagesOn, 0, pages() - 1);
        rebuildWidgets();
    }

    @Override
    public void onClose()
    {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        NpcClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        for (int index = 0; index < perPage() && page * perPage() + index < shown.size(); index++)
        {
            ItemStack icon = shown.get(page * perPage() + index).icon();
            if (!icon.isEmpty())
                graphics.renderItem(icon, x(index) - 20, y(index) + 2);
        }
        graphics.drawCenteredString(font, Component.translatable("wolffsmodnpcs.picker.page", page + 1, pages()), width / 2, height - 46, 0xA0A0A0);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
