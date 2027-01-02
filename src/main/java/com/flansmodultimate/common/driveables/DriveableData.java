package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.armor.ResolvedVehicleArmor;
import com.flansmodultimate.common.driveables.attachments.MountedAttachments;
import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.entity.DriveableSupplies;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.platform.item.ItemCapabilities;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.*;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/**
 * Server-authoritative inventory and damage state carried by a driveable item/entity.
 * It understands both the modern compact lists and the legacy per-slot NBT keys.
 */
public final class DriveableData implements Container
{
    private static final String LEGACY_NBT_ENGINE = "Engine";
    private static final String LEGACY_NBT_FUEL_IN_TANK = "FuelInTank";
    private static final String LEGACY_NBT_PAINT = "Paint";
    private static final String LEGACY_NBT_AMMO_PREFIX = "Ammo ";
    private static final String LEGACY_NBT_BOMBS_PREFIX = "Bombs ";
    private static final String LEGACY_NBT_MISSILES_PREFIX = "Missiles ";
    private static final String LEGACY_NBT_CARGO_PREFIX = "Cargo ";

    /** Hard packet bound; mecha slots are always preferred over decorative missile rows. */
    public static final int MAX_RENDER_SYNC_SLOTS = 256;
    public static final String NBT_DATA = "driveable_data";
    private static final String NBT_TYPE = "type";
    private static final String NBT_ENGINE = "engine";
    private static final String NBT_FUEL = "fuel_in_tank";
    public static final String NBT_HYPERDRIVE_FUEL = "hyperdrive_fuel";
    private static final String NBT_PAINT = "paintjob_id";
    private static final String NBT_ITEMS = "items";
    private static final String NBT_PARTS = "parts";
    private static final String NBT_AMMO_LAYOUT = "ammo_layout";
    private static final String NBT_STOCK_TROOPS = "stock_troops";
    private static final String NBT_MATERIALS_PAID = "materials_paid";
    private static final int AMMO_LAYOUT_PASSENGER_FIRST = 1;

    @Getter
    private final DriveableType driveableType;
    private final HolderLookup.Provider registries;
    @Getter
    private final int numAmmoSlots;
    @Getter
    private final int numBombSlots;
    @Getter
    private final int numMissileSlots;
    @Getter
    private final int numCargoSlots;
    @Getter
    private final int numMechaSlots;
    private final Map<EnumDriveablePart, DriveablePart> parts;
    /** Slots of bomb racks and rocket launchers on attachments, whose loads the clients draw. */
    private final List<Integer> storeSlots;
    private long debugHitboxRevision;
    @Getter
    private final NonNullList<ItemStack> inventory;
    @Getter
    private float fuelInTank;
    @Getter
    private float hyperdriveFuel;
    @Getter
    private int paintjobID;
    @Getter
    private boolean inventoryChanged;
    /** Independent of the reload dirty flag, which firing/reloading may consume before visual sync. */
    @Getter
    private long inventoryRevision;
    @Getter
    private String engineShortName = StringUtils.EMPTY;
    /** Soldiers of the troop hold's bot type still aboard as a count, deployed as new soldiers. A hold starts full of them. */
    @Getter
    private int stockTroops;
    private CompoundTag preservedTag = new CompoundTag();
    /** The attachment items it carries, or null for those its definition names. */
    @Nullable
    private ListTag attachments;
    @Getter
    private MountedAttachments mountedAttachments = MountedAttachments.NONE;
    /** What the crafting table took for it, or empty for one that was not crafted there. */
    private List<ItemStack> materialsPaid = List.of();

    public DriveableData(@NotNull DriveableType driveableType, @NotNull HolderLookup.Provider registries)
    {
        this.driveableType = driveableType;
        this.registries = registries;
        numAmmoSlots = Math.max(0, driveableType.getNumAmmoSlots());
        storeSlots = driveableType.getAttachmentStoreSlots();
        numBombSlots = Math.max(0, driveableType.getNumBombSlots());
        numMissileSlots = Math.max(0, driveableType.getNumMissileSlots());
        numCargoSlots = Math.max(0, driveableType.getNumCargoSlots());
        numMechaSlots = driveableType instanceof MechaType ? EnumMechaSlotType.values().length : 0;
        inventory = NonNullList.withSize(getFuelSlot() + 1, ItemStack.EMPTY);

        EnumMap<EnumDriveablePart, DriveablePart> mutableParts = new EnumMap<>(EnumDriveablePart.class);
        for (EnumDriveablePart part : EnumDriveablePart.values())
            mutableParts.put(part, new DriveablePart(part, driveableType.getHealth().get(part)));
        parts = Collections.unmodifiableMap(mutableParts);
        driveableType.getCrewComplements().forEach((part, men) -> parts.get(part).setCrewComplement(men, driveableType.crewLossOverHealth(part)));
        debugHitboxRevision = driveableType.getDebugHitboxRevision();

        PartType defaultEngine = driveableType.findDefaultEngine();
        if (defaultEngine != null)
            engineShortName = defaultEngine.getShortName();
        stockTroops = fullTroopStock();
        mountAttachments();
    }

