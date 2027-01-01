package com.flansmodultimate.common.inventory;

import com.flansmodultimate.FlansModMenus;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.weapons.CarriedAmmoLoader;
import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.item.PartItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.PartType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.util.InventoryHelper;
import com.flansmodultimate.util.ModUtils;
import com.mojang.brigadier.tree.CommandNode;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** One compact, scrollable menu for every driveable inventory and repair page. */
public final class DriveableInventoryMenu extends AbstractContainerMenu
{
    public static final int PAGE_BUTTON_BASE = 0;
    public static final int SCROLL_UP_BUTTON = 20;
    public static final int SCROLL_DOWN_BUTTON = 21;
    /** Creative only: loads the open weapon page, or every weapon from the hub, with default ammunition. */
    public static final int LOAD_AMMO_BUTTON = 30;
    /** As {@link #LOAD_AMMO_BUTTON}, exchanging ammunition already loaded as well. */
    public static final int REPLACE_AMMO_BUTTON = 31;
    public static final int REPAIR_BUTTON_BASE = 100;
    /** The command whose permission lets a player load rounds made from nothing outside creative mode. */
    public static final String GIVE_COMMAND = "give";

    private static final int GUI_X_OFFSET = 13;
    private static final int COLUMN_COUNT = 8;
    public static final int VISIBLE_ROWS = 3;
    private static final int GRID_SLOT_COUNT = COLUMN_COUNT * VISIBLE_ROWS;
    private static final int GUN_SLOT_COUNT = 3;
    private static final int SLOT_SIZE = 18;
    /** How many of the rounds a weapon takes are named when it refuses another one. */
    private static final int MAX_NAMED_ROUNDS = 3;

    public enum Page
    {
        MENU, GUNS, BOMBS, MISSILES, CARGO, FUEL, ADDONS, REPAIR;

        /** The page's name in the player's language. The first page has none, as its title is the driveable alone. */
        public Component getDisplayName()
        {
            return Component.translatable("gui.flansmodultimate.driveable.page." + name().toLowerCase(Locale.ROOT));
        }
    }

    @Nullable @Getter
    private final Driveable driveable;
    /** Who has the menu open: only a creative player may rearm an aircraft in flight. */
    private final Player viewer;
    private final Container driveableInventory;
    private final DriveableMappedSlot[] gridSlots = new DriveableMappedSlot[GRID_SLOT_COUNT];
    private final DriveableMappedSlot[] gunSlots = new DriveableMappedSlot[GUN_SLOT_COUNT];
    private final DriveableMappedSlot fuelSlot;
    @Getter
    private Page page = Page.MENU;
    @Getter
    private int scrollRow;
    /** Seat whose single passenger-gun slot this menu exposes, or -1 for the ordinary driver menu. */
    @Getter
    private final int passengerSeatIndex;
    private final int driveableSlotEnd;
    private final int playerInventoryStart;
    private final int playerInventoryEnd;

    public static DriveableInventoryMenu createFromNetwork(int containerId, Inventory inventory, PacketBuffer buffer)
    {
        Entity entity = inventory.player.level().getEntity(buffer.readVarInt());
        Page[] pages = Page.values();
        int pageIndex = buffer.readVarInt();
        int passengerSeatIndex = buffer.readVarInt();
        return new DriveableInventoryMenu(containerId, inventory, entity instanceof Driveable found ? found : null, pageIndex >= 0 && pageIndex < pages.length ? pages[pageIndex] : Page.MENU,
            passengerSeatIndex);
    }

    public DriveableInventoryMenu(int containerId, Inventory playerInventory, @Nullable Driveable driveable)
    {
        this(containerId, playerInventory, driveable, Page.MENU);
    }

    public DriveableInventoryMenu(int containerId, Inventory playerInventory, @Nullable Driveable driveable, Page initialPage)
    {
        this(containerId, playerInventory, driveable, initialPage, -1);
    }

