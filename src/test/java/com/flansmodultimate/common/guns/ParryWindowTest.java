package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParryWindowTest
{
    @Test
    void aGuardParriesOnlyRightAfterBeingRaised()
    {
        ParryWindow window = ParryWindow.raise(null, 100L, 6);

        assertNotNull(window);
        assertTrue(window.isOpen(100L));
        assertTrue(window.isOpen(105L));
        assertFalse(window.isOpen(106L));
    }

    @Test
    void tappingTheKeyDoesNotKeepTheWindowOpen()
    {
        ParryWindow first = ParryWindow.raise(null, 100L, 6);
        long recovered = 106L + ParryWindow.RECOVERY_TICKS;

        assertSame(first, ParryWindow.raise(first, 103L, 6));
        assertSame(first, ParryWindow.raise(first, recovered - 1L, 6));

        ParryWindow second = ParryWindow.raise(first, recovered, 6);
        assertNotNull(second);
        assertTrue(second.isOpen(recovered));
    }

    @Test
    void aWeaponWithoutParryTimeOpensNoWindow()
    {
        assertNull(ParryWindow.raise(null, 100L, 0));
    }
}
