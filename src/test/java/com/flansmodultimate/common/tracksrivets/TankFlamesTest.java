package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.mojang.serialization.Lifecycle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Flamethrowers of Tracks and Rivets against Flan's driveables. */
class TankFlamesTest
{
    private static final double STEP = 0.025D;

    /** Keeps its flight where the other mod's burning fuel does. */
    private static final class Fuel
    {
        final double[] p = {0D, 1D, 5D};
        final double[] v = {0D, 0D, 28D};
        final Entity who = mock(Entity.class);
    }

    private final Fuel fuel = new Fuel();
    private final ServerLevel level = mock(ServerLevel.class);
    private final Driveable driveable = mock(Vehicle.class);
    private final DriveableHit hit = mock(DriveableHit.class);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        MappedRegistry<DamageType> types = new MappedRegistry<>(Registries.DAMAGE_TYPE, Lifecycle.stable());
        Registry.register(types, ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("tracksrivets", "flame")), new DamageType("flame", 0F));
        types.freeze();
        when(level.registryAccess()).thenReturn(new RegistryAccess.ImmutableRegistryAccess(List.of(types)));
        when(level.clip(any())).thenReturn(BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO));
        when(level.getEntitiesOfClass(eq(Driveable.class), any(), any())).thenReturn(List.of(driveable));
        doReturn(mock(DriveableType.class)).when(driveable).getConfigType();
        when(hit.getHitPosition()).thenReturn(new Vec3(0D, 1D, 4.8D));
        when(hit.getDriveable()).thenReturn(driveable);
        when(driveable.attackFromBullet(any(), any())).thenReturn(List.of(hit));
    }

    @Test
    void fuelSetsTheDriveableItFliesIntoAlight()
    {
        assertTrue(TankFlames.strike(fuel, level, STEP));
        verify(driveable).attackFromBullet(argThat(from -> Math.abs(from.z - 4.25D) < 1.0E-6D), argThat(motion -> Math.abs(motion.z - 0.75D) < 1.0E-6D));
        verify(driveable).hurtByForeignFlame(eq(hit), argThat(source -> source.getMsgId().equals("flame") && source.getEntity() == fuel.who && source.getDirectEntity() == null), eq(4F));
    }

    @Test
    void wallAndOwnCrewAreSpared()
    {
        when(level.clip(any())).thenReturn(new BlockHitResult(new Vec3(0D, 1D, 4.5D), Direction.NORTH, BlockPos.ZERO, false));
        assertFalse(TankFlames.strike(fuel, level, STEP));
        when(level.clip(any())).thenReturn(BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO));
        when(driveable.isAboard(fuel.who)).thenReturn(true);
        assertFalse(TankFlames.strike(fuel, level, STEP));
        verify(driveable, never()).hurtByForeignFlame(any(), any(), anyFloat());
    }

    @Test
    void unknownFuelIsLeftAlone()
    {
        assertFalse(TankFlames.strike(new Object(), level, STEP));
        verifyNoInteractions(level);
    }
}
