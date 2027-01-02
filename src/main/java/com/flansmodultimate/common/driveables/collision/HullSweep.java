package com.flansmodultimate.common.driveables.collision;

import com.flansmodultimate.common.driveables.EnumDriveablePart;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Movement of one posed hull against another that stands still.
 *
 * <p>
 * Both consist of convex shapes, which are compared with the separating axis theorem. Besides the axes that do for a box, it
 * needs the edges of one shape crossed with those of the other. Shapes that overlap at the start do not stop the movement, but
 * let it only lead out.
 * </p>
 */
final class HullSweep
{
    /** Distance kept between two hulls, so that a contact is none of overlapping shapes in the next tick. */
    static final double SKIN = 2.0E-3D;
    private static final double EPSILON = DriveableHullGeometry.CONTACT_EPSILON;
    private static final double PARALLEL = 1.0E-9D;
    private static final int MAX_SLIDES = 5;
    private static final int MAX_PUSHES = 4;

    /**
     * What is left of a movement.
     *
     * @param motion
     *            the movement along the hull
     * @param contact
     *            the contact met with the highest closing speed, null without any
     * @param stands
     *            whether one of the contacts bears the mover from below
     */
    record Slide(Vec3 motion, @Nullable Contact contact, boolean stands)
    {}

    /**
     * @param normal
     *            direction from the hull to the mover
     * @param closing
     *            how fast the mover moved against the hull, in blocks per tick
     * @param place
     *            middle of the region where both touch
     */
    record Contact(Vec3 normal, double closing, EnumDriveablePart moverPart, EnumDriveablePart hullPart, Vec3 place)
    {}

    private final DriveableHullGeometry mover;
    private final DriveableHullGeometry hull;
    private final List<Integer> moverShapes = new ArrayList<>();
    private final List<Integer> hullShapes = new ArrayList<>();

    // The pair compared last
    private double offsetX;
    private double offsetY;
    private double offsetZ;
    private double motionX;
    private double motionY;
    private double motionZ;
    private boolean overlapping;
    private double depth;
    private double enter;
    private double exit;
    private double normalX;
    private double normalY;
    private double normalZ;

    /**
     * @param moving
     *            the parts of the mover that count
     * @param reach
     *            how far the mover may get from its pose, in blocks
     */
    HullSweep(DriveableHullGeometry mover, DriveableHullGeometry hull, Predicate<EnumDriveablePart> moving, double reach)
    {
        this.mover = mover;
        this.hull = hull;
        if (!mover.hasActiveShapes() || !hull.hasActiveShapes())
            return;
        double[] all = mover.totalBounds();
        for (int shape = 0; shape < hull.shapeCount(); shape++)
        {
            if (hull.isActive(shape) && overlaps(hull.bounds(shape), all, reach))
                hullShapes.add(shape);
        }
        all = hull.totalBounds();
        for (int shape = 0; shape < mover.shapeCount() && !hullShapes.isEmpty(); shape++)
        {
            if (mover.isActive(shape) && moving.test(mover.part(shape)) && overlaps(mover.bounds(shape), all, reach))
                moverShapes.add(shape);
        }
    }

    /** @return whether nothing of the two can touch */
    boolean isEmpty()
    {
        return moverShapes.isEmpty() || hullShapes.isEmpty();
    }

    /**
     * The shortest ways out of the hull, one after the other, the deepest shape first.
     *
     * @param offset
     *            how far the mover is from its pose
     * @param limit
     *            longest way
     */
    Vec3 push(Vec3 offset, double limit)
    {
        Vec3 total = Vec3.ZERO;
        double left = limit;
        for (int attempt = 0; attempt < MAX_PUSHES && left > 0D; attempt++)
        {
            Vec3 deepest = deepestWayOut(offset.add(total));
            double length = deepest.length();
            if (length <= EPSILON)
                break;
            double step = Math.min(left, length + SKIN);
            total = total.add(deepest.scale(step / length));
            left -= step;
        }
        return total;
    }

    /** @return the way out of the shape the mover is in deepest, zero when it is in none */
    Vec3 deepestWayOut(Vec3 offset)
    {
        Vec3 way = Vec3.ZERO;
        double deepest = EPSILON;
        for (int moverShape : moverShapes)
        {
            for (int hullShape : hullShapes)
            {
                if (compare(moverShape, hullShape, offset, Vec3.ZERO) && overlapping && depth > deepest)
                {
                    deepest = depth;
                    way = new Vec3(normalX, normalY, normalZ).scale(depth);
                }
            }
        }
        return way;
    }

