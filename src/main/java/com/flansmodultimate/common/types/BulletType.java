package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.common.cartridge.EnumCartridge;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.explosions.ExplosionScaling;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.*;

@NoArgsConstructor
public class BulletType extends ShootableType
{
    /** Tyrants and Plebeians {@code AmmoModelType <gun> <variant>}: which of a gun model's ammo variants shows this round, by lowercase gun shortname */
    protected final Map<String, Integer> ammoModelTypeByGun = new HashMap<>();
    public static final float DEFAULT_BULLET_SPEED = 3F;
    public static final float DEFAULT_PENETRATING_POWER = 0.7F;
    private static final int LEGACY_UNUSED_DYNAMIC_DELAY = 8999;
    /** Labjac default body-armour penetration, above every authored zone rating */
    public static final float DEFAULT_BODY_ARMOR_PENETRATION = 500F;
    public static final float DEFAULT_PENETRATION_VELOCITY_EXPONENT = 1.43F;

    /** {@code mass} in grams, {@code explosiveMass} in kg TNT equivalent, {@code bulletSpeed} in blocks per tick. */
    public record RoundStats(float mass, float explosiveMass, float bulletSpeed, float penetrationAt100m)
    {}

    public record RoundEntry(String name, int count, RoundStats stats, String tracerParticle)
    {
        public RoundEntry(String name, int count, RoundStats stats)
        {
            this(name, count, stats, "");
        }
    }

    /** The cartridge this ammunition is filled with, or null when it cannot be converted from and to cartridges. */
    @Getter
    @Nullable
    protected EnumCartridge cartridge;
    /** Whether the round, such as an arrow, stays where it hits a block and can be picked up again. Needs {@code RoundsPerItem 1}. */
    @Getter
    protected boolean stickInBlocks;
    @Getter
    protected final List<RoundEntry> period = new ArrayList<>();
    protected int periodLength;
    /** Override the bullet speed of the gun if > 0 */
    protected float bulletSpeed;
    /** Penetration @ 0° Angle of Attack (mm) at 100m */
    @Getter
    protected float penetrationAt100m;
    /**
     * Shaped-charge (HEAT) warhead. Its {@code PenetrationAt100m} is tested against a face's protection against
     * HEAT, and once through armour its explosive charge, not its speed, sets the damage inside.
     */
    @Getter
    protected boolean heat;
    /** Squash-head explosive round: stops at the first vehicle surface without using the HEAT jet channel. */
    @Getter
    protected boolean hesh;
    @Getter
    protected float speedMultiplier = 1F;
    private boolean explicitBulletSpeed;
    /** The number of flak particles to spawn upon exploding */
    @Getter
    protected int flak;
    /** The type of flak particles to spawn */
    @Getter
    protected String flakParticles = FlanParticles.LARGE_SMOKE;

    /** If true then this bullet will burn entites it hits */
    @Getter
    protected boolean setEntitiesOnFire;
    /** Whether a melee block with {@code BlockDeflectChance}, such as a lightsaber's, can send this projectile back */
    @Getter
    protected boolean deflectable = true;
    /** Effect on the deflector shields of driveables */
    @Getter
    protected float deflectorDamageMultiplier = 1F;
    /** Damage to those shields instead of its own, as of an ion weapon, or 0 */
    @Getter
    protected float deflectorDamage;
    /** Share of the damage that passes them */
    @Getter
    protected float deflectorPierce;

    /** Labjac {@code SwordEnergy}: the reach of a blade or a thrown spear, which passes through driveables without {@code canStab} and wounds their crew. */
    @Getter
    protected boolean swordEnergy;

    /** Exclusively for driveable usage. Replaces old isBomb and isShell booleans with something more flexible */
    @Getter
    protected EnumWeaponType weaponType = EnumWeaponType.GUN;

    @Getter
    protected String hitSound;
    @Getter
    protected String ricochetSound = "";
    @Getter
    protected String minorPenSound = "";
    @Getter
    protected String penetrateSound = "";
    @Getter
    protected String overPenSound = "";
    @Getter
    protected float bounceSoundRange = 25F;
    /** Null keeps the generic fly-by; an empty string explicitly disables it. */
    @Getter @Nullable
    protected String flyBySound;
    @Getter
    protected float flyBySoundRange = 5F;
    /** Labjac strength scale: 16 is neutral, zero disables suppression for this ammunition. */
    @Getter
    protected float suppression = 16F;
    @Getter
    protected float suppressionRange = 3F;
    protected float hitSoundRange = -1F;
    @Getter
    protected boolean hitSoundEnable;
    @Getter
    protected boolean dynamicHitSoundEnable;
    private boolean dynamicHitSoundConfigured;
    @Getter
    protected boolean entityHitSoundEnable;

    @Getter
    protected boolean penetrates = true;
    /** Authored penetrating power, superseded by the kinetic derivation when the round declares a mass */
    protected float penetratingPower = 1F;
    /** In % of penetration to remove per tick. */
    @Getter
    protected float penetrationDecay;
    protected float blockPenetrationModifier = -1F;

    /**
     * How much the loss of penetration power affects the damage of the bullet. 0 = damage not affected by that kind of penetration,
     * 1 = damage is fully affected by bullet penetration of that kind
     */
    @Getter
    protected float playerPenetrationEffectOnDamage;
    @Getter
    protected float entityPenetrationEffectOnDamage;
    @Getter
    protected float blockPenetrationEffectOnDamage;
    @Getter
    protected float penetrationDecayEffectOnDamage;

    /** Knocback modifier. less gives less kb, more gives more kb, 1 = normal kb. */
    @Getter
    protected float knockbackModifier;
    protected boolean knockbackModifierDeclared;
    /** Lock on variables. If true, then the bullet will search for a target at the moment it is fired */
    @Getter
    protected boolean lockOnToPlanes;
    @Getter
    protected boolean lockOnToVehicles;
    @Getter
    protected boolean lockOnToMechas;
    @Getter
    protected boolean lockOnToPlayers;
    @Getter
    protected boolean lockOnToLivings;
    /** Lock on maximum angle for finding a target */
    @Getter
    protected float maxLockOnAngle = 45F;
    /** Lock on force that pulls the bullet towards its prey. 1 is 10G */
    @Getter
    protected float lockOnForce = 1F;
    @Getter
    protected boolean proportionalNavigation;
    @Getter
    protected float proNavGain = 3.5F;
    /** Maximum proportional-navigation turn per tick in degrees; negative keeps the LockOnForce turn budget. */
    @Getter
    protected float proNavMaxTurnRate = -1F;
    /** Range in blocks inside which the gain blends to {@link #proNavTerminalGain}; 0 disables the terminal phase. */
    @Getter
    protected float proNavTerminalRange;
    @Getter
    protected float proNavTerminalGain = 4.5F;
    /** Draws a guidance wire from the launch point to the projectile (Labjac HasLine). Visual only. */
    @Getter
    protected boolean hasLine;
    @Getter
    protected String trailTexture = StringUtils.EMPTY;
    @Getter
    protected int maxDegreeOfMissile = 20;
    @Getter
    protected int tickStartHoming = 5;
    @Getter
    protected boolean enableSACLOS;
    @Getter
    protected int maxDegreeOfSACLOS = 5;
    @Getter
    protected int maxRangeOfMissile = 256;
    @Getter
    protected boolean manualGuidance;
    /** Labjac {@code FlyOverTopAttack} of an operator-guided missile, or null. */
    @Getter
    @Nullable
    protected FlyOverTopAttack flyOverTopAttack;

