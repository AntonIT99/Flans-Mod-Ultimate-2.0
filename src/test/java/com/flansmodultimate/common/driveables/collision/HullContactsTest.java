package com.flansmodultimate.common.driveables.collision;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** A fighter of 2 blocks against the hull of a ship of 200 x 10 x 200 blocks around the origin. */
class HullContactsTest
{
    private static final double DECK = 5D;
    private static final double GRAVITY = 0.1D;
    private static final double TOLERANCE = 0.01D;

    /** A driveable of one box that only has a place and a velocity. */
    private static final class Body
    {
        private final Plane plane = mock(Plane.class);
        private final DriveableCollisionHelper helper;
        private Vec3 place = Vec3.ZERO;
        private Vec3 velocity = Vec3.ZERO;
        private float yaw;
        private int age;

        private Body(Level level, float width, float height, boolean large)
        {
            CollisionBox box = CollisionBox.inWorldUnits(100F, -width / 2F, -height / 2F, -width / 2F, width, height, width, 0F, 0F);
            helper = new DriveableCollisionHelper(DriveableCollisionProfile.of(List.of(DriveableCollisionProfile.compilePartBox(EnumDriveablePart.CORE, box))));
            PlaneType type = mock(PlaneType.class);
            when(type.getHullReach()).thenReturn(width);
            when(type.isLargeHull()).thenReturn(large);
            when(plane.level()).thenReturn(level);
            when(plane.getConfigType()).thenReturn(type);
            when(plane.hasLargeHull()).thenReturn(large);
            when(plane.hasShapedHull()).thenReturn(true);
            when(plane.movesHere()).thenReturn(true);
            when(plane.isPartSolid(any())).thenReturn(true);
            when(plane.getImpulseMassKg()).thenReturn(large ? 1.0E8D : 1.0E4D);
            when(plane.getCollisionTurretPivot()).thenReturn(Vec3.ZERO);
            when(plane.getCollisionTurretOffset()).thenReturn(Vec3.ZERO);
            when(plane.getCollisionHelper()).thenReturn(helper);
            when(plane.getBoundingBox()).thenAnswer(call -> new AABB(place, place).inflate(1D));
            when(plane.position()).thenAnswer(call -> place);
            when(plane.getX()).thenAnswer(call -> place.x);
            when(plane.getY()).thenAnswer(call -> place.y);
            when(plane.getZ()).thenAnswer(call -> place.z);
            when(plane.getYaw()).thenAnswer(call -> yaw);
            when(plane.getDeltaMovement()).thenAnswer(call -> velocity);
            doAnswer(call ->
            {
                velocity = call.getArgument(0);
                return null;
            }).when(plane).setDeltaMovement(any(Vec3.class));
            doAnswer(call ->
            {
                place = place.add(call.getArgument(0, Vec3.class));
                yaw += call.getArgument(1, Float.class);
                return null;
            }).when(plane).rideHull(any(), anyFloat());
        }

        private void tickHull()
        {
            plane.tickCount = ++age;
            helper.tick(plane);
        }
    }