    /** Moves the mover until it meets the hull, and then along it. */
    Slide slide(Vec3 offset, Vec3 motion)
    {
        Vec3 done = Vec3.ZERO;
        Vec3 left = motion;
        Contact hardest = null;
        boolean stands = false;
        List<Vec3> normals = new ArrayList<>(MAX_SLIDES);
        for (int attempt = 0; attempt < MAX_SLIDES && left.lengthSqr() > PARALLEL * PARALLEL; attempt++)
        {
            Hit hit = nearest(offset.add(done), left);
            if (hit == null)
            {
                done = done.add(left);
                break;
            }
            Vec3 normal = hit.normal();
            double closing = -motion.dot(normal);
            if (hardest == null || closing > hardest.closing())
                hardest = new Contact(normal, closing, mover.part(hit.moverShape()), hull.part(hit.hullShape()), place(hit, offset.add(done)));
            stands |= normal.y >= DriveableHullGeometry.MIN_SUPPORT_NORMAL_Y;
            done = done.add(left.scale(hit.time()));
            left = along(left.scale(1D - hit.time()), normal, normals);
            normals.add(normal);
        }
        return new Slide(done, hardest, stands);
    }

    /** What is left of a movement that may lead against none of the surfaces met. */
    private static Vec3 along(Vec3 motion, Vec3 normal, List<Vec3> earlier)
    {
        Vec3 slid = motion.subtract(normal.scale(Math.min(0D, motion.dot(normal))));
        for (Vec3 other : earlier)
        {
            if (slid.dot(other) >= -PARALLEL)
                continue;
            // Into a corner, only the way along its edge is open.
            Vec3 edge = normal.cross(other);
            if (edge.lengthSqr() < PARALLEL)
                return Vec3.ZERO;
            edge = edge.normalize();
            slid = edge.scale(motion.dot(edge));
            for (Vec3 third : earlier)
            {
                if (slid.dot(third) < -PARALLEL)
                    return Vec3.ZERO;
            }
            return slid;
        }
        return slid;
    }

    private record Hit(double time, Vec3 normal, int moverShape, int hullShape)
    {}

    @Nullable
    private Hit nearest(Vec3 offset, Vec3 motion)
    {
        Hit nearest = null;
        for (int moverShape : moverShapes)
        {
            for (int hullShape : hullShapes)
            {
                if (!compare(moverShape, hullShape, offset, motion))
                    continue;
                double against = -(normalX * motionX + normalY * motionY + normalZ * motionZ);
                if (against <= PARALLEL)
                    continue;
                double time = overlapping ? 0D : Math.max(0D, enter - SKIN / against);
                if (nearest == null || time < nearest.time())
                    nearest = new Hit(time, new Vec3(normalX, normalY, normalZ), moverShape, hullShape);
            }
        }
        return nearest;
    }

    private Vec3 place(Hit hit, Vec3 offset)
    {
        double[] a = mover.bounds(hit.moverShape());
        double[] b = hull.bounds(hit.hullShape());
        return new Vec3(middle(a, b, 0, offset.x), middle(a, b, 1, offset.y), middle(a, b, 2, offset.z));
    }

    private static double middle(double[] a, double[] b, int axis, double offset)
    {
        return (Math.max(a[axis] + offset, b[axis]) + Math.min(a[axis + 3] + offset, b[axis + 3])) * 0.5D;
    }

    /**
     * Compares two shapes, the first of which starts at the offset from its pose and moves. What came out is in the fields.
     *
     * @return whether they overlap at the start, or meet on the way
     */
    private boolean compare(int moverShape, int hullShape, Vec3 offset, Vec3 motion)
    {
        double[] a = mover.bounds(moverShape);
        double[] b = hull.bounds(hullShape);
        if (separate(a, b, 0, offset.x, motion.x) || separate(a, b, 1, offset.y, motion.y) || separate(a, b, 2, offset.z, motion.z))
            return false;
        offsetX = offset.x;
        offsetY = offset.y;
        offsetZ = offset.z;
        motionX = motion.x;
        motionY = motion.y;
        motionZ = motion.z;
        overlapping = true;
        depth = Double.POSITIVE_INFINITY;
        enter = Double.NEGATIVE_INFINITY;
        exit = Double.POSITIVE_INFINITY;
        double[] moving = mover.vertices(moverShape);
        double[] still = hull.vertices(hullShape);
        return faces(hull, hullShape, moving, still) && faces(mover, moverShape, moving, still) && edges(moving, still);
    }