    /** Gives the parts the boxes of the attachments it carries now. Parts that stay keep their damage. */
    private void mountAttachments()
    {
        MountedAttachments previous = mountedAttachments;
        mountedAttachments = MountedAttachments.of(driveableType, attachments == null ? driveableType.getDefaultAttachments(paintjobID) : VehicleAttachments.typesOf(attachments));
        previous.boxes().keySet().stream().filter(part -> !mountedAttachments.isScreen(part)).forEach(part -> parts.get(part).mount(null));
        mountedAttachments.boxes().forEach((part, box) -> parts.get(part).mount(box));
    }

    /** @return the armour of the vehicle with that of its attachments */
    public ResolvedVehicleArmor getResolvedArmor()
    {
        return mountedAttachments.armor(driveableType);
    }

    /** Writes the attachment items as {@link #applyAttachments} reads them. */
    public CompoundTag saveAttachments()
    {
        CompoundTag tag = new CompoundTag();
        VehicleAttachments.write(tag, attachments);
        return tag;
    }

    /** Takes over the attachments of a trusted server snapshot. */
    public void applyAttachments(CompoundTag tag)
    {
        setAttachments(VehicleAttachments.read(tag));
    }

    private void setAttachments(@Nullable ListTag next)
    {
        if (Objects.equals(attachments, next))
            return;
        attachments = next;
        mountAttachments();
        setFuelInTank(fuelInTank);
        ++inventoryRevision;
    }

    /** The attachment items as a list to change, which starts with the default ones. */
    private ListTag attachmentItems()
    {
        if (attachments != null)
            return attachments.copy();
        ListTag items = new ListTag();
        for (VehicleAttachmentType attachment : mountedAttachments.types())
            ModUtils.getItemStack(attachment).ifPresent(stack -> items.add(ItemStackData.save(stack, registries)));
        return items;
    }

    /** @return whether it has a free point that the attachment fits */
    public boolean hasRoomFor(VehicleAttachmentType attachment)
    {
        return driveableType.takesAttachment(attachment)
            && mountedAttachments.types().stream().filter(other -> other.getPoint().equals(attachment.getPoint())).count() < driveableType.getAttachmentRoom(attachment.getPoint());
    }

    /** Puts an attachment item on, whose fit {@link #hasRoomFor} has told. */
    public void attach(ItemStack attachment)
    {
        ListTag items = attachmentItems();
        items.add(ItemStackData.save(attachment, registries));
        setAttachments(items);
    }

    /** @return whether the last attachment has no damage, which it needs to come off */
    public boolean isLastAttachmentWhole()
    {
        List<VehicleAttachmentType> types = mountedAttachments.types();
        return types.isEmpty() || mountedAttachments.isWhole(types.get(types.size() - 1), getParts());
    }

    /** @return the last attachment, taken off, or an empty stack when there is none, or it is damaged. One whose content pack is gone stays on. */
    public ItemStack detachLast()
    {
        if (!isLastAttachmentWhole())
            return ItemStack.EMPTY;
        ListTag items = attachmentItems();
        for (int i = items.size() - 1; i >= 0; i--)
        {
            ItemStack attachment = VehicleAttachments.typeOf(items.getCompound(i)) == null ? ItemStack.EMPTY : ItemStackData.parse(registries, items.getCompound(i).copy());
            if (attachment.isEmpty())
                continue;
            items.remove(i);
            setAttachments(items);
            return attachment;
        }
        return ItemStack.EMPTY;
    }

    /** @return the rounds in slots whose gun went with its attachment, taken out */
    public List<ItemStack> takeIdleRounds()
    {
        List<ItemStack> rounds = new ArrayList<>();
        for (int slot = 0; slot < numAmmoSlots; slot++)
        {
            ItemStack stack = isAmmoSlotIdle(slot) ? getAmmo(slot) : ItemStack.EMPTY;
            if (stack.isEmpty())
                continue;
            rounds.add(stack.copy());
            setItem(getAmmoInventoryStart() + slot, ItemStack.EMPTY);
        }
        return rounds;
    }

    /** A hold with a bot type starts full of it; one without starts empty. */
    private int fullTroopStock()
    {
        return StringUtils.isBlank(driveableType.getTroopType()) ? 0 : driveableType.getTroopCapacity();
    }

    /** The saved stock, or a full hold for data saved before it had one. */
    private void readStockTroops(CompoundTag data)
    {
        setStockTroops(data.contains(NBT_STOCK_TROOPS, Tag.TAG_ANY_NUMERIC) ? data.getInt(NBT_STOCK_TROOPS) : fullTroopStock());
    }

    public void setStockTroops(int stockTroops)
    {
        this.stockTroops = Math.max(0, Math.min(stockTroops, driveableType.getTroopCapacity()));
    }

    public DriveableData(@NotNull DriveableType driveableType, @Nullable CompoundTag tag, @NotNull HolderLookup.Provider registries)
    {
        this(driveableType, registries);
        if (tag != null)
            load(tag);
    }

    public static DriveableData fromStack(@NotNull DriveableType type, @NotNull ItemStack stack, @NotNull HolderLookup.Provider registries)
    {
        return new DriveableData(type, ItemStackData.copy(stack), registries);
    }

