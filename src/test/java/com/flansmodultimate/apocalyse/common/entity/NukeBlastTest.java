package com.flansmodultimate.apocalyse.common.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The blast sphere and the white-out inside it share these 1.12.2 curves. */
class NukeBlastTest
{
    @Test
    void aFallingBombHasNoBlast()
    {
        assertEquals(0F, NukeDropEntity.blastRadius(0, 0.5F));
        assertEquals(0F, NukeDropEntity.blastAlpha(0, 0.5F, 100));
    }

    @Test
    void theBlastGrowsTowardsAHundredBlocks()
    {
        assertEquals(25F, NukeDropEntity.blastRadius(5, 0F), 1.0E-4F);
        assertTrue(NukeDropEntity.blastRadius(100, 0F) > 90F && NukeDropEntity.blastRadius(100_000, 0F) <= 100F);
    }

    @Test
    void theBlastFadesFromHalfOpaqueToNothing()
    {
        assertEquals(0.5F, NukeDropEntity.blastAlpha(1, 0F, 1000), 1.0E-4F);
        assertEquals(0.375F, NukeDropEntity.blastAlpha(50, 0F, 100), 1.0E-4F);
        assertEquals(0F, NukeDropEntity.blastAlpha(150, 0F, 100));
    }
}
