package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.types.TypeFile;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import net.minecraft.util.Mth;

import java.util.Locale;

import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * The Labjac fork's {@code RotorcraftDroneFlight} tuning: a manually guided round flown as a small rotorcraft, with its {@code Drone*}
 * keys under the fork's limits. {@code DroneSideDrag}, {@code DroneHoverSignalThreshold} and {@code DroneNeutralForwardInput} are parsed
 * by the fork but never read there, so they are not read here.
 */
@Getter
public final class RotorcraftDroneTuning
{
    /** What the drone does once its controller has been gone past the grace and the failsafe hover. */
    public enum LossBehavior
    {
        /** Drops at reduced rotor power, levelled. */
        DESCEND,
        /** Descends, then is removed once {@code DroneControllerLossSelfDestructTicks} have passed. */
        SELF_DESTRUCT,
        /** Stops its rotors and falls with the round's drag and {@code DroneGravity}. */
        BALLISTIC;

        /** Reads the fork's {@code descend}, {@code selfdestruct} and {@code ballistic}; anything else keeps the fallback. */
        static LossBehavior parse(String value, LossBehavior fallback)
        {
            return switch (value.trim().toLowerCase(Locale.ROOT))
            {
                case "descend" -> DESCEND;
                case "selfdestruct" -> SELF_DESTRUCT;
                case "ballistic" -> BALLISTIC;
                default -> fallback;
            };
        }
    }

    private float rotorSpoolUp = 0.03F;
    private float rotorSpoolDown = 0.026F;
    private float collectiveRate = 0.05F;
    private float gravity = 0.0245F;
    private float liftMultiplier = 2.15F;
    private float horizontalAcceleration = 0.025F;
    private float forwardDrag = 0.008F;
    private float verticalResponse = 0.16F;
    private float maxHorizontalSpeed = 1.944444F;
    private float maxClimbSpeed = 0.2F;
    private float maxDescentSpeed = 0.25F;
    private float hoverHorizontalGain = 0.08F;
    private float hoverAltitudeGain = 0.08F;
    private float maxYawRate = 3F;
    private float yawResponse = 0.25F;
    private float pitchResponse = 0.18F;
    private float maxPitch = 25F;
    private float rollResponse = 0.18F;
    private float maxRoll = 25F;
    /** Ticks a lost controller's last commands still fly the drone. */
    private int controllerGraceTicks = 15;
    /** Ticks after the grace the drone holds a hover before its loss behaviour. */
    private int lossHoverTicks = 40;
    /** Ticks without a controller after which a self-destructing drone is removed. */
    private int lossSelfDestructTicks = 200;
    @Setter(AccessLevel.PACKAGE)
    private LossBehavior lossBehavior = LossBehavior.DESCEND;

    /** The fork's defaults. */
    public RotorcraftDroneTuning()
    {
        // Every field starts at the fork's default.
    }

    /** Reads the {@code Drone*} keys over the fork's defaults, each clamped to the fork's range. */
    public static RotorcraftDroneTuning read(TypeFile file)
    {
        RotorcraftDroneTuning tuning = new RotorcraftDroneTuning();
        tuning.rotorSpoolUp = read("DroneRotorSpoolUp", tuning.rotorSpoolUp, 0.001F, 1F, file);
        tuning.rotorSpoolDown = read("DroneRotorSpoolDown", tuning.rotorSpoolDown, 0.001F, 1F, file);
        tuning.collectiveRate = read("DroneCollectiveRate", tuning.collectiveRate, 0.001F, 1F, file);
        tuning.gravity = read("DroneGravity", tuning.gravity, 0F, 0.2F, file);
        tuning.liftMultiplier = read("DroneLiftMultiplier", tuning.liftMultiplier, 0.1F, 8F, file);
        tuning.horizontalAcceleration = read("DroneHorizontalAcceleration", tuning.horizontalAcceleration, 0F, 1F, file);
        tuning.forwardDrag = read("DroneForwardDrag", tuning.forwardDrag, 0F, 1F, file);
        tuning.verticalResponse = read("DroneVerticalResponse", tuning.verticalResponse, 0F, 1F, file);
        tuning.maxHorizontalSpeed = read("DroneMaxHorizontalSpeed", tuning.maxHorizontalSpeed, 0.01F, 8F, file);
        tuning.maxClimbSpeed = read("DroneMaxClimbSpeed", tuning.maxClimbSpeed, 0.01F, 4F, file);
        tuning.maxDescentSpeed = read("DroneMaxDescentSpeed", tuning.maxDescentSpeed, 0.01F, 4F, file);
        tuning.hoverHorizontalGain = read("DroneHoverHorizontalGain", tuning.hoverHorizontalGain, 0F, 1F, file);
        tuning.hoverAltitudeGain = read("DroneHoverAltitudeGain", tuning.hoverAltitudeGain, 0F, 1F, file);
        tuning.maxYawRate = read("DroneMaxYawRate", tuning.maxYawRate, 0.1F, 30F, file);
        tuning.yawResponse = read("DroneYawResponse", tuning.yawResponse, 0.01F, 1F, file);
        tuning.pitchResponse = read("DronePitchResponse", tuning.pitchResponse, 0.01F, 1F, file);
        tuning.maxPitch = read("DroneMaxPitch", tuning.maxPitch, 0F, 80F, file);
        tuning.rollResponse = read("DroneRollResponse", tuning.rollResponse, 0.01F, 1F, file);
        tuning.maxRoll = read("DroneMaxRoll", tuning.maxRoll, 0F, 80F, file);
        tuning.controllerGraceTicks = Mth.clamp(readValue("DroneControllerGraceTicks", tuning.controllerGraceTicks, file), 0, 200);
        tuning.lossHoverTicks = Mth.clamp(readValue("DroneControllerLossHoverTicks", tuning.lossHoverTicks, file), 0, 1200);
        tuning.lossSelfDestructTicks = Mth.clamp(readValue("DroneControllerLossSelfDestructTicks", tuning.lossSelfDestructTicks, file), 1, 12000);
        tuning.lossBehavior = LossBehavior.parse(readValue("DroneControllerLossBehavior", "", file), tuning.lossBehavior);
        return tuning;
    }

    private static float read(String key, float fallback, float min, float max, TypeFile file)
    {
        float value = readValue(key, fallback, file);
        return Float.isFinite(value) ? Mth.clamp(value, min, max) : fallback;
    }
}
