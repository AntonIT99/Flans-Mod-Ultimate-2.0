package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.FluidFuel;
import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.item.PartItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.PartType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/** Fills a placed driveable's tank and weapons from outside its own inventory, for crews and services that supply it. Server thread. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveableSupplies
{
    /** @return whether the driveable burns fuel that somebody can fill up: it has a tank, fuel is needed and its engine is not electric */
    private static boolean takesFuel(Driveable driveable)
    {
        return driveable.getFuelShare().isPresent() && !driveable.isWreck();
    }

    private static boolean electric(Driveable driveable)
    {
        PartType engine = driveable.initializedData().getEngine();
        return engine != null && engine.isUseRFPower();
    }

    /** Fills the tank to the top. @return whether any fuel was added */
    public static boolean refuel(Driveable driveable)
    {
        if (driveable.level().isClientSide || !takesFuel(driveable) || driveable.getFuel() >= driveable.initializedType().getFuelTankSize())
            return false;
        driveable.setFuel(driveable.initializedType().getFuelTankSize());
        return true;
    }

    /** Fills the hyperdrive to the top. @return whether any fuel was added */
    public static boolean fillHyperdrive(Driveable driveable)
    {
        OptionalDouble share = driveable.getHyperdriveShare();
        if (driveable.level().isClientSide || driveable.isWreck() || share.isEmpty() || share.getAsDouble() >= 1D)
            return false;
        driveable.setHyperdriveFuel(driveable.initializedType().getHyperdriveTankSize());
        return true;
    }

    /** @return whether an item is fuel for the hyperdrive of a ship, which is of no use to its engines */
    public static boolean isHyperdriveFuel(ItemStack stack)
    {
        return hyperdriveUnits(stack) > 0;
    }

    /** Puts one item of hyperdrive fuel into the hyperdrive, if there is room for all that is in it. @return whether it went in */
    static boolean fuelHyperdrive(Driveable driveable, ItemStack fuel, boolean consume)
    {
        if (driveable.level().isClientSide || !hyperdriveTakes(driveable, fuel))
            return false;
        driveable.setHyperdriveFuel(driveable.getHyperdriveFuel() + hyperdriveUnits(fuel));
        if (consume)
            fuel.shrink(1);
        return true;
    }

    private static boolean hyperdriveTakes(Driveable driveable, ItemStack fuel)
    {
        int units = hyperdriveUnits(fuel);
        return units > 0 && !driveable.isWreck() && driveable.getHyperdriveShare().isPresent() && fitsHyperdrive(units, driveable.getHyperdriveFuel(), driveable.initializedType().getHyperdriveTankSize());
    }

    /** @return whether a whole item goes in; one that holds more than the hyperdrive does goes into an empty one */
    static boolean fitsHyperdrive(int units, float stored, int size)
    {
        return units > 0 && size > 0 && stored + Math.min(units, size) <= size;
    }

    private static int hyperdriveUnits(ItemStack fuel)
    {
        return fuel.getItem() instanceof PartItem part ? part.getConfigType().getHyperdriveFuel() : 0;
    }

    /** Fills the tank from the first slot of a container with fuel in it, or from its charged items for an electric driveable. */
    public static void refuelFrom(Driveable driveable, Container container)
    {
        driveable.refuelFrom(container);
    }

    /** @return whether an item is a fuel part or a container of liquid fuel */
    public static boolean isFuel(ItemStack stack)
    {
        return capacity(stack) > 0 || FluidFuel.isFuelContainer(stack);
    }

    /** Fills the tank from a fuel part, as far as either reaches, or the hyperdrive from one item of its fuel. @return whether any fuel was added */
    public static boolean refuel(Driveable driveable, ItemStack fuel, boolean consume)
    {
        if (fuelHyperdrive(driveable, fuel, consume))
            return true;
        int transfer = driveable.level().isClientSide ? 0 : transfer(driveable, fuel);
        if (transfer <= 0)
            return false;
        driveable.setFuel(driveable.getFuel() + transfer);
        if (consume)
        {
            fuel.setDamageValue(fuel.getDamageValue() + transfer);
            if (fuel.getDamageValue() >= capacity(fuel))
            {
                fuel.shrink(1);
                // The next can of a stack is a full one.
                fuel.setDamageValue(0);
            }
        }
        return true;
    }

    private static int transfer(Driveable driveable, ItemStack fuel)
    {
        return takesFuel(driveable) && !electric(driveable) ? transfer(capacity(fuel) - fuel.getDamageValue(), driveable.initializedType().getFuelTankSize() - driveable.getFuel()) : 0;
    }

    /** @return the units of fuel a full item of the kind holds, 0 for anything that is no fuel */
    private static int capacity(ItemStack fuel)
    {
        return fuel.getItem() instanceof PartItem part && part.getConfigType().getCategory() == PartType.Category.FUEL ? Math.max(0, part.getConfigType().getFuel()) : 0;
    }

    /** @return the units of fuel that go from a can into a tank with so much room left */
    static int transfer(int stored, float room)
    {
        return room <= 0F ? 0 : Math.min(Math.max(0, stored), Mth.ceil(room));
    }

    /** @return how full the slots are that feed the weapons, or empty for a driveable nothing can be loaded into */
    public static OptionalDouble ammunitionShare(Driveable driveable)
    {
        return driveable.isWreck() ? OptionalDouble.empty() : DriveableAmmoLoader.filledShare(driveable.initializedType(), driveable.initializedData());
    }

    /** Fills every weapon with its default ammunition, leaving other rounds in place. @return whether anything was loaded */
    public static boolean rearm(Driveable driveable)
    {
        if (driveable.level().isClientSide || driveable.isWreck())
            return false;
        return DriveableAmmoLoader.load(driveable.initializedType(), driveable.initializedData(), null).changedSlots() > 0;
    }

    /** Loads one item of ammunition into the first empty slot that feeds a weapon firing it. @return whether it was loaded */
    public static boolean load(Driveable driveable, ItemStack ammunition, boolean consume)
    {
        OptionalInt slot = driveable.level().isClientSide ? OptionalInt.empty() : freeSlot(driveable, ammunition);
        if (slot.isEmpty())
            return false;
        driveable.initializedData().setItem(slot.getAsInt(), ammunition.copyWithCount(1));
        if (consume)
            ammunition.shrink(1);
        return true;
    }

    /** @return the first empty slot that feeds a weapon firing the ammunition */
    private static OptionalInt freeSlot(Driveable driveable, ItemStack ammunition)
    {
        if (driveable.isWreck() || !(ammunition.getItem() instanceof ShootableItem item))
            return OptionalInt.empty();
        DriveableData data = driveable.initializedData();
        return DriveableAmmoLoader.slotsFor(driveable.initializedType(), data, item.getConfigType()).stream().mapToInt(Integer::intValue).filter(slot -> data.getItem(slot).isEmpty()).findFirst();
    }

    /** @return whether the item is fuel there is room for in the tank, or ammunition an empty slot takes */
    public static boolean accepts(Driveable driveable, ItemStack supply)
    {
        return transfer(driveable, supply) > 0 || hyperdriveTakes(driveable, supply) || freeSlot(driveable, supply).isPresent();
    }
}