    public DriveableInventoryMenu(int containerId, Inventory playerInventory, @Nullable Driveable driveable, Page initialPage, int passengerSeatIndex)
    {
        super(FlansModMenus.driveableInventoryMenu.get(), containerId);
        this.driveable = driveable;
        viewer = playerInventory.player;
        this.passengerSeatIndex = passengerSeatIndex;
        driveableInventory = driveable == null || driveable.getDriveableData() == null ? new SimpleContainer(1) : driveable.getDriveableData();

        for (int row = 0; row < GUN_SLOT_COUNT; row++)
        {
            DriveableMappedSlot slot = new DriveableMappedSlot(driveableInventory, GUI_X_OFFSET + 29, 25 + row * 19, this::mayPlaceOnCurrentPage);
            gunSlots[row] = slot;
            addSlot(slot);
        }
        for (int row = 0; row < VISIBLE_ROWS; row++)
        {
            for (int column = 0; column < COLUMN_COUNT; column++)
            {
                int visibleIndex = row * COLUMN_COUNT + column;
                DriveableMappedSlot slot = new DriveableMappedSlot(driveableInventory, GUI_X_OFFSET + 10 + column * SLOT_SIZE, 25 + row * 19, this::mayPlaceOnCurrentPage);
                gridSlots[visibleIndex] = slot;
                addSlot(slot);
            }
        }
        fuelSlot = new DriveableMappedSlot(driveableInventory, GUI_X_OFFSET + 35, 63, this::mayPlaceOnCurrentPage);
        addSlot(fuelSlot);
        driveableSlotEnd = slots.size();

        playerInventoryStart = slots.size();
        for (int row = 0; row < 3; row++)
        {
            for (int column = 0; column < 9; column++)
                addSlot(new PageAwarePlayerSlot(playerInventory, column + row * 9 + 9, GUI_X_OFFSET + 8 + column * SLOT_SIZE, 98 + row * SLOT_SIZE));
        }
        for (int column = 0; column < 9; column++)
            addSlot(new PageAwarePlayerSlot(playerInventory, column, GUI_X_OFFSET + 8 + column * SLOT_SIZE, 156));
        playerInventoryEnd = slots.size();
        if (isPassengerGunMenu())
            page = Page.GUNS;
        else if (hasPage(initialPage))
            page = initialPage;
        remapVisibleSlots();
    }

    public boolean isPassengerGunMenu()
    {
        return passengerSeatIndex >= 0;
    }

    /** The ammunition slots on the Guns page, relative to the driveable ammo range; guns of attachments it does not carry have none. */
    public List<Integer> getVisibleGunSlots()
    {
        if (!(driveableInventory instanceof DriveableData data))
            return List.of();
        if (isPassengerGunMenu())
            return getPassengerGunAmmoIndex() >= 0 ? List.of(getPassengerGunAmmoIndex()) : List.of();
        return IntStream.range(0, data.getNumAmmoSlots()).filter(slot -> !data.isAmmoSlotIdle(slot)).boxed().toList();
    }

    public int getVisibleGunCount()
    {
        return getVisibleGunSlots().size();
    }

    private int getPassengerGunAmmoIndex()
    {
        if (driveable == null || driveable.getConfigType() == null)
            return -1;
        SeatInfo info = driveable.getConfigType().getSeat(passengerSeatIndex);
        int ammoIndex = info == null || info.isDriver() || info.getGunType() == null ? -1 : info.getGunnerID();
        return ammoIndex >= 0 && ammoIndex < driveable.getConfigType().getNumAmmoSlots() ? ammoIndex : -1;
    }

    public int getEntityId()
    {
        return driveable == null ? -1 : driveable.getId();
    }

    public boolean hasPage(Page candidate)
    {
        if (!(driveableInventory instanceof DriveableData data) || driveable == null || driveable.getConfigType() == null)
            return false;
        if (isPassengerGunMenu())
            return candidate == Page.GUNS && getPassengerGunAmmoIndex() >= 0;
        return switch (candidate)
        {
            case MENU -> true;
            case GUNS -> getVisibleGunCount() > 0;
            case BOMBS -> data.getNumBombSlots() > 0;
            case MISSILES -> data.getNumMissileSlots() > 0;
            case CARGO -> data.getNumCargoSlots() > 0;
            case FUEL -> driveable.getFuelCapacity() > 0F && driveable.getConfigType().isRefuelFromInventory();
            case ADDONS -> data.getNumMechaSlots() > 0;
            case REPAIR -> getRepairParts().stream().anyMatch(part -> part.getMaxHealth() > 0F);
        };
    }

    public int getMaxScrollRow()
    {
        if (page == Page.GUNS)
            return Math.max(0, getPageItemCount() - GUN_SLOT_COUNT);
        int rows = (getPageItemCount() + COLUMN_COUNT - 1) / COLUMN_COUNT;
        return Math.max(0, rows - VISIBLE_ROWS);
    }

