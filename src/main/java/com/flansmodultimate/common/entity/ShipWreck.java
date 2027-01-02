package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.CrashMotion;
import com.flansmodultimate.api.driveables.DriveableAttitude;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.autopilot.FlightHull;
import com.flansmodultimate.common.driveables.damage.AircraftCrashPhysics;
import com.flansmodultimate.common.driveables.damage.ShipCrashPhysics;
import com.flansmodultimate.common.driveables.damage.ShipCrashPhysics.Contact;
import com.flansmodultimate.common.driveables.damage.ShipCrashPhysics.Handling;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.PlaneType;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A ship held up by repulsors going down, crippled or dead, as {@link ShipCrashPhysics} works out. It looks for the ground
 * along its whole keel, as the collision box at its middle is far too small for that.
 */
final class ShipWreck
{
    /** Share of its list a ship takes that has lost nothing on either side. */
    private static final double UNDAMAGED_LIST = 0.6D;
    /** Share of its list and turn rate that a damaged ship hangs to its side with while it is still flown. */
    private static final double HANGING = 0.4D;
    /** How far below the keel the ground is looked for, in blocks. */
    private static final double SEARCH = 2D;
    /** Places of the keel closer together than this share of its length are looked at once. */
    private static final double SPACING = 0.04D;

    /** A place of the keel, in blocks from the position of the ship. */
    private record Point(double ahead, double side, double height, double lowest)
    {}

    private final Driveable ship;
    private final DriveableType type;
    private final Handling handling;
    private final List<Point> keel;
    private final boolean[] struck;
    private final double halfLength;
    private final double halfWidth;
    private Vec3 rotation = Vec3.ZERO;
    private boolean lying;
    private boolean touching;

    private ShipWreck(Driveable ship, DriveableType type)
    {
        this.ship = ship;
        this.type = type;
        FlightHull hull = FlightHull.of(type);
        halfLength = hull.halfLength();
        halfWidth = hull.halfWidth();
        double stern = hull.parts().stream().mapToDouble(FlightHull.Part::minAhead).min().orElse(-halfLength);
        double bow = hull.parts().stream().mapToDouble(FlightHull.Part::maxAhead).max().orElse(halfLength);
        handling = Handling.of(bow - stern);
        keel = keelOf(hull, SPACING * handling.length());
        struck = new boolean[keel.size()];
    }

    /** @return the ship going down, the given one if it still fits, or {@code null} for anything that is not held up by repulsors */
    @Nullable
    static ShipWreck of(Driveable driveable, @Nullable ShipWreck known)
    {
        DriveableType type = driveable.getConfigType();
        if (known != null && known.type == type)
            return known;
        return isShip(type) ? new ShipWreck(driveable, type) : null;
    }

    static boolean isShip(@Nullable DriveableType type)
    {
        return type instanceof PlaneType plane && plane.isHasHover();
    }

    private static List<Point> keelOf(FlightHull hull, double spacing)
    {
        double bearing = hull.bearingHeight();
        List<Point> points = new ArrayList<>();
        for (FlightHull.Part part : hull.parts())
        {
            double middle = (part.minAhead() + part.maxAhead()) / 2D;
            for (double ahead : new double[] {part.minAhead(), middle, part.maxAhead()})
            {
                add(points, new Point(ahead, part.minSide(), Math.max(part.bottom(), bearing), part.bottom()), spacing);
                add(points, new Point(ahead, part.maxSide(), Math.max(part.bottom(), bearing), part.bottom()), spacing);
            }
        }
        return points;
    }

    /** Adds a place, or keeps the lower of two that are close together. */
    private static void add(List<Point> points, Point point, double spacing)
    {
        for (int i = 0; i < points.size(); i++)
        {
            Point other = points.get(i);
            if (Math.hypot(other.ahead - point.ahead, other.side - point.side) < spacing)
            {
                if (point.lowest < other.lowest)
                    points.set(i, point);
                return;
            }
        }
        points.add(point);
    }

    double length()
    {
        return handling.length();
    }

    /**
     * The roll that damage to one side gives a ship that can still be flown. Its repulsors hold it up, so it only hangs to
     * that side, slowly for its size and never further than a part of the list it sinks with; the pilot can hold it level.
     *
     * @param imbalance
     *            how much better its left side is than its right, from -1 to 1
     * @return degrees a tick, positive to the right
     */
    float pull(float imbalance)
    {
        double over = attitude().roll() * Math.signum(imbalance);
        return over >= handling.list() * HANGING ? 0F : (float) (imbalance * handling.turnRate() * HANGING);
    }

