package com.flansmodultimate.common.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    @ParameterizedTest
    @CsvSource({"100, 0, 1000, true", "100, 900, 1000, true", "100, 901, 1000, false", "100, 1000, 1000, false", "500, 0, 200, true", "500, 1, 200, false", "0, 0, 1000, false", "100, 0, 0, false"})
    void aHyperdriveTakesOnlyWholeItems(int units, float stored, int size, boolean fits)
    {
        assertEquals(fits, DriveableSupplies.fitsHyperdrive(units, stored, size));
    }
}
