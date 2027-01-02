package com.flansmodultimate.common.immersivevehicles;

import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.ForeignWeapons;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.DamageStats;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Bullets and explosions of Immersive Vehicles, played by classes with the members the hooks read. */
class ImmersiveBulletsTest
{
    public static final class Point
    {
        public double x;
        public double y;
        public double z;

        public Point(double x, double y, double z)
        {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** Turns everything towards the ground. */
    public static final class Downwards
    {
        public Point rotate(Point point)
        {
            point.y = -point.z;
            point.z = 0D;
            return point;
        }
    }

    static final class Box
    {
        final Point globalCenter;
        double widthRadius = 1D;
        double heightRadius = 1D;
        double depthRadius = 1D;

        Box(Point globalCenter)
        {
            this.globalCenter = globalCenter;
        }
    }

    record World(Level world)
    {}

    public static final class BulletWorld
    {
        public Object getBullet(java.util.UUID gun, int number)
        {
            return null;
        }
    }

    static final class Gun
    {
        final BulletWorld world = new BulletWorld();
        final java.util.UUID uniqueUUID = java.util.UUID.randomUUID();
        final Point position = new Point(0D, 1D, 0D);
    }

    static final class Damage
    {
        final double amount = 40D;
        final Box box = new Box(new Point(0D, 1D, 0D));
        final Gun damgeSource;
        final Object entityResponsible;
        boolean isWater;
        boolean isExplosion;
        boolean ignoreArmor = true;

        Damage(Gun gun, Entity shooter)
        {
            damgeSource = gun;
            entityResponsible = WrapperEntity.getWrapperFor(shooter);
        }
    }

    static class Explosion
    {
        final float blastDamage = 10F;
        final float blastDamageVsVehicles = 20F;
        final float blastDamageVsAircraft = 0F;
        float blastDamageVsGround = 30F;
    }

    static final class Part
    {
        final Object masterEntity;

        Part(Object masterEntity)
        {
            this.masterEntity = masterEntity;
        }
    }

    record Built(Object entity)
    {}

    private static final Point MOTION = new Point(0D, 0D, 50D);

    private final ServerLevel level = mock(ServerLevel.class);
    private final LivingEntity shooter = mock(LivingEntity.class);
    private final Gun gun = new Gun();
    private final Damage damage = new Damage(gun, shooter);
    private final DamageSource source = mock(DamageSource.class);
    private MockedStatic<FlanDamageSources> sources;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        sources = mockStatic(FlanDamageSources.class);
        sources.when(() -> FlanDamageSources.createDamageSource(any(), isNull(), same(shooter), any())).thenReturn(source);
    }

    @AfterEach
    void tearDown()
    {
        sources.close();
        assertFalse(ImmersiveHooks.isDisabled());
    }

    private Driveable driveable(double distance)
    {
        Driveable driveable = mock(Driveable.class);
        when(driveable.isAlive()).thenReturn(true);
        DriveableHit hit = mock(DriveableHit.class);
        DriveableType type = mock(DriveableType.class);
        when(driveable.getConfigType()).thenReturn(type);
        when(driveable.level()).thenReturn(level);
        when(hit.getPart()).thenReturn(EnumDriveablePart.CORE);
        when(hit.getHitPosition()).thenReturn(new Vec3(0D, 1D, distance));
        when(driveable.attackFromBullet(any(), any())).thenReturn(List.of(hit));
        return driveable;
    }

    @SuppressWarnings("unchecked")
    private List<Object> trace(Driveable... driveables)
    {
        when(level.getEntitiesOfClass(eq(Driveable.class), any(AABB.class), any(Predicate.class)))
            .thenAnswer(call -> Stream.of(driveables).filter((Predicate<Driveable>) call.getArgument(2)).toList());
        List<Object> struck = new ArrayList<>();
        ImmersiveBullets.addDriveables(new World(level), damage, MOTION, struck);
        return struck;
    }

    private ForeignWeapons.Shot delivered(Driveable driveable)
    {
        ArgumentCaptor<ForeignWeapons.Shot> shot = ArgumentCaptor.forClass(ForeignWeapons.Shot.class);
        verify(driveable).hurtByForeignShot(shot.capture(), same(source), eq(40F), isNull());
        return shot.getValue();
    }