    public String getType()
    {
        return driveableType.getShortName();
    }

    @Nullable
    public DriveablePart getPart(EnumDriveablePart part)
    {
        return getParts().get(part);
    }

    public Map<EnumDriveablePart, DriveablePart> getParts()
    {
        if (debugHitboxRevision != driveableType.getDebugHitboxRevision())
        {
            parts.forEach((part, state) -> state.updateDebugBox(mountedAttachments.box(driveableType, part)));
            debugHitboxRevision = driveableType.getDebugHitboxRevision();
        }
        return parts;
    }

    public void setEngineShortName(@Nullable String engineShortName)
    {
        this.engineShortName = StringUtils.defaultString(engineShortName).trim();
    }

    /** Copies of what was paid at the crafting table. */
    public List<ItemStack> getMaterialsPaid()
    {
        return materialsPaid.stream().map(ItemStack::copy).toList();
    }

    /** Notes what was paid, with equal items put together as far as they stack. */
    public void setMaterialsPaid(List<ItemStack> paid)
    {
        List<ItemStack> noted = new ArrayList<>();
        for (ItemStack material : paid)
        {
            ItemStack rest = material.copy();
            for (ItemStack other : noted)
            {
                if (rest.isEmpty() || !ItemStackData.isSameItemSameData(other, rest))
                    continue;
                int moved = Math.min(rest.getCount(), other.getMaxStackSize() - other.getCount());
                other.grow(moved);
                rest.shrink(moved);
            }
            while (!rest.isEmpty())
                noted.add(rest.split(rest.getMaxStackSize()));
        }
        materialsPaid = List.copyOf(noted);
    }

    public void setFuelInTank(float fuelInTank)
    {
        float finiteFuel = Float.isFinite(fuelInTank) ? fuelInTank : 0F;
        this.fuelInTank = Math.max(0F, Math.min(finiteFuel, Math.max(0F, getFuelCapacity())));
    }

    /** @return the size of its tank with what its attachments hold; the sign of a type that uses no fuel stays */
    public int getFuelCapacity()
    {
        return driveableType.getFuelTankSize() <= 0 ? driveableType.getFuelTankSize() : driveableType.getFuelTankSize() + mountedAttachments.fuel();
    }

    /** @return whether an ammunition slot belongs to a gun of an attachment that is not mounted */
    public boolean isAmmoSlotIdle(int slot)
    {
        String attachment = driveableType.getAttachmentOfAmmoSlot(slot);
        return !attachment.isEmpty() && mountedAttachments.types().stream().noneMatch(type -> type.getOriginalShortName().equalsIgnoreCase(attachment));
    }

    /** In what is saved of a driveable that is to go on elsewhere. It is limited to the tank when it is loaded. */
    public static void setSavedHyperdriveFuel(CompoundTag saved, float fuel)
    {
        CompoundTag data = saved.getCompound(NBT_DATA);
        if (!data.isEmpty())
            data.putFloat(NBT_HYPERDRIVE_FUEL, Math.max(0F, fuel));
    }

    public void setHyperdriveFuel(float fuel)
    {
        hyperdriveFuel = Float.isFinite(fuel) ? Mth.clamp(fuel, 0F, driveableType.getHyperdriveTankSize()) : 0F;
    }

    /**
     * Fills up a factory-new driveable item. Only the fuel is written, because loading gives everything that is not there its
     * factory state. The creative tabs hash and read the data of thousands of these items while the player waits.
     */
    public static ItemStack fillUpNew(DriveableType type, ItemStack stack)
    {
        ItemStackData.update(stack, tag ->
        {
            CompoundTag data = new CompoundTag();
            data.putString(NBT_TYPE, type.getShortName());
            data.putFloat(NBT_FUEL, type.getFuelTankSize());
            if (type.getHyperdriveTankSize() > 0)
                data.putFloat(NBT_HYPERDRIVE_FUEL, type.getHyperdriveTankSize());
            tag.put(NBT_DATA, data);
        });
        return stack;
    }

    private void saveFuel(CompoundTag data)
    {
        data.putFloat(NBT_FUEL, fuelInTank);
        if (driveableType.getHyperdriveTankSize() > 0)
            data.putFloat(NBT_HYPERDRIVE_FUEL, hyperdriveFuel);
    }

    @Nullable
    public PartType getEngine()
    {
        InfoType resolved = InfoType.getInfoType(engineShortName, driveableType.getContentPack());
        return resolved instanceof PartType partType ? partType : driveableType.findDefaultEngine();
    }

    // Kept as a method alongside the other inventory section offsets.
    @SuppressWarnings("java:S3400")
    public int getAmmoInventoryStart()
    {
        return 0;
    }

    public int getBombInventoryStart()
    {
        return numAmmoSlots;
    }

    public int getMissileInventoryStart()
    {
        return numAmmoSlots + numBombSlots;
    }

    public int getCargoInventoryStart()
    {
        return numAmmoSlots + numBombSlots + numMissileSlots;
    }

