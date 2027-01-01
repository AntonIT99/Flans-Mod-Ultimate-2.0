package com.flansmodultimate.common.driveables.damage;

import com.flansmodultimate.api.driveables.CrashMotion;
import com.flansmodultimate.api.driveables.DriveableAttitude;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * How a ship comes down that engines and repulsors hold up, and not its wings.
 *
 * <p>
 * It neither spirals round a lost wing nor tumbles: its power fails, it lists to the side it was hit on, its bow sinks
 * and it goes down on the way it was flying until it ploughs into the ground. Everything takes its time from the size of
 * the ship. A gunship drops and banks within seconds, a dreadnought needs half a minute to lay itself on its side, as
 * only that makes it look as large as it is.
 * </p>
 *
 * <p>
 * In world space, pure and deterministic like {@link AircraftCrashPhysics}, whose rotation vectors it uses.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ShipCrashPhysics
{
    /** Lengths in blocks between which the handling changes from that of a gunship to that of a dreadnought. */
    private static final double SMALL = 15D;
    private static final double LARGE = 800D;
    /** Degrees a tick a ship of one block would turn at; the square root of the length slows it, as gravity makes things fall. */
    private static final double TURN_RATE = 4D;
    private static final double MAX_TURN_RATE = 1.1D;
    private static final double RESPONSE = 0.6D;
    /** Share of the angle left to go that is turned each tick at most, so that the ship eases into its list. */
    private static final double EASING = 0.04D;
    /** Turn to the low side, as a share of the turn rate. */
    private static final double DRIFT = 0.25D;
    /** Slow roll and pitch of a dead ship where nothing pulls it down, as a share of the turn rate. */
    private static final double WEIGHTLESS_ROLL = 0.25D;
    /** How much faster than in the air the ship tips over the end that stands on the ground. */
    private static final double PIVOT = 1.5D;
    /** How much of each end and side the ground holds up right at the middle; halfway to an end it holds up that end alone. */
    private static final double MIDDLE = 0.5D;
    private static final double GROUND_FRICTION = 0.4D;
    private static final double MAX_FRICTION = 0.5D;
    private static final double STILL = 0.002D;
    /** Share of the weight on the ground from which a ship that hardly moves any more lies still. */
    private static final double RESTING = 0.5D;

    /**
     * How a ship of a certain size goes down.
     *
     * @param length
     *            of the hull, in blocks
     * @param turnRate
     *            fastest it turns about any axis, in degrees a tick
     * @param response
     *            share of the gap to the wanted turn closed each tick
     * @param nose
     *            how far its bow sinks, in degrees
     * @param list
     *            how far it lays itself on its side, in degrees
     * @param weight
     *            share of gravity the failing repulsors leave
     * @param terminal
     *            fastest it comes down, in blocks a tick
     * @param airDrag
     *            speed lost each tick in the air, as a share
     * @param burial
     *            how deep its hull digs itself into the ground before that bears it, in blocks
     */
    public record Handling(double length, double turnRate, double response, double nose, double list, double weight, double terminal, double airDrag, double burial)
    {
        public static Handling of(double length)
        {
            double size = Double.isFinite(length) ? Math.max(1D, length) : 1D;
            double root = Math.sqrt(size);
            double share = Mth.clamp(Math.log(size / SMALL) / Math.log(LARGE / SMALL), 0D, 1D);
            return new Handling(size, Math.min(MAX_TURN_RATE, TURN_RATE / root), Math.min(0.15D, RESPONSE / root), Mth.lerp(share, 32D, 13D), Mth.lerp(share, 38D, 15D),
                Mth.lerp(share, 0.55D, 0.1D), Mth.lerp(share, 1.7D, 1D), Mth.lerp(share, 0.012D, 0.001D), Mth.clamp(0.02D * size, 0.25D, 10D));
        }
    }

    /**
     * A point of the keel at the ground.
     *
     * @param ahead
     *            its place from stern, -1, to bow, 1
     * @param side
     *            its place from the left, -1, to the right, 1
     * @param depth
     *            how deep it is in the ground, in blocks, negative above it
     */
    public record Contact(double ahead, double side, double depth)
    {}

    /** How deep each end and side is in the ground, in shares of the depth that bears the ship, and the deepest place of all. */
    private record Support(double bow, double stern, double left, double right, double deepest, double lever)
    {
        private static Support of(List<Contact> contacts, Handling handling)
        {
            double bow = 0D;
            double stern = 0D;
            double left = 0D;
            double right = 0D;
            double deepest = 0D;
            double lever = 0D;
            for (Contact contact : contacts)
            {
                double held = contact.depth / handling.burial;
                bow = Math.max(bow, held * hold(contact.ahead));
                stern = Math.max(stern, held * hold(-contact.ahead));
                right = Math.max(right, held * hold(contact.side));
                left = Math.max(left, held * hold(-contact.side));
                if (contact.depth > deepest)
                {
                    deepest = contact.depth;
                    lever = Math.abs(contact.ahead);
                }
            }
            return new Support(bow, stern, left, right, deepest, lever);
        }

        /** @return how well a place holds up the end that it is towards, from 0 to 1 */
        private static double hold(double towards)
        {
            return Mth.clamp(MIDDLE + towards, 0D, 1D);
        }

        private double touch()
        {
            return Math.min(1D, Math.max(bow, stern));
        }

        /** @return how much of the weight rests on the ground: all of it only once it holds up both ends */
        private double weight()
        {
            return Math.min(1D, Math.min(bow, stern));
        }

        /** @return the turn off the end and the side that are deeper, which ends once the keel lies as the ground does */
        private Vec3 tilt(Vec3 front, Vec3 right)
        {
            return right.scale(Mth.clamp(bow - stern, -1D, 1D)).add(front.scale(Mth.clamp(left - this.right, -1D, 1D)));
        }
    }

    /**
     * Advances a ship going down by one tick.
     *
     * @param motion
     *            its motion last tick
     * @param attitude
     *            where it points now
     * @param lowSide
     *            the side it lists to, from -1 for all the way to the left to 1 for all the way to the right
     * @param gravity
     *            the pull of gravity, in blocks a tick squared; 0 in space
     * @param contacts
     *            points of the keel near the ground, none in the air
     * @return its motion this tick
     */
    public static CrashMotion step(CrashMotion motion, DriveableAttitude attitude, Handling handling, double lowSide, double gravity, List<Contact> contacts)
    {
        Vec3 velocity = finite(motion.velocity());
        Vec3 front = unit(attitude.front(), new Vec3(1D, 0D, 0D));
        Vec3 roof = unit(attitude.roof(), new Vec3(0D, 1D, 0D));
        Vec3 right = unit(front.cross(roof), new Vec3(0D, 0D, 1D));
        Support support = Support.of(contacts, handling);
        boolean grounded = support.touch() > 0D;

        Vec3 wanted;
        if (grounded)
            wanted = support.tilt(front, right).scale(handling.turnRate * PIVOT);
        else if (gravity <= 0D)
            wanted = front.scale(Math.signum(lowSide)).subtract(right.scale(0.4D)).scale(handling.turnRate * WEIGHTLESS_ROLL);
        else
            wanted = sink(front, roof, right, velocity, handling, lowSide);
        Vec3 previous = finite(motion.rotation());
        Vec3 rotation = previous.add(wanted.subtract(previous).scale(Math.min(1D, handling.response * (grounded ? 2D : 1D))));
        if (grounded && wanted.lengthSqr() < STILL * STILL && rotation.lengthSqr() < STILL * STILL)
            rotation = Vec3.ZERO;
        return new CrashMotion(fall(velocity, handling, gravity, support), rotation);
    }

    /** The bow sinks the further the faster the ship goes down, while it lays itself on its side and turns that way. */
    private static Vec3 sink(Vec3 front, Vec3 roof, Vec3 right, Vec3 velocity, Handling handling, double lowSide)
    {
        double elevation = Math.toDegrees(Math.asin(Mth.clamp(front.y, -1D, 1D)));
        double bank = Math.toDegrees(Math.atan2(-right.y, roof.y));
        double nose = -handling.nose * Mth.clamp(0.25D - velocity.y / handling.terminal, 0.25D, 1D);
        double side = Mth.clamp(lowSide, -1D, 1D);
        // A turn about the right axis lifts the nose, one about the nose lowers the right side, one about the vertical turns to the left.
        return right.scale(ease(nose - elevation, handling.turnRate)).add(front.scale(ease(side * handling.list - bank, handling.turnRate)))
            .add(0D, -side * DRIFT * handling.turnRate, 0D);
    }

    private static double ease(double left, double most)
    {
        return Mth.clamp(left * EASING, -most, most);
    }

    private static Vec3 fall(Vec3 velocity, Handling handling, double gravity, Support support)
    {
        double air = gravity <= 0D ? 1D : 1D - handling.airDrag;
        double touch = support.touch();
        if (touch <= 0D)
            return new Vec3(velocity.x * air, Math.max(-handling.terminal, velocity.y * air - gravity * handling.weight), velocity.z * air);
        // A large ship ploughs on for hundreds of blocks; the deeper it is in the ground, the sooner it stops.
        double deep = Mth.clamp(support.deepest / handling.burial, 1D, 4D);
        double friction = Math.min(MAX_FRICTION, touch * deep * GROUND_FRICTION / Math.sqrt(handling.length));
        double vertical = Math.max(-handling.terminal, (Math.min(0D, velocity.y) - gravity * handling.weight) * (1D - support.weight()));
        // The end that stands on the ground stays there, so the middle comes down only as fast as the ship tips over it.
        if (support.deepest > handling.burial)
            vertical = Math.max(vertical, -Math.toRadians(handling.turnRate * PIVOT) * handling.length * 0.5D * support.lever);
        Vec3 ploughing = new Vec3(velocity.x * (1D - friction), vertical, velocity.z * (1D - friction));
        return support.weight() >= RESTING && ploughing.lengthSqr() < 1.0E-4D ? Vec3.ZERO : ploughing;
    }

    private static Vec3 unit(Vec3 vector, Vec3 fallback)
    {
        double length = vector.length();
        return length < 1.0E-9D || !Double.isFinite(length) ? fallback : vector.scale(1D / length);
    }

    private static Vec3 finite(Vec3 vector)
    {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z) ? vector : Vec3.ZERO;
    }
}