    private static boolean separate(double[] a, double[] b, int axis, double offset, double motion)
    {
        return a[axis + 3] + offset + Math.max(0D, motion) < b[axis] || a[axis] + offset + Math.min(0D, motion) > b[axis + 3];
    }

    private boolean faces(DriveableHullGeometry geometry, int shape, double[] moving, double[] still)
    {
        double[] axes = geometry.axes(shape);
        for (int axis = 0; axis < geometry.faceAxisCount(shape); axis++)
        {
            if (!project(axes[axis * 3], axes[axis * 3 + 1], axes[axis * 3 + 2], moving, still))
                return false;
        }
        return true;
    }

    private boolean edges(double[] moving, double[] still)
    {
        for (int[] first : DriveableHullGeometry.EDGES)
        {
            double ax = edge(moving, first, 0);
            double ay = edge(moving, first, 1);
            double az = edge(moving, first, 2);
            double lengthA = ax * ax + ay * ay + az * az;
            for (int[] second : DriveableHullGeometry.EDGES)
            {
                double bx = edge(still, second, 0);
                double by = edge(still, second, 1);
                double bz = edge(still, second, 2);
                double x = ay * bz - az * by;
                double y = az * bx - ax * bz;
                double z = ax * by - ay * bx;
                double square = x * x + y * y + z * z;
                // Edges that run nearly alike say nothing that the faces do not.
                if (square <= 1.0E-6D * lengthA * (bx * bx + by * by + bz * bz))
                    continue;
                double length = Math.sqrt(square);
                if (!project(x / length, y / length, z / length, moving, still))
                    return false;
            }
        }
        return true;
    }

    private static double edge(double[] points, int[] edge, int axis)
    {
        return points[edge[1] * 3 + axis] - points[edge[0] * 3 + axis];
    }

    /** @return false when the shapes stay apart along this axis */
    private boolean project(double x, double y, double z, double[] moving, double[] still)
    {
        double shift = x * offsetX + y * offsetY + z * offsetZ;
        double minA = Double.POSITIVE_INFINITY;
        double maxA = Double.NEGATIVE_INFINITY;
        double minB = Double.POSITIVE_INFINITY;
        double maxB = Double.NEGATIVE_INFINITY;
        for (int point = 0; point < 24; point += 3)
        {
            double a = x * moving[point] + y * moving[point + 1] + z * moving[point + 2] + shift;
            double b = x * still[point] + y * still[point + 1] + z * still[point + 2];
            minA = Math.min(minA, a);
            maxA = Math.max(maxA, a);
            minB = Math.min(minB, b);
            maxB = Math.max(maxB, b);
        }
        double along = maxB - minA;
        double against = maxA - minB;
        boolean touching = along > EPSILON && against > EPSILON;
        double speed = x * motionX + y * motionY + z * motionZ;
        if (!touching)
        {
            // From here on, only the axis entered last counts.
            overlapping = false;
            if (Math.abs(speed) < PARALLEL)
                return false;
        }
        else if (overlapping && Math.min(along, against) < depth - PARALLEL)
        {
            depth = Math.min(along, against);
            double sign = along < against ? 1D : -1D;
            setNormal(x * sign, y * sign, z * sign);
        }
        if (Math.abs(speed) < PARALLEL)
            return true;
        double first = (minB + EPSILON - maxA) / speed;
        double second = (maxB - EPSILON - minA) / speed;
        double in = Math.min(first, second);
        exit = Math.min(exit, Math.max(first, second));
        if (!touching && in > enter + PARALLEL)
        {
            enter = in;
            double sign = speed > 0D ? -1D : 1D;
            setNormal(x * sign, y * sign, z * sign);
        }
        return enter < exit && enter <= 1D && exit > 0D;
    }

    private void setNormal(double x, double y, double z)
    {
        normalX = x;
        normalY = y;
        normalZ = z;
    }

    private static boolean overlaps(double[] a, double[] b, double reach)
    {
        return a[3] + reach >= b[0] && a[0] - reach <= b[3] && a[4] + reach >= b[1] && a[1] - reach <= b[4] && a[5] + reach >= b[2] && a[2] - reach <= b[5];
    }
}
