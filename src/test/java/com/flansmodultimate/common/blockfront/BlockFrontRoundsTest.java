package com.flansmodultimate.common.blockfront;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Where BlockFront's bullets meet Flan's driveables. */
class BlockFrontRoundsTest
{
    private static final Vec3 FROM = new Vec3(0D, 1D, 0D);
    private static final Vec3 TO = new Vec3(0D, 1D, 50D);

    private final BlockFrontHooks hooks = mock(BlockFrontHooks.class);
    private final ServerLevel level = mock(ServerLevel.class);
    private final LivingEntity shooter = mock(LivingEntity.class);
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
        when(shooter.level()).thenReturn(level);
    }

    @AfterEach
    void tearDown()
    {
        statics.close();
    }

    private static Driveable driveable(double distance)
    {
        Driveable driveable = mock(Driveable.class);
        when(driveable.isAlive()).thenReturn(true);
        DriveableType type = mock(DriveableType.class);
        when(driveable.getConfigType()).thenReturn(type);
        DriveableHit hit = mock(DriveableHit.class);
        when(hit.getDriveable()).thenReturn(driveable);
        when(hit.getPart()).thenReturn(EnumDriveablePart.CORE);
        when(hit.getHitPosition()).thenReturn(new Vec3(0D, 1D, distance));
        when(driveable.attackFromBullet(any(), any())).thenReturn(List.of(hit));
        return driveable;
    }

    @SuppressWarnings("unchecked")
    private static void place(Level level, Driveable... driveables)
    {
        when(level.getEntitiesOfClass(eq(Driveable.class), any(AABB.class), any(Predicate.class)))
            .thenAnswer(call -> Stream.of(driveables).filter(((Predicate<Driveable>) call.getArgument(2))).toList());
    }

    @Test
    void theNearestHullStopsTheBullet()
    {
        Driveable near = driveable(10D);
        place(level, driveable(30D), near);
        BlockFrontRounds.Contact contact = BlockFrontRounds.contact(shooter, FROM, TO);
        assertNotNull(contact);
        assertSame(near, contact.driveable());
        assertEquals(10D, contact.at().z);
    }

    @Test
    void theCrewFiresOutOfItsOwnVehicle()
    {
        Driveable own = driveable(1D);
        when(own.isAboard(shooter)).thenReturn(true);
        place(level, own);
        assertNull(BlockFrontRounds.contact(shooter, FROM, TO));
    }

    @Test
    void nothingIsReportedToAServerThatChecksHitsItself()
    {
        place(level, driveable(10D));
        when(hooks.areHitsVerified()).thenReturn(true);
        assertNull(BlockFrontRounds.contact(shooter, FROM, TO));
    }

    @Test
    void aGuestOnSomeoneElsesServerReportsNothing()
    {
        ClientLevel remote = mock(ClientLevel.class);
        setClientSide(remote);
        when(shooter.level()).thenReturn(remote);
        place(remote, driveable(10D));
        try (MockedStatic<PlatformEnvironment> platform = mockStatic(PlatformEnvironment.class))
        {
            platform.when(PlatformEnvironment::currentServer).thenReturn(null);
            assertNull(BlockFrontRounds.contact(shooter, FROM, TO));
        }
    }

    @Test
    void hitsOnAnythingElseAreLeftToThatMod()
    {
        Object hit = new Object();
        when(hooks.hitEntityId(hit)).thenReturn(7);
        Entity other = mock(Entity.class);
        when(level.getEntity(7)).thenReturn(other);
        assertFalse(BlockFrontRounds.resolve(level, shooter, hit, ItemStack.EMPTY));
        verify(hooks, never()).hitPosition(any());
    }

    @Test
    void anUnmappedGunIsStoppedWithoutDoingHarm()
    {
        Object hit = new Object();
        Driveable driveable = driveable(10D);
        when(hooks.hitEntityId(hit)).thenReturn(7);
        when(hooks.hitPosition(hit)).thenReturn(new Vec3(0D, 1D, 10D));
        when(level.getEntity(7)).thenReturn(driveable);
        when(shooter.getEyePosition()).thenReturn(FROM);
        assertTrue(BlockFrontRounds.resolve(level, shooter, hit, ItemStack.EMPTY));
        verify(driveable, never()).hurtByForeignRound(any(), any(), any(), anyFloat());
    }

    private static void setClientSide(Level level)
    {
        try
        {
            var field = Level.class.getField("isClientSide");
            field.setAccessible(true);
            field.set(level, true);
        }
        catch (ReflectiveOperationException e)
        {
            throw new AssertionError(e);
        }
    }
}