    public int getMechaInventoryStart()
    {
        return numAmmoSlots + numBombSlots + numMissileSlots + numCargoSlots;
    }

    public int getFuelSlot()
    {
        return getMechaInventoryStart() + numMechaSlots;
    }

    public int getRenderSlotCount()
    {
        int mechaSlots = Math.min(numMechaSlots, MAX_RENDER_SYNC_SLOTS);
        int missileSlots = Math.min(numMissileSlots, MAX_RENDER_SYNC_SLOTS - mechaSlots);
        return mechaSlots + missileSlots + Math.min(storeSlots.size(), MAX_RENDER_SYNC_SLOTS - mechaSlots - missileSlots);
    }

    /** Maps a compact render-state index to the real container slot. */
    public int getRenderSlotIndex(int renderIndex)
    {
        int mechaSlots = Math.min(numMechaSlots, MAX_RENDER_SYNC_SLOTS);
        int missileSlots = Math.min(numMissileSlots, MAX_RENDER_SYNC_SLOTS - mechaSlots);
        if (renderIndex < 0 || renderIndex >= getRenderSlotCount())
            return -1;
        if (renderIndex >= missileSlots + mechaSlots)
            return getAmmoInventoryStart() + storeSlots.get(renderIndex - missileSlots - mechaSlots);
        return renderIndex < missileSlots ? getMissileInventoryStart() + renderIndex : getMechaInventoryStart() + renderIndex - missileSlots;
    }

    public boolean isRenderSlot(int slot)
    {
        int mechaSlots = Math.min(numMechaSlots, MAX_RENDER_SYNC_SLOTS);
        int missileSlots = Math.min(numMissileSlots, MAX_RENDER_SYNC_SLOTS - mechaSlots);
        return storeSlots.contains(slot - getAmmoInventoryStart()) || slot >= getMissileInventoryStart() && slot < getMissileInventoryStart() + missileSlots || slot >= getMechaInventoryStart() && slot < getMechaInventoryStart() + mechaSlots;
    }

    public ItemStack getAmmo(int index)
    {
        return getTypedSlot(index, numAmmoSlots, getAmmoInventoryStart());
    }

    public ItemStack getBomb(int index)
    {
        return getTypedSlot(index, numBombSlots, getBombInventoryStart());
    }

    public ItemStack getMissile(int index)
    {
        return getTypedSlot(index, numMissileSlots, getMissileInventoryStart());
    }

    public ItemStack getCargo(int index)
    {
        return getTypedSlot(index, numCargoSlots, getCargoInventoryStart());
    }

    public ItemStack getMechaAddon(EnumMechaSlotType slot)
    {
        return slot == null ? ItemStack.EMPTY : getTypedSlot(slot.ordinal(), numMechaSlots, getMechaInventoryStart());
    }

    public ItemStack getFuelStack()
    {
        return getItem(getFuelSlot());
    }

    public void setAmmo(int index, ItemStack stack)
    {
        setTypedSlot(index, numAmmoSlots, getAmmoInventoryStart(), stack);
    }

    public void setBomb(int index, ItemStack stack)
    {
        setTypedSlot(index, numBombSlots, getBombInventoryStart(), stack);
    }

    public void setMissile(int index, ItemStack stack)
    {
        setTypedSlot(index, numMissileSlots, getMissileInventoryStart(), stack);
    }

    public void setCargo(int index, ItemStack stack)
    {
        setTypedSlot(index, numCargoSlots, getCargoInventoryStart(), stack);
    }

    public void setMechaAddon(EnumMechaSlotType slot, ItemStack stack)
    {
        if (slot != null)
            setTypedSlot(slot.ordinal(), numMechaSlots, getMechaInventoryStart(), stack);
    }

    public void setFuelStack(ItemStack stack)
    {
        setItem(getFuelSlot(), stack);
    }

    private ItemStack getTypedSlot(int index, int size, int offset)
    {
        return index >= 0 && index < size ? getItem(offset + index) : ItemStack.EMPTY;
    }

    private void setTypedSlot(int index, int size, int offset, ItemStack stack)
    {
        if (index >= 0 && index < size)
            setItem(offset + index, stack);
    }

    @Override
    public int getContainerSize()
    {
        return inventory.size();
    }

    @Override
    public boolean isEmpty()
    {
        return inventory.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot)
    {
        return slot >= 0 && slot < inventory.size() ? inventory.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount)
    {
        ItemStack removed = ContainerHelper.removeItem(inventory, slot, amount);
        if (!removed.isEmpty())
            setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot)
    {
        ItemStack removed = ContainerHelper.takeItem(inventory, slot);
        if (!removed.isEmpty())
            setChanged();
        return removed;
    }

    @Override
    public void setItem(int slot, ItemStack stack)
    {
        if (slot < 0 || slot >= inventory.size())
            return;
        ItemStack safeStack = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack;
        if (!safeStack.isEmpty())
            safeStack.setCount(Math.min(safeStack.getCount(), Math.min(getMaxStackSize(), safeStack.getMaxStackSize())));
        inventory.set(slot, safeStack);
        setChanged();
    }

    @Override
    public void setChanged()
    {
        inventoryChanged = true;
        ++inventoryRevision;
    }

