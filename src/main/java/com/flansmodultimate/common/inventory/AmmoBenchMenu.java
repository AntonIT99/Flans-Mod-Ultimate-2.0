package com.flansmodultimate.common.inventory;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.FlansModMenus;
import com.flansmodultimate.common.cartridge.CartridgeConversion;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class AmmoBenchMenu extends AbstractContainerMenu
{
    public static final int WORK_SLOT_X = 9;
    public static final int WORK_SLOT_Y = 115;
    public static final int INVENTORY_X = 9;
    public static final int INVENTORY_Y = 150;
    public static final int HOTBAR_Y = 208;

    private static final int PLAYER_START = 1;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;

    private final ContainerLevelAccess access;
    /** Per-menu workspace, so that several players can use one bench at once. */
    private final SimpleContainer workspace = new SimpleContainer(1);

    public AmmoBenchMenu(int id, Inventory playerInv, BlockPos pos)
    {
        super(FlansModMenus.ammoBenchMenu.get(), id);
        access = ContainerLevelAccess.create(playerInv.player.level(), pos);

        addSlot(new WorkSlot(workspace));
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(playerInv, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(playerInv, col, INVENTORY_X + col * 18, HOTBAR_Y));
    }

    /** The magazine or cartridges put on the bench. */
    public ItemStack getWorkStack()
    {
        return workspace.getItem(0);
    }

    @Override
    public boolean stillValid(@NotNull Player player)
    {
        return stillValid(access, player, FlansModBlocks.ammoBench.get());
    }

    /** The bench is a workspace, not a chest: what is left on it goes back to the player. */
    @Override
    public void removed(@NotNull Player player)
    {
        super.removed(player);
        clearContainer(player, workspace);
    }

    @Override
    @NotNull
    public ItemStack quickMoveStack(@NotNull Player player, int index)
    {
        Slot slot = slots.get(index);
        if (!slot.hasItem())
            return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < PLAYER_START)
        {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true))
                return ItemStack.EMPTY;
        }
        else if (!moveItemStackTo(stack, 0, PLAYER_START, false) && !moveWithinInventory(stack, index))
        {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty())
            slot.set(ItemStack.EMPTY);
        else
            slot.setChanged();
        return copy;
    }

    private boolean moveWithinInventory(ItemStack stack, int index)
    {
        return index < HOTBAR_START ? moveItemStackTo(stack, HOTBAR_START, PLAYER_END, false) : moveItemStackTo(stack, PLAYER_START, HOTBAR_START, false);
    }

    /**
     * Takes only what the bench can convert. Not an anonymous class: that takes over the parameter names of the
     * Minecraft constructor, which are not unique in every build environment, so it failed to compile there.
     */
    private static final class WorkSlot extends Slot
    {
        private WorkSlot(Container workspace)
        {
            super(workspace, 0, WORK_SLOT_X, WORK_SLOT_Y);
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack)
        {
            return CartridgeConversion.cartridgeOf(stack) != null;
        }
    }
}
