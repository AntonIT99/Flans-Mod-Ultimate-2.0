package com.wolffsmod.npcs.combat;

import com.wolffsmod.npcs.combat.AttackWarnings.Mode;
import com.wolffsmod.npcs.drivers.WeaponAim;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class AttackWarningsTest
{
    @Test
    void eachModeAnnouncesItsRounds()
    {
        assertFalse(AttackWarnings.announces(Mode.OFF, true));
        assertTrue(AttackWarnings.announces(Mode.GRENADES, true));
        assertFalse(AttackWarnings.announces(Mode.GRENADES, false));
        assertTrue(AttackWarnings.announces(Mode.ALL, false));
    }

    @Test
    void onlyABlastThatLandsLateEnoughIsWorthAMarking()
    {
        WeaponAim.Fall slow = new WeaponAim.Fall(Vec3.ZERO, AttackWarnings.MIN_TICKS + 5D, true);
        assertTrue(AttackWarnings.worthWarning(4D, slow));
        assertFalse(AttackWarnings.worthWarning(AttackWarnings.MIN_REACH / 2D, slow), "too small a blast");
        assertFalse(AttackWarnings.worthWarning(4D, new WeaponAim.Fall(Vec3.ZERO, AttackWarnings.MIN_TICKS - 1D, true)), "no time to react");
        assertFalse(AttackWarnings.worthWarning(4D, new WeaponAim.Fall(Vec3.ZERO, 400D, false)), "never lands");
    }

    @Test
    void aFallAlongAnArcLandsWhereTheTraceMeetsTheGround()
    {
        // A shell lobbed at 1 block a tick, both ways, onto flat ground at height 0.
        WeaponAim.Fall fall = WeaponAim.fall(new Vec3(0D, 1D, 0D), new Vec3(1D, 1D, 0D), 0.05D, 1D, 0D);
        assertTrue(fall.landed());
        assertTrue(fall.ticks() >= AttackWarnings.MIN_TICKS);
        assertEquals(0D, fall.impact().y, 1.0E-9D);
        assertTrue(fall.impact().x > 30D);
    }
}