    @Getter
    protected List<MobEffectInstance> hitEffects = new ArrayList<>();

    @Getter
    protected float dragInAir = AIR_DEFAULT_DRAG;
    /** Whether the definition sets {@code DragInAir} itself, which keeps the constant-retention drag it describes. */
    @Getter
    protected boolean explicitDragInAir;
    /** {@code QuadraticDrag}: unset follows the projectile's mass, true forces speed-dependent drag, false turns it off. */
    @Nullable
    protected Boolean quadraticDrag;
    /** Scales the speed-dependent drag coefficient, for shapes far from a typical round: above 1 for blunt shells, below for long rods. */
    @Getter
    protected float quadraticDragMultiplier = 1F;
    /** How steeply armour penetration follows impact speed: 1.43 after de Marre, about 1 for long rods, 0 for blast-only ratings. */
    @Getter
    protected float penetrationVelocityExponent = DEFAULT_PENETRATION_VELOCITY_EXPONENT;
    @Getter
    protected float dragInWater = WATER_DEFAULT_DRAG;
    @Getter
    protected boolean canSpotEntityDriveable;
    @Getter
    protected int maxRange = -1;
    @Getter
    protected boolean shootForSettingPos;
    @Getter
    protected int shootForSettingPosHeight = 100;
    @Getter
    protected boolean isDoTopAttack;

    // Other stuff
    @Getter
    protected boolean vls;
    @Getter
    protected int vlsTime;
    @Getter
    protected boolean fixedDirection;
    @Getter
    protected float turnRadius = 3;
    @Getter
    protected String boostPhaseParticle;
    @Getter
    protected float trackPhaseSpeed = 2;
    @Getter
    protected float trackPhaseTurn = 0.1F;
    @Getter
    protected boolean torpedo;
    /**
     * Labjac acoustic homing torpedo: it runs as a torpedo that keeps its depth and, on its first tick in water, listens once
     * for a driveable it may lock on to. Implies {@link #torpedo}.
     */
    @Getter
    protected boolean modernTorpedo;
    /** Blocks within which a modern torpedo hears even a silent driveable. */
    @Getter
    protected float aswMinRange = 5F;
    /** Blocks a modern torpedo's hearing reaches beyond {@link #aswMinRange} against a driveable at full throttle. */
    @Getter
    protected float seekerRange = 250F;
    /** Labjac anti-radiation seeker: it locks on to a driveable whose radar is emitting and follows it past its seeker cone. */
    @Getter
    protected boolean antiRadiation;
    /** Labjac {@code earlyInfrared}: an early heat seeker that locks on only to a target flying away from it. */
    @Getter
    protected boolean earlyInfrared;
    /** Labjac {@code wingVisible}: an aircraft with {@code missileVisible} shows this round under its wings while loaded. */
    @Getter
    protected boolean wingVisible;
    /** Labjac {@code BypassPassiveAPS} (or {@code PassiveAPSECCM}): soft-kill protection systems cannot throw the missile off. */
    @Getter
    protected boolean bypassPassiveAPS;
    /** Labjac {@code TVguided}: a player firing it from a driveable seat watches its flight from the round itself. */
    @Getter
    protected boolean tvGuided;
    /**
     * Labjac {@code TPVdrone}: a manually guided round its pilot, seated in a driveable, speeds up and brakes to a hover by tapping the
     * missile up and down keys.
     */
    @Getter
    protected boolean tpvDrone;
    /** Labjac {@code droneSpeed}: a TPV drone's top speed is three tenths of it; 0 for three fifths of its speed three ticks after launch. */
    @Getter
    protected float droneSpeed;
    /** Labjac {@code canDroneDrop}: a TPV drone lets its submunition go, once, on a tap of the missile left or right key. */
    @Getter
    protected boolean canDroneDrop;
    /** Labjac {@code RotorcraftDroneFlight} (or {@code RotorcraftDrone}): the round flies as a small rotorcraft, so tuned; null otherwise. */
    @Getter
    @Nullable
    protected RotorcraftDroneTuning rotorcraftDrone;
    /** Labjac {@code scoutBullet}: the player who fired it is told where it came down and how far that is from them. */
    @Getter
    protected boolean scoutBullet;
    @Getter
    protected boolean depthCharge;
    @Getter
    protected float activationDepth = 20F;
    /** Depth charges may need longer than the ordinary thirty-second projectile lifetime to reach deep settings. */
    @Getter
    protected int depthChargeLifetime = 2400;
    /** Omitted overrides use the dimension's sea level, including custom dimensions. */
    @Getter
    protected int depthChargeSeaLevel = Integer.MIN_VALUE;
    @Getter
    protected boolean laserGuidance;

    // Missile flight presentation and terrain following
    /** Guided missiles roll about their flight axis while rendering. */
    @Getter
    protected boolean missileTwirl = true;
    /** Roll rate in degrees per tick. */
    @Getter
    protected float missileTwirlSpeed = 28F;
    /** Amplitude in degrees of the irregular roll added on top of the steady rate. */
    @Getter
    protected float missileTwirlWobble = 4F;
    /** Height in blocks above natural ground within which a level guided missile skims instead of striking the surface; 0 disables. */
    @Getter
    protected float missileGroundSkimTolerance = 0.12F;

    // Long-range soft-target performance
    /** Flight time in ticks after which {@link #dynamicDamage} replaces the round's damage against living targets; negative disables. */
    @Getter
    protected int dynamicBulletDelay = -1;
    /** Damage against living targets once the round has flown longer than {@link #dynamicBulletDelay}. */
    @Getter
    protected float dynamicDamage = 1F;

