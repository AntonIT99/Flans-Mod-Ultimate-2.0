package com.flansmodultimate.common.types;

import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.driveables.TroopHold;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac troop transport and evil machine keys, through the real parser, as Tyrants and Plebeians authors them. */
class LabjacTroopTypesTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "test"));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    private static VehicleType read(String... lines)
    {
        VehicleType type = new VehicleType();
        type.read(new TypeFile("testVehicle", EnumType.VEHICLE, PACK, List.of(lines)));
        return type;
    }

    @Test
    void aTransportAppendsItsHoldAfterTheAuthoredSeats()
    {
        VehicleType type = read("Driver 0 16 0", "Passengers 2", "Passenger 1 0 16 8 core", "Passenger 2 0 16 -8 core", "mobileInfantry true", "troopType americaWW2",
            "troopCapacity 3", "DeploymentPoint -48 0 0");
        assertEquals(3, type.getTroopCapacity());
        assertEquals("americaWW2", type.getTroopType());
        assertEquals(2, type.getNumPassengers(), "the hold seats are not authored passengers");
        assertEquals(3, type.getFirstTroopHoldSeat());
        assertEquals(6, type.getSeats().size());
        assertFalse(type.isTroopHoldSeat(2));
        for (int index = 3; index < 6; index++)
        {
            SeatInfo hold = type.getSeat(index);
            assertTrue(hold.isTroopHold());
            assertTrue(hold.isInvisiblePassenger(), "troops ride hidden");
            assertTrue(hold.isInvincible(), "and shielded");
            assertNull(hold.getGunType());
            assertEquals(-3F, hold.getPosition().x, 1.0E-6F, "at the deployment point, in blocks");
        }
    }

    @Test
    void aVehicleWithoutTroopsHasNoHoldAndItsCapacityIsCapped()
    {
        VehicleType plain = read("Driver 0 0 0");
        assertEquals(0, plain.getTroopCapacity());
        assertEquals(1, plain.getSeats().size());
        assertEquals(TroopHold.MAX_CAPACITY, read("Driver 0 0 0", "troopCapacity 500").getTroopCapacity());
    }

    @Test
    void theHoldHasRoomBesideTheStockAndTheRiders()
    {
        assertEquals(3, TroopHold.freeRoom(10, 6, 1));
        assertEquals(0, TroopHold.freeRoom(4, 4, 0), "a full stock leaves no seat free");
        assertEquals(0, TroopHold.freeRoom(4, 2, 3));
    }

    @Test
    void evilMachinesReadTheirRangeAndDropAllowance()
    {
        VehicleType evil = read("Driver 0 0 0", "evilGolem true", "evilRange 256", "evilGravity 2");
        assertTrue(evil.isEvilGolem());
        assertTrue(evil.isEvil(), "the API reads the same flag");
        assertEquals(256, evil.getEvilRange());
        assertEquals(2, evil.getEvilGravity());
        VehicleType plain = read("Driver 0 0 0");
        assertFalse(plain.isEvil());
        assertEquals(TroopHold.DEFAULT_EVIL_RANGE, plain.getEvilRange());
    }
}
