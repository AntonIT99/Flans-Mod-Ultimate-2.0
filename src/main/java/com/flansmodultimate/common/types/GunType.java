package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.FlansModSounds;
import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.parts.WeaponParts;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.types.keyframe.GunKeyframeConfig;
import com.flansmodultimate.config.CommonConfigSnapshot;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ResourceUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static com.flansmodultimate.util.TypeReaderUtils.*;

@NoArgsConstructor
public class GunType extends PaintableType implements IScope, IAmmoGroupUser, IAmmoOverrideUser
{
    private static final String KEY_MELEE_DAMAGE = "MeleeDamage";
    /** The fastest a minigun spins; content packs have never been able to set it. */
    private static final float MINIGUN_MAX_SPEED = 30F;
    /** Packs wrote Knockback while it did nothing, some of them up to 100 million, so a shot never pushes harder than this. */
    public static final float MAX_SHOOTER_KNOCKBACK = 0.5F;
    protected static final Random rand = new Random();
    protected static final int DEFAULT_SHOOT_DELAY = 2;
    /** The vanilla trident's charge time */
    protected static final int DEFAULT_THROW_CHARGE_TIME = 10;
    /** The vanilla bow's draw time */
    protected static final int DEFAULT_DRAW_TIME = 20;
    protected static final float DEFAULT_SHIELD_BLOCK_CHANCE = 0.5F;
    /** Blocks every blade and polearm of the melee ladder up to a sledgehammer (9), not energy blades */
    protected static final float DEFAULT_SHIELD_MAX_BLOCKABLE_MELEE_DAMAGE = 10F;
    /** Labjac Edition melee block duration in ticks */
    protected static final int DEFAULT_BLOCK_TIME = 100;
    /** Slowness IV, as in the Labjac Edition */
    protected static final float DEFAULT_BLOCK_MOVE_SPEED = 0.4F;
    private static final String HIP_FIRE_WHILE_SPRINTING_KEY = "HipFireWhileSprinting";
    protected static final int DEFAULT_PARRY_STAGGER_TIME = 20;
    /** Spread and bullet speed multipliers applied to a {@code ShootMelee} gun-sword's projectile */
    protected static final float SHOOT_MELEE_SPREAD_MULTIPLIER = 10F;
    protected static final float SHOOT_MELEE_SPEED_MULTIPLIER = 0.8F;

    /** Extended Recoil System */
    protected final GunRecoil recoil = new GunRecoil();
    @Getter
    protected boolean useFancyRecoil;

    // Labjac Edition infantry screen shake, opt-in per gun
    /** Whether firing punches the shooter's field of view in */
    @Getter
    protected boolean hasScreenShake;
    /** {@code ScreenShakeStyle Sustained} (default) strengthens the punch with sustained fire; {@code Clean} does not */
    @Getter
    protected boolean screenShakeUsesSustainedRecoil = true;
    @Getter
    protected float screenShakeIntensity = 1F;
    /** Whether a screen-shaking gun also kicks the camera upwards by {@link #cameraRecoil} */
    @Getter
    protected boolean screenShakeCameraKick = true;
    /** Camera kick strength; defaults to the vertical FancyRecoil value when FancyRecoil is used */
    @Getter
    protected float cameraRecoil;

    // Recoil Variables
    /**
     * Base value for Upwards cursor/view recoil
     */
    protected float recoilPitch;
    /**
     * Base value for Left/Right cursor/view recoil
     */
    protected float recoilYaw;
    /**
     * Modifier for setting the maximum additional pitch when randomizing recoil: randomized pitch recoil in [recoilPitch, recoilPitch + rndRecoilYawRange)
     */
    protected float rndRecoilPitchRange = 0.5F;
    /**
     * Modifier for setting the yaw divergence when randomizing recoil: randomized yaw recoil in [recoilYaw - rndRecoilYawRange/2, recoilYaw +
     * rndRecoilYawRange/2)
     */
    protected float rndRecoilYawRange = 0.3F;

    /**
     * DEPRECATED DO NOT USE. Subtracts from pitch recoil when crouching.
     */
    protected float decreaseRecoilPitch;
    /**
     * DEPRECATED DO NOT USE. Divisor for yaw recoil when crouching, so 2 halves
     * it. Zero means the gun did not author one and
     * {@link #recoilSneakingMultiplierYaw} applies instead; a gun stating both
     * keeps this one, as {@link #decreaseRecoilPitch} does for pitch.
     */
    protected float decreaseRecoilYaw;

    /**
     * The alternatives to the above. Simple multipliers for sneaking, sprinting and walking on yaw and pitch respectively. 1F = no change.
     * -1F is to be used to enable backwards compatibility for sneaking (-2F rather than multiplying)
     */
    protected float recoilWalkingMultiplier = 1F;
    protected float recoilWalkingMultiplierYaw = 1.1F;
    protected float recoilSprintingMultiplier = 1F;
    protected float recoilSprintingMultiplierYaw = 1.2F;
    protected float recoilSneakingMultiplier = -1F;
    protected float recoilSneakingMultiplierYaw = 0.8F;

    public static final float DEFAULT_RECOIL_CONTROL = 0.8F;
    public static final float DEFAULT_RECOIL_CONTROL_SPRINTING = 0.9F;
    public static final float DEFAULT_RECOIL_CONTROL_SNEAKING = 0.7F;
    /** Lying prone, the ground carries the gun: unless stated, the sneaking control applied twice. */
    public static final float DEFAULT_RECOIL_CONTROL_PRONE = DEFAULT_RECOIL_CONTROL_SNEAKING * DEFAULT_RECOIL_CONTROL_SNEAKING;

    /* Countering gun recoil can be modelled with angle=n^tick where n is the coefficient here. */
    /**
     * HIGHER means less force to center, meaning it takes longer to return.
     */
    protected float recoilCounterCoefficient = DEFAULT_RECOIL_CONTROL;
    /**
     * The above variable but for sprinting.
     */
    protected float recoilCounterCoefficientSprinting = DEFAULT_RECOIL_CONTROL_SPRINTING;
    /**
     * The above variable but for sneaking.
     */
    protected float recoilCounterCoefficientSneaking = DEFAULT_RECOIL_CONTROL_SNEAKING;
    /**
     * The above variable but for lying prone; unset (NaN) takes the sneaking one squared.
     */
    protected float recoilCounterCoefficientProne = Float.NaN;

    // Ammo & Reload Variables
    /**
     * The list of bullet types that can be used in this gun
     */
    @Getter
    protected final Set<String> ammo = new LinkedHashSet<>();
    /**
     * Ammo groups pulled in with "UseAmmoGroup". Every ammo item declaring "AddToAmmoGroup" with one of these
     * names is usable in this gun, exactly as if it had been listed individually.
     */
    @Getter
    protected final Set<String> ammoGroups = new LinkedHashSet<>();
    /** Per-ammunition statistic overrides declared by this gun. */
    @Getter
    protected AmmoOverrides ammoOverrides = AmmoOverrides.EMPTY;
    /** Ammunition this weapon explicitly refuses; applied after every other ammunition source. */
    @Getter
    protected RemovedAmmo removedAmmo = RemovedAmmo.EMPTY;
    /** The ammunition the gun takes, as last resolved, with the ammunition revision it was resolved at. */
    private final AtomicReference<ResolvedAmmo> resolvedAmmo = new AtomicReference<>();
    /**
     * Whether the player can press the reload key (default R) to reload this gun
     */
    @Getter
    protected boolean canForceReload = true;
    /**
     * Whether the player can receive ammo for this gun from an ammo mag
     */
    @Getter
    protected boolean allowRearm = true;
    /**
     * The time (in ticks) it takes to reload this gun
     */
    @Getter
    protected int reloadTime;
    @Getter
    protected float tacticalReloadTime = -1F;
    @Getter
    protected float tacticalReloadMultiplier = 0.8F;
    /**
     * Ticks to load a full magazine round by round (Tyrants and Plebeians). With {@code UseLoopReloadAnimation}, a
     * single-magazine gun that still holds rounds only loads the missing ones and takes this share of the time.
     */
    @Getter
    protected float stagedReloadTime = -1F;
    @Getter
    protected float secondarySwitchTime = 8F;
    @Getter
    protected float secondaryUnSwitchTime = 8F;
    @Getter
    protected boolean secondarySwitchMovement = true;

    /**
     * Digital ammo system: which ammo type to consume (1-7 by default)
     */
    @Getter
    protected int consumeBulletType = 1;
    /**
     * Digital ammo system: how much ammo to consume per reload (supports decimals, e.g., 3.4 = 3.4%)
     */
    @Getter
    protected double bulletsPerReload = 30.0;

    // Projectile Mechanic Variables
    /**
     * The amount that bullets spread out when fired from this gun
     */
    protected float bulletSpread;
    protected boolean readDispersion;
    protected EnumSpreadPattern spreadPattern = EnumSpreadPattern.CIRCLE;
    protected float walkSpreadModifier = 1.8F;
    protected float sneakSpreadModifier = 0.63F;
    /** Spread multiplier while lying prone; unset (NaN) takes the sneaking one squared. */
    protected float proneSpreadModifier = Float.NaN;
    protected float sprintSpreadModifier = 7.0F;
    protected float airborneSpreadModifier = 1.5F;
    /**
     * If true, spread determined by loaded ammo type
     */
    @Getter
    protected boolean allowSpreadByBullet;
    /**
     * Damage inflicted by this gun. Multiplied by the bullet damage.
     */
    protected float damage;
    /**
     * The damage inflicted upon punching someone with this gun
     */
    protected float meleeDamage = 1F;
    /** Fully charged ordinary melee attacks per second. Defaults to the vanilla empty-hand rate. */
    @Getter
    protected float meleeSpeed = 4F;
    /** Ordinary melee reach in blocks; custom melee paths keep their authored damage points. */
    @Getter
    protected float meleeRange = 3F;
    /** Modifier for melee damage against specifically driveable entities. */
    protected float meleeDamageDriveableModifier = 1F;
    /** Absolute vehicle melee damage before attachments; NaN keeps the legacy multiplier path. */
    protected float meleeDamageVsDriveables = Float.NaN;
    /**
     * The speed of bullets upon leaving this gun. 0.0f means instant.
     */
    @Getter
    protected float bulletSpeed = 5F;
    /**
     * The number of bullet entities created by each shot
     */
    protected int numBullets = 1;
    /**
     * Allows you to set how many bullet entities are fired per shot via the ammo used
     */
    protected boolean allowNumBulletsByBulletType = true;
    /**
     * The delay between shots in ticks (1/20ths of seconds) OUTDATED, USE RPM
     */
    protected float shootDelay;
    /**
     * Number of ammo items that the gun may hold. Most guns will hold one magazine.
     * Some may hold more, such as Nerf pistols, revolvers or shotguns
     */
    protected int numPrimaryAmmoItems = 1;
    /**
     * The fire rate of the gun in RPM, 1200 = MAX
     */
    protected float roundsPerMin;
    /**
     * The firing mode of the gun. One of semi-auto, full-auto, minigun or burst
     */
    @Getter
    protected EnumFireMode mode = EnumFireMode.SEMIAUTO;
    /**
     * Fire modes selectable on this gun, in the order declared by the content
     * pack. A missing {@code Mode} entry must remain a semi-automatic gun.
     */
    protected EnumFireMode[] submode = new EnumFireMode[]{EnumFireMode.SEMIAUTO};
    protected EnumFireMode defaultmode = mode;
    /**
     * The number of bullets to fire per burst in burst mode
     */
    @Getter
    protected int numBurstRounds = 3;
    /**
     * The required speed for minigun mode guns to start firing
     */
    @Getter
    protected float minigunStartSpeed = 15F;
    /**
     * Labjac {@code hasLabigunDelay}: the trigger lights a fuse, and the round leaves {@code MinigunStartSpeed} ticks later
     */
    protected boolean fuseLit;
    /**
     * Whether this gun can be used underwater
     */
    protected boolean canShootUnderwater = true;
    /**
     * The amount of knockback to impact upon the player per shot (0.5, the most that counts, is about a tenth of a block). Negated by sneaking
     */
    @Getter
    protected float knockback;
    /**
     * The primary function of this gun.
     */
    @Getter
    protected EnumFunction primaryFunction = EnumFunction.SHOOT;
    /**
     * The secondary function of this gun.
     */
    @Getter
    protected EnumFunction secondaryFunction = EnumFunction.ADS_ZOOM;
    /**
     * Mass in grams of this weapon when thrown with {@link EnumFunction#THROW}. A positive value
     * derives the hit damage kinetically from the throw speed, like a bullet with a {@code Mass};
     * otherwise the gun's {@code Damage} applies.
     */
    @Getter
    protected float throwMass;
    /** Ticks the throw must be charged before releasing it launches the weapon. */
    @Getter
    protected int throwChargeTime = DEFAULT_THROW_CHARGE_TIME;
    /** Ticks a weapon with {@link EnumFunction#DRAW} is drawn until it shoots at its full velocity. */
    @Getter
    protected int drawTime = DEFAULT_DRAW_TIME;
    /** Played when a weapon with {@link EnumFunction#DRAW} starts to be drawn. */
    @Getter
    protected String drawSound = StringUtils.EMPTY;
    /**
     * If true, then this gun can be dual wielded
     */
    protected boolean oneHanded = true;
    /** Keeps this gun's holding arm raised even when the holder uses the dynamic aim pose. */
    @Getter
    protected boolean forceAimPose;
    /** Whether the holder's empty other arm reaches across to support this gun while it is raised and follows its swings. */
    @Getter
    protected boolean supportArm = true;
    /** Mirrors the held model across its side axis when rendered in the left hand. */
    @Getter
    protected boolean mirrorInLeftHand;
    /** Whether a soldier or bot that carries this gun beside another one holds it in the off hand and fires both. */
    @Getter
    protected boolean offHandWeapon;
    /**
     * For one shot items like a panzerfaust
     */
    @Getter
    protected boolean consumeGunUponUse;
    /**
     * Show the crosshair when holding this weapon
     */
    protected boolean showCrosshair = true;
    /**
     * Item to drop on shooting
     */
    @Getter
    protected String dropItemOnShoot;
    /**
     * Set these to make guns only usable by a certain type of entity
     */
    @Getter
    protected boolean usableByPlayers = true;
    @Getter
    protected boolean usableByMechas = true;
    /**
     * If false, then attachments wil not be listed in item GUI
     */
    @Getter
    protected boolean showAttachments = true;
    /**
     * Show statistics
     */
    @Getter
    protected boolean showDamage = true;
    @Getter
    protected boolean showRecoil = true;
    @Getter
    protected boolean showSpread = true;
    @Getter
    protected boolean showReloadTime = true;
    @Getter
    protected boolean showShootDelay = true;
    @Getter
    protected boolean showBulletSpeed = true;
    @Getter
    protected boolean showMode = true;
    /**
     * Whether Gun makes players to be UseAnim.BOW
     */
    @Getter
    protected UseAnim itemUseAction = UseAnim.BOW;
    /* Whether the gun can be hipfired while sprinting */
    /**
     * 0=use flansmod.cfg default, 1=force allow, 2=force deny
     **/
    protected int hipFireWhileSprinting;

