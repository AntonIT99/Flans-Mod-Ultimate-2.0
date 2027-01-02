package com.flansmodultimate.common.entity;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.CentralGunControl;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.LegacyDriveableCoordinates;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The driver aims and fires the guns of empty seats, and keeps passengers out of them. */
class CentralGunControlTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void aGunBearsWithinEightDegreesOfTheLookAcrossTheWrap()
    {
        assertTrue(CentralGunControl.bears(176F, 0F, -176F, 0F));
        assertFalse(CentralGunControl.bears(170F, 0F, -176F, 0F));
        assertTrue(CentralGunControl.bears(0F, -8F, 0F, 0F));
        assertFalse(CentralGunControl.bears(0F, -9F, 0F, 0F));
    }

    @Test
    void aGunThatCannotTurnAllTheWaySwingsBackThroughItsArc()
    {
        SeatInfo turret = info(1, -150F, 150F);
        float yaw = 150F;
        for (int tick = 0; tick < 200; tick++)
        {
            float step = Mth.clamp(Mth.wrapDegrees(CentralGunControl.nextYaw(turret, yaw, -145F) - yaw), -2F, 2F);
            yaw = turret.clampYaw(yaw + step);
        }
        assertEquals(-145F, yaw, 1.0E-3F);
        assertEquals(-145F, CentralGunControl.nextYaw(info(1, -180F, 180F), 150F, -145F), 1.0E-3F, "a full traverse takes the short way");
    }

    @Test
    void theTriggerEndsWhenTheDriverLeavesTheControls()
    {
        Player driver = player();
        CentralGunControl control = new CentralGunControl();
        control.setTrigger(driver, true);
        control.tick(driver);
        assertTrue(control.isTriggerHeld(driver));
        assertFalse(control.isTriggerHeld(player()));
        control.setTrigger(player(), false);
        assertTrue(control.isTriggerHeld(driver), "someone else's release does not count");
        control.tick(null);
        assertFalse(control.isTriggerHeld(driver), "it does not fire again when the driver returns");
    }

    @Test
    void gunsFarApartConvergeOnThePointTheDriverLooksAt()
    {
        try (EntityTestWorld world = new EntityTestWorld())
        {
            ServerPlayer driver = mock(ServerPlayer.class);
            when(driver.getUUID()).thenReturn(UUID.randomUUID());
            Vehicle ship = ship(driver);
            doAnswer(call -> Vec3.directionFromRotation(call.getArgument(1, Float.class), call.getArgument(0, Float.class))).when(ship).aimedDirection(anyFloat(), anyFloat());
            Seat driverSeat = seat(world, ship, info(0, -180F, 180F));
            Seat port = seat(world, ship, info(1, -90F, 90F));
            Seat starboard = seat(world, ship, info(2, -90F, 90F));
            when(ship.getDriverSeat()).thenReturn(driverSeat);
            when(ship.getPassengerGunCentre(1)).thenReturn(new Vec3(50D, 0D, 0D));
            when(ship.getPassengerGunCentre(2)).thenReturn(new Vec3(-50D, 0D, 0D));
            Vec3 target = new Vec3(0D, 0D, 100D);
            boolean bears = false;
            for (int tick = 0; tick < 40; tick++)
                bears = port.followAim(driverSeat, target) & starboard.followAim(driverSeat, target);
            assertTrue(bears);
            float inwards = (float) Math.toDegrees(Math.atan2(50D, 100D));
            assertEquals(inwards, port.getAimYaw(), 0.05F);
            assertEquals(-inwards, starboard.getAimYaw(), 0.05F);
        }
    }

    @Test
    void theGunsOfABatteryMeetAtTheRangeButNeverAtASharpAngle()
    {
        Vec3 ahead = new Vec3(0D, 0D, 1D);
        Vec3 gun = new Vec3(10D, 0D, 0D);
        Vec3 shot = Driveable.converge(gun, Vec3.ZERO, ahead, 200D);
        assertEquals(0D, gun.add(shot.scale(200D / shot.z)).x, 1.0E-6D);
        Vec3 close = Driveable.converge(gun, Vec3.ZERO, ahead, 5D);
        assertTrue(close.dot(ahead) > Math.cos(Math.toRadians(15D)));
    }

    @Test
    void anEmptyGunSeatTurnsToTheDriversLookAndFiresOnceItBears()
    {
        try (EntityTestWorld world = new EntityTestWorld())
        {
            ServerPlayer driver = mock(ServerPlayer.class);
            when(driver.getUUID()).thenReturn(UUID.randomUUID());
            Vehicle ship = ship(driver);
            Seat driverSeat = seat(world, ship, info(0, -180F, 180F));
            Seat gunSeat = seat(world, ship, info(1, -90F, 90F));
            when(ship.getDriverSeat()).thenReturn(driverSeat);
            assertTrue(driverSeat.acceptInput(driver, 0, 30F, -10F, 1));

            CentralGunControl control = new CentralGunControl();
            control.setTrigger(driver, true);
            assertFalse(control.operate(ship, gunSeat), "still turning");
            assertEquals(2F, gunSeat.getAimYaw(), 1.0E-3F, "at the seat's own speed");
            for (int tick = 0; tick < 20; tick++)
                control.operate(ship, gunSeat);
            assertEquals(30F, gunSeat.getAimYaw(), 1.0E-3F);
            assertEquals(-10F, gunSeat.getAimPitch(), 1.0E-3F);
            assertTrue(control.operate(ship, gunSeat));
            control.setTrigger(driver, false);
            assertFalse(control.operate(ship, gunSeat));

            control.setTrigger(driver, true);
            driverSeat.acceptInput(driver, 0, 140F, -10F, 2);
            for (int tick = 0; tick < 60; tick++)
                assertFalse(tick > 5 && control.operate(ship, gunSeat), "a gun that cannot reach the look holds fire");
            assertEquals(90F, gunSeat.getAimYaw(), 1.0E-3F);

            LivingEntity npcDriver = mock(LivingEntity.class);
            when(ship.getOperator()).thenReturn(npcDriver);
            assertFalse(control.operate(ship, gunSeat), "only a player's look is followed");
        }
    }

    @Test
    void aSharedGunAnswersToTheDriverWithoutCentralControl()
    {
        try (EntityTestWorld world = new EntityTestWorld())
        {
            ServerPlayer driver = mock(ServerPlayer.class);
            when(driver.getUUID()).thenReturn(UUID.randomUUID());
            Vehicle walker = ship(driver);
            when(walker.hasCentralGunControl()).thenReturn(false);
            SeatInfo shared = info(1, -90F, 90F);
            shared.setSharedGun(true);
            Seat driverSeat = seat(world, walker, info(0, -180F, 180F));
            Seat sharedSeat = seat(world, walker, shared);
            Seat ownSeat = seat(world, walker, info(2, -90F, 90F));
            when(walker.getDriverSeat()).thenReturn(driverSeat);
            assertTrue(driverSeat.acceptInput(driver, 0, 30F, -10F, 1));

            CentralGunControl control = new CentralGunControl();
            assertFalse(control.firesShared(walker, sharedSeat), "nobody holds the trigger");
            control.setTrigger(driver, true);
            assertTrue(control.firesShared(walker, sharedSeat), "it fires wherever its gunner points it");
            assertFalse(control.firesShared(walker, ownSeat));
            for (int tick = 0; tick < 20; tick++)
            {
                control.operate(walker, sharedSeat);
                assertFalse(control.operate(walker, ownSeat));
            }
            assertTrue(control.operate(walker, sharedSeat), "with nobody in the seat it follows the driver's look");
            assertEquals(30F, sharedSeat.getAimYaw(), 1.0E-3F);
            assertEquals(0F, ownSeat.getAimYaw(), 1.0E-3F, "the other guns stay with their gunners");

            when(walker.getOperator()).thenReturn(null);
            assertFalse(control.firesShared(walker, sharedSeat));
        }
    }

    @Test
    void theLockKeepsNewcomersOutOfThePassengerSeats()
    {
        try (EntityTestWorld world = new EntityTestWorld())
        {
            Vehicle ship = ship(null);
            Seat driverSeat = seat(world, ship, info(0, -180F, 180F));
            Seat gunSeat = seat(world, ship, info(1, -90F, 90F));
            when(ship.locksOut(any(), any())).thenCallRealMethod();
            Player newcomer = player();
            Player crew = player();
            when(crew.getVehicle()).thenReturn(driverSeat);
            assertTrue(SeatOccupants.canEnter(gunSeat, newcomer, false));

            when(ship.getFlag(Driveable.FLAG_PASSENGERS_LOCKED)).thenReturn(true);
            assertFalse(SeatOccupants.canEnter(gunSeat, newcomer, false));
            assertTrue(SeatOccupants.canEnter(driverSeat, newcomer, false));
            assertTrue(SeatOccupants.canEnter(gunSeat, crew, false), "whoever is aboard changes seats freely");
            assertFalse(gunSeat.canAddPassenger(mock(LivingEntity.class)), "NPCs stay out too");
        }
    }

    private static SeatInfo info(int id, float minYaw, float maxYaw)
    {
        return new SeatInfo(id, new Vector3f(), EnumDriveablePart.CORE, id == 0, minYaw, maxYaw, -40F, 40F, null, null);
    }

    private static Player player()
    {
        Player player = mock(Player.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        return player;
    }

    /** A vehicle with central gun control that the player controls from afar, so its seats stay empty. */
    private static Vehicle ship(ServerPlayer driver)
    {
        Vehicle ship = mock(Vehicle.class);
        when(ship.getConfigType()).thenReturn(new VehicleType());
        when(ship.hasCentralGunControl()).thenReturn(true);
        when(ship.getOperator()).thenReturn(driver);
        when(ship.isRemotelyPilotedBy(driver)).thenReturn(driver != null);
        when(ship.getSeatWorldPosition(anyInt())).thenReturn(Vec3.ZERO);
        when(ship.getMountedViewAngles(anyFloat(), anyFloat())).thenReturn(new LegacyDriveableCoordinates.ViewAngles(0F, 0F, 0F));
        return ship;
    }

    private static Seat seat(EntityTestWorld world, Vehicle ship, SeatInfo info)
    {
        Seat seat = new Seat(EntityType.MINECART, world.level);
        seat.bind(ship, info.getId(), info);
        return seat;
    }
}
