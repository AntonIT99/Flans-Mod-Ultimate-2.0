package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.DriveableUse;
import com.flansmodultimate.common.driveables.DriveableCargo;
import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.weapons.CargoAmmoLoader;
import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.DriveableType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import java.util.List;

/**
 * A standing supply vehicle ({@code SupplyRange}) hands ammunition and fuel from its cargo to the vehicles, guns and aircraft that stand
 * around it. Nothing is made from nothing. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class FieldSupply
{
    /** Ticks between two handovers, each of one slot of ammunition and one can of fuel. */
    static final int INTERVAL = 40;
    /** Fastest either side may move, in blocks per tick. */
    private static final double MAX_SPEED = 0.05D;

    static void tick(Driveable supplier)
    {
        DriveableType type = supplier.getConfigType();
        DriveableData data = supplier.getDriveableData();
        if (type == null || data == null || type.getSupplyRange() <= 0F || supplier.tickCount % INTERVAL != 0 || !stands(supplier))
            return;
        DriveableCargo cargo = new DriveableCargo(data);
        if (cargo.isEmpty())
            return;
        int supplied = 0;
        for (Driveable other : supplier.level().getEntitiesOfClass(Driveable.class, supplier.getBoundingBox().inflate(type.getSupplyRange()),
            other -> other != supplier && stands(other) && maySupply(supplier, other)))
        {
            if (!supply(other, cargo))
                continue;
            ++supplied;
            supplier.level().playSound(null, other.getX(), other.getY(), other.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.NEUTRAL, 0.6F, 0.8F);
            tell(other.getControllingEntity(), Component.translatable("message.flansmodultimate.supply.received", supplier.getDisplayName()));
        }
        if (supplied > 0)
            tell(supplier.getControllingEntity(), Component.translatable("message.flansmodultimate.supply.given", supplied));
    }

    private static boolean stands(Driveable driveable)
    {
        return driveable.isAlive() && !driveable.isWreck() && !driveable.isHeld() && !driveable.isCarried() && driveable.getDriveableData() != null && driveable.isStoppedForRepair()
            && driveable.getDeltaMovement().horizontalDistance() <= MAX_SPEED && (driveable.isSupportedByGround() || driveable.isInWater());
    }

    /** One of the two needs a driver who may use the other: nobody empties a locked truck, and an abandoned tank takes nothing by itself. */
    private static boolean maySupply(Driveable supplier, Driveable other)
    {
        return supplier.getControllingEntity() instanceof Player driver && other.canPlayerUseWithoutBinding(driver, DriveableUse.RIDE)
            || other.getControllingEntity() instanceof Player crew && supplier.canPlayerUseWithoutBinding(crew, DriveableUse.RIDE);
    }

    private static boolean supply(Driveable other, DriveableCargo cargo)
    {
        DriveableData data = other.initializedData();
        boolean armed = CargoAmmoLoader.loadSlot(data, cargo, round -> slotsFor(other, data, round));
        float fuel = other.getFuel();
        float hyperdriveFuel = other.getHyperdriveFuel();
        DriveableSupplies.refuelFrom(other, cargo);
        return armed || other.getFuel() > fuel || other.getHyperdriveFuel() > hyperdriveFuel;
    }

    private static List<Integer> slotsFor(Driveable driveable, DriveableData data, Item round)
    {
        return round instanceof ShootableItem item ? DriveableAmmoLoader.slotsFor(driveable.initializedType(), data, item.getConfigType()) : List.of();
    }

    private static void tell(@Nullable Entity driver, Component message)
    {
        if (driver instanceof Player player)
            player.displayClientMessage(message, true);
    }
}
