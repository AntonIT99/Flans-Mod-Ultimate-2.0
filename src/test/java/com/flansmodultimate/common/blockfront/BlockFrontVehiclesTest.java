package com.flansmodultimate.common.blockfront;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** How Flan's weapons reach a vehicle of BlockFront. */
class BlockFrontVehiclesTest
{
    private static final Vec3 FROM = new Vec3(0D, 1D, 0D);
    private static final Vec3 TO = new Vec3(0D, 1D, 20D);

    private final BlockFrontHooks hooks = mock(BlockFrontHooks.class);
    private final Entity vehicle = mock(Entity.class);
    private MockedStatic<BlockFrontHooks> statics;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        statics = mockStatic(BlockFrontHooks.class);
        statics.when(BlockFrontHooks::get).thenReturn(Optional.of(hooks));
        ServerLevel level = mock(ServerLevel.class);
        when(vehicle.level()).thenReturn(level);
        when(vehicle.getBoundingBox()).thenReturn(new AABB(-2D, 0D, 5D, 2D, 3D, 9D));
    }

    @AfterEach
    void tearDown()
    {
        statics.close();
    }

    @Test
    void onlyPlayersAreNamedAsTheAttacker()
    {
        Player player = mock(Player.class);
        assertTrue(BlockFrontVehicles.hurt(vehicle, player, 25F));
        verify(hooks).damage(vehicle, player, 25F);
        assertTrue(BlockFrontVehicles.hurt(vehicle, mock(Zombie.class), 5F));
        verify(hooks).damage(vehicle, null, 5F);
    }

    @Test
    void uselessAmountsNeverReachTheVehicle()
    {
        assertFalse(BlockFrontVehicles.hurt(vehicle, null, 0F));
        assertFalse(BlockFrontVehicles.hurt(vehicle, null, Float.NaN));
        assertFalse(BlockFrontVehicles.hurt(vehicle, null, Float.POSITIVE_INFINITY));
        verify(hooks, never()).damage(any(), any(), anyFloat());
    }

    @Test
    void thePreciseShapeIsPreferredToTheBoundingBox()
    {
        assertEquals(new Vec3(0D, 1D, 5D), BlockFrontVehicles.trace(vehicle, FROM, TO).orElseThrow());
        when(hooks.hasShape()).thenReturn(true);
        assertTrue(BlockFrontVehicles.trace(vehicle, FROM, TO).isEmpty(), "a round may pass over the hull within the box");
        when(hooks.trace(vehicle, FROM, TO)).thenReturn(new Vec3(0D, 1D, 6D));
        assertEquals(6D, BlockFrontVehicles.trace(vehicle, FROM, TO).orElseThrow().z);
    }

    @Test
    void aFailingHookIsSwitchedOff()
    {
        BlockFrontHooks.HookException failure = mock(BlockFrontHooks.HookException.class);
        when(hooks.maxHealth(vehicle)).thenThrow(failure);
        assertEquals(0F, BlockFrontVehicles.maxHealth(vehicle));
        statics.verify(() -> BlockFrontHooks.disable(failure));
    }
}
