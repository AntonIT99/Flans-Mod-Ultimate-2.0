package com.flansmodultimate.common.driveables.weapons;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DriveableFilledShareTest
{
    @Test
    void onlyTheMagazineInUseCountsAsPartEmpty()
    {
        assertEquals(1D, DriveableAmmoLoader.filledShare(4, 4, 1D));
        assertEquals(0.875D, DriveableAmmoLoader.filledShare(4, 4, 0.5D));
        assertEquals(0.25D, DriveableAmmoLoader.filledShare(1, 4, 1D));
        assertEquals(0D, DriveableAmmoLoader.filledShare(1, 1, 0D));
        assertEquals(1D, DriveableAmmoLoader.filledShare(8, 4, 1D));
    }
}
