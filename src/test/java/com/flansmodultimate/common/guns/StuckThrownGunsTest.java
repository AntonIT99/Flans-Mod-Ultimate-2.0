package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StuckThrownGunsTest
{
    private static final Weapon OWN = new Weapon(900, true);
    private static final Weapon OLD = new Weapon(600, false);
    private static final Weapon MIDDLE = new Weapon(300, false);
    private static final Weapon NEW = new Weapon(1, false);

    @Test
    void oldestUnrecoverableWeaponsGoFirst()
    {
        assertEquals(List.of(OLD), excess(3, NEW, OLD, OWN, MIDDLE));
        assertEquals(List.of(OLD, MIDDLE), excess(2, NEW, OLD, OWN, MIDDLE));
    }

    @Test
    void nothingGoesUpToTheLimitOrWithoutOne()
    {
        assertEquals(List.of(), excess(4, NEW, OLD, OWN, MIDDLE));
        assertEquals(List.of(), excess(0, NEW, OLD, OWN, MIDDLE));
    }

    @Test
    void recoverableWeaponsStayEvenBeyondTheLimit()
    {
        assertEquals(List.of(), excess(1, OWN, OWN, OWN));
        assertEquals(List.of(OLD), excess(1, OWN, OLD, OWN));
    }

    private static List<Weapon> excess(int limit, Weapon... weapons)
    {
        return StuckThrownGuns.excess(List.of(weapons), limit, Weapon::recoverable, Comparator.comparingInt(Weapon::ticksStuck).reversed());
    }

    private record Weapon(int ticksStuck, boolean recoverable)
    {
    }
}
