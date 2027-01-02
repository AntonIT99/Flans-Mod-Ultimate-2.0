package com.flansmodultimate.common.item;

import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Aircraft that hover are placed where there is nothing to stand on, and hover from the start. */
class DriveableAirPlacementTest
{
    private BlockGetter level;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void emptyWorld()
    {
        level = mock(BlockGetter.class);
        when(level.getMinBuildHeight()).thenReturn(-64);
        when(level.getFluidState(any())).thenReturn(Fluids.EMPTY.defaultFluidState());
    }

    @Test
    void theVoidBelowTheWorldWillDoUntilItTakesEntitiesAway()
    {
        assertTrue(DriveableItem.isOpenAir(level, new Vec3(0D, 200D, 0D), 0D));
        assertTrue(DriveableItem.isOpenAir(level, new Vec3(0D, -128D, 0D), 0D));
        assertFalse(DriveableItem.isOpenAir(level, new Vec3(0D, -129D, 0D), 0D));
        assertTrue(DriveableItem.isOpenAir(level, new Vec3(0D, -129D, 0D), 2D), "counts where the ship itself is");
    }

    @Test
    void waterIsNoOpenAir()
    {
        when(level.getFluidState(any())).thenReturn(Fluids.WATER.defaultFluidState());
        assertFalse(DriveableItem.isOpenAir(level, new Vec3(0D, 50D, 0D), 0D));
    }

    @Test
    void anAircraftIsOnlyPlacedInTheAirIfItHoversThere()
    {
        PlaneItem item = mock(PlaneItem.class, CALLS_REAL_METHODS);
        Plane plane = mock(Plane.class);
        doAnswer(call -> when(plane.isHovering()).thenReturn(true)).when(plane).startHover();
        assertTrue(item.holdInAir(plane));

        Plane wreck = mock(Plane.class);
        assertFalse(item.holdInAir(wreck));
        verify(wreck).startHover();
    }
}
