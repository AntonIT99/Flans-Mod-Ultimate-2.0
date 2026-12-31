package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Where homing rounds steer on their target. */
class MissileAimHeightTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void vehiclesOfOtherModsAreStruckInTheMiddleInsteadOfAtTheGround()
    {
        assertEquals(65D, MissileFlightProfile.aimHeight(target(Entity.class)));
        assertEquals(64D, MissileFlightProfile.aimHeight(target(LivingEntity.class)));
        assertEquals(64D, MissileFlightProfile.aimHeight(target(Driveable.class)));
    }

    private static <T extends Entity> T target(Class<T> type)
    {
        T target = mock(type);
        when(target.getY()).thenReturn(64D);
        when(target.getBoundingBox()).thenReturn(new AABB(-1D, 64D, -1D, 1D, 66D, 1D));
        return target;
    }
}
