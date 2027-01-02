package com.wolffsmod.npcs.trade;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TraderStockTest
{
    private static final long MINUTE = TraderStock.TICKS_PER_MINUTE;

    @Test
    void offersAreUnlimitedUntilGivenALimit()
    {
        TraderStock stock = new TraderStock();
        stock.take(0);
        assertTrue(stock.available(0));
        assertEquals(TraderStock.UNLIMITED, stock.left(0));
        assertFalse(stock.limited());
    }

    @Test
    void aLimitedOfferSellsOutAndARestockFillsItUp()
    {
        TraderStock stock = new TraderStock();
        stock.setLimit(3, 2);
        stock.setRestockMinutes(10);
        stock.restock(0L);
        stock.take(3);
        stock.take(3);
        assertFalse(stock.available(3));
        stock.take(3);
        assertEquals(0, stock.left(3), "a sold-out offer stays at 0");

        assertFalse(stock.restock(10 * MINUTE - 1));
        assertEquals(1, stock.minutesToRestock(10 * MINUTE - 1));
        assertTrue(stock.restock(10 * MINUTE));
        assertEquals(2, stock.left(3));
    }

    @Test
    void restocksStayOnScheduleWhenNobodyVisits()
    {
        TraderStock stock = new TraderStock();
        stock.setLimit(0, 1);
        stock.setRestockMinutes(10);
        stock.restock(0L);
        stock.take(0);
        assertTrue(stock.restock(25 * MINUTE));
        assertEquals(5, stock.minutesToRestock(25 * MINUTE), "the next one is due at 30 minutes, not 35");
    }

    @Test
    void aStockThatNeverRestocksStaysSoldOut()
    {
        TraderStock stock = new TraderStock();
        stock.setLimit(0, 1);
        stock.take(0);
        assertFalse(stock.restock(1_000_000L));
        assertEquals(0, stock.left(0));
        assertEquals(TraderStock.UNLIMITED, stock.minutesToRestock(1_000_000L));
    }

    @Test
    void changingALimitFillsTheOfferUpToIt()
    {
        TraderStock stock = new TraderStock();
        stock.setLimit(0, 5);
        stock.take(0);
        stock.setLimit(0, 5);
        assertEquals(4, stock.left(0), "setting the same limit again keeps what was sold");
        stock.setLimit(0, 8);
        assertEquals(8, stock.left(0));
        stock.setLimit(0, 100_000);
        assertEquals(TraderStock.MAX_LIMIT, stock.limit(0));
    }

    @Test
    void savedStockLoadsAsItWas()
    {
        TraderStock stock = new TraderStock();
        stock.setLimit(17, 3);
        stock.take(17);
        stock.setRestockMinutes(60);
        TraderStock loaded = new TraderStock();
        loaded.load(stock.save());
        assertEquals(2, loaded.left(17));
        assertEquals(60, loaded.getRestockMinutes());
        assertEquals(TraderStock.UNLIMITED, loaded.left(0));
    }
}
