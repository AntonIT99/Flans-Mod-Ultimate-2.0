package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.entity.CompanionSavedData.Place;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompanionSavedDataTest
{
    private static final UUID OWNER = new UUID(1L, 2L);
    private static final UUID COMPANION = new UUID(3L, 4L);

    private final CompanionSavedData data = new CompanionSavedData();
    private final Place place = new Place(OWNER, Level.NETHER, new BlockPos(100, 70, -40));

    @BeforeAll
    static void startRegistries() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void remembersWhereACompanionIsOverARestart()
    {
        data.note(COMPANION, place);
        CompanionSavedData loaded = CompanionSavedData.load(data.save(new CompoundTag(), null), null);
        assertEquals(Map.of(COMPANION, place), loaded.of(OWNER));
        assertTrue(loaded.of(COMPANION).isEmpty(), "somebody else's");
    }

    @Test
    void onlyALongerWayIsWrittenToDisk()
    {
        data.note(COMPANION, place);
        data.setDirty(false);
        data.note(COMPANION, new Place(OWNER, Level.NETHER, place.position().east(3)));
        assertFalse(data.isDirty());
        data.note(COMPANION, new Place(OWNER, Level.OVERWORLD, place.position()));
        assertTrue(data.isDirty());
    }

    @Test
    void forgetsOneThatIsGone()
    {
        data.note(COMPANION, place);
        data.forget(COMPANION);
        assertTrue(data.of(OWNER).isEmpty());
    }
}