    public List<DriveablePart> getRepairParts()
    {
        if (isPassengerGunMenu() || !(driveableInventory instanceof DriveableData data))
            return List.of();
        return data.getParts().values().stream().filter(part -> part.getMaxHealth() > 0F).sorted(Comparator.comparing(part -> part.getType().getName(), String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @Override
    public boolean clickMenuButton(@NotNull Player player, int id)
    {
        if (!stillValid(player))
            return false;
        if (id >= PAGE_BUTTON_BASE && id < PAGE_BUTTON_BASE + Page.values().length)
        {
            return selectPage(player, Page.values()[id - PAGE_BUTTON_BASE]);
        }
        if (id == SCROLL_UP_BUTTON && scrollRow > 0)
        {
            --scrollRow;
            remapVisibleSlots(player);
            return true;
        }
        if (id == SCROLL_DOWN_BUTTON && scrollRow < getMaxScrollRow())
        {
            ++scrollRow;
            remapVisibleSlots(player);
            return true;
        }
        if (id == LOAD_AMMO_BUTTON || id == REPLACE_AMMO_BUTTON)
            return loadDefaultAmmo(player, id == REPLACE_AMMO_BUTTON);
        if (id >= REPAIR_BUTTON_BASE && id < REPAIR_BUTTON_BASE + EnumDriveablePart.values().length)
        {
            if (!player.level().isClientSide)
                repairPart(player, EnumDriveablePart.values()[id - REPAIR_BUTTON_BASE]);
            return true;
        }
        return false;
    }

    private boolean selectPage(Player player, Page requested)
    {
        if (!hasPage(requested))
            return false;
        page = requested;
        scrollRow = 0;
        remapVisibleSlots(player);
        return true;
    }

    /** Whether the player may load ammunition out of nowhere into what the current page shows, as creative players do. */
    public boolean canLoadAmmo(Player player)
    {
        if (!player.getAbilities().instabuild)
            return false;
        return switch (page)
        {
            case MENU -> hasPage(Page.GUNS) || hasPage(Page.BOMBS) || hasPage(Page.MISSILES);
            case GUNS, BOMBS, MISSILES -> hasPage(page);
            default -> false;
        };
    }

    private boolean loadDefaultAmmo(Player player, boolean replace)
    {
        if (driveable == null || !canLoadAmmo(player) || !(driveableInventory instanceof DriveableData data))
            return false;
        if (player.level().isClientSide)
            return true;
        switch (page)
        {
            case MENU -> DriveableAmmoLoader.loadAllDefaults(driveable.getConfigType(), data, replace);
            case GUNS -> getVisibleGunSlots().forEach(slot -> DriveableAmmoLoader.loadGunDefaults(driveable.getConfigType(), data, slot, 1, replace));
            case BOMBS, MISSILES -> DriveableAmmoLoader.loadBankDefaults(driveable.getConfigType(), data, page == Page.BOMBS, replace);
            default ->
            {
                // The other pages hold no ammunition.
            }
        }
        return true;
    }

    /**
     * Loads a round picked by the player into the open weapon page; one its weapons do not take is ignored. Creative players
     * and those who ask to be given it, if they may use /give, get it for nothing. Everyone else loads what they carry.
     *
     * @param slot
     *            the slot to load, counted from the first one of the page
     * @param wholePage
     *            whether to load every slot of the page that takes the round instead
     * @param give
     *            whether to make the rounds instead of taking them from the player's inventory
     */
    public void loadPickedAmmo(ServerPlayer player, ShootableItem item, int slot, boolean wholePage, boolean give)
    {
        int size = getWeaponSlotCount();
        if (driveable == null || !stillValid(player) || !canChooseAmmo() || !(driveableInventory instanceof DriveableData data) || !wholePage && (slot < 0 || slot >= size))
            return;
        boolean creative = canLoadAmmo(player);
        if (!creative && (give ? !mayGive(player) : rearmingInFlight()))
            return;
        ShootableType round = item.getConfigType();
        int first = wholePage ? 0 : slot;
        int count = wholePage ? size : 1;
        List<Integer> slots = page == Page.GUNS ? DriveableAmmoLoader.gunSlotsFor(driveable.getConfigType(), data, getVisibleGunSlots().subList(first, first + count), round)
            : DriveableAmmoLoader.bankSlotsFor(driveable.getConfigType(), data, page == Page.BOMBS, first, count, round);
        if (creative)
            DriveableAmmoLoader.loadRound(data, slots, round);
        else
        {
            List<ItemStack> displaced = give ? DriveableAmmoLoader.loadRound(data, slots, round) : CarriedAmmoLoader.load(data, slots, player.getInventory(), item);
            displaced.forEach(player.getInventory()::placeItemBackInInventory);
        }
        broadcastChanges();
    }

    /** Asks the command itself, so that a changed permission level or a permission mod counts here as well. */
    private static boolean mayGive(ServerPlayer player)
    {
        CommandNode<CommandSourceStack> command = player.server.getCommands().getDispatcher().getRoot().getChild(GIVE_COMMAND);
        return command != null && command.canUse(player.createCommandSourceStack());
    }

    /** Whether the open page has weapons to choose rounds for. */
    public boolean canChooseAmmo()
    {
        return isWeaponPage() && hasPage(page);
    }

    private boolean isWeaponPage()
    {
        return page == Page.GUNS || page == Page.BOMBS || page == Page.MISSILES;
    }

    /** How many ammunition slots the open page has, in view or not; none if it is no weapon page. */
    public int getWeaponSlotCount()
    {
        return isWeaponPage() ? getPageItemCount() : 0;
    }

    public int getSlotsPerRow()
    {
        return page == Page.GUNS ? 1 : COLUMN_COUNT;
    }

    /** The first slot in view, counted from the first one of the page. */
    public int getFirstVisibleSlot()
    {
        return scrollRow * getSlotsPerRow();
    }

    /** What the ammunition slots in view hold; the client knows no others. */
    public List<ItemStack> getVisibleWeaponStacks()
    {
        if (!isWeaponPage())
            return List.of();
        return weaponSlots().map(Slot::getItem).toList();
    }

    /** The gun fed by a slot of the guns page, counted from the first one of the page. */
    @Nullable
    public GunType getGunType(int slot)
    {
        List<Integer> slots = getVisibleGunSlots();
        return driveable == null || driveable.getConfigType() == null || slot < 0 || slot >= slots.size() ? null : driveable.getConfigType().getGunTypeForAmmoSlot(slots.get(slot));
    }

    /** The rounds a player may pick for a slot of the open weapon page, counted from the first one of the page. */
    public List<ShootableType> getAmmoChoices(int slot)
    {
        if (!isWeaponPage() || driveable == null || driveable.getConfigType() == null)
            return List.of();
        List<ShootableType> choices;
        if (page == Page.GUNS)
        {
            GunType gun = getGunType(slot);
            choices = gun == null ? List.of() : DriveableAmmoLoader.gunChoices(driveable.getConfigType(), gun);
        }
        else
            choices = DriveableAmmoLoader.bankChoices(driveable.getConfigType(), page == Page.BOMBS);
        return choices.stream().filter(round -> ModUtils.getItemStack(round).isPresent()).toList();
    }

    private void repairPart(Player player, EnumDriveablePart partType)
    {
        if (driveable == null || page != Page.REPAIR || !(driveableInventory instanceof DriveableData data))
            return;
        DriveablePart part = data.getPart(partType);
        if (part == null || !part.isDestroyed() || part.getMaxHealth() <= 0F)
            return;
        if (Arrays.stream(partType.getParents()).anyMatch(parent -> !driveable.isPartIntact(parent)))
            return;

        List<ItemStack> required = driveable.getConfigType().getItemsRequired(part, data.getEngine());
        boolean creative = player.getAbilities().instabuild;
        if (!creative && !InventoryHelper.canConsumeAll(player.getInventory(), required))
            return;
        if (!driveable.repairPart(partType, DriveableRepairRules.rebuildHealth(part.getType(), part.getMaxHealth())))
            return;
        InventoryHelper.tryConsumeAll(player.getInventory(), required, creative);
    }

    private int getPageItemCount()
    {
        if (!(driveableInventory instanceof DriveableData data))
            return 0;
        return switch (page)
        {
            case MENU -> 0;
            case GUNS -> getVisibleGunCount();
            case BOMBS -> data.getNumBombSlots();
            case MISSILES -> data.getNumMissileSlots();
            case CARGO -> data.getNumCargoSlots();
            case FUEL -> 1;
            case ADDONS -> data.getNumMechaSlots();
            case REPAIR -> 0;
        };
    }

    private int getPageStart()
    {
        if (!(driveableInventory instanceof DriveableData data))
            return -1;
        return switch (page)
        {
            case MENU -> -1;
            // Driver and passenger menus deliberately map onto the same DriveableData slot.
            // Server-side menu clicks are serialized, and each open menu broadcasts that shared state.
            case GUNS -> data.getAmmoInventoryStart();
            case BOMBS -> data.getBombInventoryStart();
            case MISSILES -> data.getMissileInventoryStart();
            case CARGO -> data.getCargoInventoryStart();
            case FUEL -> data.getFuelSlot();
            case ADDONS -> data.getMechaInventoryStart();
            case REPAIR -> -1;
        };
    }

    /**
     * Remaps the slots for a page or scroll change. The client only ever received the slots it had in view, so slots
     * filled while out of view are sent again even if they equal what the same visible slot showed before.
     */
    private void remapVisibleSlots(Player player)
    {
        remapVisibleSlots();
        if (!player.level().isClientSide)
            sendAllDataToRemote();
    }

    private void remapVisibleSlots()
    {
        for (DriveableMappedSlot slot : gunSlots)
            slot.mapTo(-1);
        for (DriveableMappedSlot slot : gridSlots)
            slot.mapTo(-1);
        fuelSlot.mapTo(-1);

        int start = getPageStart();
        int count = getPageItemCount();
        if (start < 0 || count <= 0)
            return;
        if (page == Page.GUNS)
        {
            List<Integer> slots = getVisibleGunSlots();
            for (int visible = 0; visible < gunSlots.length; visible++)
            {
                int relative = scrollRow + visible;
                gunSlots[visible].mapTo(relative < count ? start + slots.get(relative) : -1);
            }
            return;
        }
        if (page == Page.FUEL)
        {
            fuelSlot.mapTo(start);
            return;
        }
        int offset = scrollRow * COLUMN_COUNT;
        for (int visible = 0; visible < gridSlots.length; visible++)
        {
            int relative = offset + visible;
            gridSlots[visible].mapTo(relative < count ? start + relative : -1);
        }
    }

    /** Whether the viewer may not bring ammunition aboard because the aircraft is flying. */
    public boolean rearmingInFlight()
    {
        return driveable instanceof Plane plane && plane.getPlaneMode() != EnumPlaneMode.HELI && !plane.isSupportedByGround() && plane.getParkingSpot() == null
            && (viewer == null || !viewer.isCreative());
    }

    private boolean mayPlaceOnCurrentPage(ItemStack stack)
    {
        if (stack.isEmpty() || driveable == null || driveable.getConfigType() == null)
            return false;
        return switch (page)
        {
            case MENU -> false;
            // The mapped DriveableData slot only takes rounds its weapon can fire.
            // As in the Labjac fork, an aircraft in flight takes no new ammunition unless a creative player loads it.
            case GUNS, BOMBS, MISSILES -> !rearmingInFlight();
            case CARGO -> true;
            case FUEL -> stack.getItem() instanceof PartItem part && part.getConfigType().getCategory() == PartType.Category.FUEL;
            // The mapped DriveableData slot enforces the exact mecha slot type,
            // including legacy gun tools and bullet-fed arm slots.
            case ADDONS -> true;
            case REPAIR -> false;
        };
    }

    /**
     * Why a click on the open weapon page leaves an item where it is.
     *
     * @param slot
     *            the clicked slot, or null for a click beside all slots
     * @param button
     *            the mouse button, or the hotbar slot of a swap
     * @return the lines to tell the player, or none if nothing was refused
     */
    public List<Component> getRefusal(@Nullable Slot slot, int button, ClickType click)
    {
        if (slot == null || !canChooseAmmo())
            return List.of();
        if (click == ClickType.QUICK_MOVE)
        {
            // Anything but ammunition is only moved between the hotbar and the rest of the inventory.
            ItemStack moved = slot instanceof DriveableMappedSlot || !(slot.getItem().getItem() instanceof ShootableItem) ? ItemStack.EMPTY : slot.getItem();
            if (moved.isEmpty() || weaponSlots().anyMatch(candidate -> candidate.mayPlace(moved)))
                return List.of();
            return refusal(moved, page == Page.GUNS && getWeaponSlotCount() > 1 ? -1 : 0);
        }
        if (!(slot instanceof DriveableMappedSlot) || !slot.isActive())
            return List.of();
        ItemStack placed = switch (click)
        {
            case PICKUP -> getCarried();
            case SWAP -> viewer.getInventory().getItem(button);
            default -> ItemStack.EMPTY;
        };
        if (placed.isEmpty() || slot.mayPlace(placed))
            return List.of();
        int index = slot.getContainerSlot() - getPageStart();
        return refusal(placed, page == Page.GUNS ? getVisibleGunSlots().indexOf(index) : index);
    }

    private Stream<DriveableMappedSlot> weaponSlots()
    {
        return Arrays.stream(page == Page.GUNS ? gunSlots : gridSlots).filter(Slot::isActive);
    }

    /** @param slot the slot that refused the item, counted from the first one of the page, or -1 if several different guns did */
    private List<Component> refusal(ItemStack stack, int slot)
    {
        if (rearmingInFlight())
            return List.of(Component.translatable("gui.flansmodultimate.driveable.pick_ammo.in_flight"));
        List<Component> lines = new ArrayList<>();
        GunType gun = page == Page.GUNS && slot >= 0 ? getGunType(slot) : null;
        lines.add(gun == null ? Component.translatable("gui.flansmodultimate.driveable.wrong_ammo", stack.getHoverName())
            : Component.translatable("gui.flansmodultimate.driveable.wrong_ammo.gun", stack.getHoverName(), ModUtils.getDisplayName(gun)));
        List<ShootableType> choices = slot < 0 ? List.of() : getAmmoChoices(slot);
        if (!choices.isEmpty())
        {
            MutableComponent names = Component.empty();
            for (int i = 0; i < Math.min(choices.size(), MAX_NAMED_ROUNDS); i++)
                names.append(i > 0 ? ", " : "").append(ModUtils.getDisplayName(choices.get(i)));
            if (choices.size() > MAX_NAMED_ROUNDS)
                names.append(", …");
            lines.add(Component.translatable("gui.flansmodultimate.driveable.wrong_ammo.takes", names));
        }
        return lines;
    }

    @Override
    public boolean stillValid(@NotNull Player player)
    {
        if (driveable == null || !driveable.isAlive() || !driveable.canPlayerAccessInventory(player))
            return false;
        if (!isPassengerGunMenu())
            return true;
        Seat seat = driveable.getSeat(player);
        return seat != null && !seat.isDriverSeat() && seat.getSeatIndex() == passengerSeatIndex && getPassengerGunAmmoIndex() >= 0;
    }

    @Override
    @NotNull
    public ItemStack quickMoveStack(@NotNull Player player, int index)
    {
        if (index < 0 || index >= slots.size())
            return ItemStack.EMPTY;
        Slot source = slots.get(index);
        if (!source.hasItem())
            return ItemStack.EMPTY;
        ItemStack sourceStack = source.getItem();
        ItemStack copy = sourceStack.copy();

        if (index < driveableSlotEnd)
        {
            if (!moveItemStackTo(sourceStack, playerInventoryStart, playerInventoryEnd, true))
                return ItemStack.EMPTY;
        }
        else if (!moveItemStackTo(sourceStack, 0, driveableSlotEnd, false))
        {
            int hotbarStart = playerInventoryEnd - 9;
            if (index < hotbarStart)
            {
                if (!moveItemStackTo(sourceStack, hotbarStart, playerInventoryEnd, false))
                    return ItemStack.EMPTY;
            }
            else if (!moveItemStackTo(sourceStack, playerInventoryStart, hotbarStart, false))
                return ItemStack.EMPTY;
        }

        if (sourceStack.isEmpty())
            source.set(ItemStack.EMPTY);
        else
            source.setChanged();
        if (sourceStack.getCount() == copy.getCount())
            return ItemStack.EMPTY;
        source.onTake(player, sourceStack);
        return copy;
    }

    private final class PageAwarePlayerSlot extends Slot
    {
        private PageAwarePlayerSlot(Container container, int index, int x, int y)
        {
            super(container, index, x, y);
        }

        @Override
        public boolean isActive()
        {
            return page != Page.REPAIR;
        }
    }
}