    /** Forgets its turning, as when it gets its controls back. */
    void steady()
    {
        rotation = Vec3.ZERO;
    }

    /** The impact of a ship that was already on the ground has been shown. */
    void markStruck()
    {
        Arrays.fill(struck, true);
    }

    /** Turns the ship by one tick in the air. @return its new velocity. Deterministic, so a predicting client keeps in step. */
    Vec3 fall(Vec3 velocity, double gravity)
    {
        return step(velocity, gravity, List.of());
    }

    /**
     * Turns the ship by one tick, resting on whatever ground its keel finds. Server side.
     *
     * @param impacts
     *            takes the places that strike the ground for the first time
     * @return its new velocity
     */
    Vec3 settle(Vec3 velocity, double gravity, List<Vec3> impacts)
    {
        DriveableAttitude attitude = attitude();
        Vec3 right = attitude.front().cross(attitude.roof());
        List<Contact> contacts = new ArrayList<>();
        boolean bow = false;
        boolean stern = false;
        for (int i = 0; i < keel.size(); i++)
        {
            Point point = keel.get(i);
            Vec3 at = ship.position().add(attitude.front().scale(point.ahead)).add(right.scale(point.side)).add(attitude.roof().scale(point.lowest));
            double ground = groundAt(at);
            if (Double.isNaN(ground) || ground <= at.y)
                continue;
            if (!struck[i])
            {
                struck[i] = true;
                impacts.add(new Vec3(at.x, ground, at.z));
            }
            // What reaches further down than the rest of the underside digs itself in and bears nothing.
            double depth = ground - at.y - attitude.roof().y * (point.height - point.lowest);
            if (depth <= 0D)
                continue;
            contacts.add(new Contact(point.ahead / halfLength, point.side / halfWidth, depth));
            bow |= point.ahead >= 0D;
            stern |= point.ahead <= 0D;
        }
        lying = bow && stern;
        touching = bow || stern;
        return step(velocity, gravity, contacts);
    }

    /** @return whether the ground holds up both its ends */
    boolean isLying()
    {
        return lying;
    }

    /** @return whether the ground holds up any part of it */
    boolean isTouching()
    {
        return touching;
    }

    private Vec3 step(Vec3 velocity, double gravity, List<Contact> contacts)
    {
        CrashMotion next = ShipCrashPhysics.step(new CrashMotion(velocity, rotation), attitude(), handling, lowSide(), gravity, contacts);
        rotation = next.rotation();
        AircraftCrashPhysics.Angles turned = AircraftCrashPhysics.turn(ship::attitudeAt, new AircraftCrashPhysics.Angles(ship.getYaw(), ship.getPitch(), ship.getRoll()), rotation);
        ship.setOrientation(turned.yaw(), turned.pitch(), turned.roll());
        return next.velocity();
    }

    private DriveableAttitude attitude()
    {
        return ship.attitudeAt(ship.getYaw(), ship.getPitch(), ship.getRoll());
    }

    /** It goes over to the side it has lost most on. */
    private double lowSide()
    {
        boolean left = hasLost(EnumDriveablePart.LEFT_WING);
        boolean right = hasLost(EnumDriveablePart.RIGHT_WING);
        if (left != right)
            return left ? -1D : 1D;
        return ship.isWreckMirrored() ? -UNDAMAGED_LIST : UNDAMAGED_LIST;
    }

    private boolean hasLost(EnumDriveablePart part)
    {
        DriveablePart state = ship.getDriveableData() == null ? null : ship.getDriveableData().getPart(part);
        return state != null && state.isDestroyed();
    }

    /** @return the height of the ground, or of the hull of another ship, at a place of the keel, or {@code NaN} if there is none or it is not loaded */
    private double groundAt(Vec3 at)
    {
        Level level = ship.level();
        if (!level.hasChunkAt(BlockPos.containing(at)))
            return Double.NaN;
        Vec3 from = new Vec3(at.x, Math.max(at.y, ship.getY()) + 1D, at.z);
        BlockHitResult hit = ship.clipTerrain(from, at.subtract(0D, SEARCH, 0D), ClipContext.Fluid.NONE);
        return hit == null ? Double.NaN : hit.getLocation().y;
    }
}
