package com.flansmodultimate.common.distant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LargeHullLoaderTest
{
    @Test
    void aPlayerOnTheBowKeepsTheShipLoaded()
    {
        double reach = 400D;
        double view = 160D;
        assertTrue(LargeHullLoader.isWithin(400D, 0D, reach + view));
        assertTrue(LargeHullLoader.isWithin(-390D, 390D, reach + view));
        assertFalse(LargeHullLoader.isWithin(0D, 561D, reach + view));
    }

    @Test
    void theFasterTheShipTheMoreOfItsPathIsLoaded()
    {
        assertEquals(3, LargeHullLoader.chunksAhead(1D));
        assertEquals(18, LargeHullLoader.chunksAhead(6.94D));
        assertEquals(32, LargeHullLoader.chunksAhead(500D));
    }
}
