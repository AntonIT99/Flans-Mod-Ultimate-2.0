package com.flansmodultimate.client.gui;

import com.flansmodultimate.common.inventory.PaintjobTableMenu;
import com.flansmodultimate.common.item.ArmorAttachments;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.PacketArmorAttachment;
import com.flansmodultimate.platform.client.ClientPlatform;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The page of the paintjob table for what an armour piece wears: first its attachments and free points, then what the player
 * carries that fits, and the piece on an armour stand above.
 */
@RequiredArgsConstructor
class ArmorAttachmentsPage
{
    private static final String KEY = "gui.flansmodultimate.paintjob_table.";
    private static final int COLUMNS = 9;
    private static final int ROWS = 3;
    private static final int CELL = 18;
    private static final int WORN_COLOUR = 0x6040A040;
    private static final int FREE_COLOUR = 0x40000000;
    private static final int HOVER_COLOUR = 0x80FFFFFF;
    private static final int STAND_SCALE = 36;

    private final PaintjobTableMenu menu;
    private final List<Cell> cells = new ArrayList<>();
    private int left;
    private int top;
    @Nullable
    private Cell hovered;
    @Nullable
    private ArmorStand stand;

    private enum Kind
    {
        WORN, FREE, CARRIED
    }

    /** @param index where the item is among those the piece wears, or in the player's inventory */
    private record Cell(int column, int row, Kind kind, ItemStack stack, int index, String point)
    {}

    /** @return whether there is anything to do here for the piece in the table */
    boolean isUseful()
    {
        ItemStack armor = menu.getPaintableStack();
        if (!(armor.getItem() instanceof CustomArmorItem item))
            return false;
        layOut();
        return item.getConfigType().hasAttachmentPoints() || !cells.isEmpty();
    }

    private void layOut()
    {
        cells.clear();
        Minecraft minecraft = Minecraft.getInstance();
        ItemStack armor = menu.getPaintableStack();
        if (minecraft.player == null || armor.isEmpty())
            return;
        List<ItemStack> worn = ArmorAttachments.getItems(armor, minecraft.player.level().registryAccess());
        for (int i = 0; i < worn.size(); i++)
            if (!worn.get(i).isEmpty())
                add(0, Kind.WORN, worn.get(i), i, StringUtils.EMPTY);
        for (String point : ArmorAttachments.getFreePoints(armor))
            add(0, Kind.FREE, ItemStack.EMPTY, -1, point);

        int firstRow = cells.isEmpty() ? 0 : cells.get(cells.size() - 1).row() + 1;
        Inventory inventory = minecraft.player.getInventory();
        int before = cells.size();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
        {
            ItemStack carried = inventory.getItem(slot);
            if (!carried.isEmpty() && ArmorAttachments.takes(armor, carried))
                add(firstRow * COLUMNS - before, Kind.CARRIED, carried, slot, StringUtils.EMPTY);
        }
    }

    private void add(int shift, Kind kind, ItemStack stack, int index, String point)
    {
        int place = cells.size() + shift;
        if (place / COLUMNS < ROWS)
            cells.add(new Cell(place % COLUMNS, place / COLUMNS, kind, stack, index, point));
    }

    void render(GuiGraphics graphics, int left, int top, int mouseX, int mouseY)
    {
        layOut();
        this.left = left;
        this.top = top;
        hovered = cellAt(mouseX, mouseY);
        for (Cell cell : cells)
        {
            int x = left + cell.column() * CELL;
            int y = top + cell.row() * CELL;
            if (cell.kind() != Kind.CARRIED)
                graphics.fill(x, y, x + 16, y + 16, cell.kind() == Kind.WORN ? WORN_COLOUR : FREE_COLOUR);
            if (cell == hovered && cell.kind() != Kind.FREE)
                graphics.fill(x, y, x + 16, y + 16, HOVER_COLOUR);
            if (!cell.stack().isEmpty())
            {
                graphics.renderItem(cell.stack(), x, y);
                graphics.renderItemDecorations(Minecraft.getInstance().font, cell.stack(), x, y);
            }
        }
    }

    void renderTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY)
    {
        if (hovered == null)
            return;
        List<Component> lines = switch (hovered.kind())
        {
            case FREE -> List.of(Component.translatable(KEY + "free_point", StringUtils.capitalize(hovered.point().replace('_', ' '))));
            case WORN -> List.of(hovered.stack().getHoverName(), Component.translatable(KEY + "take_off").withStyle(ChatFormatting.GRAY));
            case CARRIED -> List.of(hovered.stack().getHoverName(), Component.translatable(KEY + "put_on").withStyle(ChatFormatting.GRAY));
        };
        graphics.renderTooltip(font, lines, Optional.empty(), mouseX, mouseY);
    }

    /** Shows the piece as it is worn, turned towards the mouse. */
    void renderStand(GuiGraphics graphics, int x, int feet, int mouseX, int mouseY)
    {
        Minecraft minecraft = Minecraft.getInstance();
        ItemStack armor = menu.getPaintableStack();
        if (minecraft.level == null || !(armor.getItem() instanceof CustomArmorItem item))
            return;
        if (stand == null || stand.level() != minecraft.level)
            stand = new ArmorStand(minecraft.level, 0D, 0D, 0D);
        for (EquipmentSlot slot : EquipmentSlot.values())
            stand.setItemSlot(slot, slot == item.getEquipmentSlot() ? armor : ItemStack.EMPTY);
        ClientPlatform.renderEntityInInventory(graphics, x, feet, STAND_SCALE, (float) x - mouseX, feet - STAND_SCALE * 1.6F - mouseY, stand);
    }

    boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        Cell clicked = cellAt(mouseX, mouseY);
        if (clicked == null || button != 0 || clicked.kind() == Kind.FREE)
            return false;
        PacketHandler.sendToServer(clicked.kind() == Kind.WORN ? PacketArmorAttachment.takeOff(menu.containerId, clicked.index(), clicked.stack().getItem())
            : PacketArmorAttachment.putOn(menu.containerId, clicked.index(), clicked.stack().getItem()));
        return true;
    }

    /** @return the cell at a place on the screen, where the page was last drawn, or null */
    @Nullable
    private Cell cellAt(double mouseX, double mouseY)
    {
        for (Cell cell : cells)
        {
            int x = left + cell.column() * CELL;
            int y = top + cell.row() * CELL;
            if (mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL)
                return cell;
        }
        return null;
    }
}