    public void setInventoryChanged(boolean changed)
    {
        if (changed)
            setChanged();
        else
            inventoryChanged = false;
    }

    public void setPaintjobID(int paintjobID)
    {
        if (this.paintjobID != paintjobID)
        {
            this.paintjobID = paintjobID;
            if (attachments == null)
                mountAttachments();
            ++inventoryRevision;
        }
    }

    @Override
    public boolean stillValid(Player player)
    {
        return true;
    }

    @Override
    public void clearContent()
    {
        inventory.replaceAll(ignored -> ItemStack.EMPTY);
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack)
    {
        if (slot < 0 || slot >= inventory.size() || stack == null || stack.isEmpty())
            return false;
        if (slot < getCargoInventoryStart())
            return DriveableAmmoLoader.acceptsInSlot(driveableType, this, slot, stack);
        if (slot < getMechaInventoryStart())
            return canPlaceCargo(stack);
        if (slot < getFuelSlot())
        {
            int mechaSlot = slot - getMechaInventoryStart();
            if (mechaSlot < 0 || mechaSlot >= EnumMechaSlotType.values().length)
                return false;
            EnumMechaSlotType slotType = EnumMechaSlotType.values()[mechaSlot];
            if ((slotType == EnumMechaSlotType.LEFT_TOOL || slotType == EnumMechaSlotType.RIGHT_TOOL) && stack.getItem() instanceof GunItem gunItem)
                return gunItem.getConfigType().isUsableByMechas();
            if ((slotType == EnumMechaSlotType.LEFT_ARM || slotType == EnumMechaSlotType.RIGHT_ARM) && stack.getItem() instanceof BulletItem)
                return true;
            return stack.getItem() instanceof MechaAddonItem addon && slotType.accepts(addon.getConfigType().getMechaItemType());
        }
        if (DriveableSupplies.isHyperdriveFuel(stack))
            return driveableType.getHyperdriveTankSize() > 0;
        PartType engine = getEngine();
        if (engine != null && engine.isUseRFPower())
            return ItemCapabilities.energy(stack) != null;
        if (stack.getItem() instanceof PartItem partItem && partItem.getConfigType().getCategory() == PartType.Category.FUEL)
            return true;
        return FluidFuel.isFuelContainer(stack);
    }

    private boolean canPlaceCargo(ItemStack stack)
    {
        if (!(driveableType instanceof MechaType mechaType) || !mechaType.isRestrictInventoryInput())
            return true;
        if (stack.getItem() instanceof ShootableItem)
            return true;
        if (stack.getItem() instanceof PartItem partItem && partItem.getConfigType().getCategory() == PartType.Category.FUEL)
            return true;
        if (FluidFuel.isFuelContainer(stack))
            return true;
        return mechaType.isAllowMechaToolsInRestrictedInv() && stack.getItem() instanceof MechaAddonItem;
    }

    public CompoundTag save(@Nullable CompoundTag destination)
    {
        CompoundTag output = destination == null ? new CompoundTag() : destination;
        CompoundTag data = preservedTag.copy();
        removeSerializedState(data);
        data.putString(NBT_TYPE, getType());
        data.putInt(NBT_STOCK_TROOPS, stockTroops);
        data.putString(NBT_ENGINE, engineShortName);
        saveFuel(data);
        data.putInt(NBT_PAINT, paintjobID);
        data.putInt(NBT_AMMO_LAYOUT, AMMO_LAYOUT_PASSENGER_FIRST);

        ListTag itemTags = new ListTag();
        for (int slot = 0; slot < inventory.size(); slot++)
        {
            ItemStack stack = inventory.get(slot);
            if (stack.isEmpty())
                continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("slot", slot);
            ItemStackData.save(stack, registries, entry);
            itemTags.add(entry);
        }
        data.put(NBT_ITEMS, itemTags);

        ListTag partTags = new ListTag();
        for (DriveablePart part : parts.values())
        {
            CompoundTag entry = new CompoundTag();
            part.save(entry);
            partTags.add(entry);
        }
        data.put(NBT_PARTS, partTags);

        data.remove(NBT_MATERIALS_PAID);
        if (!materialsPaid.isEmpty())
        {
            ListTag paidTags = new ListTag();
            materialsPaid.forEach(material -> paidTags.add(ItemStackData.save(material, registries)));
            data.put(NBT_MATERIALS_PAID, paidTags);
        }

        // Keep one root-level legacy mirror for old worlds and integrations. Writing it
        // inside the canonical payload as well needlessly tripled occupied slot data.
        writeLegacyState(output);
        output.put(NBT_DATA, data);
        VehicleAttachments.write(output, attachments);
        output.putInt(IPaintableItem.NBT_PAINTJOB_ID, paintjobID);
        return output;
    }

