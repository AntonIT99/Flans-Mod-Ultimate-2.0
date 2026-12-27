package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansModSounds;
import lombok.Getter;
import org.joml.Vector3f;

import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValue;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/** The jetpack an armour piece carries, read from its {@code Jetpack} keys. */
@Getter
public class JetpackType
{
    private static final float TICKS_PER_SECOND = 20F;
    /** Downward speed vanilla gravity adds each tick, the unit of {@code JetpackThrust}. */
    private static final float GRAVITY = 0.08F;
    /** Share of its horizontal speed an airborne player loses each tick. */
    private static final float AIR_DRAG = 0.09F;
    /** What the movement keys already add to an airborne player's speed each tick. */
    private static final float VANILLA_AIR_CONTROL = 0.02F;

    /** Fastest climb in blocks per second */
    private float climbSpeed = 8F;
    /** Fastest level flight in blocks per second */
    private float flightSpeed = 10F;
    /** Lift as a multiple of gravity; above 1 the wearer climbs */
    private float thrust = 2F;
    /** Seconds of thrust in a full tank */
    private float fuelSeconds = 6F;
    /** Seconds on the ground that fill an empty tank */
    private float rechargeSeconds = 8F;
    /** Sound looped while thrusting */
    private String sound = FlansModSounds.SOUND_JETPACK;
    /** Particle streaming from every nozzle while thrusting */
    private String particle = "flame";
    /** Where the exhaust leaves, in the pixels of the wearer's body model: x to the left, y down from the neck, z to the back */
    private List<Vector3f> nozzles = List.of(new Vector3f(0F, 9F, 4F));
    /** Shortnames of the armour pieces this jetpack can be attached to; none for a jetpack that is part of its own piece */
    private List<String> fits = List.of();

    static JetpackType read(TypeFile file)
    {
        JetpackType jetpack = new JetpackType();
        jetpack.climbSpeed = readPositive("JetpackClimbSpeed", jetpack.climbSpeed, file);
        jetpack.flightSpeed = readPositive("JetpackSpeed", jetpack.flightSpeed, file);
        jetpack.thrust = readPositive("JetpackThrust", jetpack.thrust, file);
        jetpack.fuelSeconds = readPositive("JetpackFuel", jetpack.fuelSeconds, file);
        jetpack.rechargeSeconds = readPositive("JetpackRechargeTime", jetpack.rechargeSeconds, file);
        jetpack.sound = InfoType.readSound("JetpackSound", jetpack.sound, file);
        jetpack.particle = readValue("JetpackParticle", jetpack.particle, file);
        readValuesInLines("JetpackNozzle", file, 3).ifPresent(lines -> jetpack.nozzles = readNozzles(lines, jetpack.nozzles, file));
        jetpack.fits = readValuesInLines("JetpackFits", file, 1).orElse(List.of()).stream().flatMap(Arrays::stream).toList();
        return jetpack;
    }

    private static float readPositive(String key, float defaultValue, TypeFile file)
    {
        float value = readValue(key, defaultValue, file);
        if (Float.isFinite(value) && value > 0F)
            return value;
        logError(key + " must be a finite positive value; using " + defaultValue, file);
        return defaultValue;
    }

    private static List<Vector3f> readNozzles(List<String[]> lines, List<Vector3f> defaultValue, TypeFile file)
    {
        try
        {
            List<Vector3f> nozzles = lines.stream().map(values -> new Vector3f(Float.parseFloat(values[0]), Float.parseFloat(values[1]), Float.parseFloat(values[2]))).toList();
            return nozzles.isEmpty() ? defaultValue : nozzles;
        }
        catch (NumberFormatException e)
        {
            logError("JetpackNozzle needs three numbers, x y z; using the default nozzle", file);
            return defaultValue;
        }
    }

    /** @return the vertical speed in blocks per tick after one tick of thrust; a wearer already rising faster keeps their speed */
    public double liftedSpeed(double verticalSpeed)
    {
        return Math.max(verticalSpeed, Math.min(verticalSpeed + thrust * GRAVITY, climbSpeed / TICKS_PER_SECOND));
    }

    /** @return the horizontal speed in blocks per tick to add each tick, on top of vanilla's air control, to level off at the flight speed */
    public double horizontalAcceleration()
    {
        return Math.max(0F, flightSpeed / TICKS_PER_SECOND * AIR_DRAG - VANILLA_AIR_CONTROL);
    }

    /** @return the velocity after one tick of thrust toward a wanted one, both in blocks per tick; it never pushes a wearer down */
    public Vec3 steered(Vec3 velocity, Vec3 wanted)
    {
        double speed = flightSpeed / TICKS_PER_SECOND;
        Vec3 across = new Vec3(wanted.x, 0D, wanted.z);
        if (across.length() > speed)
            across = across.normalize().scale(speed);
        Vec3 change = across.subtract(velocity.x, 0D, velocity.z);
        double push = speed * AIR_DRAG;
        if (change.length() > push)
            change = change.normalize().scale(push);
        return new Vec3(velocity.x + change.x, Math.max(velocity.y, Math.min(liftedSpeed(velocity.y), wanted.y)), velocity.z + change.z);
    }

    /** @return the share of the tank one tick of thrust burns */
    public float fuelPerTick()
    {
        return 1F / (fuelSeconds * TICKS_PER_SECOND);
    }

    /** @return the share of the tank one tick on the ground fills */
    public float rechargePerTick()
    {
        return 1F / (rechargeSeconds * TICKS_PER_SECOND);
    }
}