    private Body ship;
    private Body fighter;
    private HullContacts contacts;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        Level level = mock(Level.class, withSettings().extraInterfaces(DriveableHullLevel.class));
        when(((DriveableHullLevel) level).flansmodultimateGetDriveableHulls()).thenReturn(new DriveableCollisionWorld.LevelHulls());
        ship = new Body(level, 200F, 10F, true);
        fighter = new Body(level, 2F, 2F, false);
        contacts = new HullContacts(fighter.plane);
        ship.tickHull();
    }

    /** One tick of both, the fighter first. */
    private void tick(Vec3 velocity)
    {
        fighter.plane.tickCount++;
        fighter.velocity = contacts.resolve(fighter.helper, velocity);
        fighter.place = fighter.place.add(contacts.takePush()).add(fighter.velocity);
        contacts.settle(false);
        ship.place = ship.place.add(ship.velocity);
        ship.tickHull();
    }

    @Test
    void fighterDoesNotFlyThroughTheHull()
    {
        fighter.place = new Vec3(-150D, 0D, 0D);
        for (int i = 0; i < 20; i++)
            tick(new Vec3(12D, 0D, 0D));

        assertEquals(-101D, fighter.place.x, TOLERANCE);
    }

    @Test
    void impactTellsSpeedAndParts()
    {
        fighter.place = new Vec3(-105D, 0D, 0D);
        tick(new Vec3(12D, 0D, 0D));

        HullContacts.Impact impact = contacts.getImpact();
        assertNotNull(impact);
        assertSame(ship.plane, impact.hull());
        assertEquals(12D, impact.closing(), 1.0E-6D);
        assertFalse(impact.isLanding());
        assertEquals(EnumDriveablePart.CORE, impact.hullPart());

        tick(new Vec3(12D, 0D, 0D));
        assertNull(contacts.getImpact(), "one impact is not counted in every tick");
    }

    /** The hull comes to the fighter, which stands still. */
    @Test
    void movingHullPushesWhatIsInItsWay()
    {
        fighter.place = new Vec3(-120D, 0D, 0D);
        ship.velocity = new Vec3(-5D, 0D, 0D);
        for (int i = 0; i < 10; i++)
            tick(Vec3.ZERO);

        assertTrue(fighter.place.x + 1D <= ship.place.x - 100D + 5D + TOLERANCE, "at most the last step of the ship behind");
        assertTrue(fighter.place.x < -130D);
    }

    @Test
    void fighterLandsOnAMovingDeckAndIsCarried()
    {
        ship.velocity = new Vec3(3D, 0.5D, -1D);
        fighter.place = new Vec3(20D, DECK + 1.5D, 30D);
        // It matches the speed of the ship and comes down on it.
        Vec3 velocity = ship.velocity.add(0D, -0.2D, 0D);
        for (int i = 0; i < 10 && !contacts.isOnMovingDeck(); i++)
            tick(velocity);
        assertTrue(contacts.isOnMovingDeck());
        assertNull(contacts.getImpact());
        assertEquals(List.of((Driveable) fighter.plane), ship.helper.getRiders());

        Vec3 offset = fighter.place.subtract(ship.place);
        for (int i = 0; i < 50; i++)
            tick(fighter.velocity.add(0D, -GRAVITY, 0D));
        assertEquals(0D, fighter.place.subtract(ship.place).distanceTo(offset), 0.05D);
        assertEquals(0D, fighter.velocity.length(), TOLERANCE, "over the deck");

        tick(new Vec3(0D, 1D, 0D));
        assertFalse(contacts.isOnMovingDeck());
        assertEquals(0D, fighter.velocity.distanceTo(ship.velocity.add(0D, 1D, 0D)), TOLERANCE, "over the ground again");
        assertTrue(ship.helper.getRiders().isEmpty());
    }

    @Test
    void wheelsFindTheDeck()
    {
        fighter.place = new Vec3(0D, DECK + 3D, 0D);
        assertTrue(contacts.isAbove(2.5D));
        assertFalse(contacts.isAbove(1D));

        var hit = contacts.clip(fighter.place, fighter.place.subtract(0D, 4D, 0D), null);
        assertNotNull(hit);
        assertEquals(DECK, hit.getLocation().y, 1.0E-6D);
        contacts.settle(true);
        assertEquals(1, ship.helper.getRiders().size());
        contacts.settle(false);
        assertTrue(ship.helper.getRiders().isEmpty());
    }

    @Test
    void largeHullIgnoresTheSmallOne()
    {
        assertTrue(HullContacts.isSolidTo(ship.plane, fighter.plane));
        assertFalse(HullContacts.isSolidTo(fighter.plane, ship.plane));
        when(fighter.plane.isHoverShip()).thenReturn(true);
        assertFalse(HullContacts.isSolidTo(fighter.plane, ship.plane));
        assertTrue(contacts.isResolvedWith(ship.plane));
        when(ship.plane.hasShapedHull()).thenReturn(false);
        assertFalse(HullContacts.isSolidTo(ship.plane, fighter.plane), "boxes of parts only roughly follow a hull");
    }

    @Test
    void whatIsDeepInsideIsLetOutInTheEnd()
    {
        for (int i = 0; i < 70; i++)
        {
            tick(Vec3.ZERO);
            // Something holds it in there.
            fighter.place = Vec3.ZERO;
        }
        for (int i = 0; i < 120; i++)
            tick(new Vec3(1D, 0D, 0D));
        assertTrue(fighter.place.x > 101D);
        // And is stopped again from outside
        for (int i = 0; i < 40; i++)
            tick(new Vec3(-1D, 0D, 0D));
        assertEquals(101D, fighter.place.x, TOLERANCE);
    }

    @Test
    void wreckIsStoppedAtTheSideWhileItFalls()
    {
        fighter.place = new Vec3(-105D, 0D, 0D);
        for (int i = 0; i < 4; i++)
        {
            fighter.plane.tickCount++;
            fighter.velocity = contacts.resolveLevel(fighter.helper, new Vec3(3D, -0.5D, 0D));
            fighter.place = fighter.place.add(fighter.velocity);
            contacts.settle(false);
        }

        assertEquals(-101D, fighter.place.x, TOLERANCE);
        assertEquals(-2D, fighter.place.y, TOLERANCE, "its keel looks for the ground by itself");
    }

    @Test
    void wreckFindsTheDeckAndIsCarried()
    {
        fighter.place = new Vec3(0D, DECK + 1D, 0D);
        ship.velocity = new Vec3(4D, 0D, 0D);
        for (int i = 0; i < 10; i++)
        {
            fighter.plane.tickCount++;
            Vec3 keel = fighter.place.subtract(0D, 1D, 0D);
            assertNotNull(contacts.clip(keel.add(0D, 1D, 0D), keel.subtract(0D, 2D, 0D), null));
            fighter.velocity = contacts.resolveLevel(fighter.helper, fighter.velocity);
            fighter.place = fighter.place.add(fighter.velocity);
            contacts.settle(true);
            ship.place = ship.place.add(ship.velocity);
            ship.tickHull();
        }

        double behind = ship.place.x - fighter.place.x;
        assertTrue(fighter.place.x > 25D, () -> "carried along, but " + behind + " blocks behind");
    }

    /** One tick of a fighter that hovers: it brakes to a standstill where its velocity counts from, and climbs or sinks. */
    private void hover(double climb)
    {
        tick(new Vec3(fighter.velocity.x * 0.8D, climb, 0D));
    }

    @Test
    void hoveringFighterLiftsOffStraightFromAMovingDeck()
    {
        fighter.place = new Vec3(0D, DECK + 1.01D, 0D);
        ship.velocity = new Vec3(1D, 0D, 0D);
        for (int i = 0; i < 20; i++)
            tick(new Vec3(0D, -GRAVITY, 0D));
        double place = ship.place.x - fighter.place.x;
        when(fighter.plane.isHovering()).thenReturn(true);
        for (int i = 0; i < 40; i++)
            hover(0.1D);

        assertEquals(place, ship.place.x - fighter.place.x, TOLERANCE);
        assertEquals(DECK + 5D, fighter.place.y, 0.1D);
    }

    @Test
    void hoveringFighterLeavesTheShipWithItsSpeedOnceItIsHighAbove()
    {
        fighter.place = new Vec3(0D, DECK + 1.01D, 0D);
        ship.velocity = new Vec3(1D, 0D, 0D);
        for (int i = 0; i < 5; i++)
            tick(new Vec3(0D, -GRAVITY, 0D));
        when(fighter.plane.isHovering()).thenReturn(true);
        int ticks = 0;
        while (contacts.isOnMovingDeck() && ++ticks < 100)
            hover(0.5D);

        assertEquals(DECK + 25D, fighter.place.y, 2D);
        assertEquals(1D, fighter.velocity.x, TOLERANCE);
    }

    @Test
    void onlyAPilotHoveringOverAPassingShipJoinsIt()
    {
        fighter.place = new Vec3(0D, DECK + 6D, 0D);
        ship.velocity = new Vec3(1D, 0D, 0D);
        when(fighter.plane.isHovering()).thenReturn(true);
        for (int i = 0; i < 5; i++)
            hover(0D);
        assertEquals(0D, fighter.place.x, TOLERANCE, "nobody aboard");

        when(fighter.plane.getControllingEntity()).thenReturn(mock(Player.class));
        for (int i = 0; i < 30; i++)
            hover(0D);
        double behind = ship.place.x - fighter.place.x;
        for (int i = 0; i < 10; i++)
            hover(0D);
        assertEquals(behind, ship.place.x - fighter.place.x, TOLERANCE);

        contacts.leave();
        fighter.velocity = Vec3.ZERO;
        ship.velocity = new Vec3(4D, 0D, 0D);
        ship.place = ship.place.add(ship.velocity);
        ship.tickHull();
        fighter.place = new Vec3(ship.place.x, DECK + 6D, 0D);
        for (int i = 0; i < 5; i++)
            hover(0D);
        assertFalse(contacts.isOnMovingDeck(), "a ship that only flies past");
    }
}
