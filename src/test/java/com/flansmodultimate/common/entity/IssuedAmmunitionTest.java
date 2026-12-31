package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.weapons.PilotGun;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.driveables.weapons.SparedAmmunition;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.util.ModUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Whoever is issued ammunition fires an empty weapon with its default round, which never enters the driveable. */
class IssuedAmmunitionTest
{
    /** Rules stay registered for the whole test run, so this one names a single mob. */
    private static LivingEntity supplied;

    private EntityTestWorld world;
    private MockedStatic<ModUtils> items;
    private final LivingEntity driver = mock(LivingEntity.class);
    private final DriveableData data = mock(DriveableData.class);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        SparedAmmunition.registerIssue(user -> user == supplied);
    }

    @BeforeEach
    void open()
    {
        world = new EntityTestWorld();
        items = mockStatic(ModUtils.class, CALLS_REAL_METHODS);
        when(data.getAmmo(anyInt())).thenReturn(ItemStack.EMPTY);
        when(data.getMissile(anyInt())).thenReturn(ItemStack.EMPTY);
        when(data.getItem(anyInt())).thenReturn(ItemStack.EMPTY);
    }

    @AfterEach
    void close()
    {
        supplied = null;
        items.close();
        world.close();
    }

    @Test
    void theRuleSparesWhatIsLoadedToo()
    {
        assertFalse(SparedAmmunition.issues(driver));
        assertFalse(SparedAmmunition.spares(driver));
        supplied = driver;
        assertTrue(SparedAmmunition.issues(driver));
        assertTrue(SparedAmmunition.spares(driver));
        assertFalse(SparedAmmunition.issues(null));
    }

    @Test
    void anEmptyCannonIsLoadedWithItsDefaultShellOnlyForWhoeverIsIssuedOne()
    {
        BulletType shell = mock(BulletType.class);
        when(shell.getWeaponType()).thenReturn(EnumWeaponType.SHELL);
        ItemStack issued = stackOf(shell);
        ShootPoint point = mock(ShootPoint.class);
        DriveableType type = mock(DriveableType.class);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.SHELL);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.NONE);
        when(type.shootPoints(false)).thenReturn(List.of(point));
        when(type.getAmmoTypes()).thenReturn(List.of(shell));
        when(type.isValidAmmo(shell)).thenReturn(true);
        when(type.reloadTime(eq(false), anyInt())).thenReturn(80F);
        when(data.getNumMissileSlots()).thenReturn(1);
        Vehicle vehicle = vehicle(type);
        Seat seat = driverSeat(vehicle);

        vehicle.tickOrdnanceLoading(false);
        assertNull(vehicle.selectAmmo(point, EnumWeaponType.SHELL, false));
        assertTrue(vehicle.isOutOfAmmunition(seat));

        supplied = driver;
        vehicle.tickOrdnanceLoading(false);
        assertSame(issued, vehicle.selectAmmo(point, EnumWeaponType.SHELL, false).stack());
        assertFalse(vehicle.isOutOfAmmunition(seat));
        assertTrue(vehicle.primaryShootDelay >= 80F, "loading the default shell takes the reload any shell takes");

        // A shell really aboard is fired first.
        ItemStack loaded = stackOf(shell);
        when(data.getMissile(0)).thenReturn(loaded);
        vehicle.tickOrdnanceLoading(false);
        assertSame(loaded, vehicle.selectAmmo(point, EnumWeaponType.SHELL, false).stack());

        // Nothing is left for whoever takes the controls next.
        when(data.getMissile(0)).thenReturn(ItemStack.EMPTY);
        supplied = null;
        vehicle.tickOrdnanceLoading(false);
        assertNull(vehicle.selectAmmo(point, EnumWeaponType.SHELL, false));
        verify(data, never()).setMissile(anyInt(), any());
    }

    @Test
    void anEmptyMountedGunFiresItsDefaultRoundOnlyForWhoeverIsIssuedOne()
    {
        BulletType round = mock(BulletType.class);
        ItemStack issued = stackOf(round);
        GunType gun = mock(GunType.class);
        when(gun.getAmmoTypes()).thenReturn(List.of(round));
        when(gun.getDefaultAmmo()).thenReturn(Optional.of(round));
        PilotGun mounted = mock(PilotGun.class);
        when(mounted.getType()).thenReturn(gun);
        ShootPoint point = mock(ShootPoint.class);
        when(point.getRootPos()).thenReturn(mounted);
        DriveableType type = mock(DriveableType.class);
        when(type.weaponType(false)).thenReturn(EnumWeaponType.GUN);
        when(type.weaponType(true)).thenReturn(EnumWeaponType.NONE);
        when(type.shootPoints(false)).thenReturn(List.of(point));
        when(type.getPilotGuns()).thenReturn(List.of(mounted));
        when(data.getNumAmmoSlots()).thenReturn(1);
        Vehicle vehicle = vehicle(type);
        Seat seat = driverSeat(vehicle);

        assertNull(vehicle.selectAmmo(point, EnumWeaponType.GUN, false));
        assertTrue(vehicle.isOutOfAmmunition(seat));
        supplied = driver;
        assertSame(issued, vehicle.selectAmmo(point, EnumWeaponType.GUN, false).stack());
        assertTrue(vehicle.issuedAmmunition.contains(issued));
        assertFalse(vehicle.isOutOfAmmunition(seat));
        verify(data, never()).setAmmo(anyInt(), any());
    }

    @Test
    void anUnarmedDriveableIsNeverOutOfAmmunition()
    {
        DriveableType type = mock(DriveableType.class);
        when(type.weaponType(anyBoolean())).thenReturn(EnumWeaponType.NONE);
        when(type.shootPoints(anyBoolean())).thenReturn(List.of());
        Vehicle vehicle = vehicle(type);
        assertFalse(vehicle.isOutOfAmmunition(driverSeat(vehicle)));
        Seat passenger = mock(Seat.class);
        doReturn(false).when(vehicle).isMovementController(passenger);
        assertFalse(vehicle.isOutOfAmmunition(passenger));
    }

    @Test
    void aMechaIsOutOnceItsHandGunHasNoRoundAndItsCargoHoldsNone()
    {
        BulletType round = mock(BulletType.class);
        stackOf(round);
        GunType gun = mock(GunType.class);
        when(gun.getAmmoTypes()).thenReturn(List.of(round));
        when(gun.getDefaultAmmo()).thenReturn(Optional.of(round));
        GunItem item = mock(GunItem.class);
        when(item.getConfigType()).thenReturn(gun);
        ItemStack gunStack = mock(ItemStack.class);
        when(gunStack.getItem()).thenReturn(item);
        when(data.getMechaAddon(any())).thenReturn(ItemStack.EMPTY);
        when(data.getMechaAddon(EnumMechaSlotType.LEFT_TOOL)).thenReturn(gunStack);
        MechaType type = mock(MechaType.class);
        Mecha mecha = spy(new Mecha(EntityType.ARMOR_STAND, world.level));
        mecha.configType = type;
        mecha.driveableData = data;
        doReturn(driver).when(mecha).getOperator();
        doReturn(true).when(mecha).isPartIntact(any());
        Seat seat = driverSeat(mecha);
        assertTrue(mecha.isOutOfAmmunition(seat));
        supplied = driver;
        assertFalse(mecha.isOutOfAmmunition(seat));
    }

    private Vehicle vehicle(DriveableType type)
    {
        Vehicle vehicle = spy(new Vehicle(EntityType.ARMOR_STAND, world.level));
        vehicle.configType = type;
        vehicle.driveableData = data;
        doReturn(driver).when(vehicle).getOperator();
        return vehicle;
    }

    private static Seat driverSeat(Driveable driveable)
    {
        Seat seat = mock(Seat.class);
        doReturn(true).when(driveable).isMovementController(seat);
        return seat;
    }

    /** The item of a round, which is also what the item registry gives for its type. */
    private ItemStack stackOf(BulletType round)
    {
        ShootableItem item = mock(ShootableItem.class);
        when(item.getConfigType()).thenReturn(round);
        ItemStack stack = mock(ItemStack.class);
        when(stack.getItem()).thenReturn(item);
        when(stack.getCount()).thenReturn(1);
        items.when(() -> ModUtils.getItemStack(round, 1)).thenReturn(Optional.of(stack));
        return stack;
    }
}
