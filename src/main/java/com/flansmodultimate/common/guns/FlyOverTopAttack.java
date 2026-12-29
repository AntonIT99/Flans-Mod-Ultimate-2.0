package com.flansmodultimate.common.guns;

import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.OptionalDouble;

/**
 * The Labjac fork's fly-over top attack ({@code FlyOverTopAttack}), as of a TOW-2B: an operator-guided missile that passes a
 * vehicle closely enough steers itself over the roof and strikes straight down. No world access.
 *
 * @param acquireRange     how far ahead the missile finds a vehicle, in blocks
 * @param corridor         how far beside its course a vehicle may be, besides the vehicle's own extent, in blocks
 * @param clearance        how high above the roof it flies over, in blocks
 * @param detonationWindow how close to the point above the roof it has to pass, in blocks
 * @param turnRate         share of the way toward its aim it turns each tick
 */
public record FlyOverTopAttack(float acquireRange, float corridor, float clearance, float detonationWindow, float turnRate)
{
    /** Ticks a vehicle the missile was steered away from is left alone. */
    public static final int REJECTION_TICKS = 15;
    private static final double MAX_VEHICLE_RADIUS = 8D;
    private static final double MAX_LEAD_TICKS = 10D;
    /** Closer than this the attack is no longer called off, in blocks. */
    private static final double COMMITTED_RANGE = 8D;
    private static final double RECEDING_COSINE = -0.2D;
    private static final double OPERATOR_COSINE = 0.55D;
    private static final double TINY = 1.0E-6D;

    public FlyOverTopAttack
    {
        acquireRange = atLeast(acquireRange, 4F);
        corridor = atLeast(corridor, 0.25F);
        clearance = atLeast(clearance, 0.25F);
        detonationWindow = atLeast(detonationWindow, 0.25F);
        turnRate = Float.isFinite(turnRate) ? Mth.clamp(turnRate, 0.01F, 1F) : 0.01F;
    }

    private static float atLeast(float value, float minimum)
    {
        return Float.isFinite(value) ? Math.max(minimum, value) : minimum;
    }

    /**
     * @param toRoof        from the missile to the vehicle's roof
     * @param vehicleRadius how far the vehicle reaches from its middle, in blocks
     * @return how far along its course the missile passes the vehicle, or empty when it does not pass within the corridor
     */
    public OptionalDouble passes(Vec3 toRoof, Vec3 velocity, double vehicleRadius)
    {
        if (velocity.lengthSqr() < TINY)
            return OptionalDouble.empty();
        Vec3 toCourse = toRoof.subtract(0D, clearance, 0D);
        double along = toCourse.dot(velocity.normalize());
        if (along <= 0D || along > acquireRange)
            return OptionalDouble.empty();
        double lateralSq = Math.max(0D, toCourse.lengthSqr() - along * along);
        double allowed = corridor + Mth.clamp(vehicleRadius, 1D, MAX_VEHICLE_RADIUS);
        return lateralSq > allowed * allowed ? OptionalDouble.empty() : OptionalDouble.of(along);
    }

    /** @return the point above the roof to fly at, ahead of a moving vehicle */
    public Vec3 aim(Vec3 roof, Vec3 vehicleMotion, Vec3 position, Vec3 velocity)
    {
        Vec3 aim = roof.add(0D, clearance, 0D);
        double leadTicks = Math.min(MAX_LEAD_TICKS, aim.subtract(position).horizontalDistance() / Math.max(0.1D, velocity.horizontalDistance()));
        return aim.add(vehicleMotion.scale(leadTicks));
    }

    /** @return the velocity turned toward the aim, at the same speed */
    public Vec3 steer(Vec3 velocity, Vec3 toAim)
    {
        double speed = velocity.length();
        if (speed * speed < TINY || toAim.lengthSqr() < TINY)
            return velocity;
        Vec3 turned = velocity.normalize().lerp(toAim.normalize(), turnRate);
        return turned.lengthSqr() < TINY ? velocity : turned.normalize().scale(speed);
    }

    /** @return whether the missile passes the point above the roof closely enough this tick to strike */
    public boolean strikes(Vec3 toAim, Vec3 velocity)
    {
        double horizontalSq = velocity.x * velocity.x + velocity.z * velocity.z;
        double crossing = horizontalSq < TINY ? 0D : Mth.clamp((toAim.x * velocity.x + toAim.z * velocity.z) / horizontalSq, 0D, 1D);
        Vec3 miss = toAim.subtract(velocity.scale(crossing));
        return miss.horizontalDistanceSqr() <= detonationWindow * detonationWindow && Math.abs(miss.y) <= Math.max(1D, Math.abs(velocity.y) + clearance);
    }

    /**
     * @param operatorLook where the operator of a manually guided missile looks, or null when the missile is not theirs to steer
     * @return whether the attack is called off: the missile is flying away from the vehicle, or its operator has turned away
     */
    public static boolean isCalledOff(Vec3 toAim, Vec3 velocity, @Nullable Vec3 operatorLook)
    {
        if (toAim.lengthSqr() < COMMITTED_RANGE * COMMITTED_RANGE || velocity.lengthSqr() < TINY)
            return false;
        Vec3 direction = toAim.normalize();
        if (direction.dot(velocity.normalize()) < RECEDING_COSINE)
            return true;
        return operatorLook != null && operatorLook.lengthSqr() > TINY && direction.dot(operatorLook.normalize()) < OPERATOR_COSINE;
    }
}
