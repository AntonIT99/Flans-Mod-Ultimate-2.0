package com.flansmodultimate.common.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DriveableSuppliesTest
{
    @Test
    void aCanGivesWhatItHoldsAndTheTankTakesNoMoreThanFits()
    {
        assertEquals(100, DriveableSupplies.transfer(100, 500F));
        assertEquals(31, DriveableSupplies.transfer(100, 30.5F));
        assertEquals(0, DriveableSupplies.transfer(100, 0F));
        assertEquals(0, DriveableSupplies.transfer(100, -5F));
        assertEquals(0, DriveableSupplies.transfer(-3, 50F));
    }
}