    // Launcher variables
    @Getter
    protected int canLockOnAngle = 5;
    @Getter
    protected int lockOnSoundTime;
    @Getter
    protected String lockOnSound = StringUtils.EMPTY;
    @Getter
    protected int maxRangeLockOn = 80;
    @Getter
    protected boolean canSetPosition;
    /**
     * Determines what the launcher can lock on to
     */
    @Getter
    protected boolean lockOnToDriveables;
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

    // Shields
    /*
     * A shield is actually a gun without any shoot functionality (similar to knives or binoculars)
     * and a load of shield code on top. This means that guns can have in built shields (think Nerf Stampede)
     */
    /**
     * Whether this gun has a shield piece
     */
    @Getter
    protected boolean shield = false;
    /**
     * Shield collision box definition. In model co-ordinates
     */
    @Getter
    protected Vector3f shieldOrigin;
    @Getter
    protected Vector3f shieldDimensions;
    /**
     * Percentage of damage blocked between 0.00-1.00 (0.50F = 50%)
     */
    @Getter
    protected float shieldDamageAbsorption;
    /**
     * Chance between 0.00-1.00 that this shield entirely blocks a melee hit from the front. Melee is
     * governed by this instead of {@link #shieldDamageAbsorption}.
     */
    @Getter
    protected float shieldBlockChance = DEFAULT_SHIELD_BLOCK_CHANCE;
    /** Melee hits of a weapon stronger than this cannot be blocked, so a lightsaber cuts through a scutum */
    @Getter
    protected float shieldMaxBlockableMeleeDamage = DEFAULT_SHIELD_MAX_BLOCKABLE_MELEE_DAMAGE;

    // Sounds
    /**
     * The sound played upon shooting
     */
    @Getter
    protected String shootSound;
    /**
     * Bullet insert reload sound
     */
    @Getter
    protected String bulletInsert = FlansModSounds.SOUND_DEFAULT_SHELL_INSERT;
    /**
     * Pump Sound
     */
    @Getter
    protected String actionSound;
    @Getter
    protected String actionEndSound;
    /** Labjac {@code muzzleParticleHave}: a puff of {@code muzzleParticle} in front of the shooter with every primary shot. */
    @Getter
    protected boolean muzzleParticleHave;
    @Getter
    protected String muzzleParticle = "smallSmoke";
    @Getter
    protected int muzzleParticleCount = 7;
    /** Blocks ahead of the shooter's eyes the puff appears at. */
    @Getter
    protected float muzzleOffset = 5F;
    /**
     * The sound to play upon shooting on last round
     */
    protected String lastShootSound;

    /**
     * The sound played upon shooting with a suppressor
     */
    protected String suppressedShootSound;
    protected String lastShootSoundSuppressed;

    /**
     * The length of the sound for looping sounds
     */
    @Getter
    protected int shootSoundLength;
    /**
     * Whether to distort the sound or not. Generally only set to false for looping sounds
     */
    protected String reloadSound;
    /**
     * The sound to play upon reloading when empty
     */
    protected String reloadSoundOnEmpty;
    /**
     * The sound to play open firing when empty(once)
     */
    protected String clickSoundOnEmpty;
    /**
     * Sound to play on firing when empty(multiple times)
     */
    protected String clickSoundOnEmptyRepeated;
    /**
     * The sound to play when switching between firing modes. Defaults to the built-in firing mode switch sound
     */
    @Getter
    protected String modeSwitchSound = FlansModSounds.SOUND_SWITCH_FIRING_MODE;
    /** Sound played once when switching to this weapon. */
    @Getter
    protected String equipSound;
    @Getter
    protected Vector3f ironSightOffset = new Vector3f();
    @Getter
    protected float ironSightPitch;
    /** Authored model alignment from FirstPersonFrame; null uses 1.7.10. */
    @Getter @Nullable
    protected EnumGunFirstPersonFrame firstPersonFrame;
    @Getter
    protected float aimTimeConstant = 0.66F;
    /** Negative means use the original model sprint animation. Zero switches instantly. */
    @Getter
    protected float runPosTime = -1F;
    @Getter
    protected boolean bow;
    @Getter
    protected boolean oldGun;
    @Getter
    protected boolean repeatingGun;
    @Getter
    protected boolean heavy;

    /** The sound to play while holding the weapon in the hand. */
    @Getter
    protected String idleSound;
    /**
     * If true, the toggle key powers the weapon itself on and off (lightsabers, powered tools).
     * While powered off it cannot shoot or melee and its idle sound stops
     */
    @Getter
    protected boolean toggleable;
    /**
     * Sounds played when the toggle key switches the weapon or its attachments on or off
     */
    protected String toggleOnSound;
    protected String toggleOffSound;

    // Sound Modifiers
    /** Whether to randomize sound pitch for shots, reloads, and melee swings. */
    @Getter
    protected boolean distortSound = true;
    /**
     * The length of the idle sound for looping sounds (miniguns)
     */
    @Getter
    protected int idleSoundLength;
    /**
     * The block range for idle sounds (for miniguns etc.)
     */
    protected int idleSoundRange = -1;
    /**
     * The block range for melee sounds
     */
    protected int meleeSoundRange = -1;
    /**
     * The block range for reload sounds
     */
    protected int reloadSoundRange = -1;
    /**
     * The block range for gunshots sounds
     */
    protected int gunSoundRange = -1;

    /**
     * Sound to be played outside of normal range
     */
    @Getter
    protected String distantShootSound = StringUtils.EMPTY;
    /**
     * Max range for the sound to be played
     */
    protected int distantSoundRange = -1;

    // Looping sounds
    /**
     * Whether the looping sounds should be used. Automatically set if the player sets any one of the following sounds
     */
    @Getter
    protected boolean useLoopingSounds;
    /**
     * Played when the player starts to hold shoot
     */
    @Getter
    protected String warmupSound;
    @Getter
    protected int warmupSoundLength = 20;
    /**
     * Played in a loop until player stops holding shoot. Clients loop it seamlessly themselves.
     */
    @Getter
    protected String loopedSound;
    /** Legacy repeat interval of the looped sound, no longer needed now that clients loop it themselves. */
    @Getter
    protected int loopedSoundLength = 20;
    /**
     * Played when the player stops holding shoot
     */
    @Getter
    protected String cooldownSound;

    // Custom Melee Stuff
    /**
     * The sound to play upon weapon swing
     */
    @Getter
    protected String meleeSound;
    /**
     * The sound to play when a melee swing with this weapon damages its target
     */
    @Getter
    protected String meleeHitSound;
    /**
     * The sound to play when a melee swing with this weapon is stopped by a shield or a held item
     */
    @Getter
    protected String shieldHitSound;
    /**
     * The time delay between custom melee attacks
     */
    @Getter
    protected int meleeTime = 1;
    /**
     * The path the melee weapon takes
     */
    @Getter
    protected final ArrayList<Vector3f> meleePath = new ArrayList<>();
    @Getter
    protected final ArrayList<Vector3f> meleePathAngles = new ArrayList<>();
    /**
     * The points on the melee weapon that damage is actually done from.
     */
    @Getter
    protected final ArrayList<Vector3f> meleeDamagePoints = new ArrayList<>();
    @Getter
    protected boolean useCustomMeleeWhenShoot;
    /**
     * Optional left, right and overhead custom melee swings, chosen by holding strafe left, strafe right or forward while attacking
     */
    protected final EnumMap<EnumMeleeDirection, MeleeSwing> directionalMeleeSwings = new EnumMap<>(EnumMeleeDirection.class);
    /** The default {@code AddNode} swing, built on first use after loading */
    private MeleeSwing defaultMeleeSwing;
    /**
     * Labjac Edition gun-sword: attacks fire the default ammo as a short-lived projectile without loading or consuming a magazine,
     * playing the custom melee swing instead of the shot animation
     */
    @Getter
    protected boolean shootMelee;
    /**
     * Whether the secondary function key raises a timed melee block with this weapon
     */
    @Getter
    protected boolean canBlock;
    /**
     * Duration of a melee block in ticks
     */
    @Getter
    protected int blockTime = DEFAULT_BLOCK_TIME;
    /**
     * The sound to play when raising a melee block
     */
    @Getter
    protected String blockSound;
    /**
     * Whether a block lasts only while the key is held, at most {@link #blockTime} ticks, rather than for its full time
     */
    @Getter
    protected boolean holdToBlock;
    /**
     * Movement speed multiplier while blocking; the Labjac Edition's Slowness IV by default
     */
    @Getter
    protected float blockMoveSpeed = DEFAULT_BLOCK_MOVE_SPEED;
    /**
     * Chance between 0.00-1.00 that a raised block sends a frontal projectile back where the holder looks
     */
    @Getter
    protected float blockDeflectChance;
    /**
     * Share between 0.00-1.00 of a frontal melee hit's damage a raised block takes away. At 1 the hit is stopped outright, below it
     * the holder still takes the rest.
     */
    @Getter
    protected float blockDamageReduction = 1F;
    /**
     * Whether a raised block stops arrows and thrown weapons
     */
    @Getter
    protected boolean blockProjectiles = true;
    /**
     * Ticks after raising a block in which it parries: a melee hit it can hold is stopped outright and staggers the attacker
     */
    @Getter
    protected int parryTime;
    /**
     * Ticks a parried attacker is slowed and cannot strike
     */
    @Getter
    protected int parryStaggerTime = DEFAULT_PARRY_STAGGER_TIME;
    /**
     * The sound to play when a raised block deflects a projectile
     */
    @Getter
    protected String deflectSound;
    /**
     * Held weapon translation and rotation, in blocks and degrees, of the guard stance while blocking. The default tilts an
     * upright blade across the chest, towards the other arm, from where {@code GuardPose} holds the hand.
     */
    @Getter
    protected Vector3f blockStanceTranslate = new Vector3f(0F, 0F, 0F);
    @Getter
    protected Vector3f blockStanceRotate = new Vector3f(-17F, 0F, 0F);
    /** Whether the definition sets a guard stance of its own, which then also applies in first person */
    @Getter
    protected boolean customBlockStance;
    /**
     * Armour penetration of custom melee swings, in the units of armour {@code PenetrationResistance}. A swing striking armour that
     * resists more is deflected. Negative disables the check.
     */
    @Getter
    protected float meleeArmorPenetration = -1F;

    // Placeable Settings
    /** If true, using the item on a block stands it there, or mounts it on a wall, for decoration. Meant for flags. */
    @Getter
    protected boolean placeable;
    /** How far the foot of the pole lies below the origin of the gun model, in model units. */
    @Getter
    protected float placeableFootDepth = 20F;

    // Deployable Settings
    /**
     * If true, then the bullet does not shoot when right-clicked, but must instead be placed on the ground
     */
    @Getter
    protected boolean deployable;
    @Getter
    protected String deployableModelName = StringUtils.EMPTY;
    @Getter
    protected String deployableModelClassName = StringUtils.EMPTY;

    /** Dedicated-server-safe counterpart to the client-populated model class name. */
    public String resolveDeployableModelClassName()
    {
        return StringUtils.isNotBlank(deployableModelClassName) ? deployableModelClassName : findModelClass(deployableModelName, contentPack);
    }
    @Getter
    protected ResourceLocation deployableTexture;
    /**
     * The deployable model's texture
     */
    protected String deployableTextureName = StringUtils.EMPTY;
    /**
     * Various deployable settings controlling the player view limits and standing position
     */
    @Getter
    protected float standBackDist = 1.5F;
    @Getter
    protected float topViewLimit = -60F;
    @Getter
    protected float bottomViewLimit = 30F;
    @Getter
    protected float sideViewLimit = 40F;
    @Getter
    protected float pivotHeight = 0.375F;
    @Nullable
    private Vec3 measuredDeployableMuzzlePivot;
    @Nullable
    private Vec3 measuredDeployableMuzzle;

    // Default Scope Settings. Overriden by scope attachments
    // In many cases, this will simply be iron sights
    /**
     * The zoom level of the default scope
     */
    @Getter
    protected float zoomFactor = 1F;
    /**
     * The FOV zoom level of the default scope
     */
    @Getter
    protected float fovFactor = 1.5F;
    /**
     * Gives night vision while scoped if true
     */
    @Getter
    protected boolean allowNightVision;
    /** Thermal imaging while looking through the gun's own scope, from the Labjac Edition's {@code HasThermalVision} */
    protected boolean thermalVision;

    /** Whether shots eject spent casings, as an authored casing model or the default casing particle; off for caseless weapons */
    @Getter
    protected boolean ejectCasings = true;
    /**
     * For adding a bullet casing model to render
     */
    protected String casingModelName = StringUtils.EMPTY;
    @Getter
    protected String casingModelClassName = StringUtils.EMPTY;
    @Getter
    protected ResourceLocation casingTexture;
    /*
     * Tyrants and Plebeians smoke puffs. Its parser swaps the two settings, so MuzzleSmokeModel and MuzzleSmokeTexture
     * pick the chamber smoke and ChamberSmokeModel and ChamberSmokeTexture the muzzle smoke; packs made for it rely on that.
     */
    protected String muzzleSmokeModelName = StringUtils.EMPTY;
    protected String muzzleSmokeTextureName = StringUtils.EMPTY;
    protected String chamberSmokeModelName = StringUtils.EMPTY;
    protected String chamberSmokeTextureName = StringUtils.EMPTY;
    @Getter
    protected String muzzleSmokeModelClassName = StringUtils.EMPTY;
    @Getter
    protected ResourceLocation muzzleSmokeTexture;
    @Getter
    protected String chamberSmokeModelClassName = StringUtils.EMPTY;
    @Getter
    protected ResourceLocation chamberSmokeTexture;
    /** Class of the built-in flash selected by {@code FlashModel DefaultFlash}; named here so common code need not load it. */
    public static final String DEFAULT_FLASH_MODEL_CLASS = "com.flansmod.client.model.ModelDefaultFlash";

