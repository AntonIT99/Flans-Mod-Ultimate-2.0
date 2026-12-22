package com.flansmodultimate.apocalyse.common.world;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ApocalypseSavedDataTest
{
    private static final UUID PLAYER = new UUID(1L, 2L);
    private static final BlockPos DEATH = new BlockPos(100, 70, -40);

    private final ApocalypseSavedData data = new ApocalypseSavedData();

    @Test
    void aDeathInTheApocalypseAnswersForOneRespawnOnly()
    {
        data.recordDeath(PLAYER, DEATH);

        assertEquals(Optional.of(DEATH), data.takeDeathPoint(PLAYER));
        assertEquals(Optional.empty(), data.takeDeathPoint(PLAYER));
    }

    @Test
    void aLaterDeathElsewhereForgetsTheOneInTheApocalypse()
    {
        data.recordDeath(PLAYER, DEATH);
        data.recordDeath(PLAYER, null);

        assertEquals(Optional.empty(), data.takeDeathPoint(PLAYER));
    }

    @Test
    void aPlayerWhoLeavesOnTheDeathScreenStillRespawnsThere()
    {
        data.recordDeath(PLAYER, DEATH);

        assertEquals(Optional.of(DEATH), ApocalypseSavedData.load(data.save(new CompoundTag(), null), null).takeDeathPoint(PLAYER));
    }

    @Test
    void onlyChangesAreWrittenToDisk()
    {
        data.setDirty(false);
        data.recordDeath(PLAYER, null);
        assertFalse(data.isDirty());

        data.recordDeath(PLAYER, DEATH);
        assertTrue(data.isDirty());
    }
}