    // Per-zone body armour
    /** Penetration tested against the zone ratings of worn armour, such as {@code bodyArmor}. */
    @Getter
    protected float bodyArmorPenetration = DEFAULT_BODY_ARMOR_PENETRATION;
    /** Body-armour penetration once the round has flown longer than {@link #dynamicBulletDelay}; defaults to {@link #bodyArmorPenetration}. */
    @Getter
    protected float dynamicBodyArmorPenetration = DEFAULT_BODY_ARMOR_PENETRATION;
    /** Share of damage kept by a round that does not penetrate a zone's armour. */
    @Getter
    protected float nonPenPenalty;
    /** Share of damage kept by a round that only barely penetrates a zone's armour. */
    @Getter
    protected float barelyPenPenalty = 0.01F;

    /** Keeps the chunks ahead of the projectile loaded while it flies, within the server's projectile ticket limits. */
    @Getter
    protected boolean projectileChunkLoading;

    // Submunitions
    @Getter
    protected boolean hasSubmunitions;
    @Getter
    protected String submunition = StringUtils.EMPTY;
    @Getter
    protected int numSubmunitions;
    @Getter
    protected int subMunitionTimer;
    @Getter
    protected float submunitionSpread = 1F;
    @Getter
    protected boolean destroyOnDeploySubmunition;

    /** Whether the ammo tooltip offers the detailed statistics, as the 1.7.10 FancyDescription did. */
    @Getter
    protected boolean fancyDescription = true;

    /** 0 = disable, otherwise sets velocity scale on block hit particle fx */
    @Getter
    protected float blockHitFXScale;
    protected boolean readBlockHitFXScale;

    /** Coloured sparks that spray from whatever a round of this ammunition strikes */
    @Getter
    protected ImpactSparks impactSparks = ImpactSparks.DEFAULT;

    // Labjac Edition tracer beams and mixed ammunition belts
    /** 3D tracer beam drawn behind every round of this ammunition */
    @Getter
    protected TracerBeam tracerBeam = TracerBeam.DEFAULT;
    /** Beam drawn behind alternate rounds instead of {@link #tracerBeam}, when enabled */
    @Getter
    protected TracerBeam alternateTracerBeam = TracerBeam.DEFAULT;
    /** Labjac {@code Noise}: the sound a round makes on its way, again every {@code NoiseLength} ticks; empty for none. */
    @Getter
    protected String flightSound = StringUtils.EMPTY;
    @Getter
    protected int flightSoundLength = 20;
    protected String droppedModelName = StringUtils.EMPTY;
    /** Labjac {@code launcherMesh}: the model of a drone munition that has let its submunition go; empty to keep the ordinary one. */
    @Getter
    protected String droppedModelClassName = StringUtils.EMPTY;
    /** Enables alternate rounds; without it the {@code Alternate*} keys have no effect, as in the Labjac Edition */
    @Getter
    protected boolean hasAlternateModel;
    /** Every n-th round fired from an item of this ammunition is an alternate round; 1 or less disables them */
    @Getter
    protected int alternateBulletLoad;
    protected String alternateModelName = StringUtils.EMPTY;
    @Getter
    protected String alternateModelClassName = StringUtils.EMPTY;
    protected String alternateTextureName = StringUtils.EMPTY;
    /** Texture of alternate rounds, or null to keep the ordinary texture */
    @Getter @Nullable
    protected ResourceLocation alternateTexture;
    @Getter
    protected boolean alternateTrailParticles;
    @Getter
    protected String alternateTrailParticleType = FlanParticles.SMOKE;
    @Getter
    protected int alternateTrailParticleCount = 10;

    /**
     * The share of vanilla knockback a hit gives. A bullet pushes only if its definition says so; a melee strike pushes like any blow unless its
     * definition says otherwise.
     */
    public float getKnockbackModifier(boolean meleeStrike)
    {
        return meleeStrike && !knockbackModifierDeclared ? 1F : knockbackModifier;
    }

    /** Unconfigured packs retain the old material fallback; an explicit flag controls the extra layer. */
    public boolean usesMaterialImpactSounds()
    {
        return dynamicHitSoundConfigured ? dynamicHitSoundEnable : StringUtils.isBlank(hitSound);
    }

    public float getHitSoundRange()
    {
        return ModCommonConfig.packSoundRange(hitSoundRange, ModCommonConfig.get().bulletHitSoundRange());
    }

    private void readArmourImpactSounds(TypeFile file)
    {
        ricochetSound = readSound("ricochetSound", ricochetSound, file);
        minorPenSound = readSound("minorPenSound", minorPenSound, file);
        penetrateSound = readSound("penetrateSound", penetrateSound, file);
        overPenSound = readSound("overPenSound", overPenSound, file);
        bounceSoundRange = readValue("bounceSoundRange", bounceSoundRange, file);
        if (!Float.isFinite(bounceSoundRange) || bounceSoundRange < 0F)
            bounceSoundRange = 25F;
    }

    private void readProportionalNavigation(TypeFile file)
    {
        proportionalNavigation = readValue("ProportionalNavigation", proportionalNavigation, file);
        proNavGain = readValue("ProNavGain", proNavGain, file);
        if (!Float.isFinite(proNavGain))
            proNavGain = 3.5F;
        proNavGain = Math.max(0F, Math.min(10F, proNavGain));
        float maxTurnRate = readValue("ProNavMaxTurnRate", proNavMaxTurnRate, file);
        if (Float.isFinite(maxTurnRate) && maxTurnRate >= 0F)
            proNavMaxTurnRate = Math.min(90F, maxTurnRate);
        float terminalRange = readValue("ProNavTerminalRange", proNavTerminalRange, file);
        if (Float.isFinite(terminalRange))
            proNavTerminalRange = Math.max(0F, terminalRange);
        float terminalGain = readValue("ProNavTerminalGain", proNavTerminalGain, file);
        if (Float.isFinite(terminalGain))
            proNavTerminalGain = Math.max(0F, Math.min(10F, terminalGain));
    }

    private void readMissileFlightProfile(TypeFile file)
    {
        missileTwirl = readValue("ATGMTwirl", missileTwirl, file);
        missileTwirl = readValue("MissileTwirl", missileTwirl, file);
        missileTwirlSpeed = finiteOr(readValue("MissileTwirlSpeed", readValue("ATGMTwirlSpeed", missileTwirlSpeed, file), file), 28F);
        missileTwirlWobble = finiteOr(readValue("MissileTwirlWobble", readValue("ATGMTwirlWobble", missileTwirlWobble, file), file), 4F);
        float skim = readValue("MissileGroundSkimTolerance", readValue("ATGMGroundSkimTolerance", missileGroundSkimTolerance, file), file);
        missileGroundSkimTolerance = Mth.clamp(finiteOr(skim, 0.12F), 0F, 4F);
    }

