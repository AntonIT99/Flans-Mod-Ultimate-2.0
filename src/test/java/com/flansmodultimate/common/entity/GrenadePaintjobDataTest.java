package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.types.GrenadeType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

/** A grenade lying in the world keeps its paintjob over a restart. */
class GrenadePaintjobDataTest
{
    private static final String NAME = "painttestgrenade";

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void thePaintjobIsSavedWithTheGrenade()
    {
        try (EntityTestWorld world = new EntityTestWorld(); MockedStatic<InfoType> types = mockStatic(InfoType.class))
        {
            types.when(() -> InfoType.getInfoType(anyString())).thenReturn(new GrenadeType());
            assertEquals(3, reloaded(world, 3).getPaintjobId());
            assertEquals(0, reloaded(world, 0).getPaintjobId());
        }
    }

    private static Grenade reloaded(EntityTestWorld world, int paintjobId)
    {
        Grenade grenade = new Grenade(EntityType.SNOWBALL, world.level);
        grenade.shortname = NAME;
        grenade.setPaintjobId(paintjobId);
        CompoundTag tag = new CompoundTag();
        grenade.addAdditionalSaveData(tag);

        Grenade loaded = new Grenade(EntityType.SNOWBALL, world.level);
        loaded.readAdditionalSaveData(tag);
        assertFalse(loaded.isRemoved());
        return loaded;
    }
}
