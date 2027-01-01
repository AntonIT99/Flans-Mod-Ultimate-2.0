package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.api.driveables.CrashMotion;
import com.flansmodultimate.api.driveables.DriveableAttitude;
import com.flansmodultimate.common.driveables.damage.ShipCrashPhysics.Contact;
import com.flansmodultimate.common.driveables.damage.ShipCrashPhysics.Handling;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Pins that ships go down heavily, each size at its own pace, and come to rest on the ground. */
class ShipCrashPhysicsTest
{
    private static final double GRAVITY = 0.08D;

    /** A ship as a flat plate over level ground at height 0. */
    private static final class Ship
    {
        private final Handling handling;
        private final double length;
        /** How much higher than the stern the underside is, as a share of the length, at stern, middle and bow. */
        private double[] rise = {0D, 0D, 0D};
        private CrashMotion motion;
        private DriveableAttitude attitude = DriveableAttitude.of(0F, 0F, 0F);
        private double height;
        private double fastestTurn;
        private double path;
        private double deepest;

        private Ship(double length, double height, double speed)
        {
            this.length = length;
            this.height = height;
            handling = Handling.of(length);
            motion = CrashMotion.of(attitude.front().scale(speed));
        }

        private void fly(int ticks, double lowSide, double gravity)
        {
            for (int tick = 0; tick < ticks; tick++)
            {
                List<Contact> contacts = new ArrayList<>();
                Vec3 right = attitude.front().cross(attitude.roof());
                for (int ahead = -1; ahead <= 1; ahead++)
                {
                    for (int side = -1; side <= 1; side++)
                    {
                        double depth = -(height + attitude.front().y * ahead * length * 0.5D + right.y * side * length * 0.2D + attitude.roof().y * rise[ahead + 1] * length);
                        contacts.add(new Contact(ahead, side, depth));
                        deepest = Math.max(deepest, depth);
                    }
                }
                motion = ShipCrashPhysics.step(motion, attitude, handling, lowSide, gravity, contacts);
                attitude = AircraftCrashPhysics.rotate(attitude, motion.rotation());
                fastestTurn = Math.max(fastestTurn, motion.rotation().length());
                height += motion.velocity().y;
                path += motion.velocity().horizontalDistance();
            }
        }
    }

    @Test
    @DisplayName("The larger the ship, the slower it turns and the less it leans")
    void sizeSetsThePace()
    {
        Handling gunship = Handling.of(17D);
        Handling fury = Handling.of(34D);
        Handling dreadnought = Handling.of(800D);
        assertTrue(gunship.turnRate() > fury.turnRate() && fury.turnRate() > 4D * dreadnought.turnRate());
        assertTrue(gunship.list() > fury.list() && fury.list() > dreadnought.list());
        assertTrue(dreadnought.turnRate() < 0.15D, "under three degrees a second");
    }

    @ParameterizedTest
    @ValueSource(doubles = {12D, 17D, 34D, 150D, 800D})
    @DisplayName("It sinks bow first and lists to its damaged side, but never rolls over or spins")
    void sinksBowFirst(double length)
    {
        Ship ship = new Ship(length, 1.0E6D, 2D);
        ship.fly(1200, 1D, GRAVITY);
        assertEquals(-ship.handling.nose(), ship.attitude.pitch(), 3F);
        assertEquals(ship.handling.list(), ship.attitude.roll(), 3F);
        assertEquals(-ship.handling.terminal(), ship.motion.velocity().y, 0.05D);
        assertTrue(ship.fastestTurn <= ship.handling.turnRate() * 1.8D, "turned " + ship.fastestTurn);
        Ship left = new Ship(length, 1.0E6D, 2D);
        left.fly(1200, -1D, GRAVITY);
        assertEquals(-ship.attitude.roll(), left.attitude.roll(), 1.0E-3F);
    }

    @ParameterizedTest
    @ValueSource(doubles = {12D, 17D, 34D, 150D, 800D})
    @DisplayName("It ploughs into the ground, comes down on its whole keel and lies still")
    void comesToRest(double length)
    {
        Ship ship = new Ship(length, length * 0.6D + 20D, 2D);
        ship.fly(4000, 1D, GRAVITY);
        assertEquals(Vec3.ZERO, ship.motion.velocity());
        assertEquals(Vec3.ZERO, ship.motion.rotation());
        assertEquals(0F, ship.attitude.pitch(), 1.5F);
        assertEquals(0F, ship.attitude.roll(), 2.5F);
        assertTrue(ship.deepest < ship.handling.burial() * 4D + 1.5D, "dug in " + ship.deepest);
        assertTrue(ship.path > length * 0.3D, "slid " + ship.path);
    }

    @ParameterizedTest
    @ValueSource(doubles = {17D, 34D, 150D, 800D})
    @DisplayName("A hull that rises to the bow lies down on both ends, with neither left hanging in the air")
    void liesOnBothEnds(double length)
    {
        Ship ship = new Ship(length, length * 0.6D + 20D, 2D);
        ship.rise = new double[] {0D, 0.01D, 0.025D};
        ship.fly(4000, 1D, GRAVITY);
        assertEquals(Vec3.ZERO, ship.motion.velocity());
        double bow = ship.height + ship.attitude.front().y * length * 0.5D + ship.rise[2] * length;
        double stern = ship.height - ship.attitude.front().y * length * 0.5D;
        assertTrue(bow <= 0D && stern <= 0D, "bow " + bow + ", stern " + stern);
    }

    @Test
    @DisplayName("In space a dead ship drifts on and rolls slowly")
    void driftsInSpace()
    {
        Ship ship = new Ship(800D, 0D, 2D);
        ship.height = 1.0E6D;
        ship.fly(400, -1D, 0D);
        assertEquals(2D, ship.motion.velocity().length(), 1.0E-6D);
        assertTrue(ship.fastestTurn < 0.05D);
        assertTrue(ship.attitude.roll() < -5F);
    }

    @Test
    @DisplayName("Broken numbers do not spread")
    void survivesBrokenNumbers()
    {
        CrashMotion broken = new CrashMotion(new Vec3(Double.NaN, 0D, 0D), new Vec3(0D, Double.POSITIVE_INFINITY, 0D));
        CrashMotion next = ShipCrashPhysics.step(broken, DriveableAttitude.of(0F, 0F, 0F), Handling.of(Double.NaN), 0D, GRAVITY, List.of());
        assertTrue(Double.isFinite(next.velocity().lengthSqr()) && Double.isFinite(next.rotation().lengthSqr()));
    }
}
