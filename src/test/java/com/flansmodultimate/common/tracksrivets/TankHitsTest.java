package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** What becomes of Flan's rounds once a Tracks and Rivets tank has answered them. */
class TankHitsTest
{
    private static final Vec3 AT = new Vec3(0D, 1D, 5D);
    private static final Vec3 MOTION = new Vec3(0D, 0D, 40D);

    private final TracksRivetsHooks hooks = mock(TracksRivetsHooks.class);
    private final ServerLevel level = mock(ServerLevel.class);
    private final Entity tank = mock(Entity.class);
    private final Entity shell = mock(Entity.class);
    private final FiredShot shot = mock(FiredShot.class);
    private final BulletType type = mock(BulletType.class);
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
        statics.when(() -> TracksRivetsHooks.kind(tank)).thenReturn(TracksRivetsHooks.Kind.TANK);
        AtomicReference<Vec3> position = new AtomicReference<>(AT);
        when(shell.position()).thenAnswer(call -> position.get());
        doAnswer(call ->
        {
            position.set(new Vec3(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
            return null;
        }).when(shell).setPos(anyDouble(), anyDouble(), anyDouble());
        when(hooks.createShell(any(), any(), any(), any(), any())).thenReturn(shell);
        when(hooks.trace(any(), any(), any())).thenReturn(-1D);
        when(tank.getPassengers()).thenReturn(List.of());
        when(shot.getBulletType()).thenReturn(type);
        when(shot.getAttacker()).thenReturn(Optional.empty());
        when(shot.getCausingEntity()).thenReturn(Optional.empty());
        when(shot.getProjectileMass()).thenReturn(6800F);
        when(shot.getPenetrationAt(any(), any())).thenReturn(100F);
        when(shot.getImpactVelocity(any(), any())).thenReturn(40F);
    }

    @AfterEach
    void tearDown()
    {
        statics.close();
    }

    private TankHits.Outcome strike()
    {
        return TankHits.strike(level, shot, tank, AT, MOTION);
    }

    @Test
    void roundArrivesInTheUnitsOfTheOtherMod()
    {
        strike();
        verify(hooks).createShell(eq(level), argThat(round -> round.massKg() > 6.7D && round.massKg() < 6.9D && round.penetrationMm() == 100D), eq(AT),
            argThat(velocity -> Math.abs(velocity.z - 800D) < 1.0E-6D), isNull());
    }

    @Test
    void stoppedRoundEndsAtTheTank()
    {
        when(hooks.hit(any(), any(), any(), any())).thenReturn(null);
        when(hooks.isHoled(any(), anyLong())).thenReturn(true);
        assertEquals(new TankHits.Outcome(true, true, 0F), strike());
    }

    @Test
    void roundThroughTheSkirtMeetsTheHullBehindIt()
    {
        when(hooks.hit(any(), any(), any(), any())).thenReturn(new Vec3(0D, 0D, 700D)).thenReturn(null);
        when(hooks.trace(any(), any(), any())).thenReturn(0.05D);
        TankHits.Outcome outcome = strike();
        assertTrue(outcome.struck());
        assertEquals(0F, outcome.powerKept());
        verify(hooks, times(2)).hit(any(), any(), any(), any());
        verify(hooks).hit(any(), any(), argThat(at -> at.z > AT.z + 0.5D), argThat(velocity -> velocity.z == 700D));
    }

    @Test
    void roundLeavingTheTankKeepsItsShareOfEnergy()
    {
        when(hooks.hit(any(), any(), any(), any())).thenReturn(new Vec3(0D, 0D, 400D));
        assertEquals(0.25F, strike().powerKept(), 1.0E-4F);
    }

    @Test
    void bouncedRoundEndsBecauseFlanTracesAStraightLine()
    {
        when(hooks.hit(any(), any(), any(), any())).thenReturn(new Vec3(0D, 400D, 400D));
        TankHits.Outcome outcome = strike();
        assertTrue(outcome.struck());
        assertEquals(0F, outcome.powerKept());
    }

    @Test
    void roundThatMeetsNothingFliesOn()
    {
        when(hooks.hit(any(), any(), any(), any())).thenAnswer(call -> call.getArgument(3));
        assertEquals(new TankHits.Outcome(false, false, 1F), strike());
    }

    @Test
    void contactsWithOneTankAreLimited()
    {
        when(hooks.hit(any(), any(), any(), any())).thenReturn(new Vec3(0D, 0D, 700D));
        when(hooks.trace(any(), any(), any())).thenReturn(0D);
        assertTrue(strike().struck());
        verify(hooks, times(24)).hit(any(), any(), any(), any());
    }

    @Test
    void roundThatComesOutOfAPlaneOrLorryWentThroughIt()
    {
        statics.when(() -> TracksRivetsHooks.kind(tank)).thenReturn(TracksRivetsHooks.Kind.VEHICLE);
        when(hooks.hit(any(), any(), any(), any())).thenReturn(new Vec3(0D, 0D, 760D));
        TankHits.Outcome outcome = strike();
        assertTrue(outcome.pierced());
        assertTrue(outcome.powerKept() > 0.9F);
        when(hooks.hit(any(), any(), any(), any())).thenReturn(new Vec3(0D, 400D, 400D));
        assertEquals(new TankHits.Outcome(true, false, 0F), strike());
        verify(hooks, never()).isHoled(any(), anyLong());
    }

    @Test
    void crewOfAnOpenVehicleIsHitLikeAnyoneElse()
    {
        Entity driver = mock(Entity.class);
        statics.when(() -> TracksRivetsHooks.kind(tank)).thenReturn(TracksRivetsHooks.Kind.VEHICLE);
        when(driver.getVehicle()).thenReturn(tank);
        assertFalse(TankHits.isCovered(driver));
    }

    @Test
    void shapedChargeIsSpentOnTheTank()
    {
        when(type.isHeat()).thenReturn(true);
        when(hooks.hit(any(), any(), any(), any())).thenReturn(new Vec3(0D, 0D, 700D));
        assertEquals(0F, strike().powerKept());
    }

    @Test
    void clientLeavesTheOutcomeToTheServer()
    {
        assertEquals(new TankHits.Outcome(true, false, 0F), TankHits.strike(mock(Level.class), shot, tank, AT, MOTION));
        verifyNoInteractions(hooks);
    }

    @Test
    void slowRoundStillFindsATankWhoseHullIsLongerThanItsBox()
    {
        AABB segment = new AABB(0D, 0D, 0D, 0.1D, 0D, 1D);
        statics.when(() -> TracksRivetsHooks.isTarget(tank)).thenReturn(true);
        when(tank.isAlive()).thenReturn(true);
        when(tank.getBoundingBox()).thenReturn(new AABB(-1D, 0D, 3D, 1D, 2D, 5D));
        when(level.getEntities(nullable(Entity.class), any(AABB.class), any())).thenAnswer(call ->
        {
            Predicate<Entity> filter = call.getArgument(2);
            return Stream.of(tank).filter(filter).toList();
        });
        assertEquals(List.of(), TankHits.tanksBeyond(level, null, segment, segment.inflate(1D)), "the other mod is absent");
        statics.when(TracksRivetsHooks::isInstalled).thenReturn(true);
        assertEquals(List.of(tank), TankHits.tanksBeyond(level, null, segment, segment.inflate(1D)));
        assertEquals(List.of(), TankHits.tanksBeyond(level, null, segment, segment.inflate(2.5D)), "already among the entities found");
        assertEquals(List.of(), TankHits.tanksBeyond(level, null, segment, segment.inflate(10D)));
    }

    @Test
    void crewBehindArmourAndTankBoxesAreReachedThroughTheTankOnly()
    {
        Entity gunner = mock(Entity.class);
        Entity commander = mock(Entity.class);
        Entity box = mock(Entity.class);
        when(gunner.getVehicle()).thenReturn(tank);
        when(commander.getVehicle()).thenReturn(tank);
        when(hooks.standsOut(tank, commander)).thenReturn(true);
        statics.when(() -> TracksRivetsHooks.kind(box)).thenReturn(TracksRivetsHooks.Kind.TANK_PART);
        assertTrue(TankHits.isCovered(gunner));
        assertFalse(TankHits.isCovered(commander));
        assertTrue(TankHits.isCovered(box));
        assertFalse(TankHits.isCovered(mock(Entity.class)));
    }
}
