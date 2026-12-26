package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.parts.PartArmor;
import com.flansmodultimate.api.projectiles.AmmunitionArmor;
import com.wolffsmod.npcs.combat.NpcVehicleArmament.Round;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class NpcVehicleArmamentTest
{
    private static final Round BALL = new Round(new AmmunitionArmor(12D, false, 12D), false);
    private static final Round SOLID = new Round(new AmmunitionArmor(90D, false, 7000D), false);
    private static final Round HEAT = new Round(new AmmunitionArmor(75D, true, 5000D), true);
    private static final Round HIGH_EXPLOSIVE = new Round(new AmmunitionArmor(0D, false, 6000D), true);

    @Test
    void theBestRoundOfAnyWeaponCountsAgainstThePlateItsKindIsStoppedBy()
    {
        NpcVehicleArmament tank = NpcVehicleArmament.read(List.of(List.of(HIGH_EXPLOSIVE, SOLID, HEAT), List.of(BALL)));
        assertEquals(new NpcVehicleArmament(true, false, 90D, 75D), tank);
        assertTrue(tank.antiArmor());
        assertTrue(tank.pierces(Optional.of(new PartArmor(80F, 200F))), "the solid shot gets through");
        assertTrue(tank.pierces(Optional.of(new PartArmor(120F, 70F))), "the shaped charge gets through");
        assertFalse(tank.pierces(Optional.of(new PartArmor(120F, 120F))));
        assertTrue(tank.pierces(Optional.empty()), "an unknown plate is never taken for proof");
    }

    @Test
    void machineGunsAloneHarmOnlyThinPlates()
    {
        NpcVehicleArmament car = NpcVehicleArmament.read(List.of(List.of(BALL)));
        assertFalse(car.antiArmor());
        assertFalse(car.pierces(Optional.of(new PartArmor(30F, 30F))));
        assertTrue(car.pierces(Optional.of(new PartArmor(8F, 8F))));
    }

    @Test
    void weaponsWithoutPenetrationDataAreNeverTakenForHarmless()
    {
        assertTrue(NpcVehicleArmament.read(List.of(List.of(HIGH_EXPLOSIVE), List.of(BALL))).antiArmor());
        assertTrue(NpcVehicleArmament.read(List.of(List.of(new Round(null, false)))).antiArmor());
        assertFalse(NpcVehicleArmament.read(List.of(List.of(), List.of())).armed());
    }
}
