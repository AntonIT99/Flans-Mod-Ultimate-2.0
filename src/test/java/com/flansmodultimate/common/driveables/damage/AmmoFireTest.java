package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import static org.junit.jupiter.api.Assertions.*;

class AmmoFireTest
{
    private static AmmoFire lit(int warning)
    {
        AmmoFire fire = new AmmoFire();
        fire.light(EnumDriveablePart.TURRET, warning);
        return fire;
    }

    private static int ticksUntilTheCrewReacts(int warning)
    {
        AmmoFire fire = lit(warning);
        for (int ticks = 0; ticks <= warning; ticks++)
        {
            if (fire.crewReacts())
                return ticks;
            fire.tick();
        }
        return -1;
    }

    @Test
    void aFireSmouldersForItsWarningAndThenBurns()
    {
        AmmoFire fire = lit(21);
        assertEquals(2, fire.secondsLeft());
        assertNull(fire.burning());
        fire.tick();
        assertEquals(1, fire.secondsLeft());
        for (int tick = 0; tick < 20; tick++)
            fire.tick();
        assertFalse(fire.smoulders());
        assertEquals(EnumDriveablePart.TURRET, fire.burning());
        assertFalse(fire.extinguish(5));
    }

    @Test
    void withoutAWarningItBurnsAtOnceAndASecondHitChangesNothing()
    {
        AmmoFire fire = lit(0);
        fire.light(EnumDriveablePart.CORE, 100);
        assertEquals(EnumDriveablePart.TURRET, fire.burning());
        assertEquals(0, fire.secondsLeft());
    }

    @Test
    void extinguishersRunOutUntilTheVehicleIsRepaired()
    {
        AmmoFire fire = lit(100);
        assertTrue(fire.extinguish(1));
        assertNull(fire.getPart());
        fire.light(EnumDriveablePart.CORE, 100);
        assertFalse(fire.extinguish(1));
        assertTrue(fire.smoulders());
        fire.restore();
        assertNull(fire.getPart());
        assertEquals(1, fire.extinguishersLeft(1));
    }

    @Test
    void aCrewOfNpcsTakesTwoSecondsOrHalfAShortWarning()
    {
        assertEquals(AmmoFire.CREW_REACTION_TICKS, ticksUntilTheCrewReacts(100));
        assertEquals(10, ticksUntilTheCrewReacts(20));
    }

    @Test
    void savingKeepsTheWarningAndAnOlderSaveBurns()
    {
        AmmoFire fire = lit(100);
        fire.extinguish(2);
        fire.light(EnumDriveablePart.CORE, 60);
        CompoundTag tag = new CompoundTag();
        fire.save(tag);
        AmmoFire loaded = new AmmoFire();
        loaded.load(tag);
        assertEquals(EnumDriveablePart.CORE, loaded.getPart());
        assertEquals(3, loaded.secondsLeft());
        assertEquals(1, loaded.extinguishersLeft(2));
        CompoundTag old = new CompoundTag();
        old.putString("ammo_fire", EnumDriveablePart.TURRET.getShortName());
        loaded.load(old);
        assertEquals(EnumDriveablePart.TURRET, loaded.burning());
    }
}
