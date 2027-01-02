package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.mojang.serialization.Lifecycle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Shells of Tracks and Rivets on their way to one of Flan's driveables. */
class TankShellHitsTest
{
    private static final double STEP = 0.0125D;
    private static final Vec3 VELOCITY = new Vec3(0D, 0D, 800D);
    private static final Vec3 IMPACT = new Vec3(0D, 0D, 5D);

    private final TracksRivetsHooks hooks = mock(TracksRivetsHooks.class);
    private final ServerLevel level = mock(ServerLevel.class);
    private final Entity shell = mock(Entity.class);
    private final Entity shooter = mock(Entity.class);
    private final Driveable driveable = mock(Vehicle.class);
    private final DriveableHit hit = mock(DriveableHit.class);
    private MockedStatic<TracksRivetsHooks> statics;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        statics = mockStatic(TracksRivetsHooks.class);
        statics.when(() -> TracksRivetsHooks.of(any())).thenReturn(hooks);
        statics.when(() -> TracksRivetsHooks.kind(any())).thenReturn(TracksRivetsHooks.Kind.OTHER);
        statics.when(() -> TracksRivetsHooks.kind(shell)).thenReturn(TracksRivetsHooks.Kind.SHELL);
        MappedRegistry<DamageType> types = new MappedRegistry<>(Registries.DAMAGE_TYPE, Lifecycle.stable());
        for (String name : List.of("bullet", "shell"))
            Registry.register(types, ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("tracksrivets", name)), new DamageType(name, 0F));
        types.freeze();
        when(level.registryAccess()).thenReturn(new RegistryAccess.ImmutableRegistryAccess(List.of(types)));
        when(level.getFluidState(any())).thenReturn(Fluids.EMPTY.defaultFluidState());
        when(level.clip(any())).thenReturn(BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO));
        when(level.getEntitiesOfClass(eq(Driveable.class), any(), any())).thenReturn(List.of(driveable));
        when(level.getEntities(any(Entity.class), any(AABB.class), any())).thenReturn(List.of());
        when(shell.position()).thenReturn(Vec3.ZERO);
        when(hooks.velocity(shell)).thenReturn(VELOCITY);
        when(hooks.shooter(shell, level)).thenReturn(shooter);
        when(hooks.round(shell)).thenReturn(new TracksRivetsHooks.Round(0.075D, 6.8D, 0D, false, 0D, 0D));
        when(hooks.penetration(any(), anyDouble())).thenReturn(95D);
        when(hit.getHitPosition()).thenReturn(IMPACT);
        when(hit.getDriveable()).thenReturn(driveable);
        when(hit.getPart()).thenReturn(EnumDriveablePart.CORE);
        doReturn(mock(DriveableType.class)).when(driveable).getConfigType();
        when(driveable.attackFromBullet(any(), any())).thenReturn(List.of(hit));
    }

    @AfterEach
    void tearDown()
    {
        statics.close();
    }

    private void assertFliesOn()
    {
        assertFalse(TankShellHits.strike(shell, level, STEP));
        verify(shell, never()).discard();
        verify(driveable, never()).hurtByForeignRound(any(), any(), any(), anyFloat());
    }

    @Test
    void solidShellBringsItsBallisticsToTheDriveable()
    {
        assertTrue(TankShellHits.strike(shell, level, STEP));
        verify(driveable).hurtByForeignRound(eq(hit), argThat(source -> source.getMsgId().equals("shell") && source.getEntity() == shooter && source.getDirectEntity() == shell),
            argThat(round -> round.massGrams() == 6800F && round.velocityMs() == 800F && round.penetrationMm() == 95F && !round.heat()), floatThat(damage -> damage > 0F));
        verify(hooks, never()).burst(any(), any(), any(), any(), anyDouble());
        verify(shell).discard();
    }

    @Test
    void highExplosiveGoesOffInFrontOfTheHull()
    {
        when(hooks.round(shell)).thenReturn(new TracksRivetsHooks.Round(0.075D, 5.7D, 0D, true, 4D, 0D));
        assertTrue(TankShellHits.strike(shell, level, STEP));
        verify(hooks).burst(eq(level), argThat(at -> at.z < IMPACT.z && at.z > IMPACT.z - 0.1D), eq(shell), eq(shooter), eq(4D));
    }

    @Test
    void machineGunRoundDealsBulletDamage()
    {
        when(hooks.round(shell)).thenReturn(new TracksRivetsHooks.Round(0.0079D, 0.0115D, 0D, false, 0D, 0D));
        assertTrue(TankShellHits.strike(shell, level, STEP));
        verify(driveable).hurtByForeignRound(any(), argThat(source -> source.getMsgId().equals("bullet")), any(), anyFloat());
    }

    @Test
    void shellSparesTheDriveableItsGunnerSitsIn()
    {
        when(driveable.isAboard(shooter)).thenReturn(true);
        assertFliesOn();
    }

    @Test
    void wallInFrontStopsTheShellFirst()
    {
        when(level.clip(any())).thenReturn(new BlockHitResult(new Vec3(0D, 0D, 3D), Direction.NORTH, BlockPos.ZERO, false));
        assertFliesOn();
    }

    @Test
    void someoneInFrontIsHitFirst()
    {
        LivingEntity soldier = mock(LivingEntity.class);
        when(soldier.getBoundingBox()).thenReturn(new AABB(-0.3D, -1D, 2D, 0.3D, 1D, 2.6D));
        when(level.getEntities(any(Entity.class), any(AABB.class), any())).thenReturn(List.of(soldier));
        assertFliesOn();
    }

    @Test
    void tankInFrontIsHitFirstButOneBehindIsNot()
    {
        Entity tank = mock(Entity.class);
        statics.when(() -> TracksRivetsHooks.isTarget(tank)).thenReturn(true);
        when(level.getEntities(any(Entity.class), any(AABB.class), any())).thenReturn(List.of(tank));
        when(hooks.trace(eq(tank), any(), any())).thenReturn(0.2D);
        assertFliesOn();
        when(hooks.trace(eq(tank), any(), any())).thenReturn(0.9D);
        assertTrue(TankShellHits.strike(shell, level, STEP));
    }

    @Test
    void shapedChargeBringsThePenetrationOfItsJet()
    {
        when(hooks.round(shell)).thenReturn(new TracksRivetsHooks.Round(0.088D, 7.65D, 0D, true, 3D, 110D));
        assertTrue(TankShellHits.strike(shell, level, STEP));
        verify(driveable).hurtByForeignRound(any(), any(), argThat(round -> round.penetrationMm() == 110F && round.heat() && Math.abs(round.explosiveKg() - 0.51F) < 1.0E-4F), anyFloat());
        verify(hooks).burst(any(), any(), any(), any(), eq(3D));
    }

    @Test
    void jetStrikesOnlyWithinItsReach()
    {
        when(hooks.round(shell)).thenReturn(new TracksRivetsHooks.Round(0.04D, 0.05D, 0D, false, 0D, 0.088D));
        when(hooks.velocity(shell)).thenReturn(new Vec3(0D, 0D, 4000D)).thenReturn(new Vec3(0D, 0D, 1000D));
        when(hooks.jetOrigin(shell)).thenReturn(new Vec3(0D, 0D, -1D));
        when(hooks.penetration(shell, 1000D)).thenReturn(20D);
        when(hit.getHitPosition()).thenReturn(new Vec3(0D, 0D, 1D));
        assertTrue(TankShellHits.strike(shell, level, STEP));
        verify(driveable).attackFromBullet(eq(Vec3.ZERO), argThat(motion -> Math.abs(motion.z - 1.64D) < 1.0E-6D && motion.y == 0D));
        verify(hooks).thinJet(eq(shell), doubleThat(gap -> Math.abs(gap - 2D) < 1.0E-6D));
        verify(driveable).hurtByForeignRound(any(), any(), argThat(round -> round.penetrationMm() == 20F && round.velocityMs() == 1000F && round.heat()), anyFloat());
        verify(hooks, never()).burst(any(), any(), any(), any(), anyDouble());
    }

    @Test
    void spentJetStrikesNothing()
    {
        when(hooks.round(shell)).thenReturn(new TracksRivetsHooks.Round(0.04D, 0.05D, 0D, false, 0D, 0.088D));
        when(hooks.jetOrigin(shell)).thenReturn(new Vec3(0D, 0D, -3D));
        assertFliesOn();
    }

    @Test
    void vehicleInFrontStopsTheShellUnlessItWasFiredFromIt()
    {
        Entity lorry = mock(Entity.class);
        statics.when(() -> TracksRivetsHooks.isTarget(lorry)).thenReturn(true);
        statics.when(() -> TracksRivetsHooks.kind(lorry)).thenReturn(TracksRivetsHooks.Kind.VEHICLE);
        when(level.getEntities(any(Entity.class), any(AABB.class), any())).thenReturn(List.of(lorry));
        when(hooks.trace(eq(lorry), any(), any())).thenReturn(0.2D);
        assertFliesOn();
        when(hooks.isFiredFrom(eq(lorry), any(), anyInt())).thenReturn(true);
        assertTrue(TankShellHits.strike(shell, level, STEP));
    }

    @Test
    void stepFollowsGravityAndDrag()
    {
        Vec3 end = TankShellHits.stepEnd(Vec3.ZERO, VELOCITY, 1.0E-4D, STEP);
        assertEquals(10D - 0.5D * 64D * STEP * STEP, end.z, 1.0E-9D);
        assertEquals(-0.5D * 9.81D * STEP * STEP, end.y, 1.0E-9D);
    }

    @Test
    void burstStrengthBecomesACharge()
    {
        assertEquals(0.68F, TankShellBlast.chargeKg(4D), 1.0E-4F);
        assertEquals(0F, TankShellBlast.chargeKg(0D));
        assertEquals(0F, TankShellBlast.chargeKg(Double.NaN));
    }
}
