package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.ImpactSparks;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/** The deflector shield an armour piece raises around its wearer, read from its {@code Deflect} keys. */
@Getter
public class DeflectorType
{
    private static final float TICKS_PER_SECOND = 20F;

    /** Most damage of a single shot that glances off; stronger ones pass */
    private float damage;
    /** Radius of the shield in blocks */
    private float radius = 1.25F;
    /** Height of its middle above the wearer's feet in blocks */
    private float height = 0.95F;
    /** Share of its damage a shot keeps when it glances off */
    private float damageShare = 0.5F;
    /** Damage the shield turns away before it breaks down, or 0 for one that never does */
    private float strength;
    /** Seconds without a hit after which the shield recovers */
    private float recoveryDelay = 3F;
    /** Seconds an exhausted shield takes to recover */
    private float recoveryTime = 5F;
    /** Slowest grenade in blocks per second that is turned away; slower ones roll through */
    private float grenadeSpeed = 6F;
    /** Sparks where something glances off, from the keys {@code DeflectSparks}, {@code DeflectSparkColor} and {@code DeflectSparkSize} */
    private ImpactSparks sparks = ImpactSparks.DEFAULT;
    private String sound = "";
    private String breakSound = "";

    /** @return the shield of the piece, or null when it has none */
    @Nullable
    static DeflectorType read(TypeFile file)
    {
        DeflectorType shield = new DeflectorType();
        shield.damage = readPositive("DeflectDamage", 0F, file);
        if (shield.damage <= 0F)
            return null;
        shield.radius = readPositive("DeflectRadius", shield.radius, file);
        shield.height = readPositive("DeflectHeight", shield.height, file);
        shield.damageShare = Math.min(1F, readPositive("DeflectDamageShare", shield.damageShare, file));
        shield.strength = readPositive("DeflectStrength", shield.strength, file);
        shield.recoveryDelay = readPositive("DeflectRecoveryDelay", shield.recoveryDelay, file);
        shield.recoveryTime = readPositive("DeflectRecoveryTime", shield.recoveryTime, file);
        shield.grenadeSpeed = readPositive("DeflectGrenadeSpeed", shield.grenadeSpeed, file);
        shield.sparks = ImpactSparks.read(file, "DeflectSpark");
        shield.sound = InfoType.readSound("DeflectSound", shield.sound, file);
        shield.breakSound = InfoType.readSound("DeflectBreakSound", shield.breakSound, file);
        return shield;
    }

    private static float readPositive(String key, float fallback, TypeFile file)
    {
        float value = readValue(key, fallback, file);
        return Float.isFinite(value) ? Math.max(0F, value) : fallback;
    }

    public Vec3 centre(Vec3 feet)
    {
        return feet.add(0D, height, 0D);
    }

    public int recoveryDelayTicks()
    {
        return Math.round(recoveryDelay * TICKS_PER_SECOND);
    }

    public int recoveryTicks()
    {
        return Math.max(1, Math.round(recoveryTime * TICKS_PER_SECOND));
    }

    /** @return the speed in blocks per tick from which grenades are turned away */
    public double grenadeSpeedPerTick()
    {
        return grenadeSpeed / TICKS_PER_SECOND;
    }
}
