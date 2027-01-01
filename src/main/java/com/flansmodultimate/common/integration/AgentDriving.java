package com.flansmodultimate.common.integration;

import com.flansmodultimate.api.driveables.DriveControl;
import com.flansmodultimate.api.equipment.WeaponBallistics;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Set;

/**
 * The keys a mob an agent commands holds to take a driveable somewhere over open ground, and where it has to point a gun
 * for its rounds to land. It knows no paths and no traffic, which the NPC drivers of the CustomNPCs addon do. Angles are
 * in degrees, positive to the right; distances in blocks, speeds in blocks per tick. No world access.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AgentDriving
{
    static final double STOPPED = 0.02D;
    /** Degrees off its way within which a driveable does not steer. */
    private static final float ON_COURSE = 4F;
    /** Degrees off beyond which a tracked vehicle turns on the spot, and a wheeled one takes the turn slowly. */
    private static final float SHARP_TURN = 45F;
    /** Fastest a wheeled vehicle takes a sharp turn; it has to roll, or it does not turn at all. */
    private static final double TURN_SPEED = 0.25D;
    /** Ticks of travel ahead of its goal at which a vehicle and a ship let go of the throttle. */
    private static final double COAST = 15D;
    private static final double SHIP_COAST = 90D;
    /** Ticks a round is followed; one that takes longer is out of reach. */
    private static final int LONGEST_FLIGHT = 200;

    /**
     * @param off
     *            degrees its goal lies off its heading
     * @param remaining
     *            blocks left to where it should stop
     * @param speed
     *            along its heading, negative in reverse
     */
    record Situation(float off, double remaining, double speed, boolean tracked, boolean ship)
    {}

    static Set<DriveControl> drive(Situation situation)
    {
        double speed = Math.abs(situation.speed());
        if (situation.remaining() <= 0D)
            return stop(situation.speed());
        Set<DriveControl> controls = turn(situation.off(), situation.speed(), situation.tracked());
        boolean sharp = Math.abs(situation.off()) > SHARP_TURN;
        if (situation.remaining() < speed * (situation.ship() ? SHIP_COAST : COAST))
            return controls;
        if (!sharp || situation.ship() || !situation.tracked() && situation.speed() < TURN_SPEED)
            controls.add(DriveControl.FORWARD);
        return controls;
    }

    /** Backs away from what holds it, turning its front towards the goal: the first half of a three-point turn. */
    static Set<DriveControl> backAway(float off, double speed, boolean tracked)
    {
        Set<DriveControl> controls = turn(off, speed, tracked);
        controls.add(DriveControl.BACKWARD);
        return controls;
    }

    /** A mecha steps to any side without turning. */
    static Set<DriveControl> walk(float off, double remaining)
    {
        Set<DriveControl> controls = EnumSet.noneOf(DriveControl.class);
        if (remaining <= 0D)
            return controls;
        float aside = Math.abs(off);
        if (aside < 67.5F)
            controls.add(DriveControl.FORWARD);
        else if (aside > 112.5F)
            controls.add(DriveControl.BACKWARD);
        if (aside > 22.5F && aside < 157.5F)
            controls.add(off > 0F ? DriveControl.RIGHT : DriveControl.LEFT);
        return controls;
    }

    static Set<DriveControl> stop(double speed)
    {
        return Math.abs(speed) > STOPPED ? EnumSet.of(DriveControl.BRAKE) : EnumSet.noneOf(DriveControl.class);
    }

    /** Turns where it stands or as it rolls. A wheeled vehicle rolling backward turns the other way round, as a car does. */
    static Set<DriveControl> turn(float off, double speed, boolean tracked)
    {
        Set<DriveControl> controls = EnumSet.noneOf(DriveControl.class);
        if (Math.abs(off) < ON_COURSE)
            return controls;
        boolean right = off > 0F;
        if (!tracked && speed < -STOPPED)
            right = !right;
        controls.add(right ? DriveControl.RIGHT : DriveControl.LEFT);
        return controls;
    }

    /** @return degrees from one horizontal direction to another, positive to the right */
    public static float off(Vec3 heading, Vec3 way)
    {
        return Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-way.x, way.z) - Math.atan2(-heading.x, heading.z)));
    }

    /**
     * Where to point a gun so that its rounds come down on the target: above it by what they fall on the way. It does not
     * lead a moving target.
     */
    public static Vec3 aimPoint(Vec3 muzzle, Vec3 target, WeaponBallistics ballistics)
    {
        double distance = muzzle.distanceTo(target);
        if (ballistics.speed() <= 0D || ballistics.gravity() <= 0D)
            return target;
        double retention = ballistics.drag(distance);
        double speed = ballistics.speed();
        double travelled = 0D;
        double sinking = 0D;
        double fallen = 0D;
        for (int tick = 0; tick < LONGEST_FLIGHT && travelled < distance; tick++)
        {
            // Only the share of the last tick it takes to get there counts, or a fast shell is aimed a whole tick too high.
            double share = speed <= 0D ? 1D : Math.min(1D, (distance - travelled) / speed);
            travelled += speed;
            fallen += sinking * share;
            speed *= retention;
            sinking = sinking * retention + ballistics.gravity();
        }
        return target.add(0D, fallen, 0D);
    }
}
