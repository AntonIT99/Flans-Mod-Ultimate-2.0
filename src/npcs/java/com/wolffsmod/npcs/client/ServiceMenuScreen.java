package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.network.ServiceChoicePacket;
import com.wolffsmod.npcs.network.ServiceMenuPacket;
import com.wolffsmod.npcs.platform.client.NpcClientPlatform;
import com.wolffsmod.npcs.services.ServiceMenu;
import org.jetbrains.annotations.NotNull;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

/** What a service NPC offers a player, or the orders for a hired squad: one button per choice, with its price beside it. */
final class ServiceMenuScreen extends Screen
{
    private static final int ROW_WIDTH = 220;
    private static final int PRICE_WIDTH = 110;
    private static final int ROW = 24;
    private static final int TOP = 58;
    private static final int GREY = 0xA0A0A0;

    private final ServiceMenuPacket packet;
    private final List<ServiceMenu.Row> rows;
    private int page;

    ServiceMenuScreen(ServiceMenuPacket packet)
    {
        super(packet.menu().title());
        this.packet = packet;
        rows = packet.menu().rows();
    }

    private int perPage()
    {
        return Math.max(1, (height - TOP - 56) / ROW);
    }

    private int pages()
    {
        return Math.max(1, Mth.positiveCeilDiv(rows.size(), perPage()));
    }

    private int left()
    {
        return width / 2 - (ROW_WIDTH + PRICE_WIDTH) / 2;
    }

    @Override
    protected void init()
    {
        page = Mth.clamp(page, 0, pages() - 1);
        for (int index = 0; index < perPage() && page * perPage() + index < rows.size(); index++)
        {
            ServiceMenu.Row row = rows.get(page * perPage() + index);
            Button button = Button.builder(row.label(), pressed -> choose(row)).bounds(left(), TOP + index * ROW, ROW_WIDTH, 20).tooltip(Tooltip.create(row.tooltip())).build();
            button.active = row.enabled();
            addRenderableWidget(button);
        }
        if (pages() > 1)
        {
            addRenderableWidget(Button.builder(Component.literal("<"), pressed -> turn(-1)).bounds(width / 2 - 60, height - 52, 20, 20).build()).active = page > 0;
            addRenderableWidget(Button.builder(Component.literal(">"), pressed -> turn(1)).bounds(width / 2 + 40, height - 52, 20, 20).build()).active = page < pages() - 1;
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, pressed -> onClose()).bounds(width / 2 - 75, height - 28, 150, 20).build());
    }

    private void turn(int pagesOn)
    {
        page += pagesOn;
        rebuildWidgets();
    }

    private void choose(ServiceMenu.Row row)
    {
        NpcNetwork.sendToServer(new ServiceChoicePacket(packet.entityId(), row.action()));
        onClose();
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        NpcClientPlatform.renderBackground(this, graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        int y = 26;
        for (FormattedCharSequence line : font.split(packet.menu().hint(), ROW_WIDTH + PRICE_WIDTH))
        {
            graphics.drawCenteredString(font, line, width / 2, y, GREY);
            y += 10;
        }
        for (int index = 0; index < perPage() && page * perPage() + index < rows.size(); index++)
            graphics.drawString(font, rows.get(page * perPage() + index).price(), left() + ROW_WIDTH + 6, TOP + 6 + index * ROW, 0xFFD97F);
        if (rows.isEmpty())
            graphics.drawCenteredString(font, Component.translatable("wolffsmodnpcs.service.empty"), width / 2, TOP + 6, GREY);
        if (pages() > 1)
            graphics.drawCenteredString(font, Component.translatable("wolffsmodnpcs.picker.page", page + 1, pages()), width / 2, height - 46, GREY);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