    /**
     * For adding a muzzle flash model to render
     */
    protected String flashModelName = StringUtils.EMPTY;
    @Getter
    protected String flashModelClassName = StringUtils.EMPTY;
    @Getter
    protected ResourceLocation flashTexture;
    protected String muzzleFlashModelName = StringUtils.EMPTY;
    @Getter
    protected String muzzleFlashModelClassName = StringUtils.EMPTY;
    /**
     * Set a bullet casing texture
     */
    protected String casingTextureName = StringUtils.EMPTY;
    /**
     * Set a muzzle flash texture
     */
    protected String flashTextureName = StringUtils.EMPTY;
    /**
     * Set a hit marker texture
     */
    protected String hitTextureName = StringUtils.EMPTY;
    /** Client-side hit marker texture, replacing the built-in one while this gun is held */
    @Getter
    protected ResourceLocation hitTexture;

    @Getter
    protected String muzzleFlashParticle = FlanParticles.FM_MUZZLE_FLASH;
    @Getter
    protected float muzzleFlashParticleSize = 1F;
    protected boolean useMuzzleFlashDefaults = true;
    protected boolean showMuzzleFlashParticles = true;
    @Getter
    protected boolean showMuzzleFlashParticlesFirstPerson;
    @Getter
    protected Vector3f muzzleFlashParticlesHandOffset = new Vector3f();
    @Getter
    protected Vector3f muzzleFlashParticlesShoulderOffset = new Vector3f();

    // Attachment settings
    /**
     * If this is true, then all attachments are allowed. Otherwise, the list is checked.
     */
    protected boolean allowAllAttachments = true;
    /**
     * The list of allowed attachments for this gun
     */
    @Getter
    protected final List<AttachmentType> allowedAttachments = new ArrayList<>();
    /**
     * Whether each attachment slot is available
     */
    @Getter
    protected boolean allowBarrelAttachments;
    @Getter
    protected boolean allowScopeAttachments;
    @Getter
    protected boolean allowStockAttachments;
    @Getter
    protected boolean allowGripAttachments;
    @Getter
    protected boolean allowGadgetAttachments;
    @Getter
    protected boolean allowSlideAttachments;
    @Getter
    protected boolean allowPumpAttachments;
    @Getter
    protected boolean allowAccessoryAttachments;
    /**
     * The number of generic attachment slots there are on this gun
     */
    @Getter
    protected int numGenericAttachmentSlots;

    // Modifiers
    /**
     * Speeds up or slows down player movement when this item is held
     */
    protected float moveSpeedModifier = 1F;
    /**
     * Gives knockback resistance to the player
     */
    @Getter
    protected float knockbackModifier;
    /** Modifier for (usually decreasing) spread when gun is ADS. -1 uses default values from flansmod.cfg */
    @Getter
    protected float adsSpreadModifier = -1F;
    /** Modifier for (usually decreasing) spread when gun is ADS. -1 uses default values from flansmod.cfg. For shotguns. */
    @Getter
    protected float adsSpreadModifierShotgun = -1F;
    @Getter
    protected float switchDelay;
    protected boolean hasVariableZoom = false;
    protected float minZoom = 1F;
    protected float maxZoom = 4F;
    protected float zoomAugment = 1F;

