package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.types.VehicleType;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TurretTossTest
{
    private static final WreckLoad FULL = new WreckLoad(1F, 1F);

    private static VehicleType tank(float chance)
    {
        VehicleType type = mock(VehicleType.class);
        when(type.isTank()).thenReturn(true);
        when(type.isCookOff()).thenReturn(true);
        when(type.getTurretTossChance()).thenReturn(chance);
        return type;
    }

    private static DriveablePart part(EnumDriveablePart type)
    {
        return new DriveablePart(type, new CollisionBox(10F, 0F, 0F, 0F, 1F, 1F, 1F));
    }

    @Test
    void aTankLosesItsTurretOnceShortlyAfterItsDeath()
    {
        VehicleType type = tank(1F);
        TurretToss toss = TurretToss.of(type, FULL, new UUID(1L, 2L));
        assertTrue(toss.throwsTurret());
        List<DriveablePart> standing = List.of(part(EnumDriveablePart.CORE), part(EnumDriveablePart.TURRET), part(EnumDriveablePart.LEFT_TRACK));
        List<Integer> ages = new ArrayList<>();
        for (int age = 0; age <= TurretToss.LAST_TICK; age++)
        {
            Set<EnumDriveablePart> lost = toss.partsLost(type, age, standing);
            if (!lost.isEmpty())
            {
                ages.add(age);
                assertEquals(Set.of(EnumDriveablePart.TURRET), lost);
            }
        }
        assertEquals(1, ages.size());
        assertTrue(ages.get(0) > TurretToss.TANK_TICK);
        assertTrue(toss.partsLost(type, ages.get(0), List.of(part(EnumDriveablePart.CORE))).isEmpty());
    }

    @Test
    void nothingIsThrownWithoutAmmunitionOrWhenThePackForbidsIt()
    {
        for (long seed = 0; seed < 50; seed++)
        {
            assertFalse(TurretToss.of(tank(1F), new WreckLoad(0F, 1F), new UUID(0L, seed)).throwsTurret());
            assertFalse(TurretToss.of(tank(0F), FULL, new UUID(0L, seed)).throwsTurret());
        }
    }

    @Test
    void bothSidesDecideAlikeForTheSameMachine()
    {
        UUID identity = new UUID(123L, 456L);
        assertEquals(TurretToss.of(tank(0.5F), FULL, identity), TurretToss.of(tank(0.5F), FULL, identity));
        assertEquals(0.35F, TurretToss.chance(-1F, FULL), 1.0E-6F);
        assertEquals(0.4F, TurretToss.chance(1F, new WreckLoad(0.1F, 1F)), 1.0E-6F);
    }
}