    @Test
    void aBulletIsStoppedWhereItMeetsTheHull()
    {
        List<Object> struck = trace(driveable(10D));
        assertEquals(1, struck.size());
        Box bounds = new Box(new Point(5D, 5D, 5D));
        ImmersiveBullets.narrowBounds(struck.get(0), bounds);
        assertEquals(new Vec3(0D, 1D, 10D), ImmersiveHooks.vector(bounds.globalCenter));
        assertEquals(0D, bounds.widthRadius + bounds.heightRadius + bounds.depthRadius);

        // Whoever asks later wants the real bounds.
        Box later = new Box(new Point(5D, 5D, 5D));
        ImmersiveBullets.narrowBounds(struck.get(0), later);
        assertEquals(1D, later.widthRadius);
    }

    @Test
    void theCrewFiresOutOfItsOwnDriveable()
    {
        Driveable own = driveable(1D);
        when(own.isAboard(shooter)).thenReturn(true);
        assertTrue(trace(own).isEmpty());
    }

    @Test
    void damageWaitsForThePointOfImpact()
    {
        Driveable driveable = driveable(10D);
        assertTrue(ImmersiveBullets.hold(WrapperEntity.getWrapperFor(driveable), damage));
        verify(driveable, never()).hurtByForeignShot(any(), any(), anyFloat(), any());

        ImmersiveBullets.land(new Gun(), 1, new Point(0D, 1D, 10D), new Downwards());
        verify(driveable, never()).hurtByForeignShot(any(), any(), anyFloat(), any());

        ImmersiveBullets.land(gun, 1, new Point(0D, 1D, 10D), new Downwards());
        ImmersiveBullets.land(gun, 1, new Point(0D, 1D, 10D), new Downwards());
        assertEquals(new ForeignWeapons.Shot(new Vec3(0D, 1D, 10D), new Vec3(0D, -1D, 0D), true), delivered(driveable));
    }

    @Test
    void aBulletWithoutOrientationCameStraightFromTheGun()
    {
        Driveable driveable = driveable(10D);
        ImmersiveBullets.hold(WrapperEntity.getWrapperFor(driveable), damage);
        ImmersiveBullets.land(gun, 1, new Point(0D, 1D, 10D), null);
        assertEquals(new Vec3(0D, 0D, 1D), delivered(driveable).direction());
    }

    @Test
    void waterDoesNoHarm()
    {
        Driveable driveable = driveable(10D);
        damage.isWater = true;
        assertTrue(ImmersiveBullets.hold(WrapperEntity.getWrapperFor(driveable), damage));
        ImmersiveBullets.land(gun, 1, new Point(0D, 1D, 10D), null);
        verify(driveable, never()).hurtByForeignShot(any(), any(), anyFloat(), any());
    }

    @Test
    void otherEntitiesStayWithTheOtherMod()
    {
        assertFalse(ImmersiveBullets.hold(WrapperEntity.getWrapperFor(shooter), damage));
    }

    @Test
    void aBlastDealsWhatIsAuthoredForTheKindOfVehicle()
    {
        DamageStats blast = ImmersiveBlast.damage(new Explosion(), 2F);
        assertEquals(60F, blast.getDamageVsVehicles());
        assertEquals(40F, blast.getDamageVsPlanes());
        Explosion general = new Explosion();
        general.blastDamageVsGround = 0F;
        assertEquals(20F, ImmersiveBlast.damage(general, 1F).getDamageVsVehicles());
    }

    @Test
    void aSeatBelongsToTheVehicleItsPartIsOn()
    {
        Object body = new Object();
        assertTrue(ImmersiveVehicles.seatBelongsTo(new Built(new Part(body)), new Built(body)));
        assertTrue(ImmersiveVehicles.seatBelongsTo(new Built(body), new Built(body)));
        assertFalse(ImmersiveVehicles.seatBelongsTo(new Built(new Part(new Object())), new Built(body)));
        assertFalse(ImmersiveVehicles.seatBelongsTo(new Built(null), new Built(null)));
    }

    @Test
    void theStandInFliesThroughThePointOfImpact()
    {
        Vec3 hit = new Vec3(3D, 4D, 5D);
        Entity round = ImmersiveVehicles.standIn(level, hit, new Vec3(0D, 0D, 0.2D));
        assertEquals(5D - ImmersiveVehicles.RUN_UP, round.position().z, 1.0E-9D);
        assertEquals(new Vec3(0D, 0D, ImmersiveVehicles.REACH), round.getDeltaMovement());
    }
}