    @Getter
    protected final GunAnimationConfig animationConfig = new GunAnimationConfig();
    /** Extending, glow, swing trail, melee sparks and light of a blade, before the parts of the weapon change them */
    @Getter
    protected BladeEffects bladeEffects = BladeEffects.NONE;
    /** The slots and presets of a weapon that is put together from parts */
    @Getter
    protected WeaponParts weaponParts = new WeaponParts(this);
    /** The definitions this weapon took the place of, each with the preset or paintjob that looks like it, or nothing */
    @Getter
    protected Map<String, String> replacedNames = Map.of();
    @Getter
    protected final GunKeyframeConfig keyframes = new GunKeyframeConfig();

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);

        // Damage
        damage = readValue("Damage", damage, file);
        meleeDamage = readValue(KEY_MELEE_DAMAGE, meleeDamage, file);
        float configuredMeleeSpeed = readValue("MeleeSpeed", meleeSpeed, file);
        if (Float.isFinite(configuredMeleeSpeed) && configuredMeleeSpeed > 0F)
            meleeSpeed = configuredMeleeSpeed;
        float configuredMeleeRange = readValue("MeleeRange", meleeRange, file);
        if (Float.isFinite(configuredMeleeRange) && configuredMeleeRange > 0F)
            meleeRange = configuredMeleeRange;
        meleeDamageDriveableModifier = readValue("MeleeDamageDriveableModifier", meleeDamageDriveableModifier, file);
        readVehicleMeleeDamage(file);

        // Reload
        canForceReload = readValue("CanForceReload", canForceReload, file);
        reloadTime = readValue("ReloadTime", reloadTime, file);
        readHandling(file);
        keyframes.read(file);
        consumeBulletType = readValue("ConsumeBulletType", consumeBulletType, file);
        bulletsPerReload = readValue("BulletsPerReload", bulletsPerReload, file);

        // Fire Rate
        shootDelay = readValue("ShootDelay", shootDelay, file);
        roundsPerMin = readValue("RPM", roundsPerMin, file);
        roundsPerMin = readValue("RoundsPerMin", roundsPerMin, file);

        // Accuracy
        bulletSpread = readValue("Accuracy", bulletSpread, file);
        bulletSpread = readValue("Spread", bulletSpread, file);
        if (hasValueForConfigField("Dispersion", file))
        {
            bulletSpread = readValue("Dispersion", 0F, file) * Mth.DEG_TO_RAD / ShootingHelper.ANGULAR_SPREAD_FACTOR;
            readDispersion = true;
        }
        spreadPattern = readValue("SpreadPattern", spreadPattern, EnumSpreadPattern.class, file);
        adsSpreadModifier = readValue("ADSSpreadModifier", adsSpreadModifier, file);
        adsSpreadModifierShotgun = readValue("ADSSpreadModifierShotgun", adsSpreadModifierShotgun, file);

        // Recoil
        recoilPitch = readValue("Recoil", recoilPitch, file);
        recoilCounterCoefficient = readValue("CounterRecoilForce", recoilCounterCoefficient, file);
        recoilCounterCoefficientSneaking = readValue("CounterRecoilForceSneaking", recoilCounterCoefficientSneaking, file);
        recoilCounterCoefficientProne = readValue("CounterRecoilForceProne", recoilCounterCoefficientProne, file);
        recoilCounterCoefficientSprinting = readValue("CounterRecoilForceSprinting", recoilCounterCoefficientSprinting, file);
        recoilYaw = readValue("RecoilYaw", recoilYaw, file);
        rndRecoilPitchRange = readValue("RandomRecoilRange", rndRecoilPitchRange, file);
        rndRecoilYawRange = readValue("RandomRecoilYawRange", rndRecoilYawRange, file);
        decreaseRecoilPitch = readValue("DecreaseRecoil", decreaseRecoilPitch, file);
        decreaseRecoilYaw = readValue("DecreaseRecoilYaw", decreaseRecoilYaw, file);
        recoilWalkingMultiplier = readValue("RecoilWalkingMultiplier", recoilWalkingMultiplier, file);
        recoilWalkingMultiplierYaw = readValue("RecoilWalkingMultiplierYaw", recoilWalkingMultiplierYaw, file);
        recoilSprintingMultiplier = readValue("RecoilSprintingMultiplier", recoilSprintingMultiplier, file);
        recoilSprintingMultiplierYaw = readValue("RecoilSprintingMultiplierYaw", recoilSprintingMultiplierYaw, file);
        recoilSneakingMultiplier = readValue("RecoilSneakingMultiplier", recoilSneakingMultiplier, file);
        recoilSneakingMultiplierYaw = readValue("RecoilSneakingMultiplierYaw", recoilSneakingMultiplierYaw, file);
        readFancyRecoil(file);
        readScreenShake(file);

        // Ammo
        numBullets = readValue("NumBullets", numBullets, file);
        numPrimaryAmmoItems = readValue("NumAmmoSlots", numPrimaryAmmoItems, file);
        numPrimaryAmmoItems = readValue("NumAmmoItemsInGun", numPrimaryAmmoItems, file);
        numPrimaryAmmoItems = readValue("LoadIntoGun", numPrimaryAmmoItems, file);
        numBurstRounds = readValue("NumBurstRounds", numBurstRounds, file);
        allowSpreadByBullet = readValue("AllowSpreadByBullet", allowSpreadByBullet, file);
        allowNumBulletsByBulletType = readValue("AllowNumBulletsByBulletType", allowNumBulletsByBulletType, file);
        bulletSpeed = readValue("BulletSpeed", StringUtils.EMPTY, file).equalsIgnoreCase("instant") ? 0F : readValue("BulletSpeed", bulletSpeed, file);
        float muzzleVelocity = readValue("MuzzleVelocity", 0F, file);
        if (muzzleVelocity > 0F)
            bulletSpeed = muzzleVelocity / 20F;
        readLines("Ammo", file).ifPresent(lines -> lines.forEach(ammoLine -> ammo.add(ResourceUtils.sanitize(ammoLine))));
        ShootableType.readAmmoGroups(file, ammoGroups);
        ammoOverrides = readAmmoOverrides(file);
        removedAmmo = RemovedAmmo.read(file);
        resolvedAmmo.set(null);

        // Lock on settings
        canLockOnAngle = readValue("CanLockOnAngle", canLockOnAngle, file);
        canLockOnAngle = readValue("CanLockAngle", canLockOnAngle, file);
        lockOnToDriveables = readValue("LockOnToDriveables", lockOnToDriveables, file);
        lockOnToVehicles = readValue("LockOnToVehicle", lockOnToVehicles, file);
        lockOnToVehicles = readValue("LockOnToVehicles", lockOnToVehicles, file);
        lockOnToPlanes = readValue("LockOnToPlanes", lockOnToPlanes, file);
        lockOnToMechas = readValue("LockOnToMechas", lockOnToMechas, file);
        lockOnToPlayers = readValue("LockOnToPlayers", lockOnToPlayers, file);
        lockOnToLivings = readValue("LockOnToLivings", lockOnToLivings, file);
        maxRangeLockOn = readValue("MaxRangeLockOn", maxRangeLockOn, file);

        // Other settings
        knockback = readValue("Knockback", knockback, file);
        walkSpreadModifier = readValue("WalkSpreadModifier", walkSpreadModifier, file);
        walkSpreadModifier = readValue("WalkSpreadMultiplier", walkSpreadModifier, file);
        sneakSpreadModifier = readValue("SneakSpreadModifier", sneakSpreadModifier, file);
        sneakSpreadModifier = readValue("SneakSpreadMultiplier", sneakSpreadModifier, file);
        proneSpreadModifier = readValue("ProneSpreadModifier", proneSpreadModifier, file);
        proneSpreadModifier = readValue("ProneSpreadMultiplier", proneSpreadModifier, file);
        sprintSpreadModifier = readValue("SprintSpreadModifier", sprintSpreadModifier, file);
        sprintSpreadModifier = readValue("SprintSpreadMultiplier", sprintSpreadModifier, file);
        airborneSpreadModifier = readValue("AirborneSpreadModifier", airborneSpreadModifier, file);
        airborneSpreadModifier = readValue("AirborneSpreadMultiplier", airborneSpreadModifier, file);
        allowRearm = readValue("AllowRearm", allowRearm, file);
        consumeGunUponUse = readValue("ConsumeGunOnUse", consumeGunUponUse, file);
        showCrosshair = readValue("ShowCrosshair", showCrosshair, file);
        dropItemOnShoot = readValue("DropItemOnShoot", dropItemOnShoot, file);
        minigunStartSpeed = readValue("MinigunStartSpeed", minigunStartSpeed, file);
        fuseLit = readValue("hasLabigunDelay", fuseLit, file);
        canShootUnderwater = readValue("CanShootUnderwater", canShootUnderwater, file);
        canSetPosition = readValue("CanSetPosition", canSetPosition, file);
        oneHanded = readValue("OneHanded", oneHanded, file);
        forceAimPose = readValue("ForceAimPose", forceAimPose, file);
        supportArm = readValue("SupportArm", supportArm, file);
        mirrorInLeftHand = readValue("MirrorInLeftHand", mirrorInLeftHand, file);
        offHandWeapon = readValue("OffHandWeapon", offHandWeapon, file);
        usableByPlayers = readValue("UsableByPlayers", usableByPlayers, file);
        toggleable = readValue("Toggleable", toggleable, file);
        usableByMechas = readValue("UsableByMechas", usableByMechas, file);
        standBackDist = readValue("StandBackDistance", standBackDist, file);
        topViewLimit = readValue("TopViewLimit", topViewLimit, file);
        if (topViewLimit > 0F)
            topViewLimit = -topViewLimit;
        bottomViewLimit = readValue("BottomViewLimit", bottomViewLimit, file);
        sideViewLimit = Math.min(40F, readValue("SideViewLimit", sideViewLimit, file));
        pivotHeight = readValue("PivotHeight", pivotHeight, file);
        itemUseAction = readValue("ItemUseAction", itemUseAction, UseAnim.class, file);
        // This is needed, because the presence of the value overrides the default value of zero.
        if (file.hasConfigLine(HIP_FIRE_WHILE_SPRINTING_KEY))
            hipFireWhileSprinting = readValue(HIP_FIRE_WHILE_SPRINTING_KEY, false, file) ? 1 : 2;

        // Melee
        meleeTime = readValue("MeleeTime", meleeTime, file);
        readFloatValuesInLines("AddNode", file, 6).ifPresent(lines -> lines.forEach(values ->
        {
            meleePath.add(new Vector3f(values[0] / 16F, values[1] / 16F, values[2] / 16F));
            meleePathAngles.add(new Vector3f(values[3], values[4], values[5]));
        }));
        readFloatValuesInLines("MeleeDamagePoint", file, 3).ifPresent(lines -> lines.forEach(values -> meleeDamagePoints.add(new Vector3f(values[0] / 16F, values[1] / 16F, values[2] / 16F))));
        readFloatValuesInLines("MeleeDamageOffset", file, 3).ifPresent(lines -> lines.forEach(values -> meleeDamagePoints.add(new Vector3f(values[0] / 16F, values[1] / 16F, values[2] / 16F))));
        readDirectionalMeleeSwing(EnumMeleeDirection.LEFT, file);
        readDirectionalMeleeSwing(EnumMeleeDirection.RIGHT, file);
        readDirectionalMeleeSwing(EnumMeleeDirection.UP, file);
        meleeArmorPenetration = readValue("SwordArmorPen", meleeArmorPenetration, file);
        meleeArmorPenetration = readValue("MeleeArmorPenetration", meleeArmorPenetration, file);
        readShootMelee(file);
        bladeEffects = BladeEffects.read(file);
        weaponParts = new WeaponParts(this, file, bladeEffects);
        Map<String, String> replaced = new LinkedHashMap<>();
        PlayerClass.readReplacements(file).forEach((oldName, look) -> replaced.put(ResourceUtils.sanitize(oldName), look));
        replacedNames = Collections.unmodifiableMap(replaced);

        // Player modifiers
        moveSpeedModifier = readValue("MoveSpeedModifier", moveSpeedModifier, file);
        moveSpeedModifier = readValue("Slowness", moveSpeedModifier, file);
        knockbackModifier = readValue("KnockbackReduction", knockbackModifier, file);
        knockbackModifier = readValue("KnockbackModifier", knockbackModifier, file);
        switchDelay = readValue("SwitchDelay", switchDelay, file);

        // Information
        showAttachments = readValue("ShowAttachments", showAttachments, file);
        showDamage = readValue("ShowDamage", showDamage, file);
        showRecoil = readValue("ShowRecoil", showRecoil, file);
        showSpread = readValue("ShowAccuracy", showSpread, file);
        showReloadTime = readValue("ShowReloadTime", showReloadTime, file);
        showShootDelay = readValue("ShowShootDelay", showShootDelay, file);
        showBulletSpeed = readValue("ShowBulletSpeed", showBulletSpeed, file);
        showMode = readValue("ShowMode", showMode, file);

        // Sounds
        distortSound = readValue("DistortSound", distortSound, file);
        shootSoundLength = readValue("SoundLength", shootSoundLength, file);
        idleSoundLength = readValue("IdleSoundLength", idleSoundLength, file);
        warmupSoundLength = readValue("WarmupSoundLength", warmupSoundLength, file);
        idleSoundRange = readValue("IdleSoundRange", idleSoundRange, file);
        meleeSoundRange = readValue("MeleeSoundRange", meleeSoundRange, file);
        reloadSoundRange = readValue("ReloadSoundRange", reloadSoundRange, file);
        gunSoundRange = readValue("GunSoundRange", gunSoundRange, file);
        shootSound = readSound("ShootSound", shootSound, file);
        bulletInsert = readSound("BulletInsertSound", bulletInsert, file);
        actionSound = readSound("ActionSound", actionSound, file);
        actionEndSound = readSound("ActionEndSound", actionEndSound, file);
        muzzleParticleHave = readValue("muzzleParticleHave", muzzleParticleHave, file);
        muzzleParticle = readValue("muzzleParticle", muzzleParticle, file).trim();
        muzzleParticleCount = Math.max(0, Math.min(64, readValue("muzzleParticleCount", muzzleParticleCount, file)));
        float offset = readValue("muzzleOffset", muzzleOffset, file);
        muzzleOffset = Float.isFinite(offset) ? Math.max(0F, Math.min(16F, offset)) : 5F;
        lastShootSound = readSound("LastShootSound", lastShootSound, file);
        suppressedShootSound = readSound("SuppressedShootSound", suppressedShootSound, file);
        lastShootSoundSuppressed = readSound("LastSuppressedShootSound", lastShootSoundSuppressed, file);
        reloadSound = readSound("ReloadSound", reloadSound, file);
        reloadSoundOnEmpty = readSound("EmptyReloadSound", reloadSoundOnEmpty, file);
        clickSoundOnEmpty = readSound("EmptyClickSound", clickSoundOnEmpty, file);
        clickSoundOnEmptyRepeated = readSound("EmptyClickSoundRepeated", clickSoundOnEmptyRepeated, file);
        modeSwitchSound = readSound("ModeSwitchSound", modeSwitchSound, file);
        equipSound = readSound("EquipSound", equipSound, file);
        ironSightOffset = readVector("IronSightOffset", ironSightOffset, file);
        if (!Float.isFinite(ironSightOffset.x) || !Float.isFinite(ironSightOffset.y) || !Float.isFinite(ironSightOffset.z))
            ironSightOffset = new Vector3f();
        aimTimeConstant = readValue("AimTimeConstant", aimTimeConstant, file);
        aimTimeConstant = Float.isFinite(aimTimeConstant) && aimTimeConstant >= 0F ? Math.min(0.95F, aimTimeConstant) : 0.66F;
        runPosTime = readValue("RunPosTime", runPosTime, file);
        runPosTime = Float.isFinite(runPosTime) && runPosTime >= 0F ? Math.min(1200F, runPosTime) : -1F;
        ironSightPitch = readValue("IronSightPitch", ironSightPitch, file);
        if (!Float.isFinite(ironSightPitch))
            ironSightPitch = 0F;
        String configuredFrame = readValue("FirstPersonFrame", firstPersonFrame == null ? StringUtils.EMPTY : firstPersonFrame.getDisplayName(), file);
        if (!configuredFrame.isBlank())
        {
            EnumGunFirstPersonFrame parsedFrame = EnumGunFirstPersonFrame.parse(configuredFrame);
            if (parsedFrame == null)
                FlansLog.log.warn("Unknown FirstPersonFrame '{}' in {}; expected 1.7.10 or 1.12.2", configuredFrame, originalShortName);
            firstPersonFrame = parsedFrame;
        }
        bow = readValue("Bow", bow, file);
        oldGun = readValue("OldGun", oldGun, file);
        repeatingGun = readValue("RepeatingGun", repeatingGun, file);
        heavy = readValue("Heavy", heavy, file);
        idleSound = readSound("IdleSound", idleSound, file);
        toggleOnSound = readSound("ToggleOnSound", toggleOnSound, file);
        toggleOffSound = readSound("ToggleOffSound", toggleOffSound, file);
        meleeSound = readSound("MeleeSound", meleeSound, file);
        meleeHitSound = readSound("MeleeHitSound", meleeHitSound, file);
        shieldHitSound = readSound("ShieldHitSound", shieldHitSound, file);

        // Looping sounds
        warmupSound = readSound("WarmupSound", warmupSound, file);
        loopedSound = readSound("LoopedSound", loopedSound, file);
        loopedSound = readSound("SpinSound", loopedSound, file);
        cooldownSound = readSound("CooldownSound", cooldownSound, file);
        lockOnSound = readSound("LockOnSound", lockOnSound, file);
        distantShootSound = readSound("DistantSound", distantShootSound, file);
        distantShootSound = readSound("DistantShootSound", distantShootSound, file);
        loopedSoundLength = readValue("LoopedSoundLength", loopedSoundLength, file);
        loopedSoundLength = readValue("SpinSoundLength", loopedSoundLength, file);
        lockOnSoundTime = readValue("LockOnSoundTime", lockOnSoundTime, file);
        distantSoundRange = readValue("DistantSoundRange", distantSoundRange, file);
        useLoopingSounds = StringUtils.isNotBlank(warmupSound) || StringUtils.isNotBlank(loopedSound) || StringUtils.isNotBlank(cooldownSound);

        registerSoundTimer("SoundLength", () -> shootSound, () -> shootSoundLength, length -> shootSoundLength = length);
        registerSoundTimer("IdleSoundLength", () -> idleSound, () -> idleSoundLength, length -> idleSoundLength = length);
        registerSoundTimer("WarmupSoundLength", () -> warmupSound, () -> warmupSoundLength, length -> warmupSoundLength = length);
        registerSoundTimer("LoopedSoundLength", () -> loopedSound, () -> loopedSoundLength, length -> loopedSoundLength = length);

        // Mode. Legacy content permits multiple values here (for example
        // "Mode FullAuto Burst SemiAuto"). Do not use readValue: it correctly
        // warns about additional values for scalar fields, but Mode is a list.
        String[] submodeSplit = readValues("Mode", file);
        if (submodeSplit.length > 0)
        {
            // A LinkedHashSet preserves the author-defined cycle order while
            // keeping duplicate entries from producing a no-op key press.
            Set<EnumFireMode> configuredModes = new LinkedHashSet<>();
            for (String configuredMode : submodeSplit)
                configuredModes.add(EnumFireMode.getFireMode(configuredMode));

            submode = configuredModes.toArray(EnumFireMode[]::new);
            mode = submode[0];
        }
        defaultmode = mode;

        // Overlay and zoom settings
        overlayName = readResource("Scope", overlayName, file);
        if (overlayName.equals("none"))
            overlayName = StringUtils.EMPTY;
        zoomFactor = readValue("ZoomLevel", zoomFactor, file);
        fovFactor = readValue("FOVZoomLevel", fovFactor, file);
        allowNightVision = readValue("AllowNightVision", allowNightVision, file);
        thermalVision = readValue("HasThermalVision", thermalVision, file);
        thermalVision = readValue("HasThermal", thermalVision, file);
        hasVariableZoom = readValue("HasVariableZoom", hasVariableZoom, file);
        minZoom = readValue("MinZoom", minZoom, file);
        maxZoom = readValue("MaxZoom", maxZoom, file);
        zoomAugment = readValue("ZoomAugment", zoomAugment, file);
        if (maxZoom > 1F && hasVariableZoom)
            secondaryFunction = EnumFunction.ZOOM;

        // Models & Textures
        placeable = readValue("Placeable", placeable, file);
        placeableFootDepth = readValue("PlaceableFootDepth", placeableFootDepth, file);
        deployable = readValue("Deployable", deployable, file);
        deployableModelName = readValue("DeployedModel", deployableModelName, file);
        deployableTextureName = readResource("DeployedTexture", deployableTextureName, file);
        ejectCasings = readValue("EjectCasings", ejectCasings, file);
        casingModelName = readValue("CasingModel", casingModelName, file);
        casingTextureName = readResource("CasingTexture", casingTextureName, file);
        muzzleSmokeModelName = readValue("ChamberSmokeModel", muzzleSmokeModelName, file);
        muzzleSmokeTextureName = readResource("ChamberSmokeTexture", muzzleSmokeTextureName, file);
        chamberSmokeModelName = readValue("MuzzleSmokeModel", chamberSmokeModelName, file);
        chamberSmokeTextureName = readResource("MuzzleSmokeTexture", chamberSmokeTextureName, file);
        flashModelName = readValue("FlashModel", flashModelName, file);
        flashTextureName = readResource("FlashTexture", flashTextureName, file);
        muzzleFlashModelName = readValue("MuzzleFlashModel", muzzleFlashModelName, file);
        hitTextureName = readResource("HitTexture", hitTextureName, file);

        // Particles
        muzzleFlashParticle = readValue("MuzzleFlashParticle", muzzleFlashParticle, file);
        muzzleFlashParticleSize = readValue("MuzzleFlashParticleSize", muzzleFlashParticleSize, file);
        showMuzzleFlashParticlesFirstPerson = readValue("ShowMuzzleFlashParticleFirstPerson", showMuzzleFlashParticlesFirstPerson, file);
        muzzleFlashParticlesShoulderOffset = readVector("MuzzleFlashParticleShoulderOffset", muzzleFlashParticlesShoulderOffset, file);
        muzzleFlashParticlesHandOffset = readVector("MuzzleFlashParticleHandOffset", muzzleFlashParticlesHandOffset, file);
        showMuzzleFlashParticles = readValue("ShowMuzzleFlashParticle", showMuzzleFlashParticles, file);
        useMuzzleFlashDefaults = !file.hasConfigLine("ShowMuzzleFlashParticle");

        // Attachment settings
        allowAllAttachments = readValue("AllowAllAttachments", allowAllAttachments, file);
        if (hasValueForConfigField("AllowAttachments", file))
            readValuesToList("AllowAttachments", file).forEach(attachment -> allowedAttachments.add(AttachmentType.getAttachment(ResourceUtils.sanitize(attachment))));

        allowBarrelAttachments = readValue("AllowBarrelAttachments", allowBarrelAttachments, file);
        allowScopeAttachments = readValue("AllowScopeAttachments", allowScopeAttachments, file);
        allowStockAttachments = readValue("AllowStockAttachments", allowStockAttachments, file);
        allowGripAttachments = readValue("AllowGripAttachments", allowGripAttachments, file);
        allowGadgetAttachments = readValue("AllowGadgetAttachments", allowGadgetAttachments, file);
        allowSlideAttachments = readValue("AllowSlideAttachments", allowSlideAttachments, file);
        allowPumpAttachments = readValue("AllowPumpAttachments", allowPumpAttachments, file);
        allowAccessoryAttachments = readValue("AllowAccessoryAttachments", allowAccessoryAttachments, file);
        numGenericAttachmentSlots = readValue("NumGenericAttachmentSlots", numGenericAttachmentSlots, file);

        // Shield settings
        readFloatValues("Shield", file, 7).ifPresent(values ->
        {
            shield = true;
            shieldDamageAbsorption = values[0];
            shieldOrigin = new Vector3f(values[1] / 16F, values[2] / 16F, values[3] / 16F);
            shieldDimensions = new Vector3f(values[4] / 16F, values[5] / 16F, values[6] / 16F);
        });
        shieldBlockChance = Mth.clamp(readValue("ShieldBlockChance", shieldBlockChance, file), 0F, 1F);
        shieldMaxBlockableMeleeDamage = readValue("ShieldMaxBlockableMeleeDamage", shieldMaxBlockableMeleeDamage, file);

        // Primary Function
        if (file.hasConfigLine(KEY_MELEE_DAMAGE) && meleeDamage > 0F && ammo.isEmpty())
            primaryFunction = EnumFunction.MELEE;
        useCustomMeleeWhenShoot = readValue("UseCustomMeleeWhenShoot", useCustomMeleeWhenShoot, file);
        if (readFieldWithOptionalValue("UseCustomMelee", false, file) && ammo.isEmpty())
            primaryFunction = EnumFunction.CUSTOM_MELEE;
        primaryFunction = EnumFunction.get(readValue("PrimaryFunction", primaryFunction.toString(), file));

        // Secondary Function
        if ((file.hasConfigLine("ZoomLevel") && zoomFactor > 1F) || (maxZoom > 1F && hasVariableZoom))
            secondaryFunction = EnumFunction.ZOOM;
        else if (file.hasConfigLine("FOVZoomLevel") && fovFactor > 1F)
            secondaryFunction = EnumFunction.ADS_ZOOM;
        if (file.hasConfigLine(KEY_MELEE_DAMAGE) && meleeDamage > 0F && primaryFunction != EnumFunction.MELEE && StringUtils.isBlank(overlayName))
            secondaryFunction = EnumFunction.MELEE;
        if (readFieldWithOptionalValue("UseCustomMelee", false, file) && primaryFunction != EnumFunction.CUSTOM_MELEE)
            secondaryFunction = EnumFunction.CUSTOM_MELEE;
        secondaryFunction = EnumFunction.get(readValue("SecondaryFunction", secondaryFunction.toString(), file));
        if (secondaryFunction == EnumFunction.THROW && hasValueForConfigField("ThrowSpeedMs", file))
            bulletSpeed = readValue("ThrowSpeedMs", bulletSpeed * 20F, file) / 20F;
        // Throwing is driven by the vanilla use key, which only the secondary function is bound to.
        if (primaryFunction == EnumFunction.THROW)
        {
            logError("PrimaryFunction Throw is not supported, use SecondaryFunction Throw instead", file);
            primaryFunction = EnumFunction.SHOOT;
        }

        // Like throwing, drawing is driven by the vanilla use key. The other button must not shoot without a draw.
        if (primaryFunction == EnumFunction.DRAW)
        {
            logError("PrimaryFunction Draw is not supported, use SecondaryFunction Draw instead", file);
            primaryFunction = EnumFunction.SHOOT;
            secondaryFunction = EnumFunction.DRAW;
        }
        if (secondaryFunction == EnumFunction.DRAW && primaryFunction == EnumFunction.SHOOT)
            primaryFunction = EnumFunction.MELEE;

        // Drawing
        drawTime = Math.max(1, readValue("DrawTime", drawTime, file));
        drawSound = readSound("DrawSound", drawSound, file);

        // Throwing
        throwMass = readValue("ThrowMass", throwMass, file);
        throwChargeTime = Math.max(0, readValue("ThrowChargeTime", throwChargeTime, file));

        recoilYaw /= 10F;
        // Zero means "not authored", which is what hands crouching over to
        // RecoilSneakingMultiplierYaw. A divisor of zero or less cannot decrease
        // anything - it would divide by zero or flip the recoil - so it is
        // discarded rather than honoured.
        if (decreaseRecoilYaw < 0F || !Float.isFinite(decreaseRecoilYaw))
            decreaseRecoilYaw = 0F;

        if (lockOnToDriveables)
        {
            lockOnToPlanes = true;
            lockOnToVehicles = true;
            lockOnToMechas = true;
        }
    }

    @Override
    protected void readClient(TypeFile file)
    {
        animationConfig.read(file);
        keyframes.loadAnimations(contentPack, file);
        super.readClient(file);
        deployableModelClassName = findModelClass(deployableModelName, contentPack);
        deployableTexture = loadTexture(deployableTextureName, this);
        casingModelClassName = findModelClass(casingModelName, contentPack);
        casingTexture = loadTexture(casingTextureName, this);
        muzzleSmokeModelClassName = findModelClass(muzzleSmokeModelName, contentPack);
        muzzleSmokeTexture = loadTexture(muzzleSmokeTextureName, this);
        chamberSmokeModelClassName = findModelClass(chamberSmokeModelName, contentPack);
        chamberSmokeTexture = loadTexture(chamberSmokeTextureName, this);
        flashModelClassName = findModelClass(flashModelName, contentPack);
        flashTexture = StringUtils.isBlank(flashTextureName) && DEFAULT_FLASH_MODEL_CLASS.equalsIgnoreCase(flashModelClassName)
            ? FlansModTextures.TEXTURE_DEFAULTFLASH
            : loadTexture(flashTextureName, this);
        hitTexture = StringUtils.isBlank(hitTextureName) ? null : loadTexture(hitTextureName, this);
        muzzleFlashModelClassName = findModelClass(muzzleFlashModelName, contentPack);
    }

    public float getIdleSoundRange()
    {
        return ModCommonConfig.packSoundRange(idleSoundRange, ModCommonConfig.get().gunActionSoundRange());
    }

    public float getMeleeSoundRange()
    {
        return ModCommonConfig.packSoundRange(meleeSoundRange, ModCommonConfig.get().meleeSoundRange());
    }

    public float getReloadSoundRange()
    {
        return ModCommonConfig.packSoundRange(reloadSoundRange, ModCommonConfig.get().reloadSoundRange());
    }

    public float getGunSoundRange()
    {
        return ModCommonConfig.packSoundRange(gunSoundRange, ModCommonConfig.get().gunFireSoundRange());
    }

    public float getDistantSoundRange()
    {
        return ModCommonConfig.packSoundRange(distantSoundRange, ModCommonConfig.get().gunFireSoundRange() * 1.5F);
    }

    // Named after the definition's CanShootUnderwater flag; callers naturally ask whether a gun cannot.
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public boolean canShootUnderwater()
    {
        return canShootUnderwater;
    }

    /** @return the maximum speed a minigun mode gun can reach */
    public float getMinigunMaxSpeed()
    {
        return MINIGUN_MAX_SPEED;
    }

    public boolean shouldShowCrosshair()
    {
        return showCrosshair;
    }

    public boolean canHipFireWhileSprinting()
    {
        CommonConfigSnapshot config = ModCommonConfig.get();
        boolean defaultDisabled = config != null && config.disableSprintHipFireByDefault();
        return hipFireWhileSprinting != 2 && !(hipFireWhileSprinting == 0 && defaultDisabled);
    }

    public String getClickSoundOnEmpty(boolean repeated)
    {
        if (repeated && StringUtils.isNotBlank(clickSoundOnEmptyRepeated))
            return clickSoundOnEmptyRepeated;
        return clickSoundOnEmpty;
    }

    public String getShootSound(@Nullable ItemStack stack, boolean lastBullet)
    {
        AttachmentType grip = stack == null ? null : getGrip(stack);
        boolean secondaryFire = stack != null && getSecondaryFire(stack);
        if (secondaryFire && grip != null && StringUtils.isNotBlank(grip.secondaryShootSound))
            return grip.secondaryShootSound;

        boolean silenced = isSilencedSound(stack) && !secondaryFire;
        if (lastBullet && silenced && StringUtils.isNotBlank(lastShootSoundSuppressed))
            return lastShootSoundSuppressed;
        if (lastBullet && StringUtils.isNotBlank(lastShootSound))
            return lastShootSound;
        if (silenced && StringUtils.isNotBlank(suppressedShootSound))
            return suppressedShootSound;
        return shootSound;
    }

    // Named after the definition's ShowMuzzleFlashParticles flag; callers naturally ask whether a gun shows none.
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public boolean shouldShowMuzzleFlashParticles()
    {
        CommonConfigSnapshot config = ModCommonConfig.get();
        return useMuzzleFlashDefaults ? config == null || config.muzzleFlashParticlesDefault() : showMuzzleFlashParticles;
    }

    /**
     * Whether this gun has a muzzle flash model configured. This is
     * deliberately based on the raw definition names so common code can decide
     * whether to dispatch a passenger flash without resolving client-only model
     * classes.
     */
    public boolean hasMuzzleFlashModel()
    {
        return !isBlankModelName(flashModelName) || !isBlankModelName(muzzleFlashModelName);
    }

    /**
     * False when a flash model already draws in the shooter's view. Reads the raw names, since the
     * server asks and only clients resolve model classes; the built-in flash needs no texture line.
     */
    public boolean shouldShowMuzzleFlashParticleToShooter()
    {
        return StringUtils.isBlank(flashTextureName) && isBlankModelName(flashModelName) && StringUtils.isBlank(muzzleFlashModelName);
    }

    private static boolean isBlankModelName(String modelName)
    {
        return StringUtils.isBlank(modelName) || modelName.equalsIgnoreCase("null") || modelName.equalsIgnoreCase("none");
    }

    private void readFancyRecoil(TypeFile file)
    {
        readValues("FancyRecoil", file, 1).ifPresent(fancyRecoil ->
        {
            try
            {
                recoil.read(fancyRecoil);
                useFancyRecoil = true;
                // The Labjac Edition takes the camera kick from the vertical FancyRecoil value
                String vertical = fancyRecoil[0];
                cameraRecoil = Float.parseFloat(vertical.substring(vertical.indexOf('=') + 1));
            }
            catch (Exception ex)
            {
                useFancyRecoil = false;
                logError("Failed to read FancyRecoil '" + String.join(StringUtils.SPACE, fancyRecoil) + "'", file, ex);
            }
        });
    }

    private void readScreenShake(TypeFile file)
    {
        hasScreenShake = readValue("HasScreenShake", hasScreenShake, file);
        screenShakeUsesSustainedRecoil = !"Clean".equalsIgnoreCase(readValue("ScreenShakeStyle", "Sustained", file));
        screenShakeIntensity = Math.max(0F, readValue("ScreenShakeIntensity", screenShakeIntensity, file));
        cameraRecoil = Math.max(0F, readValue("CameraRecoil", cameraRecoil, file));
        screenShakeCameraKick = readValue("ScreenShakeCameraKick", screenShakeCameraKick, file);
    }

    public boolean isAllowAllAttachments()
    {
        return allowAllAttachments || ModCommonConfig.forceAllowAllAttachments();
    }

    /** Whether this gun is currently allowed to occupy one hand under the server's gameplay policy. */
    public boolean isOneHanded()
    {
        return effectiveOneHanded(oneHanded, ModCommonConfig.disableDualWielding());
    }

    static boolean effectiveOneHanded(boolean definitionAllows, boolean globallyDisabled)
    {
        return definitionAllows && !globallyDisabled;
    }

    public Optional<ShootableType> getDefaultAmmo()
    {
        return ShootableType.findDefaultAmmo(getAmmoTypes(), contentPack);
    }

    /** @return the ammunition loaded without carrying any, for the mode the gun is in */
    public Optional<ShootableType> getDefaultAmmo(ItemStack stack)
    {
        return ShootableType.findDefaultAmmo(getAmmoTypes(stack), contentPack);
    }

    @Override
    public boolean hasZoomOverlay()
    {
        return getOverlay().isPresent();
    }

    @Override
    public boolean hasThermalVision()
    {
        return thermalVision;
    }

    @Override
    public ResourceLocation getZoomOverlay()
    {
        return Optional.ofNullable(overlay).orElse(FlansModTextures.FALLBACK_TEXTURE);
    }

    /** @return the ammunition the gun takes, as a list of the caller's own */
    public List<ShootableType> getAmmoTypes()
    {
        return new ArrayList<>(resolvedAmmoTypes());
    }

    /**
     * @return the ammunition this gun takes in its current mode, as a list of the caller's own: the {@code SecondaryAmmo} of its grip in secondary mode, or the gun's own when the grip names
     *         none that is registered
     */
    public List<ShootableType> getAmmoTypes(ItemStack stack)
    {
        AttachmentType grip = getSecondaryFire(stack) ? getGrip(stack) : null;
        if (grip != null && !grip.getSecondaryAmmo().isEmpty())
        {
            List<ShootableType> secondary = new ArrayList<>(ShootableType.findAmmoTypes(new LinkedHashSet<>(grip.getSecondaryAmmo()), grip.getContentPack()));
            if (!secondary.isEmpty())
                return secondary;
        }
        return getAmmoTypes();
    }

    /** @return whether the gun takes any ammunition, without copying the list */
    public boolean hasAmmoTypes()
    {
        return !resolvedAmmoTypes().isEmpty();
    }

    /**
     * Resolves the ammunition by name across every content pack, which guns ask for constantly, so the result is kept
     * until the ammunition the packs register changes.
     */
    private List<ShootableType> resolvedAmmoTypes()
    {
        int revision = ShootableType.getAmmoGroupRevision();
        ResolvedAmmo cached = resolvedAmmo.get();
        if (cached != null && cached.revision() == revision)
            return cached.types();
        List<ShootableType> resolved = List.copyOf(resolveAmmoTypes());
        resolvedAmmo.set(new ResolvedAmmo(revision, resolved));
        return resolved;
    }

    private List<ShootableType> resolveAmmoTypes()
    {
        List<ShootableType> ammoInGunType = ShootableType.findAmmoTypes(ammo, contentPack);
        List<ShootableType> ammoFromAdditionalMapping = ShootableType.getAdditionalAmmoMapping().getOrDefault(originalShortName, List.of());
        List<ShootableType> ammoFromGroups = ShootableType.findAmmoTypesInGroups(ammoGroups);
        List<ShootableType> ammoTypes = new ArrayList<>(ammoInGunType.size() + ammoFromAdditionalMapping.size() + ammoFromGroups.size());
        ammoTypes.addAll(ammoInGunType);
        ammoTypes.addAll(ammoFromAdditionalMapping);
        ammoFromGroups.stream().filter(ammoType -> !ammoTypes.contains(ammoType)).forEach(ammoTypes::add);
        // RemoveAmmo is applied last so it overrides Ammo, AddAmmo and every ammo group.
        if (!removedAmmo.isEmpty())
            ammoTypes.removeIf(ammoType -> removedAmmo.removes(ammoType.getOriginalShortName()));
        return ammoTypes;
    }

    /**
     * Return the currently active scope on this gun. Search attachments, and by default, simply give the gun
     */
    @NotNull
    public IScope getCurrentScope(ItemStack gunStack)
    {
        IScope attachedScope = getScope(gunStack);
        return attachedScope == null ? this : attachedScope;
    }

    @Override
    public boolean hasVariableZoom()
    {
        return hasVariableZoom;
    }

    @Override
    public float getMinZoom()
    {
        return minZoom;
    }

    @Override
    public float getMaxZoom()
    {
        return maxZoom;
    }

    @Override
    public float getZoomAugment()
    {
        return zoomAugment;
    }

    /**
     * The ammunition currently chambered in this gun, or null when it is empty or
     * not a gun item. Guns holding several magazines report the first loaded one,
     * which is also the one they fire next.
     *
     * <p>
     * Used for the stats a round modifies while it merely sits in the weapon -
     * recoil and reload time - rather than at the moment it leaves the barrel.
     * </p>
     */
    @Nullable
    public ShootableType getLoadedAmmo(@Nullable ItemStack gunStack)
    {
        if (gunStack == null || !(gunStack.getItem() instanceof GunItem gunItem))
            return null;
        for (int slot = 0; slot < getNumAmmoItemsInGun(gunStack); slot++)
        {
            ItemStack ammoStack = gunItem.getAmmoItemStack(gunStack, slot, ItemStackData.builtInRegistries());
            if (ammoStack != null && ammoStack.getItem() instanceof ShootableItem shootableItem && ShootableItem.hasRoundsLeft(ammoStack))
                return shootableItem.getConfigType();
        }
        return null;
    }

    /** Model-space deployable muzzle data measured by the authoritative content loader. */
    public void setMeasuredDeployableMuzzle(@Nullable Vec3 pivot, @Nullable Vec3 muzzle)
    {
        measuredDeployableMuzzlePivot = pivot;
        measuredDeployableMuzzle = muzzle;
    }

    public boolean hasMeasuredDeployableMuzzle()
    {
        return measuredDeployableMuzzlePivot != null && measuredDeployableMuzzle != null;
    }

    @Nullable
    public Vec3 getMeasuredDeployableMuzzlePivot()
    {
        return measuredDeployableMuzzlePivot;
    }

    @Nullable
    public Vec3 getMeasuredDeployableMuzzle()
    {
        return measuredDeployableMuzzle;
    }

    /** The recoil factor of the chambered round, or 1 when the gun is empty. */
    private float loadedRecoilMultiplier(@Nullable ItemStack gunStack)
    {
        ShootableType loadedAmmo = getLoadedAmmo(gunStack);
        return loadedAmmo == null ? 1F : loadedAmmo.getRecoilMultiplier();
    }

    /** The effects of the blade of this stack, with the colours that its parts bring. */
    public BladeEffects getBladeEffects(ItemStack stack)
    {
        return weaponParts.of(stack).effects();
    }

    /**
     * Returns all types of attachments currently attached to the specified gun, the parts of a weapon that is put together from them included
     */
    public List<AttachmentType> getCurrentAttachments(ItemStack gun)
    {
        checkForTags(gun);
        List<AttachmentType> attachments = new ArrayList<>();
        for (int i = 0; i < numGenericAttachmentSlots; i++)
        {
            appendToTypeList(gun, GunItem.NBT_GENERIC + i, attachments);
        }
        appendToTypeList(gun, GunItem.NBT_BARREL, attachments);
        appendToTypeList(gun, GunItem.NBT_SCOPE, attachments);
        appendToTypeList(gun, GunItem.NBT_STOCK, attachments);
        appendToTypeList(gun, GunItem.NBT_GRIP, attachments);
        appendToTypeList(gun, GunItem.NBT_GADGET, attachments);
        appendToTypeList(gun, GunItem.NBT_SLIDE, attachments);
        appendToTypeList(gun, GunItem.NBT_PUMP, attachments);
        appendToTypeList(gun, GunItem.NBT_ACCESSORY, attachments);
        weaponParts.of(gun).parts().forEach(part -> attachments.add(part.type()));
        return attachments;
    }

    /**
     * Returns all attachment items currently attached to the specified gun
     */
    public List<ItemStack> getCurrentAttachmentItems(ItemStack gun)
    {
        checkForTags(gun);
        List<ItemStack> attachmentItems = new ArrayList<>();
        for (int i = 0; i < numGenericAttachmentSlots; i++)
        {
            appendToItemStackList(gun, GunItem.NBT_GENERIC + i, attachmentItems);
        }
        appendToItemStackList(gun, GunItem.NBT_BARREL, attachmentItems);
        appendToItemStackList(gun, GunItem.NBT_SCOPE, attachmentItems);
        appendToItemStackList(gun, GunItem.NBT_STOCK, attachmentItems);
        appendToItemStackList(gun, GunItem.NBT_GRIP, attachmentItems);
        appendToItemStackList(gun, GunItem.NBT_GADGET, attachmentItems);
        appendToItemStackList(gun, GunItem.NBT_SLIDE, attachmentItems);
        appendToItemStackList(gun, GunItem.NBT_PUMP, attachmentItems);
        appendToItemStackList(gun, GunItem.NBT_ACCESSORY, attachmentItems);
        weaponParts.of(gun).parts().forEach(part -> attachmentItems.add(part.stack().copy()));
        return attachmentItems;
    }

    private void appendToTypeList(ItemStack gun, String name, List<AttachmentType> attachments)
    {
        AttachmentType type = getAttachment(gun, name);
        if (type != null)
            attachments.add(type);
    }

    private void appendToItemStackList(ItemStack gun, String name, List<ItemStack> attachmentItems)
    {
        ItemStack itemStack = getAttachmentItemStack(gun, name);
        if (!itemStack.isEmpty() && itemStack.getItem() instanceof AttachmentItem)
            attachmentItems.add(itemStack);
    }

    // Attachment getter methods
    public AttachmentType getBarrel(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_BARREL);
    }

    public AttachmentType getScope(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_SCOPE);
    }

    public AttachmentType getStock(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_STOCK);
    }

    public AttachmentType getGrip(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_GRIP);
    }

    public AttachmentType getGadget(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_GADGET);
    }

    public AttachmentType getSlide(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_SLIDE);
    }

    public AttachmentType getPump(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_PUMP);
    }

    public AttachmentType getAccessory(ItemStack gun)
    {
        return getAttachment(gun, GunItem.NBT_ACCESSORY);
    }

    public AttachmentType getGeneric(ItemStack gun, int i)
    {
        return getAttachment(gun, GunItem.NBT_GENERIC + i);
    }

    // Attachment ItemStack getter methods
    public ItemStack getBarrelItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_BARREL);
    }

    public ItemStack getScopeItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_SCOPE);
    }

    public ItemStack getStockItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_STOCK);
    }

    public ItemStack getGripItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_GRIP);
    }

    public ItemStack getGadgetItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_GADGET);
    }

    public ItemStack getSlideItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_SLIDE);
    }

    public ItemStack getPumpItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_PUMP);
    }

    public ItemStack getAccessoryItemStack(ItemStack gun)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_ACCESSORY);
    }

    public ItemStack getGenericItemStack(ItemStack gun, int i)
    {
        return getAttachmentItemStack(gun, GunItem.NBT_GENERIC + i);
    }

    /**
     * Generalised attachment getter method
     */
    public AttachmentType getAttachment(ItemStack gun, String name)
    {
        checkForTags(gun);
        CompoundTag tag = ItemStackData.view(gun);
        CompoundTag attachments = tag.getCompound(GunItem.NBT_ATTACHMENTS);
        CompoundTag data = attachments.getCompound(name);
        return AttachmentType.getFromNBT(data);
    }

    /**
     * Generalised attachment ItemStack getter method
     */
    public ItemStack getAttachmentItemStack(ItemStack gun, String name)
    {
        checkForTags(gun);
        CompoundTag tag = ItemStackData.view(gun);
        CompoundTag attachments = tag.getCompound(GunItem.NBT_ATTACHMENTS);
        CompoundTag stackTag = attachments.getCompound(name);
        return ItemStackData.parseBuiltIn(stackTag);
    }

    /**
     * Method to check for null tags and assign default empty tags in that case
     */
    public void checkForTags(ItemStack gun)
    {
        // Asked before every attachment read: a gun that has its tags is only looked at, not copied.
        if (ItemStackData.view(gun).contains(GunItem.NBT_ATTACHMENTS, Tag.TAG_COMPOUND))
            return;
        // Ensure the root tag exists
        CompoundTag tag = ItemStackData.copy(gun);

        // If there's no "attachments" compound, create and populate it
        if (!tag.contains(GunItem.NBT_ATTACHMENTS, Tag.TAG_COMPOUND))
        {
            CompoundTag attachments = new CompoundTag();

            for (int i = 0; i < numGenericAttachmentSlots; i++)
                attachments.put(GunItem.NBT_GENERIC + i, new CompoundTag());

            attachments.put(GunItem.NBT_BARREL, new CompoundTag());
            attachments.put(GunItem.NBT_SCOPE, new CompoundTag());
            attachments.put(GunItem.NBT_STOCK, new CompoundTag());
            attachments.put(GunItem.NBT_GRIP, new CompoundTag());
            attachments.put(GunItem.NBT_GADGET, new CompoundTag());
            attachments.put(GunItem.NBT_SLIDE, new CompoundTag());
            attachments.put(GunItem.NBT_PUMP, new CompoundTag());
            attachments.put(GunItem.NBT_ACCESSORY, new CompoundTag());

            tag.put(GunItem.NBT_ATTACHMENTS, attachments);
            ItemStackData.set(gun, tag);
        }
    }

    public String getReloadSound(@Nullable ItemStack stack)
    {
        if (stack != null && getSecondaryFire(stack) && getGrip(stack) != null && StringUtils.isNotBlank(getGrip(stack).secondaryReloadSound))
            return getGrip(stack).secondaryReloadSound;
        else if (StringUtils.isNotBlank(reloadSoundOnEmpty))
            return reloadSoundOnEmpty;
        return reloadSound;
    }

    /**
     * Get the melee damage of a specific gun, taking into account attachments
     */
    public float getMeleeDamage(ItemStack stack, boolean driveable)
    {
        if (isPoweredOff(stack))
            return 0F;

        boolean vehicleOverride = driveable && Float.isFinite(meleeDamageVsDriveables);
        float stackMeleeDamage = vehicleOverride ? meleeDamageVsDriveables : meleeDamage;

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackMeleeDamage *= attachment.meleeDamageMultiplier;

        return stackMeleeDamage * (driveable && !vehicleOverride ? meleeDamageDriveableModifier : 1F);
    }

    private void readVehicleMeleeDamage(TypeFile file)
    {
        float vehicleMeleeDamage = readValue("MeleeVsDriveable", meleeDamageVsDriveables, file);
        vehicleMeleeDamage = readValue("MeleeVsDriveables", vehicleMeleeDamage, file);
        vehicleMeleeDamage = readValue("MeleeDamageVsDriveable", vehicleMeleeDamage, file);
        vehicleMeleeDamage = readValue("MeleeDamageVsDriveables", vehicleMeleeDamage, file);
        if (Float.isFinite(vehicleMeleeDamage) && vehicleMeleeDamage >= 0F)
            meleeDamageVsDriveables = vehicleMeleeDamage;
    }

    /**
     * Reads a Labjac Edition directional swing: {@code MeleeLeft true} with {@code MeleeLeftTime}, {@code AddLeftNode} and
     * {@code MeleeLeftDamagePoint} lines, likewise for Right and Up. Without its own damage points the swing uses the default ones.
     */
    private void readDirectionalMeleeSwing(EnumMeleeDirection direction, TypeFile file)
    {
        String name = direction.getConfigName();
        String meleeKey = "Melee" + name;
        if (!readValue(meleeKey, false, file))
            return;

        List<Vector3f> path = new ArrayList<>();
        List<Vector3f> angles = new ArrayList<>();
        List<Vector3f> points = new ArrayList<>();
        readFloatValuesInLines("Add" + name + "Node", file, 6).ifPresent(lines -> lines.forEach(values ->
        {
            path.add(new Vector3f(values[0] / 16F, values[1] / 16F, values[2] / 16F));
            angles.add(new Vector3f(values[3], values[4], values[5]));
        }));
        readFloatValuesInLines(meleeKey + "DamagePoint", file, 3).ifPresent(lines -> lines.forEach(values -> points.add(new Vector3f(values[0] / 16F, values[1] / 16F, values[2] / 16F))));
        readFloatValuesInLines(meleeKey + "DamageOffset", file, 3).ifPresent(lines -> lines.forEach(values -> points.add(new Vector3f(values[0] / 16F, values[1] / 16F, values[2] / 16F))));

        if (path.isEmpty())
        {
            logError(meleeKey + " needs Add" + name + "Node lines; the swing is ignored", file);
            return;
        }
        int time = Math.max(1, readValue(meleeKey + "Time", meleeTime, file));
        directionalMeleeSwings.put(direction, new MeleeSwing(direction, time, path, angles, points.isEmpty() ? meleeDamagePoints : points));
    }

    /**
     * Reads the Labjac Edition gun-sword settings. {@code ShootMelee} widens the projectile's spread, slows it, allows attacking while
     * sprinting and makes the weapon block, unless the definition says otherwise.
     */
    private void readShootMelee(TypeFile file)
    {
        shootMelee = readValue("ShootMelee", shootMelee, file);
        if (shootMelee)
        {
            bulletSpread *= SHOOT_MELEE_SPREAD_MULTIPLIER;
            bulletSpeed *= SHOOT_MELEE_SPEED_MULTIPLIER;
            if (!file.hasConfigLine(HIP_FIRE_WHILE_SPRINTING_KEY))
                hipFireWhileSprinting = 1;
        }
        canBlock = readValue("CanBlock", shootMelee, file);
        blockTime = Math.max(1, readValue("BlockTime", blockTime, file));
        blockSound = readSound("BlockSound", blockSound, file);
        holdToBlock = readValue("HoldToBlock", holdToBlock, file);
        blockMoveSpeed = Mth.clamp(readValue("BlockMoveSpeed", blockMoveSpeed, file), 0F, 1F);
        blockDeflectChance = Mth.clamp(readValue("BlockDeflectChance", blockDeflectChance, file), 0F, 1F);
        deflectSound = readSound("DeflectSound", deflectSound, file);
        blockDamageReduction = Mth.clamp(readValue("BlockDamageReduction", blockDamageReduction, file), 0F, 1F);
        blockProjectiles = readValue("BlockProjectiles", blockProjectiles, file);
        parryTime = Math.max(0, readValue("ParryTime", parryTime, file));
        parryStaggerTime = Math.max(0, readValue("ParryStaggerTime", parryStaggerTime, file));
        customBlockStance = file.hasAnyConfigLine("BlockStanceTranslate", "BlockStanceRotate");
        readFloatValues("BlockStanceTranslate", file, 3).ifPresent(values -> blockStanceTranslate = new Vector3f(values[0], values[1], values[2]));
        readFloatValues("BlockStanceRotate", file, 3).ifPresent(values -> blockStanceRotate = new Vector3f(values[0], values[1], values[2]));
    }

    /**
     * Get the damage of a specific gun, taking into account attachments
     */
    public float getDamage(@Nullable ItemStack stack)
    {
        float stackDamage = damage;

        if (stack != null)
        {
            if (getGrip(stack) != null && getSecondaryFire(stack))
                stackDamage = getGrip(stack).secondaryDamage;

            for (AttachmentType attachment : getCurrentAttachments(stack))
                stackDamage *= attachment.damageMultiplier;
        }

        return stackDamage * ModCommonConfig.get().gunDamageModifier();
    }

    /** @return whether a raised block only softens melee hits, as a sword's does, instead of stopping them */
    public boolean isPartialBlock()
    {
        return canBlock && blockDamageReduction < 1F;
    }

    /** @return whether a raised block stops a hit it can hold outright: a melee hit, or else an arrow or a thrown weapon */
    public boolean isStoppedByBlock(boolean melee)
    {
        return melee ? blockDamageReduction >= 1F : blockProjectiles;
    }

    public boolean isThrowable()
    {
        return secondaryFunction == EnumFunction.THROW;
    }

    /** @return whether the weapon is drawn and shoots when it is let go, like a bow */
    public boolean isDrawn()
    {
        return secondaryFunction == EnumFunction.DRAW;
    }

    /**
     * The damage dealt when this weapon is thrown and hits an entity. A {@code ThrowMass} makes it
     * kinetic, from the mass and the throw speed like any other projectile; without one the gun's
     * {@code Damage} is used as written. Either is rounded to the nearest half point.
     */
    public float getThrowDamage(@Nullable ItemStack stack)
    {
        float throwDamage = throwMass > 0F ? ShootingHelper.getKineticDamage(throwMass, getBulletSpeed(stack)) : getDamage(stack);
        return Math.round(throwDamage * 2F) / 2F;
    }

    public float getDamageForDisplay(ShootableType type, ItemStack gunStack)
    {
        return getDamageForDisplay(type, gunStack, null);
    }

    public float getDamageForDisplay(ShootableType type, ItemStack gunStack, @Nullable Class<? extends Entity> entityClass)
    {
        if (type.useKineticDamageSystem())
            // Kinetic rounds take their damage from mass and velocity alone, so
            // neither the weapon's Damage nor the round's DamageMultiplier applies.
            return ShootingHelper.getKineticDamage(type.getMass(), getBulletSpeed(gunStack));
        else
            return type.getDamage().getDamageAgainstEntityClass(entityClass) * getDamage(gunStack) * type.getDamageMultiplier();
    }

    /**
     * Get the bullet spread of a specific gun, taking into account attachments
     */
    public float getSpread(@Nullable ItemStack stack, EnumMovement enumMovement, boolean airborne)
    {
        float stackSpread = bulletSpread;

        if (stack != null)
        {
            if (getGrip(stack) != null && getSecondaryFire(stack))
                stackSpread = getGrip(stack).secondarySpread;

            for (AttachmentType attachment : getCurrentAttachments(stack))
                stackSpread *= attachment.spreadMultiplier;
        }

        switch (enumMovement)
        {
            case SPRINTING :
                stackSpread *= sprintSpreadModifier;
                break;
            case WALKING :
                stackSpread *= walkSpreadModifier;
                break;
            case SNEAKING :
                stackSpread *= sneakSpreadModifier;
                break;
            case PRONE :
                stackSpread *= getProneSpreadModifier();
                break;
            default :
                break;
        }

        if (airborne)
        {
            stackSpread *= airborneSpreadModifier;
        }

        return stackSpread * (readDispersion ? ModCommonConfig.get().gunDispersionModifier() : ModCommonConfig.get().gunAccuracySpreadModifier());
    }

    /** The spread multiplier while lying prone: as stated, or else the sneaking one squared, so prone always steadies more. */
    public float getProneSpreadModifier()
    {
        return Float.isNaN(proneSpreadModifier) ? sneakSpreadModifier * sneakSpreadModifier : proneSpreadModifier;
    }

    public float getSpread(@Nullable ItemStack stack)
    {
        return getSpread(stack, EnumMovement.NONE, false);
    }

    public float getDispersionForDisplay(ItemStack stack)
    {
        return Mth.RAD_TO_DEG * ShootingHelper.ANGULAR_SPREAD_FACTOR * getSpread(stack);
    }

    /**
     * What aiming down the sights does to this gun's spread.
     *
     * <p>
     * Shotguns use their own modifier, because tightening a pellet cone the way a single
     * bullet's spread tightens would turn every shotgun into a slug gun. A modifier of -1 means
     * the pack did not author one, so the server's configured default applies.
     *
     * <p>
     * Aim state is player state, so this is a multiplier rather than a spread: the caller
     * folds it into the shot it is composing and nothing here is stored on the shared type.
     */
    public float getAdsSpreadMultiplier(@Nullable ItemStack stack)
    {
        if (getNumBullets(stack, null) == 1)
            return adsSpreadModifier == -1F ? ModCommonConfig.get().defaultADSSpreadMultiplier() : adsSpreadModifier;
        else
            return adsSpreadModifierShotgun == -1F ? ModCommonConfig.get().defaultADSSpreadMultiplierShotgun() : adsSpreadModifierShotgun;
    }

    public EnumSpreadPattern getSpreadPattern(@Nullable ItemStack stack)
    {
        if (stack != null)
        {
            for (AttachmentType attachment : getCurrentAttachments(stack))
            {
                if (attachment.spreadPattern != null)
                    return attachment.spreadPattern;
            }
        }
        return spreadPattern;
    }

    /**
     * Get the pitch recoil of a specific gun, taking into account attachments, randomess and sneak/sprint
     */
    public float getRecoilPitch(ItemStack stack, EnumMovement enumMovement)
    {
        float stackRecoil = recoilPitch + (rand.nextFloat() * rndRecoilPitchRange);

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackRecoil *= attachment.recoilMultiplier;

        stackRecoil *= loadedRecoilMultiplier(stack);

        switch (enumMovement)
        {
            // Lying prone braces the gun at least as well as sneaking.
            case SNEAKING, PRONE :
                if (decreaseRecoilPitch != 0)
                {
                    // backwards compatibility
                    stackRecoil -= decreaseRecoilPitch;
                }
                else if (recoilSneakingMultiplier == -1)
                {
                    // backwards compatibility 2: simulate decreaseRecoilPitch 2
                    stackRecoil = stackRecoil < 0.5F ? 0 : stackRecoil - 0.5F;
                }
                else
                {
                    stackRecoil *= recoilSneakingMultiplier;
                }
                break;
            case SPRINTING :
                stackRecoil *= recoilSprintingMultiplier;
                break;
            case WALKING :
                stackRecoil *= recoilWalkingMultiplier;
                break;
            default :
                break;
        }

        return stackRecoil * ModCommonConfig.get().gunRecoilModifier();
    }

    /**
     * Yaw recoil while crouched.
     *
     * <p>
     * {@code DecreaseRecoilYaw} is a divisor, matching its name and the pitch
     * side's {@code DecreaseRecoil}: a gun stating 2 fires with half its yaw
     * recoil while crouched. It has priority over
     * {@code RecoilSneakingMultiplierYaw}, exactly as {@code DecreaseRecoil} has
     * over {@code RecoilSneakingMultiplier}, and a gun that states neither takes
     * the multiplier's default.
     * </p>
     *
     * <p>
     * Anything other than a positive divisor means no legacy value was
     * authored, so the modern multiplier applies. This is the whole fix: the
     * divisor used to be tested for being negative, which the parser had already
     * made impossible, so every authored {@code DecreaseRecoilYaw} was ignored.
     * </p>
     */
    static float sneakingYawRecoil(float recoilYaw, float decreaseRecoilYaw, float sneakingMultiplierYaw)
    {
        return decreaseRecoilYaw > 0F ? recoilYaw / decreaseRecoilYaw : recoilYaw * sneakingMultiplierYaw;
    }

    /**
     * Get the yaw recoil of a specific gun, taking into account attachments, randomess and sneak/sprint
     */
    public float getRecoilYaw(ItemStack stack, EnumMovement enumMovement)
    {
        float stackRecoilYaw = recoilYaw + ((rand.nextFloat() - 0.5F) * rndRecoilYawRange);

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackRecoilYaw *= attachment.recoilMultiplier;

        stackRecoilYaw *= loadedRecoilMultiplier(stack);

        switch (enumMovement)
        {
            case SNEAKING, PRONE :
                stackRecoilYaw = sneakingYawRecoil(stackRecoilYaw, decreaseRecoilYaw, recoilSneakingMultiplierYaw);
                break;
            case SPRINTING :
                stackRecoilYaw *= recoilSprintingMultiplierYaw;
                break;
            case WALKING :
                stackRecoilYaw *= recoilWalkingMultiplierYaw;
                break;
            case NONE :
                break;
        }

        return stackRecoilYaw * ModCommonConfig.get().gunRecoilModifier();
    }

    public float getDisplayVerticalRecoil(ItemStack stack)
    {
        float stackRecoil = recoilPitch;

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackRecoil *= attachment.recoilMultiplier;

        stackRecoil *= loadedRecoilMultiplier(stack);

        return stackRecoil * ModCommonConfig.get().gunRecoilModifier();
    }

    public float getDisplayHorizontalRecoil(ItemStack stack)
    {
        float stackRecoilYaw = recoilYaw;

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackRecoilYaw *= attachment.recoilMultiplier;

        stackRecoilYaw *= loadedRecoilMultiplier(stack);

        return stackRecoilYaw * ModCommonConfig.get().gunRecoilModifier();
    }

    /**
     * Push-back one shot gives the player who fires it: the Knockback value, at most {@link #MAX_SHOOTER_KNOCKBACK}, scaled by the common config's
     * gunShooterKnockbackModifier. Mobs and NPCs ignore it.
     */
    public float getShooterKnockback()
    {
        return Math.min(knockback, MAX_SHOOTER_KNOCKBACK) * ModCommonConfig.gunShooterKnockbackModifier();
    }

    /**
     * The muzzle velocity this gun supplies on its own, honouring a secondary grip but not the
     * attachment multipliers. Ammunition that declares a {@code MuzzleVelocity} replaces this value;
     * see {@link com.flansmodultimate.common.guns.FiredShot#getMuzzleVelocity()}.
     */
    public float getBaseBulletSpeed(@Nullable ItemStack stack)
    {
        if (stack != null && getGrip(stack) != null && getSecondaryFire(stack))
            return getGrip(stack).secondarySpeed;

        return bulletSpeed;
    }

    /**
     * The combined muzzle-velocity multiplier of the attachments on this gun. It is applied on top of
     * whichever velocity wins, so a barrel still speeds up ammunition that states its own.
     */
    public float getBulletSpeedMultiplier(@Nullable ItemStack stack)
    {
        if (stack == null)
            return 1F;

        float multiplier = 1F;

        for (AttachmentType attachment : getCurrentAttachments(stack))
            multiplier *= attachment.bulletSpeedMultiplier;

        return multiplier;
    }

    /**
     * Get the bullet speed of a specific gun, taking into account attachments
     */
    public float getBulletSpeed(@Nullable ItemStack stack)
    {
        return getBaseBulletSpeed(stack) * getBulletSpeedMultiplier(stack);
    }

    /**
     * Get the reload time of a specific gun, taking into account attachments
     */
    public float getReloadTime(ItemStack stack)
    {
        return getReloadTime(stack, false);
    }

    /** Tactical selection is made from the ammunition present before a reload is queued. */
    public float getReloadTime(ItemStack stack, boolean tactical)
    {
        return applyReloadTimeModifiers(stack, GunHandlingTiming.reloadTime(reloadTime, tacticalReloadTime, tacticalReloadMultiplier, tactical));
    }

    /** Time to load a whole magazine round by round; falls back to the tactical reload time without {@code StagedReloadTime}. */
    public float getStagedReloadTime(ItemStack stack)
    {
        float baseTime = stagedReloadTime > 0F ? stagedReloadTime : GunHandlingTiming.reloadTime(reloadTime, tacticalReloadTime, tacticalReloadMultiplier, true);
        return applyReloadTimeModifiers(stack, baseTime);
    }

    private float applyReloadTimeModifiers(ItemStack stack, float baseTime)
    {
        float stackReloadTime = baseTime;

        if (getGrip(stack) != null && getSecondaryFire(stack))
            stackReloadTime = getGrip(stack).secondaryReloadTime;

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackReloadTime *= attachment.reloadTimeMultiplier;

        ShootableType loadedAmmo = getLoadedAmmo(stack);
        if (loadedAmmo != null)
            stackReloadTime *= loadedAmmo.getReloadTimeMultiplier();

        return stackReloadTime;
    }

    /**
     * Get the fire rate of a specific gun
     */
    public float getShootDelay(@Nullable ItemStack stack)
    {
        float stackShootDelay;

        if (stack != null && getGrip(stack) != null && getSecondaryFire(stack))
            stackShootDelay = getGrip(stack).secondaryShootDelay;
        else
            stackShootDelay = ShotCooldown.baseDelay(roundsPerMin, shootDelay, DEFAULT_SHOOT_DELAY);

        if (stack != null)
        {
            for (AttachmentType attachment : getCurrentAttachments(stack))
            {
                stackShootDelay *= attachment.shootDelayMultiplier;
            }
            for (AttachmentType attachment : getCurrentAttachments(stack))
            {
                if (attachment.modeOverride == EnumFireMode.BURST)
                    return Math.max(stackShootDelay, 3F);
            }
        }

        return stackShootDelay;
    }

    /**
     * Get the number of bullets fired per shot of a specific gun
     */
    public int getNumBullets(@Nullable ItemStack stack, @Nullable ShootableType shootableType)
    {
        int bullets = -1;
        if (allowNumBulletsByBulletType && shootableType != null)
            bullets = shootableType.getNumBullets();
        if (bullets <= 0)
            bullets = numBullets;

        if (stack != null && getGrip(stack) != null && getSecondaryFire(stack))
            bullets = getGrip(stack).secondaryNumBullets;

        return bullets;
    }

    public int getNumBullets()
    {
        return getNumBullets(null, null);
    }

    /**
     * Get the movement speed of a specific gun, taking into account attachments
     */
    public float getMovementSpeed(ItemStack stack)
    {
        float stackMovement = moveSpeedModifier;

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackMovement *= attachment.moveSpeedMultiplier;

        return stackMovement;
    }

    /**
     * Get the recoil counter coefficient of the gun, taking into account attachments
     */
    public float getRecoilControl(ItemStack stack, boolean isSprinting, boolean isSneaking)
    {
        return getRecoilControl(stack, isSprinting, isSneaking, false);
    }

    /**
     * Get the recoil counter coefficient of the gun, taking into account attachments. Lying prone, which the ground
     * supports, comes before sneaking.
     */
    public float getRecoilControl(ItemStack stack, boolean isSprinting, boolean isSneaking, boolean isProne)
    {
        float control;

        if (isSprinting)
            control = recoilCounterCoefficientSprinting;
        else if (isProne)
            control = Float.isNaN(recoilCounterCoefficientProne) ? recoilCounterCoefficientSneaking * recoilCounterCoefficientSneaking : recoilCounterCoefficientProne;
        else if (isSneaking)
            control = recoilCounterCoefficientSneaking;
        else
            control = recoilCounterCoefficient;

        for (AttachmentType attachment : getCurrentAttachments(stack))
        {
            if (isSprinting)
                control *= attachment.recoilControlMultiplierSprinting;
            else if (isProne)
                control *= attachment.getRecoilControlMultiplierProne();
            else if (isSneaking)
                control *= attachment.recoilControlMultiplierSneaking;
            else
                control *= attachment.recoilControlMultiplier;
        }

        return Math.max(0, Math.min(1, control));
    }

    /**
     * Set the secondary or primary fire mode
     */
    public void setSecondaryFire(ItemStack stack, boolean mode)
    {
        ItemStackData.update(stack, tag -> tag.putBoolean(GunItem.NBT_SECONDARY_FIRE, mode));
    }

    /** @return ticks from pulling the trigger to the shot, 0 for a gun that fires at once. A rotary gun spins up and a grip's own weapon has no fuse. */
    public int getFuseTicks(ItemStack stack)
    {
        if (!fuseLit || !Float.isFinite(minigunStartSpeed) || getFireMode(stack) == EnumFireMode.MINIGUN || getSecondaryFire(stack))
            return 0;
        return Math.max(0, Math.round(minigunStartSpeed));
    }

    public boolean isBayonetMode(ItemStack stack)
    {
        AttachmentType grip = getGrip(stack);
        return grip != null && grip.isBayonet() && getSecondaryFire(stack);
    }

    public Optional<ShootableType> getBayonetAmmo(ItemStack stack)
    {
        AttachmentType grip = getGrip(stack);
        if (grip == null || !grip.isBayonet())
            return Optional.empty();
        return ShootableType.findDefaultAmmo(ShootableType.findAmmoTypes(new LinkedHashSet<>(grip.getSecondaryAmmo()), grip.getContentPack()), grip.getContentPack());
    }

    public int getMeleeTime(ItemStack stack)
    {
        return isBayonetMode(stack) ? getGrip(stack).getBayonetMeleeTime() : meleeTime;
    }

    /**
     * @return the custom melee swing for the requested direction, or the default swing when this weapon has no such swing or attacks
     *         with a bayonet
     */
    public MeleeSwing getMeleeSwing(ItemStack stack, EnumMeleeDirection direction)
    {
        if (!isBayonetMode(stack))
        {
            MeleeSwing swing = directionalMeleeSwings.get(direction);
            if (swing != null)
                return swing;
        }
        int time = getMeleeTime(stack);
        MeleeSwing defaultSwing = getDefaultMeleeSwing();
        return time == defaultSwing.time() ? defaultSwing : new MeleeSwing(EnumMeleeDirection.FORWARD, time, meleePath, meleePathAngles, meleeDamagePoints);
    }

    /**
     * @return the path of the given swing for animation, falling back to the default path
     */
    public MeleeSwing getMeleeSwing(EnumMeleeDirection direction)
    {
        MeleeSwing swing = directionalMeleeSwings.get(direction);
        return swing != null ? swing : getDefaultMeleeSwing();
    }

    private MeleeSwing getDefaultMeleeSwing()
    {
        MeleeSwing swing = defaultMeleeSwing;
        if (swing == null)
        {
            swing = new MeleeSwing(EnumMeleeDirection.FORWARD, meleeTime, meleePath, meleePathAngles, meleeDamagePoints);
            defaultMeleeSwing = swing;
        }
        return swing;
    }

    public boolean hasDirectionalMelee()
    {
        return !directionalMeleeSwings.isEmpty();
    }

    public boolean canToggleSecondaryFire(ItemStack stack)
    {
        AttachmentType grip = getGrip(stack);
        return grip != null && (grip.secondaryFire || grip.isBayonet());
    }

    @Nullable
    public String getSecondaryFireToggleSound(ItemStack stack)
    {
        AttachmentType grip = getGrip(stack);
        return grip != null ? grip.toggleSound : null;
    }

    /**
     * Whether the toggle key does anything for this stack: the weapon itself or one of its attachments is toggleable
     */
    public boolean canToggle(ItemStack stack)
    {
        if (toggleable)
            return true;

        for (AttachmentType attachment : getCurrentAttachments(stack))
        {
            if (attachment.isToggleable())
                return true;
        }
        return false;
    }

    /**
     * Toggle state shared by the weapon and all its toggleable attachments. Stacks without the tag are on, unless they lack a part they need
     */
    public boolean isToggledOn(@Nullable ItemStack stack)
    {
        return stack == null || !ItemStackData.view(stack).getBoolean(GunItem.NBT_TOGGLED_OFF) && weaponParts.of(stack).missing() == null;
    }

    public void setToggledOn(ItemStack stack, boolean on)
    {
        ItemStackData.update(stack, tag ->
        {
            if (on)
                tag.remove(GunItem.NBT_TOGGLED_OFF);
            else
                tag.putBoolean(GunItem.NBT_TOGGLED_OFF, true);
        });
    }

    /**
     * True when the weapon itself is toggleable and switched off or lacks a part it needs, which disables shooting, melee and its idle sound
     */
    public boolean isPoweredOff(@Nullable ItemStack stack)
    {
        return !isToggledOn(stack) && (toggleable || weaponParts.of(stack).missing() != null);
    }

    /**
     * Whether a toggleable attachment on this stack is currently switched on
     */
    public boolean isAttachmentActive(ItemStack stack, @Nullable AttachmentType attachment)
    {
        return attachment != null && (!attachment.isToggleable() || isToggledOn(stack));
    }

    /**
     * Whether an entity holding this stack must skip frustum culling, because the weapon or an active attachment
     * renders parts far outside the holder's bounding box
     */
    @Override
    public boolean isFrustumCullingDisabled(ItemStack stack)
    {
        if (disableFrustumCulling && !isPoweredOff(stack))
            return true;

        for (AttachmentType attachment : getCurrentAttachments(stack))
        {
            if (attachment.isDisableFrustumCulling() && isAttachmentActive(stack, attachment))
                return true;
        }
        return false;
    }

    public String getToggleSound(ItemStack stack, boolean on)
    {
        String sound = on ? toggleOnSound : toggleOffSound;
        if (StringUtils.isNotBlank(sound))
            return sound;

        for (AttachmentType attachment : getCurrentAttachments(stack))
        {
            if (!attachment.isToggleable())
                continue;
            sound = on ? attachment.getToggleOnSound() : attachment.getToggleOffSound();
            if (StringUtils.isNotBlank(sound))
                return sound;
        }
        return FlansModSounds.SOUND_SWITCH_FIRING_MODE;
    }

    /**
     * Get whether the gun is in secondary or primary fire mode
     */
    public boolean getSecondaryFire(ItemStack stack)
    {
        CompoundTag tag = ItemStackData.view(stack);

        if (!tag.contains(GunItem.NBT_SECONDARY_FIRE))
        {
            return false;
        }

        return tag.getBoolean(GunItem.NBT_SECONDARY_FIRE);
    }

    /**
     * Get the max size of ammo items depending on what mode the gun is in
     */
    public int getNumAmmoItemsInGun(ItemStack stack)
    {
        if (getGrip(stack) != null && getSecondaryFire(stack))
            return getGrip(stack).numSecAmmoItems;
        else
            return numPrimaryAmmoItems;
    }

    public void setFireMode(ItemStack stack, EnumFireMode mode)
    {
        ItemStackData.update(stack, tag -> tag.putString(GunItem.NBT_GUN_MODE, mode.name()));
    }

    public EnumFireMode cycleFireMode(ItemStack stack)
    {
        if (!canSwitchFireMode(stack))
            return getFireMode(stack);

        EnumFireMode currentMode = getFireMode(stack);
        for (int i = 0; i < submode.length; i++)
        {
            if (submode[i] == currentMode)
            {
                EnumFireMode nextMode = submode[(i + 1) % submode.length];
                setFireMode(stack, nextMode);
                return nextMode;
            }
        }

        setFireMode(stack, mode);
        return mode;
    }

    public boolean canSwitchFireMode(@Nullable ItemStack stack)
    {
        if (submode.length <= 1)
            return false;

        if (stack == null)
            return true;

        if (getGrip(stack) != null && getSecondaryFire(stack))
            return false;

        for (AttachmentType attachment : getCurrentAttachments(stack))
        {
            if (attachment.modeOverride != null)
                return false;
        }

        return true;
    }

    public boolean hasMultipleFireModes()
    {
        return submode != null && submode.length > 1;
    }

    /**
     * Get the firing mode of a specific gun, taking into account attachments and secondary fire mode
     */
    public EnumFireMode getFireMode(@Nullable ItemStack stack)
    {
        if (stack == null)
            return mode;

        // Check for secondary fire mode
        AttachmentType grip = getGrip(stack);
        if (grip != null && getSecondaryFire(stack))
            return grip.secondaryFireMode;

        // Check for any mode overrides from attachments
        for (AttachmentType attachment : getCurrentAttachments(stack))
        {
            if (attachment.modeOverride != null)
                return attachment.modeOverride;
        }

        // Set the fire mode from the gun stack
        EnumFireMode stored = storedFireMode(stack);
        if (stored != null)
            return stored;

        // Reset fire mode to default for the gun stack
        setFireMode(stack, submode.length > 0 ? submode[0] : mode);
        return mode;
    }

    /** @return the fire mode stored on the gun stack, while it is one of the gun's own modes; null otherwise */
    @Nullable
    private EnumFireMode storedFireMode(ItemStack stack)
    {
        CompoundTag tag = ItemStackData.view(stack);
        if (!tag.contains(GunItem.NBT_GUN_MODE))
            return null;
        EnumFireMode stored = EnumFireMode.getFireMode(tag.getString(GunItem.NBT_GUN_MODE));
        for (EnumFireMode allowed : submode)
        {
            if (allowed == stored)
                return stored;
        }
        return null;
    }

    public GunRecoil getRecoil(ItemStack stack)
    {
        GunRecoil stackRecoil = recoil.copy();

        for (AttachmentType attachment : getCurrentAttachments(stack))
            stackRecoil.applyModifier(attachment.recoilMultiplier);

        stackRecoil.applyModifier(loadedRecoilMultiplier(stack));

        stackRecoil.applyModifier(ModCommonConfig.get().gunRecoilModifier());

        return stackRecoil;
    }

    public boolean isSilencedSound(@Nullable ItemStack stack)
    {
        return Optional.ofNullable(stack).map(this::getBarrel).map(AttachmentType::isSilencer).orElse(false);
    }

    private void readHandling(TypeFile file)
    {
        tacticalReloadTime = readValue("TacticalReloadTime", tacticalReloadTime, file);
        tacticalReloadTime = Float.isFinite(tacticalReloadTime) ? Mth.clamp(tacticalReloadTime, -1F, 72000F) : -1F;
        tacticalReloadMultiplier = readValue("TacticalReloadMultiplier", tacticalReloadMultiplier, file);
        tacticalReloadMultiplier = Float.isFinite(tacticalReloadMultiplier) ? Mth.clamp(tacticalReloadMultiplier, 0F, 2F) : 0.8F;
        stagedReloadTime = readValue("StagedReloadTime", stagedReloadTime, file);
        stagedReloadTime = Float.isFinite(stagedReloadTime) ? Mth.clamp(stagedReloadTime, -1F, 72000F) : -1F;
        secondarySwitchTime = GunHandlingTiming.switchTicks(readValue("SecondarySwitchTime", secondarySwitchTime, file));
        secondaryUnSwitchTime = GunHandlingTiming.switchTicks(readValue("SecondaryUnSwitchTime", secondaryUnSwitchTime, file));
        secondarySwitchMovement = readValue("SecondarySwitchMovement", secondarySwitchMovement, file);
    }

    private record ResolvedAmmo(int revision, List<ShootableType> types)
    {}
}