    /**
     * Writes only state needed by remote renderers. This deliberately excludes cargo,
     * fuel items and weapon banks from entity spawn packets.
     */
    public CompoundTag saveRenderState(@Nullable CompoundTag destination)
    {
        CompoundTag output = destination == null ? new CompoundTag() : destination;
        CompoundTag data = new CompoundTag();
        data.putString(NBT_TYPE, getType());
        data.putString(NBT_ENGINE, engineShortName);
        saveFuel(data);
        data.putInt(NBT_PAINT, paintjobID);
        data.putInt(NBT_AMMO_LAYOUT, AMMO_LAYOUT_PASSENGER_FIRST);

        ListTag itemTags = new ListTag();
        for (int index = 0; index < getRenderSlotCount(); index++)
        {
            int slot = getRenderSlotIndex(index);
            ItemStack stack = getItem(slot);
            if (stack.isEmpty())
                continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("slot", slot);
            ItemStackData.save(stack, registries, entry);
            itemTags.add(entry);
        }
        data.put(NBT_ITEMS, itemTags);

        ListTag partTags = new ListTag();
        for (DriveablePart part : parts.values())
        {
            CompoundTag entry = new CompoundTag();
            part.save(entry);
            partTags.add(entry);
        }
        data.put(NBT_PARTS, partTags);
        output.put(NBT_DATA, data);
        VehicleAttachments.write(output, attachments);
        output.putInt(IPaintableItem.NBT_PAINTJOB_ID, paintjobID);
        return output;
    }

    /** Applies a trusted, bounded S2C render slot without dirtying server inventory state. */
    public void applyRenderSlot(int slot, @Nullable ItemStack stack)
    {
        if (!isRenderSlot(slot))
            return;
        putLoadedStack(slot, stack == null ? ItemStack.EMPTY : stack.copy());
    }

    /** Removes inventory/damage payloads while retaining unrelated item metadata and capabilities. */
    public void removeSerializedState(@Nullable CompoundTag tag)
    {
        if (tag == null)
            return;
        boolean canonicalAtRoot = !tag.contains(NBT_DATA, Tag.TAG_COMPOUND)
            && (tag.contains(NBT_ITEMS, Tag.TAG_LIST) || tag.contains(NBT_PARTS, Tag.TAG_LIST) || getType().equalsIgnoreCase(tag.getString(NBT_TYPE)));
        tag.remove(NBT_DATA);
        if (canonicalAtRoot)
        {
            tag.remove(NBT_TYPE);
            tag.remove(NBT_ENGINE);
            tag.remove(NBT_FUEL);
            tag.remove(NBT_HYPERDRIVE_FUEL);
            tag.remove(NBT_PAINT);
            tag.remove(NBT_ITEMS);
            tag.remove(NBT_PARTS);
            tag.remove(NBT_AMMO_LAYOUT);
        }
        tag.remove(IPaintableItem.NBT_PAINTJOB_ID);
        VehicleAttachments.write(tag, null);
        tag.remove("Type");
        tag.remove(LEGACY_NBT_ENGINE);
        tag.remove(LEGACY_NBT_FUEL_IN_TANK);
        tag.remove(LEGACY_NBT_PAINT);
        tag.remove("Fuel");
        for (String key : new ArrayList<>(tag.getAllKeys()))
        {
            if (isLegacyIndexedKey(key, LEGACY_NBT_AMMO_PREFIX) || isLegacyIndexedKey(key, LEGACY_NBT_BOMBS_PREFIX) || isLegacyIndexedKey(key, LEGACY_NBT_MISSILES_PREFIX)
                || isLegacyIndexedKey(key, LEGACY_NBT_CARGO_PREFIX))
                tag.remove(key);
        }
        for (EnumMechaSlotType slot : EnumMechaSlotType.values())
            tag.remove(legacyMechaSlotName(slot));
        for (EnumDriveablePart part : EnumDriveablePart.values())
            DriveablePart.removeLegacyKeys(tag, part);
    }

    public ItemStack copyToStack(ItemStack stack)
    {
        ItemStackData.set(stack, save(ItemStackData.copy(stack)));
        return stack;
    }