    private void readLongRangePerformance(TypeFile file)
    {
        dynamicBulletDelay = readValue("DynamicBulletDelay", dynamicBulletDelay, file);
        // The reference fork marks unused long-range data with a delay of 9000 ticks or more.
        if (dynamicBulletDelay >= LEGACY_UNUSED_DYNAMIC_DELAY)
            dynamicBulletDelay = -1;
        dynamicDamage = Math.max(0F, finiteOr(readValue("DynamicDamage", dynamicDamage, file), 1F));
    }

    private void readZoneArmorPenetration(TypeFile file)
    {
        // The reference fork reads all four keys into one value.
        float penetration = bodyArmorPenetration;
        for (String key : new String[] {"armPen", "headPen", "bodyPen", "bodyArmorPen"})
            penetration = readValue(key, penetration, file);
        bodyArmorPenetration = Math.max(0F, finiteOr(penetration, DEFAULT_BODY_ARMOR_PENETRATION));
        // Unlike the fork's fixed 250, an unauthored long-range value keeps the round's own penetration.
        dynamicBodyArmorPenetration = Math.max(0F, finiteOr(readValue("dynamicBodyArmorPen", bodyArmorPenetration, file), bodyArmorPenetration));
        nonPenPenalty = Math.max(0F, finiteOr(readValue("nonPenPenalty", nonPenPenalty, file), 0F));
        barelyPenPenalty = Math.max(0F, finiteOr(readValue("barelyPenPenalty", barelyPenPenalty, file), 0.01F));
    }

    /** @return the round's body-armour penetration after the given flight time */
    public float getBodyArmorPenetration(float flightTicks)
    {
        return hasLongRangeDamage() && flightTicks > dynamicBulletDelay ? dynamicBodyArmorPenetration : bodyArmorPenetration;
    }

    private static float finiteOr(float value, float fallback)
    {
        return Float.isFinite(value) ? value : fallback;
    }

    private static float nonNegative(float value, float fallback)
    {
        return Math.max(0F, finiteOr(value, fallback));
    }

    /** The {@code QuadraticDrag} setting, or null when the definition leaves it to the projectile's mass. */
    @Nullable
    public Boolean getQuadraticDragSetting()
    {
        return quadraticDrag;
    }

    /** Whether the round switches to its long-range damage after {@link #dynamicBulletDelay} ticks of flight. */
    public boolean hasLongRangeDamage()
    {
        return dynamicBulletDelay >= 0;
    }

