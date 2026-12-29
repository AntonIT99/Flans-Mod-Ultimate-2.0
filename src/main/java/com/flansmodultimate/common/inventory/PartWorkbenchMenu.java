package com.flansmodultimate.common.inventory;

import com.flansmodultimate.FlansModMenus;
import com.flansmodultimate.common.block.PropBlock;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.guns.parts.PartBench;
import com.flansmodultimate.common.guns.parts.PartContainer;
import com.flansmodultimate.common.guns.parts.PartSlot;
import com.flansmodultimate.common.guns.parts.WeaponParts;
import com.flansmodultimate.common.types.PackBlockType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Exchanges the parts of a weapon that is put together from parts. The part slots show the weapon's own data; see {@link PartContainer}. */
public class PartWorkbenchMenu extends AbstractContainerMenu
{
    public static final int WEAPON_X = 9;
    public static final int SLOTS_Y = 79;
    public static final int PARTS_X = 37;
    public static final int INVENTORY_X = 34;
    public static final int INVENTORY_Y = 149;
    public static final int HOTBAR_Y = 207;
    /** Buttons of the screen; the presets follow from {@link #FIRST_PRESET} on. */
    public static final int TAKE_APART = 0;
    public static final int FIRST_PRESET = 1;

    private static final double MAX_DISTANCE_SQUARED = 64D;
    private static final int PARTS_START = 1;
    private static final int PLAYER_START = PARTS_START + PartContainer.SIZE;
    private static final int HOTBAR_START = PLAYER_START + 27;
    private static final int PLAYER_END = HOTBAR_START + 9;

    private final Player player;
    private final ContainerLevelAccess access;
    /** Per-menu workspace, so that several players can use one bench at once. */
    private final SimpleContainer workspace = new SimpleContainer(1);

    public PartWorkbenchMenu(int id, Inventory playerInv, BlockPos pos)
    {
        super(FlansModMenus.partWorkbenchMenu.get(), id);
        player = playerInv.player;
        access = ContainerLevelAccess.create(player.level(), pos);

        addSlot(new WeaponSlot(workspace));
        PartContainer parts = new PartContainer(this::getWeapon, this::onPartChanged);
        for (int i = 0; i < PartContainer.SIZE; i++)
            addSlot(new FittedPartSlot(parts, i, player));
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(playerInv, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(playerInv, col, INVENTORY_X + col * 18, HOTBAR_Y));
    }

    public ItemStack getWeapon()
    {
        return workspace.getItem(0);
    }

    /** @return the part slot of the weapon that this slot of the menu shows, or null */
    @Nullable
    public static PartSlot getPartSlot(Slot slot)
    {
        return slot instanceof FittedPartSlot part ? part.getPartSlot() : null;
    }

    @Override
    public boolean stillValid(@NotNull Player user)
    {
        return access.evaluate((level, pos) -> level.getBlockState(pos).getBlock() instanceof PropBlock prop && prop.getConfigType().getOpens() == PackBlockType.Screen.PART_WORKBENCH
            && user.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= MAX_DISTANCE_SQUARED, true);
    }

    /** The bench is a workspace, not a chest: the weapon left on it goes back to the player with its parts. */
    @Override
    public void removed(@NotNull Player user)
    {
        super.removed(user);
        clearContainer(user, workspace);
    }

    @Override
    public boolean clickMenuButton(@NotNull Player user, int id)
    {
        ItemStack weapon = getWeapon();
        WeaponParts parts = WeaponParts.ofWeapon(weapon);
        if (parts == null)
            return false;
        if (id == TAKE_APART)
        {
            if (!PartBench.takeApart(weapon, user.getInventory()))
                return false;
            playSound(SoundEvents.CHAIN_BREAK);
            return true;
        }
        int preset = id - FIRST_PRESET;
        if (preset < 0 || preset >= parts.getPresets().size())
            return false;
        if (!PartBench.fitPreset(weapon, parts.getPresets().get(preset), user.getInventory(), user.getAbilities().instabuild, type -> EraEnforcement.permits(user, type)))
            return false;
        playSound(SoundEvents.SMITHING_TABLE_USE);
        return true;
    }

    /** The last part a weapon needs sounds different, for it works from now on. */
    private void onPartChanged()
    {
        WeaponParts parts = WeaponParts.ofWeapon(getWeapon());
        boolean complete = parts != null && parts.getSlots().stream().allMatch(slot -> slot.optional() || parts.of(getWeapon()).getPart(slot) != null);
        playSound(complete ? SoundEvents.SMITHING_TABLE_USE : SoundEvents.CHAIN_PLACE);
    }

    private void playSound(SoundEvent sound)
    {
        access.execute((level, pos) ->
        {
            if (!level.isClientSide)
                level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.8F, 1.1F + level.random.nextFloat() * 0.2F);
        });
    }

    @Override
    @NotNull
    public ItemStack quickMoveStack(@NotNull Player user, int index)
    {
        Slot slot = slots.get(index);
        if (!slot.hasItem())
            return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        // The replaced part may land in the same slot, and vanilla would then fit that one in turn if it got an item back here.
        if (index >= PLAYER_START && EraEnforcement.permits(user, stack) && PartBench.exchange(getWeapon(), stack, user.getInventory()))
        {
            slot.setChanged();
            onPartChanged();
            return ItemStack.EMPTY;
        }

        ItemStack copy = stack.copy();
        if (index < PLAYER_START)
        {
            if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, true))
                return ItemStack.EMPTY;
        }
        else if (!moveItemStackTo(stack, 0, PARTS_START, false) && !moveWithinInventory(stack, index))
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

    // The slots are no anonymous classes: those take over the parameter names of the Minecraft constructor, which are not unique in every build environment.

    /** Takes only weapons that are put together from parts. */
    private static final class WeaponSlot extends Slot
    {
        private WeaponSlot(Container workspace)
        {
            super(workspace, 0, WEAPON_X, SLOTS_Y);
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack)
        {
            return WeaponParts.ofWeapon(stack) != null;
        }

        @Override
        public int getMaxStackSize()
        {
            return 1;
        }
    }

    /** A part slot of the weapon, there only as long as the weapon has one at this place. */
    private static final class FittedPartSlot extends Slot
    {
        private final PartContainer parts;
        private final Player player;

        private FittedPartSlot(PartContainer parts, int index, Player player)
        {
            super(parts, index, PARTS_X + index * 18, SLOTS_Y);
            this.parts = parts;
            this.player = player;
        }

        @Nullable
        private PartSlot getPartSlot()
        {
            return parts.getPartSlot(getContainerSlot());
        }

        @Override
        public boolean isActive()
        {
            return getPartSlot() != null;
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack)
        {
            return parts.canPlaceItem(getContainerSlot(), stack) && EraEnforcement.permits(player, stack);
        }
    }
}
