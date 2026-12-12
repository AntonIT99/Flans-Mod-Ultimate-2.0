package com.flansmodultimate.common.guns;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The Labjac fork's {@code DroneFlightController}: a manually guided round flown as a small rotorcraft. The pilot's aim is the cyclic, a
 * look below the horizon tilting the drone forward along its heading, and turns its heading toward where they look; the climb and sink
 * keys work the collective, which holds the height at its middle; the yaw keys turn it; the hover key holds it where it is. A drone
 * whose controller is gone flies on its last commands for {@link RotorcraftDroneTuning#getControllerGraceTicks()}, then hovers for
 * {@link RotorcraftDroneTuning#getLossHoverTicks()}, then descends, self-destructs or falls as {@link RotorcraftDroneTuning#getLossBehavior()}
 * says.
 *
 * <p>
 * One instance per round, ticked on the server. Velocities are in blocks per tick; yaw follows the round's {@code atan2(x, z)} convention.
 * </p>
 */
public final class RotorcraftDroneFlight
{
    private static final double GRAVITY = 0.05D;
    private static final double BASE_THRUST = 0.067D;
    private static final double BASE_LIFT_MULTIPLIER = 2.15D;
    /** Rotor power a launched drone starts with, enough to arrest its spawn drop. */
    private static final float LAUNCH_ROTOR_POWER = 0.8F;
    private static final float DESCENT_ROTOR_POWER = 0.55F;
    private static final float DESCENT_COLLECTIVE = 0.25F;
    private static final float NEUTRAL_COLLECTIVE = 0.5F;

    private float rotorPower;
    private float collective;
    private double headingX;
    private double headingZ = 1D;
    private float yaw;
    private float pitch;
    private float roll;
    private boolean initialized;
    private boolean hoverLatched;
    private boolean hoverKeyDown;
    private Vec3 hoverPoint = Vec3.ZERO;
    private int controllerLossTicks;

    /**
     * One tick of the pilot's commands, the last they gave while their controller is gone.
     *
     * @param controllerValid
     *            whether the pilot still controls the drone this tick
     * @param aim
     *            where the pilot looks
     * @param climb
     *            the collective keys, from {@code -1} sink to {@code 1} climb
     * @param yawRight
     *            the yaw keys, from {@code -1} left to {@code 1} right
     * @param hover
     *            whether the hover key is held; pressing it toggles the hover
     */
    public record Commands(boolean controllerValid, Vec3 aim, float climb, float yawRight, boolean hover)
    {}

    /** The round as it flies into this tick. */
    public record Body(Vec3 position, Vec3 velocity, float yaw, float pitch, double dragInAir)
    {}

    /**
     * The round after this tick.
     *
     * @param roll
     *            the bank shown on the model
     * @param selfDestruct
     *            whether the drone removes itself now
     */
    public record Step(Vec3 velocity, float yaw, float pitch, float roll, boolean selfDestruct)
    {}

    public Step step(RotorcraftDroneTuning tuning, Commands commands, Body body)
    {
        initialize(tuning, body);
        controllerLossTicks = commands.controllerValid() ? 0 : controllerLossTicks + 1;
        int grace = tuning.getControllerGraceTicks();
        boolean useLastCommand = commands.controllerValid() || controllerLossTicks <= grace;

        boolean hoverPressed = commands.controllerValid() && commands.hover();
        if (hoverPressed && !hoverKeyDown)
            setHover(!hoverLatched, body.position());
        hoverKeyDown = hoverPressed;

        boolean failsafeHover = !useLastCommand && controllerLossTicks <= grace + tuning.getLossHoverTicks();
        if (failsafeHover && !hoverLatched)
            setHover(true, body.position());

        RotorcraftDroneTuning.LossBehavior loss = tuning.getLossBehavior();
        boolean lost = !useLastCommand && !failsafeHover;
        boolean ballistic = lost && loss == RotorcraftDroneTuning.LossBehavior.BALLISTIC;
        boolean descend = lost && !ballistic;
        if (lost)
            hoverLatched = false;
        if (lost && loss == RotorcraftDroneTuning.LossBehavior.SELF_DESTRUCT && controllerLossTicks >= tuning.getLossSelfDestructTicks())
            return new Step(body.velocity(), yaw, pitch, roll, true);

        float rotorTarget = ballistic ? 0F : descend ? DESCENT_ROTOR_POWER : 1F;
        float spool = rotorTarget > rotorPower ? tuning.getRotorSpoolUp() : tuning.getRotorSpoolDown();
        rotorPower = Mth.clamp(rotorPower + Mth.clamp(rotorTarget - rotorPower, -spool, spool), 0F, 1F);

        if (ballistic)
        {
            double drag = body.dragInAir();
            Vec3 velocity = body.velocity();
            updateAttitude(tuning, 0F, 0F);
            return new Step(finite(new Vec3(velocity.x * drag, velocity.y * drag - tuning.getGravity(), velocity.z * drag)), yaw, pitch, roll, false);
        }

        steer(tuning, commands, hoverLatched || failsafeHover || descend);

        float collectiveTarget;
        if (hoverLatched || failsafeHover)
            collectiveTarget = NEUTRAL_COLLECTIVE;
        else if (descend)
            collectiveTarget = DESCENT_COLLECTIVE;
        else
            collectiveTarget = Mth.clamp(NEUTRAL_COLLECTIVE + commands.climb() * 0.5F, 0F, 1F);
        collective = Mth.clamp(collective + Mth.clamp(collectiveTarget - collective, -tuning.getCollectiveRate(), tuning.getCollectiveRate()), 0F, 1F);

        Vec3 velocity = lift(tuning, body.velocity());
        if (hoverLatched || failsafeHover)
            velocity = hoverCorrection(tuning, body.position(), velocity);
        return new Step(finite(limit(tuning, drag(tuning, velocity))), yaw, pitch, roll, false);
    }

    /** The heading turns toward the aim at the yaw response and the yaw keys' rate; the aim tilts the airframe unless it is levelled. */
    private void steer(RotorcraftDroneTuning tuning, Commands commands, boolean level)
    {
        Vec3 aim = commands.aim().lengthSqr() < 1.0E-6D ? new Vec3(1D, 0D, 0D) : commands.aim().normalize();
        float desiredPitch = Mth.clamp((float) Math.toDegrees(-Math.asin(Mth.clamp(aim.y, -1D, 1D))), -tuning.getMaxPitch(), tuning.getMaxPitch());
        float desiredRoll = 0F;
        float aimYawStep = 0F;
        if (Math.sqrt(aim.x * aim.x + aim.z * aim.z) > 0.001D)
        {
            float headingError = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(aim.x, aim.z)) - yaw);
            // The aim owns the intended heading, as a helicopter's cyclic does, at a bounded rate so the drone never snaps round.
            aimYawStep = Mth.clamp(headingError * tuning.getYawResponse(), -tuning.getMaxYawRate(), tuning.getMaxYawRate());
            desiredRoll = Mth.clamp(headingError, -tuning.getMaxRoll(), tuning.getMaxRoll());
        }
        if (level)
        {
            desiredPitch = 0F;
            desiredRoll = 0F;
        }
        float yawStep = Mth.clamp(aimYawStep + commands.yawRight() * tuning.getMaxYawRate(), -tuning.getMaxYawRate(), tuning.getMaxYawRate());
        yaw = Mth.wrapDegrees(yaw + yawStep);
        headingX = Math.sin(Math.toRadians(yaw));
        headingZ = Math.cos(Math.toRadians(yaw));
        updateAttitude(tuning, desiredPitch, desiredRoll);
    }

    /** The fork's port of the Flan's helicopter lift: half collective is neutral, and the tilt turns the same rotor force sideways. */
    private Vec3 lift(RotorcraftDroneTuning tuning, Vec3 velocity)
    {
        double pitchRadians = Math.toRadians(pitch);
        double rollRadians = Math.toRadians(roll);
        double forwardTilt = Math.sin(pitchRadians);
        double sideTilt = Math.sin(rollRadians);
        double verticalLift = Math.cos(pitchRadians) * Math.cos(rollRadians);
        double thrust = BASE_THRUST * (tuning.getLiftMultiplier() / BASE_LIFT_MULTIPLIER) * rotorPower;
        double upwards = collective < NEUTRAL_COLLECTIVE ? GRAVITY * collective * 2D : collective * thrust + (GRAVITY - thrust / 2D);
        double rightX = headingZ;
        double rightZ = -headingX;
        return velocity.add(upwards * (headingX * forwardTilt + rightX * sideTilt) * 0.5D, upwards * verticalLift - GRAVITY,
            upwards * (headingZ * forwardTilt + rightZ * sideTilt) * 0.5D);
    }

    private Vec3 hoverCorrection(RotorcraftDroneTuning tuning, Vec3 position, Vec3 velocity)
    {
        double maxHorizontal = tuning.getMaxHorizontalSpeed();
        double desiredX = Mth.clamp((hoverPoint.x - position.x) * tuning.getHoverHorizontalGain(), -maxHorizontal, maxHorizontal);
        double desiredZ = Mth.clamp((hoverPoint.z - position.z) * tuning.getHoverHorizontalGain(), -maxHorizontal, maxHorizontal);
        double desiredY = Mth.clamp((hoverPoint.y - position.y) * tuning.getHoverAltitudeGain(), -tuning.getMaxDescentSpeed(), tuning.getMaxClimbSpeed());
        double acceleration = tuning.getHorizontalAcceleration();
        double authority = rotorPower;
        return new Vec3(velocity.x + Mth.clamp(desiredX - velocity.x, -acceleration, acceleration) * authority,
            velocity.y + (desiredY - velocity.y) * tuning.getVerticalResponse() * authority, velocity.z + Mth.clamp(desiredZ - velocity.z, -acceleration, acceleration) * authority);
    }

    /** The helicopter drag split: {@code DroneForwardDrag} stands for the helicopter's drag. */
    private static Vec3 drag(RotorcraftDroneTuning tuning, Vec3 velocity)
    {
        double heliDrag = Mth.clamp(1D - 5D * tuning.getForwardDrag(), 0.5D, 1D);
        double horizontal = 1D - (1D - heliDrag) / 5D;
        return new Vec3(velocity.x * horizontal, velocity.y * heliDrag, velocity.z * horizontal);
    }

    private static Vec3 limit(RotorcraftDroneTuning tuning, Vec3 velocity)
    {
        double horizontal = velocity.horizontalDistance();
        double scale = horizontal > tuning.getMaxHorizontalSpeed() ? tuning.getMaxHorizontalSpeed() / horizontal : 1D;
        return new Vec3(velocity.x * scale, Mth.clamp(velocity.y, -tuning.getMaxDescentSpeed(), tuning.getMaxClimbSpeed()), velocity.z * scale);
    }

    private void setHover(boolean enabled, Vec3 position)
    {
        hoverLatched = enabled;
        if (enabled)
            hoverPoint = position;
    }

    /** On the first tick the drone takes its heading from its launch and its rotors from the launch power. */
    private void initialize(RotorcraftDroneTuning tuning, Body body)
    {
        if (initialized)
            return;
        Vec3 velocity = body.velocity();
        double horizontal = velocity.horizontalDistance();
        if (horizontal > 1.0E-4D)
        {
            headingX = velocity.x / horizontal;
            headingZ = velocity.z / horizontal;
            yaw = (float) Math.toDegrees(Math.atan2(headingX, headingZ));
        }
        else
        {
            yaw = body.yaw();
            headingX = Math.sin(Math.toRadians(yaw));
            headingZ = Math.cos(Math.toRadians(yaw));
        }
        pitch = Mth.clamp(body.pitch(), -tuning.getMaxPitch(), tuning.getMaxPitch());
        roll = 0F;
        rotorPower = LAUNCH_ROTOR_POWER;
        collective = NEUTRAL_COLLECTIVE;
        initialized = true;
    }

    private void updateAttitude(RotorcraftDroneTuning tuning, float desiredPitch, float desiredRoll)
    {
        pitch += (desiredPitch - pitch) * tuning.getPitchResponse();
        roll += (desiredRoll - roll) * tuning.getRollResponse();
    }

    private static Vec3 finite(Vec3 velocity)
    {
        return Double.isFinite(velocity.x) && Double.isFinite(velocity.y) && Double.isFinite(velocity.z) ? velocity : Vec3.ZERO;
    }
}