    public void load(CompoundTag source)
    {
        boolean hasNestedData = source.contains(NBT_DATA, Tag.TAG_COMPOUND);
        CompoundTag data = hasNestedData ? source.getCompound(NBT_DATA) : source;
        // Never embed an entire legacy item/entity root inside the modern payload.
        // Unknown keys already nested in our own payload are retained for extensions.
        preservedTag = hasNestedData ? data.copy() : new CompoundTag();
        preservedTag.remove(NBT_DATA);
        engineShortName = firstNonBlank(data.getString(NBT_ENGINE), data.getString(LEGACY_NBT_ENGINE), hasNestedData ? source.getString(NBT_ENGINE) : StringUtils.EMPTY,
            hasNestedData ? source.getString(LEGACY_NBT_ENGINE) : StringUtils.EMPTY, engineShortName);
        setHyperdriveFuel(data.getFloat(NBT_HYPERDRIVE_FUEL));
        paintjobID = readPaintjobId(source, data, hasNestedData);
        attachments = VehicleAttachments.read(source);
        mountAttachments();
        // After the attachments, which may hold fuel of their own.
        setFuelInTank(readFuel(data, hasNestedData ? source : null));
        readStockTroops(data);
        readMaterialsPaid(data);

        inventory.replaceAll(ignored -> ItemStack.EMPTY);
        CompoundTag rootInventory = hasNestedData && source.contains(NBT_ITEMS, Tag.TAG_LIST) ? source : null;
        CompoundTag canonicalInventory = data.contains(NBT_ITEMS, Tag.TAG_LIST) ? data : rootInventory;
        if (canonicalInventory != null)
        {
            loadItemList(canonicalInventory.getList(NBT_ITEMS, Tag.TAG_COMPOUND));
            if (canonicalInventory.getInt(NBT_AMMO_LAYOUT) != AMMO_LAYOUT_PASSENGER_FIRST)
                migratePilotFirstAmmoLayout();
        }
        else
        {
            if (hasNestedData)
            {
                loadLegacyInventory(source);
                loadLegacyMechaInventory(source);
            }
            loadLegacyInventory(data);
            loadLegacyMechaInventory(data);
        }

        if (data.contains(NBT_PARTS, Tag.TAG_LIST))
            loadPartList(data.getList(NBT_PARTS, Tag.TAG_COMPOUND));
        else if (hasNestedData && source.contains(NBT_PARTS, Tag.TAG_LIST))
            loadPartList(source.getList(NBT_PARTS, Tag.TAG_COMPOUND));
        else
        {
            if (hasNestedData)
                parts.values().forEach(part -> part.loadLegacy(source));
            parts.values().forEach(part -> part.loadLegacy(data));
        }
        inventoryChanged = false;
        ++inventoryRevision;
    }

    private void readMaterialsPaid(CompoundTag data)
    {
        ListTag paidTags = data.getList(NBT_MATERIALS_PAID, Tag.TAG_COMPOUND);
        List<ItemStack> paid = new ArrayList<>();
        for (int index = 0; index < paidTags.size(); index++)
            paid.add(ItemStackData.parse(registries, paidTags.getCompound(index)));
        setMaterialsPaid(paid);
    }

    private static int readPaintjobId(CompoundTag source, CompoundTag data, boolean hasNestedData)
    {
        if (source.contains(IPaintableItem.NBT_PAINTJOB_ID))
            return source.getInt(IPaintableItem.NBT_PAINTJOB_ID);
        if (data.contains(NBT_PAINT, Tag.TAG_ANY_NUMERIC))
            return data.getInt(NBT_PAINT);
        if (data.contains(LEGACY_NBT_PAINT, Tag.TAG_ANY_NUMERIC))
            return data.getInt(LEGACY_NBT_PAINT);
        return source.getInt(hasNestedData && source.contains(NBT_PAINT, Tag.TAG_ANY_NUMERIC) ? NBT_PAINT : LEGACY_NBT_PAINT);
    }

    private float readFuel(CompoundTag data, @Nullable CompoundTag root)
    {
        if (data.contains(NBT_FUEL, Tag.TAG_ANY_NUMERIC))
            return data.getFloat(NBT_FUEL);
        if (data.contains(LEGACY_NBT_FUEL_IN_TANK, Tag.TAG_ANY_NUMERIC))
            return data.getFloat(LEGACY_NBT_FUEL_IN_TANK);
        if (root != null && root.contains(NBT_FUEL, Tag.TAG_ANY_NUMERIC))
            return root.getFloat(NBT_FUEL);
        return root != null && root.contains(LEGACY_NBT_FUEL_IN_TANK, Tag.TAG_ANY_NUMERIC) ? root.getFloat(LEGACY_NBT_FUEL_IN_TANK) : 0F;
    }

    private void loadItemList(ListTag itemTags)
    {
        for (int i = 0; i < itemTags.size(); i++)
        {
            CompoundTag entry = itemTags.getCompound(i);
            putLoadedStack(entry.getInt("slot"), ItemStackData.parse(registries, entry));
        }
    }

    private void loadPartList(ListTag partTags)
    {
        for (int i = 0; i < partTags.size(); i++)
        {
            CompoundTag entry = partTags.getCompound(i);
            DriveablePart part = parts.get(EnumDriveablePart.getPart(entry.getString("part")));
            if (part != null)
                part.load(entry);
        }
    }

    private void loadLegacyInventory(CompoundTag data)
    {
        loadLegacyRange(data, LEGACY_NBT_AMMO_PREFIX, getAmmoInventoryStart(), numAmmoSlots);
        loadLegacyRange(data, LEGACY_NBT_BOMBS_PREFIX, getBombInventoryStart(), numBombSlots);
        loadLegacyRange(data, LEGACY_NBT_MISSILES_PREFIX, getMissileInventoryStart(), numMissileSlots);
        loadLegacyRange(data, LEGACY_NBT_CARGO_PREFIX, getCargoInventoryStart(), numCargoSlots);
        if (data.contains("Fuel", Tag.TAG_COMPOUND))
            putLoadedStack(getFuelSlot(), ItemStackData.parse(registries, data.getCompound("Fuel")));
    }