    private void readAmmoModelTypes(TypeFile file)
    {
        readValuesInLines("AmmoModelType", file, 2).ifPresent(lines -> lines.forEach(split ->
        {
            try
            {
                ammoModelTypeByGun.put(split[0].toLowerCase(Locale.ROOT), Mth.clamp(Integer.parseInt(split[1]), 1, 10));
            }
            catch (NumberFormatException e)
            {
                logError("Incorrect format for 'AmmoModelType " + split[0] + " " + split[1] + "': Not an integer", file);
            }
        }));
    }

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);

        readAmmoModelTypes(file);

        stickInBlocks = readValue("StickInBlocks", stickInBlocks, file);
        explicitBulletSpeed = file.hasConfigLine("BulletSpeed") || file.hasConfigLine("MuzzleVelocity");
        bulletSpeed = readValue("BulletSpeed", bulletSpeed, file);
        float muzzleVelocity = readValue("MuzzleVelocity", 0F, file);
        if (muzzleVelocity > 0F)
            bulletSpeed = muzzleVelocity / 20F;
        speedMultiplier = readValue("speedMultiplier", speedMultiplier, file);
        speedMultiplier = readValue("BulletSpeedMultiplier", speedMultiplier, file);
        if (!Float.isFinite(speedMultiplier) || speedMultiplier <= 0F)
            speedMultiplier = 1F;
        penetrationAt100m = readValue("PenetrationAt100m", penetrationAt100m, file);
        if (!Float.isFinite(penetrationAt100m) || penetrationAt100m < 0F)
        {
            logError("PenetrationAt100m must be a finite non-negative value in millimetres; ignoring it", file);
            penetrationAt100m = 0F;
        }
        // Same key the Labjac edition uses, so its packs arrive with their HEAT rounds already marked.
        heat = readValue("HEAT", heat, file);
        hesh = readValue("HESH", hesh, file);

        flak = readValue("FlakParticles", flak, file);
        flakParticles = readValue("FlakParticleType", flakParticles, file);
        setEntitiesOnFire = readValue("SetEntitiesOnFire", setEntitiesOnFire, file);
        deflectable = readValue("Deflectable", deflectable, file);
        deflectorDamageMultiplier = finitePositive(readValue("DeflectorDamageMultiplier", deflectorDamageMultiplier, file), 1F);
        deflectorDamage = finitePositive(readValue("DeflectorDamage", deflectorDamage, file), 0F);
        deflectorPierce = Math.min(1F, finitePositive(readValue("DeflectorPierce", deflectorPierce, file), 0F));
        readArmourImpactSounds(file);
        hitSoundEnable = readValue("HitSoundEnable", hitSoundEnable, file);
        dynamicHitSoundConfigured = file.hasConfigLine("DynamicHitSoundEnable");
        dynamicHitSoundEnable = readValue("DynamicHitSoundEnable", false, file);
        entityHitSoundEnable = readValue("EntityHitSoundEnable", entityHitSoundEnable, file);
        // Many content packs have a HitSound line with no parameter for no hit sound -> don't consider it a syntax error
        if (hasValueForConfigField("HitSound", file))
            hitSound = readSound("HitSound", hitSound, file);
        hitSoundRange = readValue("HitSoundRange", hitSoundRange, file);
        readCombatFeedback(file);

        // 0 and 1 remain the boolean shorthand; other numbers give the power directly. Penetration and PenetratingPower take precedence.
        String configuredPenetrates = readValue("Penetrates", null, file);
        if (isPlainNumber(configuredPenetrates) && !"0".equals(configuredPenetrates) && !"1".equals(configuredPenetrates))
            penetratingPower = Float.parseFloat(configuredPenetrates);
        else
            penetrates = readValue("Penetrates", true, file);
        penetratingPower = readValue("Penetration", penetratingPower, file);
        penetratingPower = readValue("PenetratingPower", penetratingPower, file);
        penetrationDecay = readValue("PenetrationDecay", penetrationDecay, file);
        blockPenetrationModifier = readValue("BlockPenetrationModifier", blockPenetrationModifier, file);

        playerPenetrationEffectOnDamage = readValue("PlayerPenetrationDamageEffect", playerPenetrationEffectOnDamage, file);
        entityPenetrationEffectOnDamage = readValue("EntityPenetrationDamageEffect", entityPenetrationEffectOnDamage, file);
        blockPenetrationEffectOnDamage = readValue("BlockPenetrationDamageEffect", blockPenetrationEffectOnDamage, file);
        penetrationDecayEffectOnDamage = readValue("PenetrationDecayDamageEffect", penetrationDecayEffectOnDamage, file);

        dragInAir = readValue("DragInAir", dragInAir, file);
        explicitDragInAir = file.hasConfigLine("DragInAir");
        if (file.hasConfigLine("QuadraticDrag"))
            quadraticDrag = readValue("QuadraticDrag", false, file);
        float multiplier = readValue("QuadraticDragMultiplier", quadraticDragMultiplier, file);
        quadraticDragMultiplier = Float.isFinite(multiplier) ? Mth.clamp(multiplier, 0F, 20F) : 1F;
        float exponent = readValue("PenetrationVelocityExponent", penetrationVelocityExponent, file);
        penetrationVelocityExponent = Float.isFinite(exponent) ? Mth.clamp(exponent, 0F, 3F) : DEFAULT_PENETRATION_VELOCITY_EXPONENT;
        dragInWater = readValue("DragInWater", dragInWater, file);

        bulletSpread = readValue("Accuracy", bulletSpread, file);
        bulletSpread = readValue("Spread", bulletSpread, file);
        if (hasValueForConfigField("Dispersion", file))
            bulletSpread = (readValue("Dispersion", 0F, file) * Mth.DEG_TO_RAD) / ShootingHelper.ANGULAR_SPREAD_FACTOR;

        vls = readValue("VLS", vls, file);
        vls = readValue("HasDeadZone", vls, file);
        vlsTime = readValue("DeadZoneTime", vlsTime, file);
        fixedDirection = readValue("FixedTrackDirection", fixedDirection, file);
        turnRadius = readValue("GuidedTurnRadius", turnRadius, file);
        trackPhaseSpeed = readValue("GuidedPhaseSpeed", trackPhaseSpeed, file);
        trackPhaseTurn = readValue("GuidedPhaseTurnSpeed", trackPhaseTurn, file);
        boostPhaseParticle = readValue("BoostParticle", boostPhaseParticle, file);
        torpedo = readValue("Torpedo", torpedo, file);
        modernTorpedo = readValue("modernTorpedo", modernTorpedo, file);
        // The fork runs a modern torpedo through the torpedo motion whether or not Torpedo is set as well.
        torpedo |= modernTorpedo;
        aswMinRange = nonNegative(readValue("ASWminRange", aswMinRange, file), 5F);
        seekerRange = nonNegative(readValue("seekerRange", seekerRange, file), 250F);
        antiRadiation = readValue("antiRadiation", antiRadiation, file);
        earlyInfrared = readValue("earlyInfrared", earlyInfrared, file);
        wingVisible = readValue("wingVisible", wingVisible, file);
        bypassPassiveAPS = readValue("BypassPassiveAPS", bypassPassiveAPS, file);
        bypassPassiveAPS = readValue("PassiveAPSECCM", bypassPassiveAPS, file);
        tvGuided = readValue("TVguided", tvGuided, file);
        scoutBullet = readValue("scoutBullet", scoutBullet, file);
        hasLine = readValue("HasLine", hasLine, file);
        depthCharge = readValue("depthCharge", depthCharge, file);
        activationDepth = readValue("activationDepth", activationDepth, file);
        activationDepth = Float.isFinite(activationDepth) ? Mth.clamp(activationDepth, 0F, 4096F) : 20F;
        depthChargeLifetime = Mth.clamp(readValue("DepthChargeLifetime", depthChargeLifetime, file), 1, 72000);
        depthChargeSeaLevel = readValue("DepthChargeSeaLevel", depthChargeSeaLevel, file);

        // Some content packs use true and false after this, which confuses things...
        if (readFieldWithOptionalValue("Bomb", false, file))
            weaponType = EnumWeaponType.BOMB;
        if (readFieldWithOptionalValue("Shell", false, file))
            weaponType = EnumWeaponType.SHELL;
        if (readFieldWithOptionalValue("Missile", false, file))
            weaponType = EnumWeaponType.MISSILE;

        weaponType = readValue("WeaponType", weaponType, EnumWeaponType.class, file);

        trailTexture = ResourceUtils.sanitize(readValue("TrailTexture", trailTexture, file));

        lockOnToPlanes = lockOnToVehicles = lockOnToMechas = readValue("LockOnToDriveables", lockOnToVehicles, file);
        lockOnToVehicles = readValue("LockOnToVehicle", lockOnToVehicles, file);
        lockOnToVehicles = readValue("LockOnToVehicles", lockOnToVehicles, file);
        lockOnToPlanes = readValue("LockOnToPlanes", lockOnToPlanes, file);
        lockOnToMechas = readValue("LockOnToMechas", lockOnToMechas, file);
        lockOnToPlayers = readValue("LockOnToPlayers", lockOnToPlayers, file);
        lockOnToLivings = readValue("LockOnToLivings", lockOnToLivings, file);

        maxLockOnAngle = readValue("MaxLockOnAngle", maxLockOnAngle, file);
        readProportionalNavigation(file);
        lockOnForce = readValue("LockOnForce", lockOnForce, file);
        lockOnForce = readValue("TurningForce", lockOnForce, file);
        maxDegreeOfMissile = readValue("MaxDegreeOfLockOnMissile", maxDegreeOfMissile, file);
        tickStartHoming = readValue("TickStartHoming", tickStartHoming, file);
        enableSACLOS = readValue("EnableSACLOS", enableSACLOS, file);
        maxDegreeOfSACLOS = readValue("MaxDegreeOFSACLOS", maxDegreeOfSACLOS, file);
        maxRangeOfMissile = readValue("MaxRangeOfMissile", maxRangeOfMissile, file);
        canSpotEntityDriveable = readValue("CanSpotEntityDriveable", canSpotEntityDriveable, file);
        shootForSettingPos = readValue("ShootForSettingPos", shootForSettingPos, file);
        shootForSettingPosHeight = readValue("ShootForSettingPosHeight", shootForSettingPosHeight, file);
        isDoTopAttack = readValue("IsDoTopAttack", isDoTopAttack, file);
        knockbackModifier = readValue("KnockbackModifier", knockbackModifier, file);
        knockbackModifierDeclared = hasValueForConfigField("KnockbackModifier", file);

        // Submunitions
        hasSubmunitions = readValue("HasSubmunitions", hasSubmunitions, file);
        submunition = readResource("Submunition", submunition, file);
        numSubmunitions = readValue("NumSubmunitions", numSubmunitions, file);
        subMunitionTimer = readValue("SubmunitionDelay", subMunitionTimer, file);
        submunitionSpread = readValue("SubmunitionSpread", submunitionSpread, file);
        destroyOnDeploySubmunition = readValue("DestroyOnDeploySubmunition", destroyOnDeploySubmunition, file);
        droppedModelName = readValue("launcherMesh", droppedModelName, file);
        flightSound = readSound("Noise", flightSound, file);
        flightSoundLength = Math.max(1, readValue("NoiseLength", flightSoundLength, file));

        addEffects("AddPotionEffect", hitEffects, file, false, false);
        addEffects("PotionEffect", hitEffects, file, false, false);

        manualGuidance = readValue("ManualGuidance", manualGuidance, file);
        tpvDrone = readValue("TPVdrone", tpvDrone, file);
        droneSpeed = readValue("droneSpeed", droneSpeed, file);
        canDroneDrop = readValue("canDroneDrop", canDroneDrop, file);
        // The fork's DroneDropped is parsed there but never read, so it is not read here.
        rotorcraftDrone = readValue("RotorcraftDroneFlight", false, file) || readValue("RotorcraftDrone", false, file) ? RotorcraftDroneTuning.read(file) : null;
        laserGuidance = readValue("LaserGuidance", laserGuidance, file);
        readMissileFlightProfile(file);
        readFlyOverTopAttack(file);
        readLongRangePerformance(file);
        readZoneArmorPenetration(file);
        projectileChunkLoading = readValue("ProjectileChunkLoading", projectileChunkLoading, file);
        maxRange = readValue("MaxRange", maxRange, file);

        fancyDescription = readValue("FancyDescription", fancyDescription, file);
        blockHitFXScale = readValue("BlockHitFXScale", blockHitFXScale, file);
        readBlockHitFXScale = file.hasConfigLine("BlockHitFXScale");

        // Clamp to [0, 1]
        dragInAir = Math.max(0, Math.min(1, dragInAir));
        dragInWater = Math.max(0, Math.min(1, dragInWater));

        if (!readBlockHitFXScale)
            blockHitFXScale = (float) ((Math.log(explosionRadius + 2) / Math.log(2.15)) + 0.05);

        impactSparks = ImpactSparks.read(file);
        readTracerBeamsAndAlternateRounds(file);

        if (textureName.isBlank())
            textureName = FlansModTextures.DEFAULT_BULLET_TEXTURE;
        if (trailTexture.isBlank())
            trailTexture = FlansModTextures.DEFAULT_BULLET_TRAIL_TEXTURE;

        readBelt(file);
        readCartridge(file);

        // Mass-based ammunition always uses the kinetic penetration system. Legacy packs commonly mark shells as
        // non-penetrating to disable entity pass-through, but retaining that flag would also bypass their kinetic
        // penetrating-power calculation entirely.
        if (useKineticDamageSystem())
            penetrates = true;
        else if (!penetrates)
            penetratingPower = DEFAULT_PENETRATING_POWER;
    }

    /** Only a missile its operator steers flies over its target; one with a camera or a drone pilot does not. */
    private void readFlyOverTopAttack(TypeFile file)
    {
        boolean flyOver = readValue("FlyOverTopAttack", false, file);
        FlyOverTopAttack attack = new FlyOverTopAttack(readValue("FlyOverTopAttackAcquireRange", 35F, file), readValue("FlyOverTopAttackCorridor", 3F, file),
            readValue("FlyOverTopAttackClearance", 3.5F, file), readValue("FlyOverTopAttackDetonationWindow", 1.5F, file), readValue("FlyOverTopAttackTurnRate", 0.12F, file));
        flyOverTopAttack = flyOver && (manualGuidance || enableSACLOS) && !tvGuided && !isDroneMunition() ? attack : null;
    }

    private void readBelt(TypeFile file)
    {
        if (roundsPerItem <= 1)
            return;
        // Optional tracer follows all six ballistic columns; explosive mass is authored in grams TNT equivalent.
        for (String[] round : readValuesInLines("AddRound", file, 3).orElse(List.of()))
        {
            int count = Integer.parseInt(round[1]);
            if (count <= 0)
            {
                logError("AddRound count must be greater than zero; ignoring the line", file);
                continue;
            }
            period.add(new RoundEntry(round[0], count, readRoundStats(round, file), round.length > 6 ? round[6] : ""));
        }
        periodLength = period.stream().mapToInt(RoundEntry::count).sum();
    }

    /** A mixed belt holds several kinds of rounds, so no single cartridge can stand for it. */
    private void readCartridge(TypeFile file)
    {
        String key = readValue("Cartridge", "", file);
        if (key.isBlank() || hasDifferentRounds())
            return;
        cartridge = EnumCartridge.byKey(key).orElse(null);
        if (cartridge == null)
            logError("Unknown cartridge '" + key + "'; the ammunition cannot be converted", file);
    }

    private void readTracerBeamsAndAlternateRounds(TypeFile file)
    {
        tracerBeam = TracerBeam.read("TracerBeam", TracerBeam.DEFAULT, file);
        alternateTracerBeam = TracerBeam.read("AlternateTracerBeam", TracerBeam.DEFAULT, file);

        hasAlternateModel = readValue("HasAlternateModel", hasAlternateModel, file);
        alternateBulletLoad = readValue("AlternateBulletLoad", alternateBulletLoad, file);
        alternateModelName = readValue("AlternateModel", alternateModelName, file);
        alternateTextureName = readResource("AlternateTexture", alternateTextureName, file);
        alternateTrailParticles = readValue("AlternateTrailParticles", alternateTrailParticles, file);
        alternateTrailParticleType = readValue("AlternateTrailParticleType", alternateTrailParticleType, file);
        alternateTrailParticleCount = Math.max(0, readValue("AlternateTrailParticleCount", alternateTrailParticleCount, file));
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        alternateModelClassName = StringUtils.isBlank(alternateModelName) ? StringUtils.EMPTY : findModelClass(alternateModelName, contentPack);
        droppedModelClassName = StringUtils.isBlank(droppedModelName) ? StringUtils.EMPTY : findModelClass(droppedModelName, contentPack);
        alternateTexture = StringUtils.isBlank(alternateTextureName) ? null : loadTexture(alternateTextureName, this);
    }

    /**
     * Whether a round is an alternate round of a mixed belt: every {@code AlternateBulletLoad}-th round fired
     * from one item of this ammunition, counted from the first.
     *
     * @param shot
     *            how many rounds the ammunition item had already fired, as recorded in its {@link FiredShot}
     */
    public boolean isAlternateRound(int shot)
    {
        return hasAlternateModel && alternateBulletLoad > 1 && shot >= 0 && (shot + 1) % alternateBulletLoad == 0;
    }

    /** The beam a round draws, if any. An alternate round draws its own beam instead whenever that one is enabled. */
    @Nullable
    public TracerBeam tracerBeamFor(boolean alternateRound)
    {
        TracerBeam beam = alternateRound && alternateTracerBeam.enabled() ? alternateTracerBeam : tracerBeam;
        return beam.visible() ? beam : null;
    }

    @Override
    public boolean useKineticDamageSystem()
    {
        return mass > 0F || hasDifferentRounds();
    }

    @Override
    public boolean useNewExplosionSystem()
    {
        return explosiveMass > 0F || hasDifferentRounds();
    }

    /**
     * Penetrating power of the first round, without any weapon-supplied velocity.
     *
     * @see #getPenetratingPower(int, float)
     */
    public float getPenetratingPower()
    {
        return getPenetratingPower(0, 0F);
    }

    /**
     * Penetrating power of the round fired at the given position of the magazine.
     *
     * <p>
     * Ammunition that uses the kinetic damage system, meaning it declares a projectile {@code Mass}, derives its
     * penetrating power from muzzle kinetic energy instead of from {@code Penetration} / {@code PenetratingPower},
     * so that mass and muzzle velocity alone determine both damage and penetration. Kinetic ammunition is always
     * penetrating, even when a legacy definition declares {@code Penetrates false}. Ammunition without a mass keeps
     * its authored value.
     *
     * @param shotsFired
     *            position in the magazine, which selects the round of an {@code AddRound} belt
     * @param weaponBulletSpeedBlocksPerTick
     *            velocity the firing weapon gives the projectile, used only when neither the
     *            round nor the ammunition declares one; pass 0 when no weapon is known
     */
    public float getPenetratingPower(int shotsFired, float weaponBulletSpeedBlocksPerTick)
    {
        if (!penetrates || !useKineticDamageSystem())
            return penetratingPower;

        float mass = getMass(shotsFired);
        if (mass <= 0F)
            return penetratingPower;

        return ShootingHelper.getKineticPenetratingPower(mass, getBulletSpeed(shotsFired, weaponBulletSpeedBlocksPerTick));
    }

    /**
     * @return the velocity of the round fired at the given position of the magazine, falling back to the velocity
     *         supplied by the weapon and then to the default bullet speed
     */
    public float getBulletSpeed(int shotsFired, float weaponBulletSpeedBlocksPerTick)
    {
        return getBulletSpeed(shotsFired, weaponBulletSpeedBlocksPerTick, true);
    }

    /**
     * Canonical velocity resolution: the round declared for this position of the magazine first, then the
     * ammunition's own {@code MuzzleVelocity}, then the velocity the firing weapon supplies.
     *
     * @param shotsFired
     *            position in the magazine, which selects the round of an {@code AddRound} belt
     * @param weaponBulletSpeedBlocksPerTick
     *            velocity the firing weapon gives the projectile, used only when the
     *            ammunition declares none; pass 0 when no weapon is known
     * @param useDefaultFallback
     *            when false, zero is returned if neither the ammunition nor the weapon
     *            declares a velocity, which marks the shot as an instant raytrace
     */
    public float getBulletSpeed(int shotsFired, float weaponBulletSpeedBlocksPerTick, boolean useDefaultFallback)
    {
        float speed = hasDifferentRounds() ? statsForShot(shotsFired).bulletSpeed : bulletSpeed;

        if (speed > 0F)
            return speed;
        if (weaponBulletSpeedBlocksPerTick > 0F)
            return applySpeedMultiplier(weaponBulletSpeedBlocksPerTick);

        return useDefaultFallback ? applySpeedMultiplier(DEFAULT_BULLET_SPEED) : 0F;
    }

    public float getBulletSpeed(boolean enforceDefaultFallback)
    {
        float speed = hasDifferentRounds() ? statsForShot(0).bulletSpeed : bulletSpeed;

        if (enforceDefaultFallback && speed <= 0F)
            return applySpeedMultiplier(DEFAULT_BULLET_SPEED);

        return speed;
    }

    public float getBulletSpeed()
    {
        return getBulletSpeed(false);
    }

    /** Applies the ammunition multiplier to fallback velocity only; explicit ammunition and override speeds bypass it. */
    public float applySpeedMultiplier(float speedBlocksPerTick)
    {
        return !explicitBulletSpeed && Float.isFinite(speedMultiplier) && speedMultiplier > 0F && speedMultiplier != 1F ? speedBlocksPerTick * speedMultiplier : speedBlocksPerTick;
    }

    private static float finitePositive(float value, float fallback)
    {
        return Float.isFinite(value) ? Math.max(0F, value) : fallback;
    }

    /** Whether the round is a bolt of energy rather than a solid one, which makes a difference to deflector shields. Only solid rounds have a mass. */
    public boolean isEnergyBolt()
    {
        return getMass() <= 0F && !heat && !hesh && (weaponType == EnumWeaponType.GUN || weaponType == EnumWeaponType.SHELL || weaponType == EnumWeaponType.NONE);
    }

    @Override
    public float getMass()
    {
        return getMass(0);
    }

    public float getMass(int shotsFired)
    {
        if (hasDifferentRounds())
        {
            return statsForShot(shotsFired).mass;
        }
        return super.getMass();
    }

    private RoundStats readRoundStats(String[] round, TypeFile file)
    {
        float roundMass = nonNegativeRoundValue(round, 2, "mass in grams", file);
        // Authored in grams TNT equivalent, matching the round's own mass column; stored in kg.
        float roundExplosiveMass = nonNegativeRoundValue(round, 3, "explosive mass in g TNT equivalent", file) / GRAMS_PER_KILOGRAM;
        float roundSpeed = nonNegativeRoundValue(round, 4, "muzzle velocity in m/s", file) / 20F;
        float roundPenetration = nonNegativeRoundValue(round, 5, "penetration at 100 m in millimetres", file);
        return new RoundStats(roundMass, roundExplosiveMass, roundSpeed, roundPenetration);
    }

    private float nonNegativeRoundValue(String[] round, int index, String description, TypeFile file)
    {
        if (index >= round.length)
            return 0F;
        float value;
        try
        {
            value = Float.parseFloat(round[index]);
        }
        catch (NumberFormatException ex)
        {
            logError("AddRound " + description + " must be numeric; using zero", file);
            return 0F;
        }
        if (Float.isFinite(value) && value >= 0F)
            return value;
        logError("AddRound " + description + " must be finite and non-negative; using zero", file);
        return 0F;
    }

    public float getPenetrationAt100m(int shotsFired)
    {
        return hasDifferentRounds() ? statsForShot(shotsFired).penetrationAt100m() : penetrationAt100m;
    }

    @Override
    public float getExplosiveMass()
    {
        if (hasDifferentRounds())
        {
            return statsForShot(0).explosiveMass;
        }
        return super.getExplosiveMass();
    }

    @Override
    public FlanExplosion.Stats getExplosionStats(@Nullable Entity explosiveEntity)
    {
        if (explosiveEntity instanceof Bullet bullet)
        {
            FiredShot shot = bullet.getFiredShot();
            // A per-weapon AmmoExplosiveMassTNTg/Kg or AddRoundForAmmo override replaces the
            // charge for this shot; otherwise a belt round's own charge is used.
            boolean overridden = shot != null && !shot.getAmmoOverride().isEmpty();
            if (overridden || bullet.getConfigType().hasDifferentRounds())
            {
                float explosiveCharge = shot != null ? shot.getExplosiveMass() : statsForShot(0).explosiveMass();
                float roundMass = shot != null ? shot.getProjectileMass() : statsForShot(0).mass();
                double roundSpeed = shot != null ? shot.getMuzzleVelocity(false) * 20D : getBulletSpeed(false) * 20D;
                return explosionStatsForCharge(explosiveCharge, roundMass, roundSpeed);
            }
        }
        return super.getExplosionStats(explosiveEntity);
    }

    /**
     * Explosion profile of a shot resolved through the weapon firing it, so a per-weapon charge override
     * or a belt round's own charge is reflected without a projectile entity.
     */
    public FlanExplosion.Stats getExplosionStatsForShot(FiredShot shot)
    {
        if (!shot.getAmmoOverride().isEmpty() || hasDifferentRounds())
            return explosionStatsForCharge(shot.getExplosiveMass(), shot.getProjectileMass(), shot.getMuzzleVelocity(false) * 20D);
        return super.getExplosionStats(null);
    }

    /** Derives the whole explosion profile from one bursting charge in kg TNT equivalent. */
    private FlanExplosion.Stats explosionStatsForCharge(float explosiveCharge, float projectileMassGrams, double projectileSpeedMps)
    {
        float explosionRadius = ExplosionScaling.craterRadius(ModCommonConfig.get().newDamageSystemExplosiveRadiusReference(), explosiveCharge);
        float explosionPower = (float) (ModCommonConfig.get().newDamageSystemExplosivePowerReference() * Math.cbrt(explosiveCharge));
        float explosionBlastRadius = ExplosionScaling.blastRadius(ModCommonConfig.get().newDamageSystemBlastRadiusReference(), explosiveCharge);
        DamageStats explosionBlastDamage = new DamageStats();
        explosionBlastDamage.setDamage(ExplosionScaling.blastDamage(ModCommonConfig.get().newDamageSystemExplosiveDamageReference(), explosiveCharge));
        explosionBlastDamage.calculate();
        com.flansmodultimate.common.explosions.FragmentationModel.Burst fragments = com.flansmodultimate.common.explosions.FragmentationModel
            .create(fragType, explosiveCharge, projectileMassGrams, fragMetalMassGrams, fragCount, fragPattern, projectileSpeedMps).withPeak(explosionFragDamage.getDamage());
        return new FlanExplosion.Stats(explosionRadius, explosionPower, explosionBlastRadius, explosionBlastDamage, (float) fragments.queryRadius(),
            (float) Math.min(4D, fragments.fragmentCount() / 300D), explosionFragDamage, Float.isFinite(explosiveCharge) && explosiveCharge > 0F ? explosiveCharge : 0F, fragments);
    }

    @Override
    protected com.flansmodultimate.common.explosions.FragmentationModel.Burst fragmentationFor(float chargeKg, float totalMassGrams)
    {
        return com.flansmodultimate.common.explosions.FragmentationModel.create(fragType, chargeKg, totalMassGrams, fragMetalMassGrams, fragCount, fragPattern, getBulletSpeed(false) * 20D)
            .withPeak(explosionFragDamage.getDamage());
    }

    public boolean hasDifferentRounds()
    {
        return roundsPerItem > 1 && !period.isEmpty();
    }

    public RoundStats statsForShot(int shotsFired)
    {
        return roundForShot(shotsFired).stats();
    }

    /** The belt entry used by both ballistics and visuals. Requires {@link #hasDifferentRounds()}. */
    public RoundEntry roundForShot(int shotsFired)
    {
        int k = Math.floorMod(shotsFired, periodLength);
        for (RoundEntry r : period)
        {
            if (k < r.count())
                return r;
            k -= r.count();
        }

        // unreachable if periodLen computed correctly
        return period.get(period.size() - 1);
    }

    public float getBlockPenetrationModifier()
    {
        return blockPenetrationModifier < 0F ? (float) ModCommonConfig.get().blockPenetrationModifier() : blockPenetrationModifier;
    }

    private void readCombatFeedback(TypeFile file)
    {
        flyBySound = readSound("missNoise", flyBySound, file);
        flyBySound = readSound("FlyBySound", flyBySound, file);
        flyBySoundRange = readValue("FlyBySoundRange", flyBySoundRange, file);
        suppression = readValue("Suppression", suppression, file);
        suppressionRange = readValue("SuppressionRange", suppressionRange, file);
        flyBySoundRange = Float.isFinite(flyBySoundRange) ? Mth.clamp(flyBySoundRange, 0F, 32F) : 5F;
        suppression = Float.isFinite(suppression) ? Mth.clamp(suppression, 0F, 160F) : 0F;
        suppressionRange = Float.isFinite(suppressionRange) ? Mth.clamp(suppressionRange, 0F, 32F) : 0F;
        swordEnergy = readValue("SwordEnergy", swordEnergy, file);
        // Nobody ducks from a blade that missed.
        if (swordEnergy)
            suppression = 0F;
    }

    /** The gun model's ammo variant (1 to 10) this round shows in the given gun; 1 is the plain {@code ammoModel}. */
    public int getAmmoModelTypeForGun(GunType gun)
    {
        Integer variant = ammoModelTypeByGun.get(gun.getOriginalShortName().toLowerCase(Locale.ROOT));
        if (variant == null)
            variant = ammoModelTypeByGun.get(gun.getShortName().toLowerCase(Locale.ROOT));
        return variant == null ? 1 : variant;
    }

    /** @return whether the round is one of the fork's drone munitions, which the server steers from its pilot's drone controls */
    public boolean isDroneMunition()
    {
        return tpvDrone || rotorcraftDrone != null;
    }
}