    /**
     * Canonical inventories written before the layout marker used pilot guns
     * first. Remap that one historical 2.0 layout while leaving actual 1.7.10
     * {@code Ammo n} data untouched, since it was already passenger-first.
     */
    private void migratePilotFirstAmmoLayout()
    {
        int pilotGuns = driveableType.getPilotGuns().size();
        int passengerGuns = driveableType.getNumPassengerGunners();
        int ammoSlots = pilotGuns + passengerGuns;
        if (pilotGuns <= 0 || passengerGuns <= 0 || ammoSlots > numAmmoSlots)
            return;

        ArrayList<ItemStack> oldOrder = new ArrayList<>(ammoSlots);
        for (int index = 0; index < ammoSlots; index++)
            oldOrder.add(getAmmo(index));
        for (int oldIndex = 0; oldIndex < ammoSlots; oldIndex++)
            inventory.set(remapPilotFirstAmmoIndex(oldIndex, pilotGuns, passengerGuns), oldOrder.get(oldIndex));
    }

    static int remapPilotFirstAmmoIndex(int oldIndex, int pilotGuns, int passengerGuns)
    {
        if (oldIndex < 0 || pilotGuns < 0 || passengerGuns < 0 || oldIndex >= pilotGuns + passengerGuns)
            return -1;
        return oldIndex < pilotGuns ? passengerGuns + oldIndex : oldIndex - pilotGuns;
    }

    private void loadLegacyRange(CompoundTag data, String prefix, int offset, int length)
    {
        for (int i = 0; i < length; i++)
        {
            if (data.contains(prefix + i, Tag.TAG_COMPOUND))
                putLoadedStack(offset + i, ItemStackData.parse(registries, data.getCompound(prefix + i)));
        }
    }

    private void loadLegacyMechaInventory(CompoundTag data)
    {
        for (EnumMechaSlotType slot : EnumMechaSlotType.values())
        {
            String key = legacyMechaSlotName(slot);
            if (data.contains(key, Tag.TAG_COMPOUND))
                putLoadedStack(getMechaInventoryStart() + slot.ordinal(), ItemStackData.parse(registries, data.getCompound(key)));
        }
    }

    private void putLoadedStack(int slot, ItemStack stack)
    {
        if (slot < 0 || slot >= inventory.size())
            return;
        if (stack.isEmpty())
        {
            inventory.set(slot, ItemStack.EMPTY);
            return;
        }
        stack.setCount(Math.min(stack.getCount(), Math.min(getMaxStackSize(), stack.getMaxStackSize())));
        inventory.set(slot, stack);
    }

    private void writeLegacyState(CompoundTag tag)
    {
        tag.putString("Type", getType());
        tag.putString(LEGACY_NBT_ENGINE, engineShortName);
        tag.putInt(LEGACY_NBT_FUEL_IN_TANK, Math.round(fuelInTank));
        tag.putInt(LEGACY_NBT_PAINT, paintjobID);

        writeLegacyRange(tag, LEGACY_NBT_AMMO_PREFIX, getAmmoInventoryStart(), numAmmoSlots);
        writeLegacyRange(tag, LEGACY_NBT_BOMBS_PREFIX, getBombInventoryStart(), numBombSlots);
        writeLegacyRange(tag, LEGACY_NBT_MISSILES_PREFIX, getMissileInventoryStart(), numMissileSlots);
        writeLegacyRange(tag, LEGACY_NBT_CARGO_PREFIX, getCargoInventoryStart(), numCargoSlots);
        writeLegacyStack(tag, "Fuel", getFuelStack());

        for (EnumMechaSlotType slot : EnumMechaSlotType.values())
            writeLegacyStack(tag, legacyMechaSlotName(slot), getMechaAddon(slot));
        parts.values().forEach(part -> part.saveLegacy(tag));
    }

    private void writeLegacyRange(CompoundTag tag, String prefix, int offset, int length)
    {
        for (String key : new ArrayList<>(tag.getAllKeys()))
        {
            if (isLegacyIndexedKey(key, prefix))
                tag.remove(key);
        }
        for (int index = 0; index < length; index++)
            writeLegacyStack(tag, prefix + index, getItem(offset + index));
    }

    private static boolean isLegacyIndexedKey(String key, String prefix)
    {
        if (!key.startsWith(prefix) || key.length() == prefix.length())
            return false;
        for (int index = prefix.length(); index < key.length(); index++)
        {
            if (!Character.isDigit(key.charAt(index)))
                return false;
        }
        return true;
    }

    private void writeLegacyStack(CompoundTag tag, String key, ItemStack stack)
    {
        if (stack == null || stack.isEmpty())
        {
            tag.remove(key);
            return;
        }
        CompoundTag stackTag = new CompoundTag();
        ItemStackData.save(stack, registries, stackTag);
        tag.put(key, stackTag);
    }

    private static String legacyMechaSlotName(EnumMechaSlotType slot)
    {
        String[] words = slot.name().toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder name = new StringBuilder(words[0]);
        for (int i = 1; i < words.length; i++)
            name.append(Character.toUpperCase(words[i].charAt(0))).append(words[i].substring(1));
        return name.toString();
    }

    private static String firstNonBlank(String... values)
    {
        for (String value : values)
        {
            if (StringUtils.isNotBlank(value))
                return value;
        }
        return StringUtils.EMPTY;
    }
}
