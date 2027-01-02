package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.immersivevehicles.ImmersiveVehicles;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModSounds;
import com.flansmodultimate.api.driveables.*;
import com.flansmodultimate.api.equipment.WeaponBallistics;
import com.flansmodultimate.api.projectiles.AmmunitionArmor;
import com.flansmodultimate.api.projectiles.DetonationRadii;
import com.flansmodultimate.common.*;
import com.flansmodultimate.common.block.IFlanBlock;
import com.flansmodultimate.common.distant.DistantRenderRange;
import com.flansmodultimate.common.distant.LineOfFireLoader;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.armor.*;
import com.flansmodultimate.common.driveables.attachments.MountedAttachments;
import com.flansmodultimate.common.driveables.collision.*;
import com.flansmodultimate.common.driveables.damage.*;
import com.flansmodultimate.common.driveables.optics.FireControlSolution;
import com.flansmodultimate.common.driveables.physics.*;
import com.flansmodultimate.common.driveables.radar.RadarSweep;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.entity.geometry.DeckTieDown;
import com.flansmodultimate.common.driveables.visual.DriveableVisual;
import com.flansmodultimate.common.driveables.weapons.PilotGun;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.driveables.weapons.IssuedAmmunition;
import com.flansmodultimate.common.driveables.weapons.SparedAmmunition;
import com.flansmodultimate.common.explosions.FlanExplosion;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.handler.ShootingHandler;
import com.flansmodultimate.common.inventory.DriveableInventoryMenu;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.item.tooltip.AmmoStatContext;
import com.flansmodultimate.common.outside.OutsideViews;
import com.flansmodultimate.common.physics.DimensionPhysics;
import com.flansmodultimate.common.physics.ModPhysics;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import com.flansmodultimate.common.raytracing.hits.BulletHit;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.teams.ClassMounts;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ForeignMappings;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.event.GunFiredEvent;
import com.flansmodultimate.event.PlayerEnterSeatEvent;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.driveable.*;
import com.flansmodultimate.network.client.effects.PacketParticle;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.entity.*;
import com.flansmodultimate.platform.fluid.FluidContainerPlatform;
import com.flansmodultimate.platform.item.ItemCapabilities;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.menu.MenuPlatform;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.util.*;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.*;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.*;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Server-authoritative common runtime for planes, vehicles and mechas.
 *
 * <p>
 * The client sends only a compact intent mask and constrained seat aim. All
 * transforms, fuel, inventory, weapon delays and damage are owned by the
 * server and replicated through normal entity data/position tracking.
 * </p>
 */
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public abstract class Driveable extends FlanSpawnEntity implements SpawnDataEntity, IFlanEntity<DriveableType>, IControllable, IMassiveEntity, DriveableVisual
{
    public static final String NBT_TYPE = "driveable_type";
    public static final String NBT_YAW = "driveable_yaw";
    public static final String NBT_PITCH = "driveable_pitch";
    public static final String NBT_ROLL = "driveable_roll";
    public static final String NBT_THROTTLE = "driveable_throttle";
    public static final String NBT_TURRET_YAW = "turret_yaw";
    public static final String NBT_TURRET_PITCH = "turret_pitch";
    public static final String NBT_SEAT_AIMS = "seat_aims";
    public static final String NBT_WRECK_AGE = "wreck_age";
    public static final String NBT_WRECK_DAMAGE = "wreck_damage";
    public static final String NBT_WRECK_LANDED = "wreck_landed";
    public static final String NBT_WRECK_SPIN_YAW = "wreck_spin_yaw";
    public static final String NBT_WRECK_SPIN_PITCH = "wreck_spin_pitch";
    public static final String NBT_WRECK_SPIN_ROLL = "wreck_spin_roll";
    public static final String NBT_FLAGS = "driveable_flags";
    public static final String NBT_MODE = "driveable_mode";
    public static final String NBT_OWNER = "driveable_owner";
    public static final String NBT_LOCKED = "driveable_locked";
    public static final String NBT_ENGINE_REQUESTED = "engine_requested";
    public static final String NBT_ENGINE_START_TICKS = "engine_start_ticks";
    public static final String NBT_PRIMARY_SHOOT_DELAY = "primary_shoot_delay";
    public static final String NBT_SECONDARY_SHOOT_DELAY = "secondary_shoot_delay";
    public static final String NBT_LOADED_ORDNANCE_SLOT = "loaded_ordnance_slot";
    public static final String NBT_ORDNANCE_ROUNDS_FIRED = "ordnance_rounds_fired";
    public static final String NBT_WEAPON_SLOT_LOAD_ORDER = "weapon_slot_load_order";
    public static final String NBT_WEAPON_SLOT_LOAD_SEQUENCE = "weapon_slot_load_sequence";
    public static final String NBT_RECOIL_TICKS = "recoil_ticks";
    public static final String NBT_RECOIL_DURATION = "recoil_duration";
    public static final String NBT_IT1_STAGE = "it1_stage";
    public static final String NBT_IT1_RELOAD_DELAY = "it1_reload_delay";
    public static final String NBT_IT1_CAN_FIRE = "it1_can_fire";
    public static final String NBT_IT1_RELOADING = "it1_reloading";
    public static final String NBT_IT1_DOOR_ANGLE = "it1_door_angle";
    public static final String NBT_IT1_ARM_ANGLE = "it1_arm_angle";
    public static final String NBT_IT1_RAIL_ANGLE = "it1_rail_angle";
    public static final String NBT_SOURCE_STACK = "source_stack";
    public static final String NBT_KEY_ID = "key";

    /** Throttle up to which the crew can start a repair. */
    private static final float MAX_REPAIR_THROTTLE = 0.05F;
    protected static final int FLAG_GEAR = 1;
    protected static final int FLAG_DOOR = 1 << 1;
    protected static final int FLAG_WING = 1 << 2;
    protected static final int FLAG_FLARE = 1 << 3;
    protected static final int FLAG_ENGINE = 1 << 4;

    /** Looping sound channels this vehicle drives on the client. */
    protected static final String SOUND_CHANNEL_ENGINE = "engine";
    protected static final String SOUND_CHANNEL_REVERSE = "reverse";
    /** Ticks the driving loop outlasts a closed throttle, so a brief dip does not restart the engine sound twice. */
    protected static final int ENGINE_LOOP_HOLD_TICKS = 10;
    /** How far a player outside the driveable may stand from its origin and still use its inventory. */
    private static final double INVENTORY_REACH_SQUARED = 64D;
    /** How far from their seat a player's controls are still taken. Measured from the seat, which can be far from the centre of a large hull. */
    private static final double MAX_INPUT_DISTANCE_SQUARED = 4096D;
    protected static final int FLAG_IT1_CAN_FIRE = 1 << 5;
    protected static final int FLAG_IT1_RELOADING = 1 << 6;
    /** Countermeasures have finished deploying but are not ready to fire again. */
    protected static final int FLAG_COUNTERMEASURE_RELOADING = 1 << 7;
    /** Aircraft air brakes are extended. Toggled by the pilot, never automatic. */
    protected static final int FLAG_AIR_BRAKE = 1 << 8;
    protected static final int FLAG_REPAIR = 1 << 9;
    protected static final int FLAG_LANDING_FLAPS = 1 << 10;
    protected static final float PARKED_THROTTLE = 0.05F;
    protected static final int FLAG_TIED_DOWN = 1 << 12;
    /** A catapult stroke is under way; the predicting client applies it too. */
    protected static final int FLAG_CATAPULT = 1 << 13;
    /** A discharge has cut the power: no engine and no weapons until it returns. */
    protected static final int FLAG_DISABLED = 1 << 14;
    static final String NBT_TIE_DOWN = "deck_tie_down";
    @Nullable
    private DeckTieDown tieDown;
    protected static final int FLAG_AFTERBURNER = 1 << 11;
    /** The radar is switched to passive: it no longer emits. Clear by default, so a radar starts active as in the fork. */
    protected static final int FLAG_RADAR_PASSIVE = 1 << 15;
    /** The driver keeps everyone out of the passenger seats; see {@link CentralGunControl}. */
    protected static final int FLAG_PASSENGERS_LOCKED = 1 << 16;
    /** Something else moves the driveable, as {@link DriveableCarry} describes. */
    protected static final int FLAG_CARRIED = 1 << 17;
    /** An addon holds the driveable where it is: it neither moves nor takes damage, input or riders. */
    protected static final int FLAG_HELD = 1 << 18;
    /** A walker is in the air from a leap. */
    protected static final int FLAG_LEAPING = 1 << 19;
    /** An aircraft pulls up by itself before it flies into the ground. */
    protected static final int FLAG_PULLING_UP = 1 << 20;
    /** The pilot switched off that it does. */
    protected static final int FLAG_CRASH_PREVENTION_OFF = 1 << 21;
    /** A hover vehicle uses its boost. */
    protected static final int FLAG_BOOSTING = 1 << 22;
    /** Stands on a ship that moves, and is carried by it. Only the server knows where on the deck it is, so the driver's client does not predict it. */
    protected static final int FLAG_RIDING_HULL = 1 << 23;
    private static final String NBT_VELOCITY = "driveable_velocity";

    protected static final EntityDataAccessor<Integer> DATA_WEAPON_HEAT = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_DEFLECTOR = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Boolean> DATA_WEAPON_OVERHEATED = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.BOOLEAN);
    private final VehicleWeaponHeat weaponHeat = new VehicleWeaponHeat();
    /** The deflector shield on its hull, or null without one */
    @Nullable
    private DriveableDeflector deflector;

    protected static final EntityDataAccessor<String> DATA_DRIVEABLE_TYPE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.STRING);
    protected static final EntityDataAccessor<Float> DATA_YAW = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_PITCH = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_ROLL = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_THROTTLE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_TURRET_YAW = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_TURRET_PITCH = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_FLIGHT_PITCH = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_FLIGHT_ROLL = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Boolean> DATA_MOUSE_CONTROL = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.BOOLEAN);
    protected static final EntityDataAccessor<Float> DATA_RECOIL_PROGRESS = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_IT1_DOOR_ANGLE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_PREV_IT1_DOOR_ANGLE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_IT1_ARM_ANGLE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_PREV_IT1_ARM_ANGLE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_IT1_RAIL_ANGLE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_PREV_IT1_RAIL_ANGLE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Integer> DATA_INPUT_MASK = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_FLAGS = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Float> DATA_FUEL = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_HYPERDRIVE_FUEL = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Integer> DATA_PAINTJOB_ID = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_LOCK_TARGET = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_PRIMARY_RELOAD_TICKS = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Component> DATA_PRIMARY_AMMO_NAME = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.COMPONENT);
    protected static final EntityDataAccessor<Component> DATA_SECONDARY_AMMO_NAME = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.COMPONENT);
    protected static final EntityDataAccessor<Component> DATA_NEXT_AMMO_NAME = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.COMPONENT);
    protected static final EntityDataAccessor<Integer> DATA_SECONDARY_RELOAD_TICKS = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    /** Rounds each bank has left before its next reload, and what a full magazine holds. */
    protected static final EntityDataAccessor<Integer> DATA_PRIMARY_MAGAZINE_LEFT = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_PRIMARY_MAGAZINE_SIZE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_SECONDARY_MAGAZINE_LEFT = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_SECONDARY_MAGAZINE_SIZE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    /** Ticks since the driveable was wrecked, or -1 while it still works; sent every {@link #WRECK_AGE_SYNC_INTERVAL} ticks. */
    protected static final EntityDataAccessor<Integer> DATA_WRECK_AGE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    /** What the wreck had aboard, packed by {@link WreckLoad#pack()}. */
    protected static final EntityDataAccessor<Integer> DATA_WRECK_LOAD = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    /** Soldiers aboard the troop hold, for the driver's HUD. */
    protected static final EntityDataAccessor<Integer> DATA_TROOPS_ABOARD = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    /** Men left of a ship's crew, or -1 before the server has counted them. */
    protected static final EntityDataAccessor<Integer> DATA_CREW = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    /** Main gun shells fired so far, counted so clients see each shot and rock the hull. */
    protected static final EntityDataAccessor<Integer> DATA_SHELL_SHOTS = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.INT);
    /** How far the driver's gun throws a shell at its elevation, in blocks, or NaN; for an artillery calculator. */
    protected static final EntityDataAccessor<Float> DATA_ARTILLERY_RANGE = SynchedEntityData.defineId(Driveable.class, EntityDataSerializers.FLOAT);
    /** Ticks between two estimates of an artillery calculator's range. */
    private static final int ARTILLERY_RANGE_INTERVAL = 5;
    private static final int DEFLECTOR_SYNC_INTERVAL = 5;
    /** Stands in {@link #loadedOrdnanceSlot} for a default round that lies in no slot; above every real slot number. */
    private static final int ISSUED_SLOT = 1 << 16;

    private static final int INPUT_TIMEOUT_TICKS = 12;
    private static final int CHILD_REPAIR_INTERVAL = 20;
    /** Ticks between the wreck ages the server sends; clients count on by themselves in between. */
    private static final int WRECK_AGE_SYNC_INTERVAL = 100;
    /** Blocks above and below a wreck searched for the ground it comes to rest on. */
    private static final double WRECK_GROUND_SEARCH = 3D;
    /** The least a wreck's attitude has to be out by before its new orientation is worth sending. */
    private static final float WRECK_ORIENTATION_EPSILON = 0.05F;
    /** Ticks after a wreck strikes the ground before another impact counts, so one landing is not reported twice. */
    private static final int WRECK_IMPACT_COOLDOWN = 10;
    /** Degrees a tick a collapsing mecha goes over at, which the fall's own curve never needs all of. */
    private static final float MECHA_COLLAPSE_DEGREES_PER_TICK = 8F;
    /** Share of the core's hit points a single blast has to deal as it destroys the core to count as blowing it apart. */
    private static final float BREAK_UP_DAMAGE_SHARE = 0.5F;
    /** The hardest a blast that does not break a wreck up can throw it, in blocks a tick. */
    private static final double MAX_WRECK_SHOVE = 0.8D;
    /** Length in blocks up to which a blast shoves the wreck of a ship as hard as that of a vehicle. */
    private static final double SHOVED_SHIP_LENGTH = 8D;
    /** Fireball of each part of a large hull that strikes the ground, in blocks. */
    private static final float LARGE_HULL_FIREBALL = 24F;
    /** How far behind the point they aim at the guns of a large hull keep the chunks loaded, in blocks. */
    private static final double LINE_OVERSHOOT = 64D;
    /** How many times further away than it stands from the middle of its battery a gun aims at least, which is 14 degrees inwards. */
    private static final double MIN_CONVERGENCE = 4D;
    /** Matches the radius the server used when it still broadcast emitter particles. */
    private static final double EMITTER_PARTICLE_RANGE = 128D;
    /** Just below what movement packets cut the velocity off at in every direction, in blocks per tick. */
    private static final double PACKET_SPEED_LIMIT = 3.89D;
    private static final double MAX_SPAWN_COORDINATE = 29_999_984D;
    private static final double MAX_DISMOUNT_DISTANCE = 12D;
    private static final double DISMOUNT_DISTANCE_STEP = 0.5D;
    private static final int[] DISMOUNT_HEIGHT_OFFSETS = {0, 1, -1, 2, -2, 3};
    /** The plates of a ship, as hard as a block of iron. */
    private static final float HULL_HARDNESS = 5F;
    /** Largest share of its health a part of a ship loses to one impact on it. */
    private static final float MAX_HULL_STRIKE = 0.35F;
    /** Closing speed from which an impact on a hull goes off like a bomb, in blocks per tick. */
    private static final double HARD_HULL_STRIKE = 1.5D;

    @Nullable
    protected DriveableType configType;
    @Nullable
    @Getter
    private DriveableCollisionHelper collisionHelper;
    private final HullContacts hullContacts = new HullContacts(this);
    @Getter @Nullable
    protected DriveableData driveableData;
    /** The driver's standing order to the troop hold. Server side and transient. */
    private final TroopHold troopHold = new TroopHold();
    /** The driver's hold on the guns of empty seats. Server side and transient. */
    private final CentralGunControl centralGuns = new CentralGunControl();
    /** Keeps the chunks around the guns of a large hull loaded; unused by others. */
    private final LineOfFireLoader lineOfFire = new LineOfFireLoader();
    /** The target of an evil machine's crew. Server side and transient. */
    private final EvilCrew.Command evilCommand = new EvilCrew.Command();
    /** The shell count last seen on this client, and the tick of the latest shot, for the hull's rock. Client side. */
    private int seenShellShots;
    private int lastShellShotTick = Integer.MIN_VALUE;
    protected String shortname = StringUtils.EMPTY;

    @Getter
    protected Seat[] seats = new Seat[0];
    /** Ticks until the power comes back after a discharge */
    private int disabledTicks;
    /**
     * Seat aims read from a save, as a yaw and a pitch per seat index, held until
     * the seats are created again: seats are not saved themselves. NaN marks a
     * seat with no saved aim.
     */
    private float[] savedSeatAims = new float[0];
    /**
     * Height of a passenger gun's muzzle above its authored GunOrigin, in blocks.
     *
     * <p>
     * Taken from the 1.7.10 firing path, which added
     * {@code player.getMountedYOffset()} to the origin. That resolves to
     * {@code height * 0.75} for a standing player, so 1.35. Checked against the
     * Hellcat, whose {@code GunOrigin 1 6 18 -11} plus this lands 0.6 px from the
     * centre of the barrel its model draws at rotation point Y -38.
     * </p>
     *
     * <p>
     * Held as a constant rather than read from the current occupant, which is
     * what the legacy path did: a muzzle belongs to the vehicle, and should not
     * move because a mob rather than a player took the seat, or because the
     * gunner crouched.
     * </p>
     */
    public static final double PASSENGER_GUN_MOUNTED_OFFSET = 1.35D;

    @Getter
    protected Wheel[] wheels = new Wheel[0];
    @Nullable
    protected BlockPos wheelSupport;
    protected int groundedWheelCount;
    /** What the grounded wheels last stood on, averaged; firm ground while airborne or unsampled. */
    protected SurfaceTraction.Sample wheelSurface = SurfaceTraction.Sample.FIRM;
    /** Tells this driveable's own motion apart from outside pushes, which are weighed against its mass. Server only. */
    private final ExternalImpulseTracker externalImpulses = new ExternalImpulseTracker();
    private final DriveableCarry carry = new DriveableCarry();
    @Getter
    protected final RotatedAxes axes = new RotatedAxes();

    @Getter
    protected float prevYaw;
    @Getter
    protected float prevPitch;
    @Getter
    protected float prevRoll;
    @Getter
    protected float prevTurretYaw;
    @Getter
    protected float prevTurretPitch;
    private boolean clientTransformInitialized;
    private int clientTransformLerpSteps;
    private double clientTargetX;
    private double clientTargetY;
    private double clientTargetZ;
    private float clientVisualYaw;
    private float clientVisualPitch;
    private float clientVisualRoll;
    private float clientTargetYaw;
    private float clientTargetPitch;
    private float clientTargetRoll;
    private int clientTurretLerpSteps;
    private float clientVisualTurretYaw;
    private float clientVisualTurretPitch;
    private float clientTargetTurretYaw;
    private float clientTargetTurretPitch;
    /** Prediction of the local driver's own movement. Client only, and null while not predicting. */
    @Nullable
    private DriveablePrediction prediction;
    /** Client side: where it was a tick ago, and how fast it has moved lately. */
    @Nullable
    private Vec3 clientLastPosition;
    private Vec3 clientMeasuredVelocity = Vec3.ZERO;
    /** The throttle a prediction simulates with; the synced one is a round trip old. */
    private float predictedThrottle;
    /** Pitch pivot read from the loaded vehicle model, as the model reports it: blocks, before ModelScale. */
    @Nullable
    private Vec3 modelBarrelPitchPivot;
    /**
     * Per shoot point, primary then secondary bank, the pivot of the barrel
     * section the point is built on, in the same units; {@code null} entries
     * pitch round {@link #modelBarrelPitchPivot}. Supplied by the driver's client.
     */
    private final Vec3[][] modelShootPointPitchPivots = {new Vec3[0], new Vec3[0]};
    /**
     * Per-seat gun pivots read from registered model gun rows, as the model
     * reports them: blocks, before ModelScale. Each gunner's client supplies its own.
     */
    private Vec3[] modelPassengerGunAimPivots = new Vec3[0];

    protected int localInputMask;
    protected int previousInputMask;
    protected int inputTimeout;
    /**
     * The non-player driver whose controls the driveable holds through the API. They are not timed out as a player's
     * are, since no packet of theirs can go missing, and are released once it stops being the driver.
     */
    @Nullable
    private Entity automatedDriver;
    protected float primaryShootDelay;
    protected float secondaryShootDelay;
    protected int primaryShootPointIndex;
    protected int secondaryShootPointIndex;
    /** The barrel each shoot point of a multi-barrel mount fires from next, by bank then point. */
    protected int[][] shootPointBarrelIndices = {new int[0], new int[0]};
    protected int primaryBurstRemaining;
    protected int secondaryBurstRemaining;
    protected int primaryHeldTicks;
    protected int secondaryHeldTicks;
    /**
     * Which ammunition slot each weapon bank has chambered, indexed by bank
     * (0 primary, 1 secondary); -1 while a bank has nothing loaded. Only banks
     * firing the vehicle's own ordnance use this - a bank firing mounted guns
     * feeds from its gun's own slot and has nothing to choose between.
     */
    protected final int[] loadedOrdnanceSlot = {-1, -1};
    /** The rate of each gun of a bank whose guns fire independently, by bank and then by the index of its shoot point. */
    private final GunCadence[] gunCadences = {new GunCadence(), new GunCadence()};
    /** The default rounds empty weapons fire for those who need none loaded. */
    protected final IssuedAmmunition issuedAmmunition = new IssuedAmmunition();
    /** The round type each bank last chambered, so reloading after a shot keeps firing the same type while any is left. */
    private final Item[] chamberedOrdnanceItem = new Item[2];
    /** Rounds each bank has put out since its last full reload, counted whether or not the item was consumed. */
    protected final int[] bankRoundsFired = {0, 0};
    /** The same count for each seat gun, so a gunner reloads on schedule in creative too. */
    protected int[] passengerRoundsFired = new int[0];
    /**
     * The part of each bank's cooldown that is a reload rather than the ordinary
     * wait between shots, indexed by bank. The two are tracked apart only so the
     * HUD can tell a crew which one they are waiting on; firing is gated on the
     * cooldown as before.
     */
    protected final float[] bankReloadTicks = {0F, 0F};
    /** Whether the shot each bank just fired began a reload, which then sets the wait on its own. */
    protected final boolean[] bankReloadBegan = {false, false};
    /** The delayed launch each bank has under way, and whether its shot sound already played when the trigger was pulled. */
    private final LaunchCountdown[] launches = {new LaunchCountdown(), new LaunchCountdown()};
    private final boolean[] launchSoundPlayed = {false, false};
    /** Rounds a gun bank's ammunition slot held when it was last restocked, for its HUD readout. */
    protected final int[] bankMagazineCapacity = {0, 0};
    /** The same, per seat gun. */
    protected float[] passengerReloadTicks = new float[0];
    /** Rounds each seat gun's slot held when it was last restocked, for its HUD readout. */
    protected int[] passengerMagazineCapacity = new int[0];
    /** What each seat gun's ammunition slot held at the end of the last tick, to tell a restock from firing. */
    protected Item[] passengerAmmoItem = new Item[0];
    protected int[] passengerAmmoRounds = new int[0];
    /** Whether the snapshots above describe a tick already seen, so a freshly loaded vehicle does not reload. */
    protected boolean passengerAmmoTracked;
    /** The same snapshot for each gun bank, indexed by bank. */
    protected final Item[] gunBankAmmoItem = new Item[2];
    protected final int[] gunBankAmmoRounds = new int[2];
    protected boolean gunBankAmmoTracked;
    /**
     * The order the weapon slots were filled in, one entry per weapon slot, zero
     * for an empty slot. A bank loads the oldest round aboard, so a crew that
     * stows armour-piercing first has armour-piercing chambered; slots filled in
     * the same tick are ranked by slot number.
     */
    protected int[] weaponSlotLoadOrder = new int[0];
    protected int weaponSlotLoadSequence;
    protected float[] passengerShootDelay = new float[0];
    protected int[] passengerBurstRemaining = new int[0];
    protected int[] passengerHeldTicks = new int[0];
    /** The barrel each seat's twin or quad gun fires from next. */
    protected int[] passengerBarrelIndices = new int[0];
    protected int weaponInventoryFingerprint;
    protected boolean weaponInventoryFingerprintInitialized;
    protected int renderInventoryFingerprint;
    protected boolean renderInventoryFingerprintInitialized;
    private final DriveableVisualCache ammoNameCache = new DriveableVisualCache();
    private final DriveableVisualCache renderInventoryCache = new DriveableVisualCache();
    protected int flareDelay;
    @Getter
    protected int ticksFlareUsing;
    @Getter
    private int ticksRepairing;
    private final DriveableRepairs repairs = new DriveableRepairs();
    protected int ticksSinceUsed;
    protected int markerTicks;
    protected int proxyCheckTicker;
    /** Counts down after loading while the riders saved in the seats are called back to them. Server side. */
    private int riderRecallTicks;
    /** Counts down while the start sound plays, holding the engine loop back until it has finished. */
    protected int startSoundTicks;
    /** Counts down once the throttle closes, keeping the driving loop until it reaches zero. Client side. */
    protected int engineLoopHoldTicks;
    protected int engineStartTicks;
    protected int recoilTicksRemaining;
    protected int recoilDuration;
    protected int it1Stage = 8;
    protected int it1ReloadDelay;
    protected int lockOnSoundDelay;
    protected int underWaterCheckTick = Integer.MIN_VALUE;
    protected boolean underWaterCached;
    protected boolean engineRequested;
    protected boolean engineStarting;
    protected boolean driverWasPresent;
    protected boolean wasRidden;
    protected boolean wasEngineActive;
    protected boolean placementEffectsPending;
    protected boolean destroyed;
    protected boolean suppressDrops;
    protected boolean isShowedPosition;
    @Getter
    protected boolean locked;
    protected ItemStack sourceStack = ItemStack.EMPTY;
    protected final EnumSet<EnumDriveablePart> destroyedParts = EnumSet.noneOf(EnumDriveablePart.class);
    protected final Map<UUID, Entity> ridersHiddenByDriveable = new HashMap<>();
    @Nullable
    protected Entity lockOnTarget;
    private final float[] syncedPartHealth = new float[EnumDriveablePart.values().length];
    private final int[] syncedPartFireTicks = new int[EnumDriveablePart.values().length];
    private final byte[] syncedPartFlags = new byte[EnumDriveablePart.values().length];
    private boolean partSyncInitialized;
    /** Server: ticks since the driveable became a wreck, or -1 while it works. */
    private int wreckTicks = -1;
    /** Server: whether a falling wreck has already struck the ground. */
    private boolean wreckLanded;
    /** Server: ticks since the wreck last struck the ground, so a bounce is not reported as a second landing. */
    private int wreckImpactCooldown;
    /** Server: how fast the wreck is tumbling about its own yaw, pitch and roll, in degrees a tick. */
    private float wreckSpinYaw;
    private float wreckSpinPitch;
    private float wreckSpinRoll;
    /** Server: how a wreck that died in the air comes down; {@link CrashMode#TUMBLE} for anything that only tumbles. */
    private CrashMode wreckCrashMode = CrashMode.TUMBLE;
    /** Server: the turn a falling aircraft wreck makes each tick, as a world-space rotation vector in degrees. */
    private Vec3 wreckCrashRotation = Vec3.ZERO;
    /** How a ship held up by repulsors goes down, crippled or dead; {@code null} until it does and for anything else. */
    @Nullable
    private ShipWreck shipWreck;
    /** Server: whether the blow that destroyed the core was a large blast, which may break an aircraft up in the air. */
    protected boolean blownApart;
    /** Server: the fire stage last sent, so a client is told the moment its wreck's fire changes. */
    private int wreckStageSent = -1;
    /** Server: what was aboard when the driveable was destroyed. */
    private WreckLoad wreckLoad = WreckLoad.UNKNOWN;
    /** Server: explosive damage the wreck has taken; enough of it blows the wreck apart. */
    private float wreckDamage;
    /** Client: the load a death announced without a wreck carried, or null to read the synchronised one. */
    @Nullable
    private WreckLoad announcedLoad;
    /** Client: the wreck age counted on from the last value the server sent, or -1. */
    private int clientWreckAge = -1;
    /** Client: whether the server has sent the part state once, so later changes are news rather than the starting state. */
    private boolean partStateReceived;
    /** Client: parts thrown off by a destruction effect, drawn no longer although the server still counts them. */
    private final EnumSet<EnumDriveablePart> cosmeticallyDetached = EnumSet.noneOf(EnumDriveablePart.class);

    @Getter @Nullable
    protected UUID ownerId;
    @Setter @Nullable
    protected Entity lastAtkEntity;
    /** Server: whose kill the driveable is if it is destroyed now. */
    private final DriveableKillFeed killFeed = new DriveableKillFeed();
    /** The last mapped round of another mod that struck, and when, so that a round delivered as two hits counts once. */
    private int lastForeignRoundId = -1;
    private long lastForeignRoundTime = Long.MIN_VALUE;
    /** Where a HEAT jet went through this tick, until the warhead's own explosion reads it. */
    @Nullable
    private ShapedChargeImpact shapedChargeImpact;

    private record ShapedChargeImpact(EnumDriveablePart part, Vec3 point, long gameTime)
    {}

    /** How far the detonation may sit from the recorded impact and still be that warhead's own. */
    private static final double SHAPED_CHARGE_IMPACT_MATCH_DISTANCE_SQR = 4D;

    protected Driveable(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    protected Driveable(EntityType<?> entityType, Level level, InfoType infoType)
    {
        this(entityType, level);
        if (infoType instanceof DriveableType type)
            initialize(type, ItemStack.EMPTY);
    }

    protected Driveable(EntityType<?> entityType, Level level, DriveableType type, double x, double y, double z, float yaw, @Nullable Player placer, @Nullable ItemStack stack)
    {
        this(entityType, level);
        initialize(type, stack == null ? ItemStack.EMPTY : stack);
        setPos(x, y, z);
        setOrientation(yaw, 0F, 0F);
        if (placer != null)
            ownerId = placer.getUUID();
    }

    protected final void initialize(@NotNull DriveableType type, @NotNull ItemStack stack)
    {
        configType = type;
        if (collisionHelper != null)
            collisionHelper.unregister();
        collisionHelper = new DriveableCollisionHelper(type.getCollisionProfile());
        getPersistentData().putBoolean("CanMountEntity", type.isCanMountEntity());
        engineStartTicks = 0;
        engineRequested = false;
        engineStarting = false;
        driverWasPresent = false;
        wasRidden = false;
        placementEffectsPending = !level().isClientSide;
        recoilTicksRemaining = 0;
        recoilDuration = 0;
        entityData.set(DATA_RECOIL_PROGRESS, 0F);
        it1Stage = 8;
        it1ReloadDelay = 0;
        setIT1Angles(0F, 0F, 0F, true);
        setFlag(FLAG_IT1_CAN_FIRE, type.isIt1());
        setFlag(FLAG_IT1_RELOADING, false);
        setShortName(type.getShortName());
        sourceStack = stack.copy();
        sourceStack.setCount(sourceStack.isEmpty() ? 0 : 1);
        driveableData = stack.isEmpty() ? new DriveableData(type, level().registryAccess()) : DriveableData.fromStack(type, stack, level().registryAccess());
        if (!level().isClientSide)
            entityData.set(DATA_PAINTJOB_ID, driveableData.getPaintjobID());
        deflector = DriveableDeflector.of(this, type);
        publishDeflector();
        if (!sourceStack.isEmpty())
        {
            CompoundTag sourceData = ItemStackData.copy(sourceStack);
            driveableData.removeSerializedState(sourceData);
            ItemStackData.set(sourceStack, sourceData);
        }
        weaponInventoryFingerprint = computeWeaponInventoryFingerprint();
        weaponInventoryFingerprintInitialized = true;
        renderInventoryFingerprint = computeRenderInventoryFingerprint();
        renderInventoryFingerprintInitialized = true;
        driveableData.setInventoryChanged(false);
        resizeProxyArrays();
        destroyedParts.clear();
        for (DriveablePart part : driveableData.getParts().values())
        {
            if (part.isDestroyed())
                destroyedParts.add(part.getType());
        }
        partSyncInitialized = false;
        setFuel(driveableData.getFuelInTank());
        setHyperdriveFuel(driveableData.getHyperdriveFuel());
        if (!level().isClientSide)
            updateCurrentAmmoNames();
        refreshDimensions();
    }

    private void resizeProxyArrays()
    {
        if (configType == null)
            return;
        int seatCount = configType.getSeats().size();
        int wheelCount = configType.getWheelPositions().size();
        if (seats.length != seatCount)
            seats = Arrays.copyOf(seats, seatCount);
        if (wheels.length != wheelCount)
            wheels = Arrays.copyOf(wheels, wheelCount);
        if (passengerShootDelay.length != seatCount)
        {
            passengerShootDelay = Arrays.copyOf(passengerShootDelay, seatCount);
            passengerRoundsFired = Arrays.copyOf(passengerRoundsFired, seatCount);
            passengerReloadTicks = Arrays.copyOf(passengerReloadTicks, seatCount);
            passengerMagazineCapacity = Arrays.copyOf(passengerMagazineCapacity, seatCount);
            passengerAmmoItem = Arrays.copyOf(passengerAmmoItem, seatCount);
            passengerAmmoRounds = Arrays.copyOf(passengerAmmoRounds, seatCount);
            passengerAmmoTracked = false;
            passengerBurstRemaining = Arrays.copyOf(passengerBurstRemaining, seatCount);
            passengerHeldTicks = Arrays.copyOf(passengerHeldTicks, seatCount);
            passengerBarrelIndices = Arrays.copyOf(passengerBarrelIndices, seatCount);
        }
        if (modelPassengerGunAimPivots.length != seatCount)
            modelPassengerGunAimPivots = Arrays.copyOf(modelPassengerGunAimPivots, seatCount);
    }

    /**
     * The type of an initialized driveable, for the weapon, inventory and fuel
     * helpers that only run once {@link #tick()} or their own entry point has
     * checked it. A failure names the broken invariant instead of surfacing as a
     * bare NullPointerException further in.
     */
    protected DriveableType initializedType()
    {
        return Objects.requireNonNull(configType, "Driveable type used before initialization");
    }

    /** The inventory and part state of an initialized driveable; see {@link #initializedType()}. */
    protected DriveableData initializedData()
    {
        return Objects.requireNonNull(driveableData, "Driveable data used before initialization");
    }

    @Override
    @Nullable
    public DriveableType getConfigType()
    {
        if (configType == null && InfoType.getInfoType(getShortName()) instanceof DriveableType type)
            initialize(type, ItemStack.EMPTY);
        return configType;
    }

    @Override
    public String getShortName()
    {
        String synced = entityData.get(DATA_DRIVEABLE_TYPE);
        return StringUtils.isBlank(synced) ? shortname : synced;
    }

    public void setShortName(@Nullable String value)
    {
        shortname = StringUtils.defaultString(value).trim();
        if (shortname.length() > 256)
            shortname = shortname.substring(0, 256);
        entityData.set(DATA_DRIVEABLE_TYPE, shortname);
    }

    public float getYaw()
    {
        return useClientVisualTransform() ? clientVisualYaw : getSyncedYaw();
    }

    public float getPitch()
    {
        return useClientVisualTransform() ? clientVisualPitch : getSyncedPitch();
    }

    public float getRoll()
    {
        return useClientVisualTransform() ? clientVisualRoll : getSyncedRoll();
    }

    /** Vanilla entity rotations describe look direction; driveable angles retain the legacy model basis. */
    public float getEntityFacingYaw()
    {
        return getEntityFacingYaw(getYaw());
    }

    public float getEntityFacingYaw(float driveableYaw)
    {
        return LegacyDriveableCoordinates.renderedForwardYaw(driveableYaw, this instanceof Plane);
    }

    public float getEntityFacingPitch()
    {
        return getEntityFacingPitch(getPitch());
    }

    public float getEntityFacingPitch(float driveablePitch)
    {
        return LegacyDriveableCoordinates.renderedForwardPitch(driveablePitch, this instanceof Plane);
    }

    /**
     * Vanilla camera angles of a rider looking with the given seat local aim.
     *
     * <p>
     * Seat aim describes a rotation inside the driveable's own frame, so it
     * has to be composed with the driveable orientation. Adding it to the
     * facing angles instead only agrees while the driveable is level.
     * </p>
     */
    public LegacyDriveableCoordinates.ViewAngles getMountedViewAngles(float aimYaw, float aimPitch)
    {
        return LegacyDriveableCoordinates.mountedViewAngles(getYaw(), getPitch(), getRoll(), aimYaw, aimPitch, this instanceof Plane);
    }

    /**
     * Whether a seat's aim is stored relative to the turret rather than the hull.
     * A vehicle's turret carries the passenger seats placed on it, so their guns
     * traverse within the turret and, left alone, keep pointing along it. The
     * driver's aim is what turns the turret, so it stays relative to the hull.
     */
    public boolean isTurretFramedSeat(@NotNull Seat seat)
    {
        SeatInfo info = seat.getSeatInfo();
        return this instanceof Vehicle && !seat.isDriverSeat() && info != null && info.getPart() == EnumDriveablePart.TURRET;
    }

    /** Hull-relative yaw of the frame a seat's aim is stored in; see {@link #isTurretFramedSeat}. */
    public float getSeatAimFrameYaw(@NotNull Seat seat, float partialTick)
    {
        return isTurretFramedSeat(seat) ? Mth.rotLerp(partialTick, prevTurretYaw, getTurretYaw()) : 0F;
    }

    /** Initial model pitch used when this driveable is placed in the world. */
    public float getInitialPlacementPitch()
    {
        return 0F;
    }

    public float getThrottle()
    {
        return prediction != null ? predictedThrottle : entityData.get(DATA_THROTTLE);
    }

    /** Reverse-to-forward top-speed ratio used to scale the engine sound's reverse pitch sweep. */
    public float getEngineSoundReverseSpeedRatio()
    {
        if (configType == null)
            return 0F;
        ResolvedVehiclePhysics physics = configType.getResolvedPhysics();
        Float reverseSpeed = physics == null ? null : physics.maxReverseSpeedKmh();
        if (reverseSpeed != null && physics.maxSpeedKmh() > 0F)
            return Math.max(0F, reverseSpeed / physics.maxSpeedKmh());
        float forwardPower = configType.getMaxThrottle();
        return Float.isFinite(forwardPower) && forwardPower > 0F ? Math.max(0F, configType.getMaxNegativeThrottle()) / forwardPower : 0F;
    }

    public float getTurretYaw()
    {
        return useClientVisualTransform() ? clientVisualTurretYaw : getSyncedTurretYaw();
    }

    public float getTurretPitch()
    {
        return useClientVisualTransform() ? clientVisualTurretPitch : getSyncedTurretPitch();
    }

    // While the local driver predicts, the controls are its own, not the synced ones a round trip old.
    public float getFlightPitchControl()
    {
        DriveablePrediction.Frame frame = predictedFrame();
        return frame != null ? clampFlightControl(frame.flightPitch()) : entityData.get(DATA_FLIGHT_PITCH);
    }

    public float getFlightRollControl()
    {
        DriveablePrediction.Frame frame = predictedFrame();
        return frame != null ? clampFlightControl(frame.flightRoll()) : entityData.get(DATA_FLIGHT_ROLL);
    }

    public boolean isMouseControlEnabled()
    {
        DriveablePrediction.Frame frame = predictedFrame();
        return frame != null ? frame.mouseControl() && this instanceof Plane : entityData.get(DATA_MOUSE_CONTROL);
    }

    @Override
    public int getVisualTick()
    {
        return tickCount;
    }

    public float getRecoilProgress()
    {
        return entityData.get(DATA_RECOIL_PROGRESS);
    }

    @Override
    public float getIT1DoorAngle()
    {
        return entityData.get(DATA_IT1_DOOR_ANGLE);
    }

    @Override
    public float getPrevIT1DoorAngle()
    {
        return entityData.get(DATA_PREV_IT1_DOOR_ANGLE);
    }

    @Override
    public float getIT1ArmAngle()
    {
        return entityData.get(DATA_IT1_ARM_ANGLE);
    }

    @Override
    public float getPrevIT1ArmAngle()
    {
        return entityData.get(DATA_PREV_IT1_ARM_ANGLE);
    }

    @Override
    public float getIT1RailAngle()
    {
        return entityData.get(DATA_IT1_RAIL_ANGLE);
    }

    @Override
    public float getPrevIT1RailAngle()
    {
        return entityData.get(DATA_PREV_IT1_RAIL_ANGLE);
    }

    @Override
    public boolean isCanFireIT1()
    {
        return getFlag(FLAG_IT1_CAN_FIRE);
    }

    @Override
    public boolean isReloadingDrakon()
    {
        return getFlag(FLAG_IT1_RELOADING);
    }

    public int getInputMask()
    {
        DriveablePrediction.Frame frame = predictedFrame();
        return frame != null ? DriveableInput.sanitize(frame.inputMask()) : entityData.get(DATA_INPUT_MASK);
    }

    public int getDriveableMode()
    {
        return entityData.get(DATA_MODE);
    }

    /** @return the size of its tank with what its attachments hold, 0 or less for a driveable without one */
    public float getFuelCapacity()
    {
        if (configType == null)
            return 0F;
        return driveableData == null ? configType.getFuelTankSize() : driveableData.getFuelCapacity();
    }

    public float getFuel()
    {
        return entityData.get(DATA_FUEL);
    }

    /** @return the share of the fuel tank still filled, from 0 to 1; empty without a tank, or while driveables need no fuel */
    public OptionalDouble getFuelShare()
    {
        if (configType == null || configType.getFuelTankSize() <= 0F || !FlansMod.teamsManager.isVehiclesNeedFuel())
            return OptionalDouble.empty();
        return OptionalDouble.of(Mth.clamp(getFuel() / getFuelCapacity(), 0F, 1F));
    }

    public float getHyperdriveFuel()
    {
        return entityData.get(DATA_HYPERDRIVE_FUEL);
    }

    /** @return how full the hyperdrive is, from 0 to 1; empty without one, or while driveables need no fuel */
    public OptionalDouble getHyperdriveShare()
    {
        if (configType == null || configType.getHyperdriveTankSize() <= 0 || !FlansMod.teamsManager.isVehiclesNeedFuel())
            return OptionalDouble.empty();
        return OptionalDouble.of(Mth.clamp(getHyperdriveFuel() / configType.getHyperdriveTankSize(), 0F, 1F));
    }

    /**
     * Ticks of <em>reload</em> a bank still owes. A short delay between shots is
     * excluded, so an autocannon is not shown flickering between reloading and
     * ready; a delay long enough to count as loading the next round is included,
     * see {@link ShotCooldown#hudReloadTicks}.
     */
    public int getSecondaryReloadTicks()
    {
        return level().isClientSide ? entityData.get(DATA_SECONDARY_RELOAD_TICKS) : bankHudReloadTicks(true);
    }

    public int getPrimaryReloadTicks()
    {
        return level().isClientSide ? entityData.get(DATA_PRIMARY_RELOAD_TICKS) : bankHudReloadTicks(false);
    }

    private int bankHudReloadTicks(boolean secondary)
    {
        int index = secondary ? 1 : 0;
        return ShotCooldown.hudReloadTicks(bankReloadTicks[index], secondary ? secondaryShootDelay : primaryShootDelay, getConfiguredShootDelay(secondary));
    }

    /** Rounds a bank has left before its next reload; zero when it has nothing loaded. */
    public int getMagazineLeft(boolean secondary)
    {
        return entityData.get(secondary ? DATA_SECONDARY_MAGAZINE_LEFT : DATA_PRIMARY_MAGAZINE_LEFT);
    }

    /** What a full magazine of a bank holds. One means the bank reloads after every shot. */
    public int getMagazineSize(boolean secondary)
    {
        return entityData.get(secondary ? DATA_SECONDARY_MAGAZINE_SIZE : DATA_PRIMARY_MAGAZINE_SIZE);
    }

    public Component getCurrentPrimaryAmmoName()
    {
        return entityData.get(DATA_PRIMARY_AMMO_NAME);
    }

    public Component getCurrentSecondaryAmmoName()
    {
        return entityData.get(DATA_SECONDARY_AMMO_NAME);
    }

    /** The round the ammunition-switch key would load next, or empty when there is no other round to switch to. */
    public Component getNextAmmoName()
    {
        return entityData.get(DATA_NEXT_AMMO_NAME);
    }

    private Component findNextAmmoName()
    {
        boolean secondary = switchableOrdnanceBank();
        if (!isOrdnanceBank(secondary))
            return Component.empty();
        int slot = loadedOrdnanceSlot[secondary ? 1 : 0];
        int next = nextOtherRoundSlot(secondary, slot);
        return next < 0 ? Component.empty() : getWeaponSlot(ordnanceBankFor(initializedType().weaponType(secondary)), next).getHoverName();
    }

    /** The ordnance bank the ammunition-switch key works: the primary one, unless only the secondary bank fires ordnance. */
    private boolean switchableOrdnanceBank()
    {
        return !isOrdnanceBank(false) && isOrdnanceBank(true);
    }

    private void updateCurrentAmmoNames()
    {
        if (level().isClientSide || driveableData == null || !ammoNameCache.needsRefresh(driveableData, driveableData.getInventoryRevision(), loadedOrdnanceSlot[0], loadedOrdnanceSlot[1], tickCount))
            return;
        entityData.set(DATA_PRIMARY_AMMO_NAME, findCurrentAmmoName(false));
        entityData.set(DATA_SECONDARY_AMMO_NAME, findCurrentAmmoName(true));
        entityData.set(DATA_NEXT_AMMO_NAME, findNextAmmoName());
    }

    private Component findCurrentAmmoName(boolean secondary)
    {
        if (configType == null || driveableData == null)
            return Component.empty();
        EnumWeaponType weapon = configType.weaponType(secondary);
        for (ShootPoint point : mountedShootPoints(secondary))
        {
            AmmoSelection selection = selectAmmo(point, weapon, secondary);
            if (selection != null && !selection.stack().isEmpty())
                return selection.stack().getHoverName();
        }
        return Component.empty();
    }

    private float getSyncedYaw()
    {
        return entityData.get(DATA_YAW);
    }

    private float getSyncedPitch()
    {
        return entityData.get(DATA_PITCH);
    }

    private float getSyncedRoll()
    {
        return entityData.get(DATA_ROLL);
    }

    private float getSyncedTurretYaw()
    {
        return entityData.get(DATA_TURRET_YAW);
    }

    private float getSyncedTurretPitch()
    {
        return entityData.get(DATA_TURRET_PITCH);
    }

    private boolean useClientVisualTransform()
    {
        return level().isClientSide && clientTransformInitialized;
    }

    protected void setYaw(float yaw)
    {
        if (!Float.isFinite(yaw))
            return;
        yaw = Mth.wrapDegrees(yaw);
        entityData.set(DATA_YAW, yaw);
        setYRot(getEntityFacingYaw(yaw));
        axes.setAngles(yaw, getPitch(), getRoll());
    }

    protected void setPitch(float pitch)
    {
        if (!Float.isFinite(pitch))
            return;
        pitch = Mth.clamp(pitch, -89.9F, 89.9F);
        entityData.set(DATA_PITCH, pitch);
        setXRot(getEntityFacingPitch(pitch));
        axes.setAngles(getYaw(), pitch, getRoll());
    }

    protected void setRoll(float roll)
    {
        if (!Float.isFinite(roll))
            return;
        roll = Mth.wrapDegrees(roll);
        entityData.set(DATA_ROLL, roll);
        axes.setAngles(getYaw(), getPitch(), roll);
    }

    public void setOrientation(float yaw, float pitch, float roll)
    {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch) || !Float.isFinite(roll))
            return;
        if (prediction != null)
        {
            // Predicted attitude lives in the client transform that getYaw() and the renderer read.
            clientVisualYaw = Mth.wrapDegrees(yaw);
            clientVisualPitch = Mth.clamp(pitch, -89.9F, 89.9F);
            clientVisualRoll = Mth.wrapDegrees(roll);
        }
        else
        {
            entityData.set(DATA_YAW, Mth.wrapDegrees(yaw));
            entityData.set(DATA_PITCH, Mth.clamp(pitch, -89.9F, 89.9F));
            entityData.set(DATA_ROLL, Mth.wrapDegrees(roll));
        }
        setYRot(getEntityFacingYaw(getYaw()));
        setXRot(getEntityFacingPitch(getPitch()));
        axes.setAngles(getYaw(), getPitch(), getRoll());
    }

    /** Gives a vehicle the attitude of the aircraft it hangs on. A client shows it at once, as it also moves the aircraft by itself. */
    void setCarriedOrientation(VehicleClamps.Attitude attitude)
    {
        if (level().isClientSide)
        {
            clientVisualYaw = Mth.wrapDegrees(attitude.yaw());
            clientVisualPitch = Mth.clamp(attitude.pitch(), -89.9F, 89.9F);
            clientVisualRoll = Mth.wrapDegrees(attitude.roll());
            clientTransformLerpSteps = 0;
            setYRot(getEntityFacingYaw(clientVisualYaw));
            setXRot(getEntityFacingPitch(clientVisualPitch));
            axes.setAngles(clientVisualYaw, clientVisualPitch, clientVisualRoll);
        }
        else
            setOrientation(attitude.yaw(), attitude.pitch(), attitude.roll());
    }

    /** Whether someone fires from the vehicle this aircraft carries, from the aircraft that carries this vehicle, or from beside it in the same hold. */
    public boolean isCarriedTogetherWith(@Nullable Entity shooter)
    {
        Driveable other = shooter == null ? null : ofRiddenEntity(shooter.getVehicle());
        if (other == null || other == this)
            return false;
        Driveable carrier = CargoHoist.carrierOf(this);
        Driveable otherCarrier = CargoHoist.carrierOf(other);
        return carrier == other || otherCarrier == this || carrier != null && carrier == otherCarrier;
    }

    protected void setThrottle(float throttle)
    {
        float reversePower = configType == null ? 1F : configType.getMaxNegativeThrottle();
        float normalized = DriveableControlPhysics.normalizedThrottle(getFlag(FLAG_REPAIR) ? 0F : throttle, reversePower);
        if (prediction != null)
            predictedThrottle = normalized;
        else
            entityData.set(DATA_THROTTLE, normalized);
    }

    protected void setTurretAim(float yaw, float pitch)
    {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch))
            return;
        entityData.set(DATA_TURRET_YAW, Mth.wrapDegrees(yaw));
        entityData.set(DATA_TURRET_PITCH, Mth.clamp(pitch, -89.9F, 89.9F));
    }

    protected void setFlightControls(float pitch, float roll, boolean mouseControl)
    {
        entityData.set(DATA_FLIGHT_PITCH, clampFlightControl(pitch));
        entityData.set(DATA_FLIGHT_ROLL, clampFlightControl(roll));
        entityData.set(DATA_MOUSE_CONTROL, mouseControl && this instanceof Plane);
    }

    private float clampFlightControl(float value)
    {
        float limit = this instanceof Plane ? 20F : 1F;
        return Mth.clamp(Float.isFinite(value) ? value : 0F, -limit, limit);
    }

    protected void setInputMask(int mask)
    {
        entityData.set(DATA_INPUT_MASK, DriveableInput.sanitize(mask));
    }

    protected void setDriveableMode(int mode)
    {
        entityData.set(DATA_MODE, Math.max(0, mode));
    }

    protected void setFuel(float fuel)
    {
        float tank = configType == null ? Math.max(0F, fuel) : getFuelCapacity();
        float clamped = tank < 0F ? Math.max(0F, fuel) : Mth.clamp(fuel, 0F, Math.max(0F, tank));
        entityData.set(DATA_FUEL, clamped);
        if (driveableData != null)
            driveableData.setFuelInTank(clamped);
    }

    void setHyperdriveFuel(float fuel)
    {
        DriveableData data = initializedData();
        data.setHyperdriveFuel(fuel);
        entityData.set(DATA_HYPERDRIVE_FUEL, data.getHyperdriveFuel());
    }

    protected boolean getFlag(int flag)
    {
        return (entityData.get(DATA_FLAGS) & flag) != 0;
    }

    protected void setFlag(int flag, boolean value)
    {
        int flags = entityData.get(DATA_FLAGS);
        entityData.set(DATA_FLAGS, value ? flags | flag : flags & ~flag);
    }

    public boolean isGearDeployed()
    {
        return getFlag(FLAG_GEAR);
    }

    public boolean isDoorOpen()
    {
        return getFlag(FLAG_DOOR);
    }

    public boolean isWingFolded()
    {
        return getFlag(FLAG_WING);
    }

    public boolean isVarFlare()
    {
        return getFlag(FLAG_FLARE);
    }

    public boolean isCountermeasureReloading()
    {
        return getFlag(FLAG_COUNTERMEASURE_RELOADING);
    }

    public boolean isEngineActive()
    {
        return getFlag(FLAG_ENGINE);
    }

    public boolean isAirBrakeDeployed()
    {
        return getFlag(FLAG_AIR_BRAKE);
    }

    public boolean isAfterburnerArmed()
    {
        return getFlag(FLAG_AFTERBURNER);
    }

    public void setAfterburnerArmed(boolean value)
    {
        setFlag(FLAG_AFTERBURNER, value);
    }

    /** @return whether this driveable carries a radar its driver can switch between active and passive */
    public boolean hasRadar()
    {
        return configType != null && configType.isRadar();
    }

    /** @return whether this driveable's radar is active and emitting, so anti-radiation rounds can home on it */
    public boolean isRadarEmitting()
    {
        return hasRadar() && !getFlag(FLAG_RADAR_PASSIVE) && !isWreck();
    }

    /** The driver switches the radar between active and passive. */
    protected void toggleRadar(@NotNull Player player)
    {
        if (!hasRadar())
            return;
        boolean passive = !getFlag(FLAG_RADAR_PASSIVE);
        setFlag(FLAG_RADAR_PASSIVE, passive);
        player.displayClientMessage(Component.translatable(passive ? "message.flansmodultimate.driveable.radar.passive" : "message.flansmodultimate.driveable.radar.active"), true);
    }

    /** @return whether the one at the controls aims and fires the guns of this driveable's empty seats */
    public boolean hasCentralGunControl()
    {
        return configType != null && configType.isCentralControl() && !(this instanceof Mecha);
    }

    /** @return whether the one at the controls fires guns of passenger seats, all those of empty seats or only shared ones */
    public boolean hasDriverFiredSeatGuns()
    {
        return hasCentralGunControl() || configType != null && configType.hasSharedGun() && !(this instanceof Mecha);
    }

    /** The player at the controls fires the guns of the empty seats and the shared guns, or locks the passenger seats. Server side. */
    public void orderCentralGuns(@NotNull Player player, @NotNull CentralGunControl.Order order, boolean held)
    {
        if (!hasDriverFiredSeatGuns() || isWreck() || getOperator() != player)
            return;
        if (order == CentralGunControl.Order.FIRE)
            centralGuns.setTrigger(player, held);
        else if (order == CentralGunControl.Order.TOGGLE_LOCK && held && hasCentralGunControl())
        {
            boolean lock = !getFlag(FLAG_PASSENGERS_LOCKED);
            setFlag(FLAG_PASSENGERS_LOCKED, lock);
            player.displayClientMessage(Component.translatable(lock ? "message.flansmodultimate.driveable.passengers.locked" : "message.flansmodultimate.driveable.passengers.unlocked"), true);
        }
    }

    /**
     * Whether the driver's lock keeps someone out of a seat. The driver seat and the troop hold stay open, aircraft
     * may still park, and whoever is aboard already may change seats.
     */
    public boolean locksOut(@NotNull Entity entity, @NotNull Seat seat)
    {
        return hasCentralGunControl() && getFlag(FLAG_PASSENGERS_LOCKED) && !seat.isDriverSeat() && !seat.isTroopHold() && !(entity instanceof Plane)
            && !(entity.getVehicle() instanceof Seat current && current.getDriveable() == this);
    }

    /** The driver has the troop hold put its soldiers out, or take soldiers aboard, while the key is held. Server side. */
    public void orderTroops(@NotNull Player driver, @NotNull TroopHold.Order order, boolean held)
    {
        if (configType != null && configType.getTroopCapacity() > 0 && getControllingEntity() == driver)
            troopHold.setOrder(driver, order, held);
    }

    /** @return soldiers aboard the troop hold, as the server last reported them */
    public int getTroopsAboard()
    {
        return entityData.get(DATA_TROOPS_ABOARD);
    }

    /** The pilot parks the aircraft on a nearby carrier spot, or leaves the spot it is parked on. Only aircraft dock; a ground vehicle hitches a trailer. */
    // Base implementation of a hook; the aircraft override uses the parameter.
    @SuppressWarnings("java:S1172")
    protected void toggleDocking(@NotNull Player player)
    {
        // Nothing but an aircraft parks on a carrier, and nothing but a ground vehicle tows.
    }

    /** Lets go of the vehicles on its clamps and in its bays. Only aircraft carry any. */
    protected void dropCarriedVehicles()
    {
        // Nothing but an aircraft carries vehicles.
    }

    /** Whether an afterburner is simulated, so its switch decides when afterburn exhaust shows. Only aircraft carry one. */
    public boolean hasAfterburner()
    {
        return false;
    }

    /** Whether an afterburner is actually lit. Only aircraft carry one. */
    public boolean isAfterburnerBurning()
    {
        return false;
    }

    /** @return whether the crew is repairing it at the moment, or a ship's damage control is at work */
    public boolean isRepairing()
    {
        return getFlag(FLAG_REPAIR);
    }

    /** @return whether it is slow enough for its crew to start a repair */
    public boolean isStoppedForRepair()
    {
        return Math.abs(getThrottle()) <= MAX_REPAIR_THROTTLE;
    }

    /** @return whether its crew can get at the damage, which on an aircraft takes ground close below */
    public boolean isGroundedForRepair()
    {
        return !(this instanceof Plane) || onGround() || !level().isEmptyBlock(blockPosition().below(5));
    }

    public boolean isLandingFlapsDeployed()
    {
        return getFlag(FLAG_LANDING_FLAPS);
    }

    public void setLandingFlapsDeployed(boolean value)
    {
        setFlag(FLAG_LANDING_FLAPS, value);
    }

    public void setGearDeployed(boolean value)
    {
        setFlag(FLAG_GEAR, value);
    }

    public void setDoorOpen(boolean value)
    {
        setFlag(FLAG_DOOR, value);
    }

    public void setWingFolded(boolean value)
    {
        setFlag(FLAG_WING, value);
    }

    public void setAirBrakeDeployed(boolean value)
    {
        setFlag(FLAG_AIR_BRAKE, value);
    }

    public void setEntityMarker(int ticks)
    {
        markerTicks = Math.max(markerTicks, Math.max(0, ticks));
        isShowedPosition = markerTicks > 0;
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_DRIVEABLE_TYPE, StringUtils.EMPTY);
        data.define(DATA_YAW, 0F);
        data.define(DATA_PITCH, 0F);
        data.define(DATA_ROLL, 0F);
        data.define(DATA_THROTTLE, 0F);
        data.define(DATA_TURRET_YAW, 0F);
        data.define(DATA_TURRET_PITCH, 0F);
        data.define(DATA_FLIGHT_PITCH, 0F);
        data.define(DATA_FLIGHT_ROLL, 0F);
        data.define(DATA_MOUSE_CONTROL, false);
        data.define(DATA_RECOIL_PROGRESS, 0F);
        data.define(DATA_WEAPON_HEAT, 0);
        data.define(DATA_DEFLECTOR, 0);
        data.define(DATA_WEAPON_OVERHEATED, false);
        data.define(DATA_IT1_DOOR_ANGLE, 0F);
        data.define(DATA_PREV_IT1_DOOR_ANGLE, 0F);
        data.define(DATA_IT1_ARM_ANGLE, 0F);
        data.define(DATA_PREV_IT1_ARM_ANGLE, 0F);
        data.define(DATA_IT1_RAIL_ANGLE, 0F);
        data.define(DATA_PREV_IT1_RAIL_ANGLE, 0F);
        data.define(DATA_INPUT_MASK, 0);
        data.define(DATA_FLAGS, FLAG_GEAR);
        data.define(DATA_MODE, 0);
        data.define(DATA_FUEL, 0F);
        data.define(DATA_HYPERDRIVE_FUEL, 0F);
        data.define(DATA_PAINTJOB_ID, 0);
        data.define(DATA_LOCK_TARGET, -1);
        data.define(DATA_PRIMARY_RELOAD_TICKS, 0);
        data.define(DATA_PRIMARY_AMMO_NAME, Component.empty());
        data.define(DATA_SECONDARY_AMMO_NAME, Component.empty());
        data.define(DATA_NEXT_AMMO_NAME, Component.empty());
        data.define(DATA_SECONDARY_RELOAD_TICKS, 0);
        data.define(DATA_PRIMARY_MAGAZINE_LEFT, 0);
        data.define(DATA_PRIMARY_MAGAZINE_SIZE, 0);
        data.define(DATA_SECONDARY_MAGAZINE_LEFT, 0);
        data.define(DATA_SECONDARY_MAGAZINE_SIZE, 0);
        data.define(DATA_WRECK_AGE, -1);
        data.define(DATA_WRECK_LOAD, WreckLoad.UNKNOWN.pack());
        data.define(DATA_TROOPS_ABOARD, 0);
        data.define(DATA_CREW, -1);
        data.define(DATA_SHELL_SHOTS, 0);
        data.define(DATA_ARTILLERY_RANGE, Float.NaN);
    }

    @Override
    public void writeSpawnData(PacketBuffer buffer)
    {
        CompoundTag state = new CompoundTag();
        writeRuntimeState(state);
        if (driveableData != null)
            driveableData.saveRenderState(state);
        buffer.writeUtf(getShortName(), 256);
        buffer.writeNbt(state);
    }

    @Override
    public void readSpawnData(PacketBuffer buffer)
    {
        try
        {
            setShortName(buffer.readUtf(256));
            CompoundTag state = buffer.readNbt();
            if (state == null)
                state = new CompoundTag();
            readAdditionalSaveData(state);
        }
        catch (RuntimeException exception)
        {
            FlansLog.log.warn("Invalid driveable spawn data; discarding entity", exception);
            discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        String typeName;
        if (tag.contains(NBT_TYPE, Tag.TAG_STRING))
            typeName = tag.getString(NBT_TYPE);
        else
            typeName = tag.getString("Type");
        setShortName(typeName);

        if (!(InfoType.getInfoType(typeName) instanceof DriveableType type))
        {
            FlansLog.log.warn("Unknown driveable type {}, discarding entity", typeName);
            discard();
            return;
        }

        ItemStack savedSource = tag.contains(NBT_SOURCE_STACK, Tag.TAG_COMPOUND) ? ItemStackData.parse(level().registryAccess(), tag.getCompound(NBT_SOURCE_STACK)) : ItemStack.EMPTY;
        initialize(type, savedSource);
        driveableData = new DriveableData(type, tag, level().registryAccess());
        destroyedParts.clear();
        for (DriveablePart part : driveableData.getParts().values())
        {
            if (part.isDestroyed())
                destroyedParts.add(part.getType());
        }
        if (!level().isClientSide)
            entityData.set(DATA_PAINTJOB_ID, driveableData.getPaintjobID());
        if (deflector != null)
            deflector.load(tag);
        publishDeflector();
        if (tag.contains(NBT_WRECK_AGE, Tag.TAG_INT))
        {
            // A wreck saved with the world comes back as one; one saved before it struck the ground still crashes.
            destroyed = true;
            wreckLanded = !tag.contains(NBT_WRECK_LANDED, Tag.TAG_BYTE) || tag.getBoolean(NBT_WRECK_LANDED);
            wreckTicks = Math.max(0, tag.getInt(NBT_WRECK_AGE));
            wreckLoad = WreckLoad.load(tag);
            wreckDamage = tag.getFloat(NBT_WRECK_DAMAGE);
            wreckSpinYaw = WreckPhysics.clampSpin(tag.getFloat(NBT_WRECK_SPIN_YAW));
            wreckSpinPitch = WreckPhysics.clampSpin(tag.getFloat(NBT_WRECK_SPIN_PITCH));
            wreckSpinRoll = WreckPhysics.clampSpin(tag.getFloat(NBT_WRECK_SPIN_ROLL));
            if (!level().isClientSide)
            {
                entityData.set(DATA_WRECK_LOAD, wreckLoad.pack());
                entityData.set(DATA_WRECK_AGE, wreckTicks);
            }
        }
        weaponInventoryFingerprint = computeWeaponInventoryFingerprint();
        weaponInventoryFingerprintInitialized = true;
        renderInventoryFingerprint = computeRenderInventoryFingerprint();
        renderInventoryFingerprintInitialized = true;
        driveableData.setInventoryChanged(false);
        setFuel(driveableData.getFuelInTank());
        setHyperdriveFuel(driveableData.getHyperdriveFuel());
        setOrientation(tag.getFloat(NBT_YAW), tag.getFloat(NBT_PITCH), tag.getFloat(NBT_ROLL));
        setThrottle(tag.getFloat(NBT_THROTTLE));
        setTurretAim(tag.getFloat(NBT_TURRET_YAW), tag.getFloat(NBT_TURRET_PITCH));
        entityData.set(DATA_FLAGS, tag.contains(NBT_FLAGS) ? tag.getInt(NBT_FLAGS) : FLAG_GEAR);
        // Whoever held it when the world was saved holds it again if it still has to.
        if (!level().isClientSide)
            setFlag(FLAG_HELD, false);
        // Minecraft saves the speed too, but drops whatever is above ten blocks per tick when it loads an entity.
        ListTag velocity = tag.getList(NBT_VELOCITY, Tag.TAG_DOUBLE);
        if (velocity.size() == 3)
            setDeltaMovement(velocity.getDouble(0), velocity.getDouble(1), velocity.getDouble(2));
        // Clients follow the synchronized flag and server poses while secured. Replaying a spawn-time anchor during driver prediction would pin the vehicle after release.
        if (!level().isClientSide)
        {
            tieDown = tag.contains(NBT_TIE_DOWN) ? DeckTieDown.CODEC.parse(NbtOps.INSTANCE, tag.get(NBT_TIE_DOWN)).result().orElse(null) : null;
            setFlag(FLAG_TIED_DOWN, tieDown != null);
        }
        // Spawn data can describe an engine which was already running before this client began
        // tracking it. Seed the edge detector so joining the area does not replay its startup.
        wasEngineActive = isEngineActive();
        engineRequested = tag.contains(NBT_ENGINE_REQUESTED, Tag.TAG_BYTE) ? tag.getBoolean(NBT_ENGINE_REQUESTED) : isEngineActive();
        setDriveableMode(tag.getInt(NBT_MODE));
        if (tag.hasUUID(NBT_OWNER))
            ownerId = tag.getUUID(NBT_OWNER);
        locked = tag.getBoolean(NBT_LOCKED);
        if (tag.contains(NBT_ENGINE_START_TICKS, Tag.TAG_INT))
            engineStartTicks = Math.max(0, tag.getInt(NBT_ENGINE_START_TICKS));
        engineStarting = engineRequested && !isEngineActive() && engineStartTicks > 0;
        setPrimaryShootDelay(tag.contains(NBT_PRIMARY_SHOOT_DELAY, Tag.TAG_INT) ? Math.max(0, tag.getInt(NBT_PRIMARY_SHOOT_DELAY)) : 0);
        setSecondaryShootDelay(tag.contains(NBT_SECONDARY_SHOOT_DELAY, Tag.TAG_INT) ? Math.max(0, tag.getInt(NBT_SECONDARY_SHOOT_DELAY)) : 0);
        readOrdnanceLoadingState(tag);
        recoilTicksRemaining = tag.contains(NBT_RECOIL_TICKS, Tag.TAG_INT) ? Math.max(0, tag.getInt(NBT_RECOIL_TICKS)) : 0;
        recoilDuration = tag.contains(NBT_RECOIL_DURATION, Tag.TAG_INT) ? Math.max(recoilTicksRemaining, tag.getInt(NBT_RECOIL_DURATION)) : recoilTicksRemaining;
        entityData.set(DATA_RECOIL_PROGRESS, recoilDuration <= 0 ? 0F : Mth.clamp(1F - (float) recoilTicksRemaining / recoilDuration, 0F, 1F));
        it1Stage = tag.contains(NBT_IT1_STAGE, Tag.TAG_INT) ? Mth.clamp(tag.getInt(NBT_IT1_STAGE), 1, 8) : 8;
        it1ReloadDelay = tag.contains(NBT_IT1_RELOAD_DELAY, Tag.TAG_INT) ? Math.max(0, tag.getInt(NBT_IT1_RELOAD_DELAY)) : 0;
        setIT1Angles(tag.getFloat(NBT_IT1_DOOR_ANGLE), tag.getFloat(NBT_IT1_ARM_ANGLE), tag.getFloat(NBT_IT1_RAIL_ANGLE), true);
        setFlag(FLAG_IT1_CAN_FIRE, type.isIt1() && (!tag.contains(NBT_IT1_CAN_FIRE) || tag.getBoolean(NBT_IT1_CAN_FIRE)));
        setFlag(FLAG_IT1_RELOADING, type.isIt1() && tag.getBoolean(NBT_IT1_RELOADING));
        // Loading an existing entity (including client spawn data) must not replay placement effects.
        placementEffectsPending = false;
        // Riders are saved by themselves, at their seats, and come back to them once the seats exist again.
        if (!level().isClientSide)
            riderRecallTicks = SeatRiders.RECALL_TICKS;
        resizeProxyArrays();
        hullContacts.load(tag);
        savedSeatAims = tag.contains(NBT_SEAT_AIMS, Tag.TAG_INT_ARRAY) ? decodeSeatAims(tag.getIntArray(NBT_SEAT_AIMS)) : new float[0];
    }

    /**
     * Every seat's aim, as float bits in yaw and pitch pairs by seat index. The
     * turret follows the driver's aim, and a turret gun is drawn relative to it,
     * so a seat that came back aiming straight ahead split the turret and its guns
     * from where they fire.
     */
    private int[] encodeSeatAims()
    {
        int count = Math.max(seats.length, savedSeatAims.length / 2);
        int[] bits = new int[count * 2];
        for (int index = 0; index < count; index++)
        {
            Seat seat = index < seats.length ? seats[index] : null;
            boolean live = seat != null && seat.isAlive();
            float yaw = live ? seat.getAimYaw() : savedSeatAim(index, 0);
            float pitch = live ? seat.getAimPitch() : savedSeatAim(index, 1);
            bits[index * 2] = Float.floatToIntBits(yaw);
            bits[index * 2 + 1] = Float.floatToIntBits(pitch);
        }
        return bits;
    }

    private static float[] decodeSeatAims(int[] bits)
    {
        float[] aims = new float[bits.length];
        for (int index = 0; index < bits.length; index++)
            aims[index] = Float.intBitsToFloat(bits[index]);
        return aims;
    }

    private float savedSeatAim(int seatIndex, int axis)
    {
        int index = seatIndex * 2 + axis;
        return index < savedSeatAims.length ? savedSeatAims[index] : Float.NaN;
    }

    /**
     * Gives a recreated seat the aim it was saved with. A save from before seat
     * aims were kept gives the driver the saved turret aim, which is what the
     * driver's aim drives, so the turret does not swing back to the front.
     */
    private void restoreSeatAim(Seat seat, int seatIndex)
    {
        float yaw = savedSeatAim(seatIndex, 0);
        float pitch = savedSeatAim(seatIndex, 1);
        if (Float.isFinite(yaw) && Float.isFinite(pitch))
            seat.restoreAim(yaw, pitch);
        else if (seatIndex == 0)
            seat.restoreAim(getTurretYaw(), getTurretPitch());
        // Used once: a seat recreated later in the session keeps its fresh aim.
        for (int axis = 0; axis < 2 && seatIndex * 2 + axis < savedSeatAims.length; axis++)
            savedSeatAims[seatIndex * 2 + axis] = Float.NaN;
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        DriveableType type = getConfigType();
        if (type == null || driveableData == null)
            return;
        writeRuntimeState(tag);
        hullContacts.save(tag);
        tag.putIntArray(NBT_SEAT_AIMS, encodeSeatAims());
        if (wreckTicks >= 0)
        {
            tag.putInt(NBT_WRECK_AGE, wreckTicks);
            tag.putFloat(NBT_WRECK_DAMAGE, wreckDamage);
            tag.putBoolean(NBT_WRECK_LANDED, wreckLanded);
            if (isTumbling())
            {
                tag.putFloat(NBT_WRECK_SPIN_YAW, wreckSpinYaw);
                tag.putFloat(NBT_WRECK_SPIN_PITCH, wreckSpinPitch);
                tag.putFloat(NBT_WRECK_SPIN_ROLL, wreckSpinRoll);
            }
            wreckLoad.save(tag);
        }
        if (!sourceStack.isEmpty())
        {
            CompoundTag sourceTag = new CompoundTag();
            ItemStackData.save(sourceStack, level().registryAccess(), sourceTag);
            tag.put(NBT_SOURCE_STACK, sourceTag);
        }
        driveableData.save(tag);
    }

    private void writeRuntimeState(@NotNull CompoundTag tag)
    {
        tag.putString(NBT_TYPE, getShortName());
        tag.putString("Type", getShortName());
        tag.putFloat(NBT_YAW, getYaw());
        tag.putFloat(NBT_PITCH, getPitch());
        tag.putFloat(NBT_ROLL, getRoll());
        tag.putFloat(NBT_THROTTLE, getThrottle());
        tag.putFloat(NBT_TURRET_YAW, getTurretYaw());
        tag.putFloat(NBT_TURRET_PITCH, getTurretPitch());
        tag.putInt(NBT_FLAGS, entityData.get(DATA_FLAGS));
        if (deflector != null)
            deflector.save(tag);
        if (getDeltaMovement().lengthSqr() > 1D)
        {
            ListTag velocity = new ListTag();
            for (double part : new double[]{getDeltaMovement().x, getDeltaMovement().y, getDeltaMovement().z})
                velocity.add(DoubleTag.valueOf(part));
            tag.put(NBT_VELOCITY, velocity);
        }
        if (tieDown != null)
            DeckTieDown.CODEC.encodeStart(NbtOps.INSTANCE, tieDown).result().ifPresent(value -> tag.put(NBT_TIE_DOWN, value));
        tag.putInt(NBT_MODE, getDriveableMode());
        if (ownerId != null)
            tag.putUUID(NBT_OWNER, ownerId);
        tag.putBoolean(NBT_LOCKED, locked);
        tag.putBoolean(NBT_ENGINE_REQUESTED, engineRequested);
        tag.putInt(NBT_ENGINE_START_TICKS, Math.max(0, engineStartTicks));
        tag.putInt(NBT_PRIMARY_SHOOT_DELAY, ShotCooldown.displayTicks(primaryShootDelay));
        tag.putInt(NBT_SECONDARY_SHOOT_DELAY, ShotCooldown.displayTicks(secondaryShootDelay));
        tag.putIntArray(NBT_LOADED_ORDNANCE_SLOT, loadedOrdnanceSlot.clone());
        tag.putIntArray(NBT_ORDNANCE_ROUNDS_FIRED, bankRoundsFired.clone());
        tag.putIntArray(NBT_WEAPON_SLOT_LOAD_ORDER, weaponSlotLoadOrder.clone());
        tag.putInt(NBT_WEAPON_SLOT_LOAD_SEQUENCE, weaponSlotLoadSequence);
        tag.putInt(NBT_RECOIL_TICKS, Math.max(0, recoilTicksRemaining));
        tag.putInt(NBT_RECOIL_DURATION, Math.max(0, recoilDuration));
        tag.putInt(NBT_IT1_STAGE, Mth.clamp(it1Stage, 1, 8));
        tag.putInt(NBT_IT1_RELOAD_DELAY, Math.max(0, it1ReloadDelay));
        tag.putBoolean(NBT_IT1_CAN_FIRE, isCanFireIT1());
        tag.putBoolean(NBT_IT1_RELOADING, isReloadingDrakon());
        tag.putFloat(NBT_IT1_DOOR_ANGLE, getIT1DoorAngle());
        tag.putFloat(NBT_IT1_ARM_ANGLE, getIT1ArmAngle());
        tag.putFloat(NBT_IT1_RAIL_ANGLE, getIT1RailAngle());
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key)
    {
        super.onSyncedDataUpdated(key);
        if (DATA_DRIVEABLE_TYPE.equals(key) && configType == null)
            getConfigType();
        if (DATA_YAW.equals(key) || DATA_PITCH.equals(key) || DATA_ROLL.equals(key))
        {
            if (level().isClientSide)
            {
                initializeClientTransform();
                clientTargetYaw = getSyncedYaw();
                clientTargetPitch = getSyncedPitch();
                clientTargetRoll = getSyncedRoll();
                clientTransformLerpSteps = Math.max(clientTransformLerpSteps, 2);
            }
            axes.setAngles(getYaw(), getPitch(), getRoll());
        }
        if ((DATA_TURRET_YAW.equals(key) || DATA_TURRET_PITCH.equals(key)) && level().isClientSide)
        {
            initializeClientTransform();
            clientTargetTurretYaw = getSyncedTurretYaw();
            clientTargetTurretPitch = getSyncedTurretPitch();
            clientTurretLerpSteps = Math.max(clientTurretLerpSteps, 2);
        }
        if (DATA_DEFLECTOR.equals(key) && deflector != null && level().isClientSide)
            deflector.getState().unpack(entityData.get(DATA_DEFLECTOR));
        if (DATA_FUEL.equals(key) && driveableData != null)
            driveableData.setFuelInTank(getFuel());
        if (DATA_HYPERDRIVE_FUEL.equals(key) && driveableData != null)
            driveableData.setHyperdriveFuel(getHyperdriveFuel());
        if (DATA_WRECK_AGE.equals(key) && level().isClientSide)
            receiveWreckAge(entityData.get(DATA_WRECK_AGE));
    }

    /**
     * Non-living entities teleport to every movement packet by default. A
     * moving driveable needs the same short client interpolation used by
     * vanilla boats and minecarts, otherwise its mounted camera visibly runs
     * at the server tick rate even while the renderer is much faster.
     */
    @Override
    protected void lerpEntity(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport)
    {
        if (!level().isClientSide)
        {
            super.lerpEntity(x, y, z, yaw, pitch, steps, teleport);
            return;
        }

        initializeClientTransform();
        clientTargetX = x;
        clientTargetY = y;
        clientTargetZ = z;
        // Movement packets carry the aligned vanilla entity rotation. Keep the
        // separately synced simulation angles in the legacy driveable basis.
        clientTargetYaw = LegacyDriveableCoordinates.driveableYawFromRenderedForward(yaw, this instanceof Plane);
        clientTargetPitch = Mth.clamp(LegacyDriveableCoordinates.driveablePitchFromRenderedForward(pitch, this instanceof Plane), -89.9F, 89.9F);
        // A predicted driveable already moves ahead of these packets. The target is
        // kept for when prediction ends; its reports correct the prediction instead.
        if (prediction != null)
            return;

        double distanceSquared = distanceToSqr(x, y, z);
        if (teleport || !Double.isFinite(distanceSquared) || distanceSquared > 4096D)
        {
            setPos(x, y, z);
            clientVisualYaw = clientTargetYaw;
            clientVisualPitch = clientTargetPitch;
            clientVisualRoll = clientTargetRoll;
            clientTransformLerpSteps = 0;
            setYRot(getEntityFacingYaw(clientVisualYaw));
            setXRot(getEntityFacingPitch(clientVisualPitch));
            axes.setAngles(clientVisualYaw, clientVisualPitch, clientVisualRoll);
            return;
        }

        // Two to three ticks remove packet stepping without making steering
        // feel detached from the locally controlled vehicle.
        clientTransformLerpSteps = Mth.clamp(steps, 2, 3);
    }

    @Override
    public void lerpMotion(double x, double y, double z)
    {
        if (prediction == null)
            super.lerpMotion(x, y, z);
    }

    private void measureClientVelocity()
    {
        Vec3 now = position();
        Vec3 moved = clientLastPosition == null ? Vec3.ZERO : now.subtract(clientLastPosition);
        clientLastPosition = now;
        // Anything further was a teleport.
        if (moved.lengthSqr() < 4096D)
            clientMeasuredVelocity = clientMeasuredVelocity.lerp(moved, 0.15D);
    }

    /**
     * Movement packets cut the velocity off in every direction, so whoever does not predict the flight, such as the pilot of an
     * aircraft that its autopilot flies, only knows from its movement how fast it is.
     *
     * @return the velocity to show, in blocks per tick
     */
    public Vec3 getDisplayedVelocity()
    {
        Vec3 motion = getDeltaMovement();
        boolean cut = level().isClientSide && prediction == null && Math.max(Math.abs(motion.x), Math.max(Math.abs(motion.y), Math.abs(motion.z))) >= PACKET_SPEED_LIMIT;
        return cut ? clientMeasuredVelocity : motion;
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
        {
            initializeClientTransform();
            prevYaw = clientVisualYaw;
            prevPitch = clientVisualPitch;
            prevRoll = clientVisualRoll;
            prevTurretYaw = clientVisualTurretYaw;
            prevTurretPitch = clientVisualTurretPitch;
            if (prediction == null && !isFollowingHook())
                tickClientTransformInterpolation();
            tickClientTurretInterpolation();
        }
        else
        {
            prevYaw = getYaw();
            prevPitch = getPitch();
            prevRoll = getRoll();
            prevTurretYaw = getTurretYaw();
            prevTurretPitch = getTurretPitch();
            ClassMounts.tick(this);
            if (isRemoved())
                return;
        }

        DriveableType type = getConfigType();
        if (type == null || driveableData == null)
        {
            if (!level().isClientSide)
                discard();
            return;
        }

        axes.setAngles(getYaw(), getPitch(), getRoll());
        if (markerTicks > 0)
        {
            --markerTicks;
            isShowedPosition = markerTicks > 0;
        }

        if (level().isClientSide)
        {
            noteShellShots();
            tickEngineSounds();
            if (prediction != null && tickPredictedMovement(prediction))
                tickPredictedClientDriveable();
            else
                tickClientDriveable();
            measureClientVelocity();
            if (collisionHelper != null)
                collisionHelper.tick(this);
            DriveableSearch.register(this);
            if (clientWreckAge >= 0)
                ++clientWreckAge;
            ClientHooks.RENDER.tickDriveableDamageEffects(this);
            if (clientWreckAge < 0)
                emitConfiguredParticles();
            return;
        }

        if (++proxyCheckTicker >= CHILD_REPAIR_INTERVAL || tickCount <= 1)
        {
            proxyCheckTicker = 0;
            ensureProxyEntities();
        }

        updatePartState();
        if (destroyed || isRemoved())
        {
            if (wreckTicks >= 0 && !isRemoved())
                tickWreck();
            return;
        }

        if (riderRecallTicks > 0 && --riderRecallTicks % SeatRiders.RECALL_INTERVAL == 0)
            SeatRiders.recall(this, seats);

        weaponHeat.tick(type.getOverheatLimit(), type.getCoolingBonus());
        publishWeaponHeat();
        if (deflector != null)
        {
            deflector.tick();
            if (tickCount % DEFLECTOR_SYNC_INTERVAL == 0)
                publishDeflector();
        }
        expireInput();

        int previousPrimaryShootDelay = ShotCooldown.displayTicks(primaryShootDelay);
        setPrimaryShootDelay(ShotCooldown.tick(primaryShootDelay));
        setSecondaryShootDelay(ShotCooldown.tick(secondaryShootDelay));
        gunCadences[0].tick();
        gunCadences[1].tick();
        bankReloadTicks[0] = Math.max(0F, bankReloadTicks[0] - 1F);
        bankReloadTicks[1] = Math.max(0F, bankReloadTicks[1] - 1F);
        publishBankState();
        tickTimedWeaponSounds(previousPrimaryShootDelay);
        applyPlacementEffects();
        if (flareDelay > 0)
            --flareDelay;
        updateFlares();
        tickRepairs();
        refuelFromInventory();
        FieldSupply.tick(this);
        updateRiderVisibility();
        updateEngineState();
        updateLockOnTargeting();
        RadarSweep.tick(this);
        absorbExternalImpulses();
        if (isHeld() || hullContacts.isWaitingForDeck())
            setDeltaMovement(Vec3.ZERO);
        else if (!carry.tick(this))
            tickDriveable();
        if (isCarried() != carry.isActive())
            setFlag(FLAG_CARRIED, carry.isActive());
        if (isRidingHull() != hullContacts.isOnMovingDeck())
            setFlag(FLAG_RIDING_HULL, hullContacts.isOnMovingDeck());
        if (ticksRepairing > 0)
            setThrottle(0F);
        finishSinking();
        if (isRemoved())
            return;
        if (collisionHelper != null)
            collisionHelper.tick(this);
        DriveableSearch.register(this);
        externalImpulses.settle(getDeltaMovement());
        if (configType.isEvilGolem())
            evilCommand.tick(this);
        tickWeapons();
        tickArtilleryRange();
        tickTroopHold();
        updateCurrentAmmoNames();
        tickWeaponAnimations();
        previousInputMask = getInputMask();
        for (Seat seat : seats)
        {
            if (seat != null)
                seat.finishInputTick();
        }
        updateProxyPositions();
        syncChangedPartState();
        syncRenderInventoryState();
        updateLifetime();
        sendPredictionReport();
    }

    /**
     * Subclass physics tick. It also runs on the driver's client to predict the
     * driveable's movement, so anything beyond moving it, such as damage, fuel, sounds,
     * messages or effects on other entities, must be limited to the server.
     */
    protected abstract void tickDriveable();

    /** Called on the server each time the driver's main gun fires a shell. */
    protected void onShellFired()
    {
        // Only aircraft feel their cannon's recoil in their speed; a hull's rock is drawn by its clients.
    }

    private void noteShellShots()
    {
        int shots = entityData.get(DATA_SHELL_SHOTS);
        if (shots != seenShellShots)
        {
            if (shots > seenShellShots && tickCount > 1)
                lastShellShotTick = tickCount;
            seenShellShots = shots;
        }
    }

    /**
     * @return how far the hull tips away from its main gun after a shot, in degrees, as Labjac {@code primaryRecoilStrength}
     *         rocks it; 0 for a ship, a diving boat or a vehicle without it. Client side.
     */
    public float getHullRecoilDegrees(float partialTick)
    {
        if (configType == null || configType.getPrimaryRecoilStrength() <= 0F || configType.isShip() || lastShellShotTick == Integer.MIN_VALUE)
            return 0F;
        return VehicleRecoil.hullRockDegrees(configType.getPrimaryRecoilStrength(), tickCount - lastShellShotTick + partialTick);
    }

    /** The range an artillery calculator shows the driver for the gun's elevation, worked out on the server, which knows the shell. */
    private void tickArtilleryRange()
    {
        if (!configType.isArtilleryCalculator() || tickCount % ARTILLERY_RANGE_INTERVAL != 0)
            return;
        float range = Float.NaN;
        if (getControllingEntity() != null)
        {
            boolean secondary = configType.weaponType(true) == EnumWeaponType.SHELL && configType.weaponType(false) != EnumWeaponType.SHELL;
            WeaponBallistics ballistics = getDriverWeaponBallistics(secondary);
            Vec3 direction = getDriverWeaponDirection(secondary);
            if (ballistics != null && direction != null && direction.lengthSqr() > 1.0E-6D)
            {
                float elevation = (float) Math.toDegrees(Math.asin(Mth.clamp(direction.normalize().y, -1D, 1D)));
                range = (float) FireControlSolution.groundRange(elevation, ballistics);
            }
        }
        entityData.set(DATA_ARTILLERY_RANGE, range);
    }

    /** @return how far the driver's gun throws its shell at its present elevation, in blocks, or NaN when unknown */
    public float getArtilleryRange()
    {
        return entityData.get(DATA_ARTILLERY_RANGE);
    }

    /** One soldier gets out of the troop hold of a burning vehicle, as in the Labjac fork. Server side. */
    protected void letTroopEscape()
    {
        troopHold.escapeOne(this, ownerId);
    }

    private void tickTroopHold()
    {
        if (configType == null || configType.getTroopCapacity() <= 0)
            return;
        troopHold.tick(this);
        entityData.set(DATA_TROOPS_ABOARD, TroopHold.aboard(this));
    }

    /** Lightweight visual state update; world simulation remains server-owned. */
    protected void tickClientDriveable()
    {}

    /**
     * Visual update that replaces {@link #tickClientDriveable()} while the local driver
     * predicts, after {@link #tickDriveable()} has already advanced the controls.
     */
    protected void tickPredictedClientDriveable()
    {}

    /** Whether this is the client of the driver, which moves the driveable itself. */
    protected final boolean isPredictingMovement()
    {
        return prediction != null;
    }

    /** Whether another vehicle draws it along, which then moves it on both sides, and its weapons are stowed. */
    protected boolean isFollowingHook()
    {
        return false;
    }

    /** Whether the other one is coupled to it, so that the two do not push each other. */
    // Base implementation of a hook; the ground vehicle override uses the parameter.
    @SuppressWarnings("java:S1172")
    protected boolean isHitchedTo(@NotNull Entity other)
    {
        return false;
    }

    /** Whether this wheel rests on the ground where the terrain allows it. */
    // Base implementation of a hook; the ground vehicle override uses the parameter.
    @SuppressWarnings("java:S1172")
    protected boolean isWheelDown(int index)
    {
        return true;
    }

    /** Whether a moving ship it stands on carries it along. */
    public boolean isRidingHull()
    {
        return getFlag(FLAG_RIDING_HULL);
    }

    /** Whether it is lashed to a deck, which then moves it. */
    public boolean isTiedDown()
    {
        return getFlag(FLAG_TIED_DOWN);
    }

    /** Whether this side moves it: the server, and the driver's client while it predicts. */
    public boolean movesHere()
    {
        return !level().isClientSide || isPredictingMovement();
    }

    /** Whether repulsors hold it up, as they do a starship. */
    public boolean isHoverShip()
    {
        return ShipWreck.isShip(configType);
    }

    /** Whether collision meshes shape its hull. */
    public boolean hasShapedHull()
    {
        return collisionHelper != null && collisionHelper.isShaped();
    }

    /** Takes it along with the ship it stands on, by how far the deck moved and turned below it. */
    public void rideHull(@NotNull Vec3 step, float turn)
    {
        DriveableCollisionWorld.moveIgnoringHulls(this, step.x, step.y, step.z);
        if (Math.abs(turn) > 1.0E-3F)
            setOrientation(getYaw() + turn, getPitch(), getRoll());
        if (!level().isClientSide)
            updateProxyPositions();
    }

    /** Puts right what depends on the position after something else than its own tick moved it. Server side. */
    void settleAfterPull()
    {
        externalImpulses.settle(getDeltaMovement());
        updateProxyPositions();
    }

    /** Whether the driver's client may predict this driveable's movement. */
    public boolean supportsClientPrediction()
    {
        return false;
    }

    /**
     * Hands the local driver's input for the next tick to the movement prediction,
     * starting one if needed. Client only.
     */
    public void submitPredictedInput(@NotNull DriveablePrediction.Frame frame)
    {
        if (!level().isClientSide || !supportsClientPrediction() || isWreck() || isCarried() || isHeld() || isRidingHull())
            return;
        if (prediction == null)
            startPrediction();
        prediction.submit(frame);
    }

    /** Corrects the local driver's prediction with a server report. Client only. */
    public void acceptPredictionReport(int serverStep, int acknowledgedStep, @NotNull DriveablePrediction.State server)
    {
        if (prediction == null)
            return;
        DriveablePrediction.Reconciliation result = prediction.reconcile(serverStep, acknowledgedStep, server);
        switch (result.outcome())
        {
            case CORRECTED -> {
                setDeltaMovement(getDeltaMovement().add(result.vx(), result.vy(), result.vz()));
                setThrottle(getThrottle() + result.throttle());
            }
            case RESYNC -> {
                DriveablePrediction.State state = Objects.requireNonNull(result.resyncTo());
                setPos(state.x(), state.y(), state.z());
                setDeltaMovement(state.vx(), state.vy(), state.vz());
                setOrientation(state.yaw(), state.pitch(), state.roll());
                setThrottle(state.throttle());
            }
            default -> {
                // UNMATCHED and AGREED leave the prediction running as it is.
            }
        }
    }

    private void startPrediction()
    {
        initializeClientTransform();
        prediction = new DriveablePrediction();
        predictedThrottle = entityData.get(DATA_THROTTLE);
        // Start from the latest server transform, not from an interpolation still catching up with it.
        setPos(clientTargetX, clientTargetY, clientTargetZ);
        clientTransformLerpSteps = 0;
        setOrientation(clientTargetYaw, clientTargetPitch, clientTargetRoll);
        onPredictionStarted();
    }

    /** Takes over what the server synched of the state that the predicted movement steps on its own. */
    protected void onPredictionStarted()
    {}

    private void endPrediction()
    {
        prediction = null;
        // Interpolate back onto the server's state, which lerpTo kept as the target.
        clientTargetYaw = getSyncedYaw();
        clientTargetPitch = getSyncedPitch();
        clientTargetRoll = getSyncedRoll();
        clientTransformLerpSteps = 3;
    }

    /**
     * Simulates the local driver's next input step with the same movement code the
     * server runs. False once the driver has stopped sending input.
     */
    private boolean tickPredictedMovement(@NotNull DriveablePrediction active)
    {
        DriveablePrediction.Frame frame = isHeld() ? null : active.nextFrame();
        if (frame == null)
        {
            endPrediction();
            return false;
        }
        DriveablePrediction.Blend blend = active.drainBlend();
        if (blend != DriveablePrediction.Blend.NONE)
        {
            setPos(getX() + blend.x(), getY() + blend.y(), getZ() + blend.z());
            setOrientation(getYaw() + blend.yaw(), getPitch() + blend.pitch(), getRoll() + blend.roll());
        }
        predictRisingInputs(active.risingInputs());
        tickDriveable();
        active.record(frame.sequence(), predictionState());
        return true;
    }

    /** Does on the driver's own screen what the server does at once with the controls that move the driveable. */
    protected void predictRisingInputs(int rising)
    {
        if (DriveableInput.isDown(rising, DriveableInput.TRIM))
            setOrientation(getYaw(), 0F, 0F);
    }

    private DriveablePrediction.State predictionState()
    {
        Vec3 velocity = getDeltaMovement();
        return new DriveablePrediction.State(getX(), getY(), getZ(), velocity.x, velocity.y, velocity.z, getYaw(), getPitch(), getRoll(), getThrottle());
    }

    @Nullable
    private DriveablePrediction.Frame predictedFrame()
    {
        return prediction == null ? null : prediction.currentFrame();
    }

    /** Tells a predicting driver where the server has the driveable after this tick. */
    private void sendPredictionReport()
    {
        if (isRemoved() || !supportsClientPrediction() || isCarried() || isHeld() || isRidingHull())
            return;
        Seat driver = getDriverSeat();
        if (driver == null || !driver.isInputPredicted() || !(driver.getRiddenByEntity() instanceof ServerPlayer player))
            return;
        OptionalInt acknowledged = driver.getAcknowledgedInputSequence();
        if (acknowledged.isPresent())
            PacketHandler.sendTo(new PacketDriveablePrediction(this, tickCount, acknowledged.getAsInt(), predictionState()), player);
    }

    private void initializeClientTransform()
    {
        if (clientTransformInitialized || !level().isClientSide)
            return;
        clientTransformInitialized = true;
        clientTargetX = getX();
        clientTargetY = getY();
        clientTargetZ = getZ();
        clientVisualYaw = clientTargetYaw = getSyncedYaw();
        clientVisualPitch = clientTargetPitch = getSyncedPitch();
        clientVisualRoll = clientTargetRoll = getSyncedRoll();
        clientVisualTurretYaw = clientTargetTurretYaw = getSyncedTurretYaw();
        clientVisualTurretPitch = clientTargetTurretPitch = getSyncedTurretPitch();
        setYRot(getEntityFacingYaw(clientVisualYaw));
        setXRot(getEntityFacingPitch(clientVisualPitch));
    }

    private void tickClientTransformInterpolation()
    {
        if (clientTransformLerpSteps <= 0)
            return;

        double divisor = clientTransformLerpSteps;
        setPos(getX() + (clientTargetX - getX()) / divisor, getY() + (clientTargetY - getY()) / divisor, getZ() + (clientTargetZ - getZ()) / divisor);
        clientVisualYaw = Mth.wrapDegrees(clientVisualYaw + Mth.wrapDegrees(clientTargetYaw - clientVisualYaw) / (float) divisor);
        clientVisualPitch += (clientTargetPitch - clientVisualPitch) / (float) divisor;
        clientVisualRoll = Mth.wrapDegrees(clientVisualRoll + Mth.wrapDegrees(clientTargetRoll - clientVisualRoll) / (float) divisor);
        --clientTransformLerpSteps;

        setYRot(getEntityFacingYaw(clientVisualYaw));
        setXRot(getEntityFacingPitch(clientVisualPitch));
        axes.setAngles(clientVisualYaw, clientVisualPitch, clientVisualRoll);
    }

    private void tickClientTurretInterpolation()
    {
        if (clientTurretLerpSteps <= 0)
            return;
        float divisor = clientTurretLerpSteps;
        clientVisualTurretYaw = Mth.wrapDegrees(clientVisualTurretYaw + Mth.wrapDegrees(clientTargetTurretYaw - clientVisualTurretYaw) / divisor);
        clientVisualTurretPitch += (clientTargetTurretPitch - clientVisualTurretPitch) / divisor;
        --clientTurretLerpSteps;
    }

    private void tickTimedWeaponSounds(int previousPrimaryShootDelay)
    {
        int ticksLeft = ShotCooldown.displayTicks(primaryShootDelay);
        // ShootReloadSound is the main gun's shell being worked into the breech. A
        // primary bank of mounted guns reloads with the gun's own sound instead.
        if (configType == null || isGunBank(false) || configType.getReloadSoundTick() == DriveableType.RELOAD_SOUND_TICK_UNSET || previousPrimaryShootDelay <= ticksLeft
            || ticksLeft != configType.getReloadSoundTick() || StringUtils.isBlank(configType.getShootReloadSound()))
            return;
        PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().reloadSoundRange(), configType.getShootReloadSound(), false);
    }

    private void applyPlacementEffects()
    {
        if (!placementEffectsPending || configType == null)
            return;
        placementEffectsPending = false;
        holdBank(false, Math.max(0, configType.getPlaceTimePrimary()));
        holdBank(true, Math.max(0, configType.getPlaceTimeSecondary()));

        String primarySound = configType.getPlaceSoundPrimary();
        String secondarySound = configType.getPlaceSoundSecondary();
        // Placement readies the weapon banks, so it carries as far as their reload does.
        if (StringUtils.isNotBlank(primarySound))
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().reloadSoundRange(), primarySound, false);
        if (StringUtils.isNotBlank(secondarySound) && !secondarySound.equals(primarySound))
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().reloadSoundRange(), secondarySound, false);
    }

    /** Cuts the power of engine and weapons for this many ticks, or longer if it was cut for longer already. Server side. */
    public void disableEngine(int ticks)
    {
        disabledTicks = Math.max(disabledTicks, ticks);
    }

    /** Moves the driveable in place of its own engine and wheels while it is active. Server side. */
    public DriveableCarry getCarry()
    {
        return carry;
    }

    /** Whether something else moves the driveable, on either side */
    public boolean isCarried()
    {
        return getFlag(FLAG_CARRIED);
    }

    /** @return the height above sea level, or above where the dimension counts it from, as the HUD shows it and the flight ceiling counts it */
    public double getAltitude()
    {
        double zero = DimensionPhysics.of(level()).zeroHeight();
        return getY() - (Double.isNaN(zero) ? level().getSeaLevel() : zero);
    }

    /** Whether an addon holds the driveable where it is, on either side */
    public boolean isHeld()
    {
        return getFlag(FLAG_HELD);
    }

    /** Holds the driveable where it is, or lets it go without any speed. Server side. */
    public void setHeld(boolean held)
    {
        if (held == isHeld())
            return;
        setDeltaMovement(Vec3.ZERO);
        setInputMask(0);
        previousInputMask = 0;
        setFlightControls(0F, 0F, isMouseControlEnabled());
        setFlag(FLAG_HELD, held);
    }

    public DriveableMotion getMotion()
    {
        return new DriveableMotion(getDeltaMovement(), getYaw(), getPitch(), getRoll(), getThrottle(), false);
    }

    /** Server side */
    public void setMotion(DriveableMotion motion)
    {
        setOrientation(motion.yaw(), motion.pitch(), motion.roll());
        setThrottle(motion.throttle());
        setDeltaMovement(motion.velocity());
        // It is to have this velocity, and is not pushed: its mass must not take most of it away.
        externalImpulses.settle(motion.velocity());
        hasImpulse = true;
    }

    /** @return whether a discharge has cut the power, on either side */
    public boolean isEngineDisabled()
    {
        return getFlag(FLAG_DISABLED);
    }

    private void tickDisabled()
    {
        if (level().isClientSide)
            return;
        if (disabledTicks > 0)
            disabledTicks--;
        if (isEngineDisabled() != disabledTicks > 0)
            setFlag(FLAG_DISABLED, disabledTicks > 0);
    }

    /**
     * Whether something is currently commanding this driveable, so its engine may run and
     * its controls may be acted on. Normally that means an occupied driver seat; autonomous
     * driveables override this to command themselves.
     */
    protected boolean isUnderCommand()
    {
        return getControllingEntity() != null;
    }

    protected void updateEngineState()
    {
        tickDisabled();
        if (configType == null)
            return;
        boolean occupied = isUnderCommand();
        // A driver moving to a passenger seat keeps the engine running; it is only cut
        // once the driveable is left entirely.
        // Movie prop mode of the Teams rules: every driveable runs as if it had a driver, at full throttle.
        boolean movieProp = !level().isClientSide && FlansMod.teamsManager.isMovieProp();
        boolean ridden = occupied || hasRider() || movieProp;
        if (occupied && !driverWasPresent || movieProp)
            engineRequested = true;
        else if (!ridden && wasRidden)
        {
            engineRequested = false;
            engineStarting = false;
            engineStartTicks = 0;
            setThrottle(0F);
        }
        driverWasPresent = occupied;
        wasRidden = ridden;

        boolean flooded = isUnderWater() && !configType.isWorksUnderWater();
        // Pacifism, the other Labjac rule, holds every driveable where it stands.
        boolean disabled = isEngineDisabled();
        if (flooded || disabled || !level().isClientSide && (FlansMod.teamsManager.isPacifism() || FlansMod.teamsManager.getRoundRuleRuntime().blocksCombat(this)))
            setThrottle(0F);
        else if (movieProp)
            setThrottle(1F);
        boolean canStart = ridden && !flooded && !disabled && hasFuelForEngine();
        if (!engineRequested || !canStart)
        {
            setFlag(FLAG_ENGINE, false);
            engineStarting = false;
            engineStartTicks = 0;
            return;
        }

        if (isEngineActive())
            return;
        if (!engineStarting)
        {
            engineStarting = true;
            engineStartTicks = Math.max(0, configType.getEngineStartTime());
        }
        if (engineStartTicks > 0)
            --engineStartTicks;
        if (engineStartTicks <= 0)
        {
            engineStarting = false;
            setFlag(FLAG_ENGINE, true);
        }
    }

    protected void tickWeapons()
    {
        if (configType == null || driveableData == null || level().isClientSide)
            return;

        handleInventoryReloadState();
        trackWeaponSlotLoadOrder();
        tickOrdnanceLoading(false);
        tickOrdnanceLoading(true);
        boolean primaryDown = DriveableInput.isDown(getInputMask(), DriveableInput.PRIMARY_FIRE);
        boolean secondaryDown = DriveableInput.isDown(getInputMask(), DriveableInput.SECONDARY_FIRE);
        primaryHeldTicks = primaryDown ? primaryHeldTicks + 1 : 0;
        secondaryHeldTicks = secondaryDown ? secondaryHeldTicks + 1 : 0;

        EnumFireMode primaryMode = configType.getModePrimary();
        EnumFireMode secondaryMode = configType.getModeSecondary();
        boolean primaryRising = primaryDown && !DriveableInput.isDown(previousInputMask, DriveableInput.PRIMARY_FIRE);
        boolean secondaryRising = secondaryDown && !DriveableInput.isDown(previousInputMask, DriveableInput.SECONDARY_FIRE);
        if (primaryMode == EnumFireMode.BURST && primaryRising)
            primaryBurstRemaining = 3;
        if (secondaryMode == EnumFireMode.BURST && secondaryRising)
            secondaryBurstRemaining = 3;

        tickLaunch(false);
        tickLaunch(true);

        // Each bank keeps firing for as long as its cooldown is spent, so a bank
        // whose delay is shorter than a tick gets all of its shots away in this
        // one. A semi-automatic bank stops after a single shot regardless: its
        // trigger only rises once, however much cooldown is left over.
        while (ShotCooldown.isReady(primaryShootDelay) && shouldFire(primaryMode, primaryDown, primaryRising, primaryHeldTicks, primaryBurstRemaining))
        {
            if (!pullTrigger(false) || primaryMode == EnumFireMode.SEMIAUTO)
                break;
        }
        while (ShotCooldown.isReady(secondaryShootDelay) && shouldFire(secondaryMode, secondaryDown, secondaryRising, secondaryHeldTicks, secondaryBurstRemaining))
        {
            if (!pullTrigger(true) || secondaryMode == EnumFireMode.SEMIAUTO)
                break;
        }

        tickPassengerGuns();
        recordGunBankAmmo();
    }

    /**
     * Fires a bank whose trigger is down, or begins its launch when it has a {@code LaunchDelay}.
     *
     * @return whether a round left, so that a fast bank may fire another this tick
     */
    private boolean pullTrigger(boolean secondary)
    {
        int launchDelay = initializedType().launchDelay(secondary);
        if (launchDelay <= 0)
            return shootBank(secondary);
        LaunchCountdown launch = launches[secondary ? 1 : 0];
        if (!launch.isRunning() && mayFireBank(secondary) && hasLoadedShootPoint(secondary))
        {
            // The whole launch is one recording, so it starts with the trigger rather than with the round.
            playShotSound(secondary, bankEffectPosition(secondary, List.of()));
            launch.begin(launchDelay);
        }
        return false;
    }

    /** Lets the round of a delayed launch go once its wait is over. */
    private void tickLaunch(boolean secondary)
    {
        int bank = secondary ? 1 : 0;
        if (!launches[bank].tick() || !ShotCooldown.isReady(secondary ? secondaryShootDelay : primaryShootDelay))
            return;
        launchSoundPlayed[bank] = true;
        shootBank(secondary);
        launchSoundPlayed[bank] = false;
    }

    /** Fires a bank once, charging its cooldown and burst. */
    private boolean shootBank(boolean secondary)
    {
        // Charge the shot delay against the cooldown as it stood before the shot:
        // a round that emptied the magazine has already raised the cooldown to
        // the reload, and adding the delay on top of that would double the wait
        // or undo a single-round bank's shorter reload.
        int bank = secondary ? 1 : 0;
        float before = secondary ? secondaryShootDelay : primaryShootDelay;
        bankReloadBegan[bank] = false;
        if (!fireWeaponBank(secondary))
            return false;
        if (!bankReloadBegan[bank])
        {
            float charged = initializedType().firesIndependently(secondary) ? gunCadences[bank].untilNext()
                : ShotCooldown.charge(before, getConfiguredShootDelay(secondary));
            if (secondary)
                setSecondaryShootDelay(Math.max(secondaryShootDelay, charged));
            else
                setPrimaryShootDelay(Math.max(primaryShootDelay, charged));
        }
        if (secondary)
            secondaryBurstRemaining = Math.max(0, secondaryBurstRemaining - 1);
        else
            primaryBurstRemaining = Math.max(0, primaryBurstRemaining - 1);
        return true;
    }

    protected float getConfiguredShootDelay(boolean secondary)
    {
        return authoredShootDelay(secondary) * crewReloadFactor();
    }

    private float authoredShootDelay(boolean secondary)
    {
        float shared = configType == null ? -1F : configType.shootDelay(secondary);
        if (shared >= 0F)
            return shared;
        if (configType instanceof PlaneType plane)
            return secondary ? plane.getPlaneBombDelay() : plane.getPlaneShootDelay();
        if (configType instanceof VehicleType vehicle)
            return secondary ? vehicle.getVehicleShellDelay() : vehicle.getVehicleShootDelay();
        return 1F;
    }

    /** The driveable an entity rides: the entity itself, the driveable its seat belongs to, or the one carrying the entity. */
    @Nullable
    public static Driveable ofRiddenEntity(@Nullable Entity vehicle)
    {
        if (vehicle instanceof Driveable driveable)
            return driveable;
        if (vehicle instanceof Seat seat)
            return seat.getDriveable();
        return vehicle != null && vehicle.getVehicle() instanceof Driveable parent ? parent : null;
    }

    private static boolean shouldFire(EnumFireMode mode, boolean held, boolean rising, int heldTicks, int burstRemaining)
    {
        return switch (mode)
        {
            case SEMIAUTO -> rising;
            case BURST -> burstRemaining > 0;
            case MINIGUN -> held && heldTicks >= 10;
            case FULLAUTO -> held;
        };
    }

    /** @return whether the gun of a seat cannot fire where the driveable is now, such as a deck gun under water */
    @SuppressWarnings("java:S1172") // Vehicle decides by the seat
    public boolean isSeatGunLocked(int seatIndex)
    {
        return false;
    }

    protected boolean canFireWeaponBank(boolean secondary)
    {
        if (isFollowingHook() || isEngineDisabled() || configType != null && weaponHeat.locked(configType.getOverheatLimit()) || ticksRepairing > 0 || !epicShipWeaponsAllowed())
            return false;
        if (configType == null || !configType.isWorksUnderWater() && isUnderWater())
            return false;
        return !configType.isIt1() || configType.weaponType(secondary) != EnumWeaponType.MISSILE || isCanFireIT1();
    }

    protected void tickWeaponAnimations()
    {
        tickRecoilAnimation();
        if (configType != null && configType.isIt1())
            tickIT1Reload();
    }

    private void beginRecoil()
    {
        if (configType == null || configType.getRecoilTime() <= 0F)
            return;
        recoilDuration = Math.max(1, Mth.ceil(configType.getRecoilTime()));
        recoilTicksRemaining = recoilDuration;
        entityData.set(DATA_RECOIL_PROGRESS, 0F);
    }

    private void tickRecoilAnimation()
    {
        if (recoilTicksRemaining > 0 && recoilDuration > 0)
        {
            int elapsed = recoilDuration - recoilTicksRemaining + 1;
            entityData.set(DATA_RECOIL_PROGRESS, Mth.clamp((float) elapsed / recoilDuration, 0F, 1F));
            --recoilTicksRemaining;
        }
        else if (getRecoilProgress() != 0F)
        {
            recoilTicksRemaining = 0;
            recoilDuration = 0;
            entityData.set(DATA_RECOIL_PROGRESS, 0F);
        }
    }

    private void beginIT1Reload()
    {
        it1Stage = 1;
        it1ReloadDelay = 0;
        setFlag(FLAG_IT1_CAN_FIRE, false);
        setFlag(FLAG_IT1_RELOADING, false);
    }

    private void tickIT1Reload()
    {
        if (driveableData == null)
            return;

        float door = getIT1DoorAngle();
        float arm = getIT1ArmAngle();
        float rail = getIT1RailAngle();
        if (it1ReloadDelay > 0)
        {
            --it1ReloadDelay;
            setFlag(FLAG_IT1_RELOADING, true);
            setIT1Angles(door, arm, rail, false);
            return;
        }

        switch (Mth.clamp(it1Stage, 1, 8))
        {
            case 1 -> {
                door = Mth.approach(door, 0F, 5F);
                arm = Mth.approach(arm, 0F, 3F);
                rail = Mth.approach(rail, -10F, 5F);
                if (rail == -10F)
                    it1Stage = 2;
            }
            case 2 -> {
                door = Mth.approach(door, -90F, 5F);
                arm = Mth.approach(arm, 0F, 3F);
                rail = Mth.approach(rail, -10F, 1F);
                if (door == -90F)
                    it1Stage = 3;
            }
            case 3 -> {
                door = Mth.approach(door, -90F, 5F);
                arm = Mth.approach(arm, 179F, 3F);
                rail = Mth.approach(rail, -10F, 1F);
                if (arm == 179F)
                    it1Stage = 4;
            }
            case 4 -> {
                door = Mth.approach(door, 0F, 10F);
                arm = Mth.approach(arm, 180F, 3F);
                rail = Mth.approach(rail, -10F, 1F);
                if (door == 0F && hasLoadedIT1Missile())
                {
                    it1Stage = 5;
                    it1ReloadDelay = 60;
                    door = Mth.approach(door, -90F, 10F);
                    setFlag(FLAG_IT1_RELOADING, true);
                }
            }
            case 5 -> {
                door = Mth.approach(door, -90F, 10F);
                arm = Mth.approach(arm, 180F, 3F);
                rail = Mth.approach(rail, -10F, 1F);
                setFlag(FLAG_IT1_RELOADING, true);
                if (door == -90F)
                    it1Stage = 6;
            }
            case 6 -> {
                door = Mth.approach(door, -90F, 5F);
                arm = Mth.approach(arm, 0F, 3F);
                rail = Mth.approach(rail, -10F, 1F);
                if (arm == 0F)
                    it1Stage = 7;
            }
            case 7 -> {
                door = Mth.approach(door, 0F, 10F);
                arm = Mth.approach(arm, 0F, 3F);
                rail = Mth.approach(rail, 0F, 1F);
                if (rail == 0F && door == 0F)
                {
                    it1Stage = 8;
                    setFlag(FLAG_IT1_CAN_FIRE, true);
                    setFlag(FLAG_IT1_RELOADING, false);
                }
            }
            case 8 -> {
                Seat driver = getSeat(0);
                SeatInfo info = initializedType().getSeat(0);
                float speed = info == null ? 2F : Math.max(0.1F, Math.abs(info.getAimingSpeed().y));
                rail = Mth.approach(rail, driver == null ? -getTurretPitch() : -driver.getAimPitch(), speed);
                if (!hasLoadedIT1Missile())
                    beginIT1Reload();
            }
            default -> {
                // No-op
            }
        }
        setIT1Angles(door, arm, rail, false);
    }

    private boolean hasLoadedIT1Missile()
    {
        DriveableData data = initializedData();
        for (int slot = 0; slot < data.getNumMissileSlots(); slot++)
        {
            if (validAmmo(data.getMissile(slot), EnumWeaponType.MISSILE))
                return true;
        }
        DriveableType type = initializedType();
        return type.weaponType(false) == EnumWeaponType.MISSILE && !issuedOrdnance(false).isEmpty() || type.weaponType(true) == EnumWeaponType.MISSILE && !issuedOrdnance(true).isEmpty();
    }

    private void setIT1Angles(float door, float arm, float rail, boolean snapPrevious)
    {
        float safeDoor = Float.isFinite(door) ? door : 0F;
        float safeArm = Float.isFinite(arm) ? arm : 0F;
        float safeRail = Float.isFinite(rail) ? rail : 0F;
        entityData.set(DATA_PREV_IT1_DOOR_ANGLE, snapPrevious ? safeDoor : getIT1DoorAngle());
        entityData.set(DATA_PREV_IT1_ARM_ANGLE, snapPrevious ? safeArm : getIT1ArmAngle());
        entityData.set(DATA_PREV_IT1_RAIL_ANGLE, snapPrevious ? safeRail : getIT1RailAngle());
        entityData.set(DATA_IT1_DOOR_ANGLE, safeDoor);
        entityData.set(DATA_IT1_ARM_ANGLE, safeArm);
        entityData.set(DATA_IT1_RAIL_ANGLE, safeRail);
    }

    @Override
    public boolean isUnderWater()
    {
        if (configType == null)
            return isInWater();
        if (underWaterCheckTick == tickCount)
            return underWaterCached;

        // Legacy MaxDepth tests the driveable box shifted upwards. Sampling
        // fluid states directly preserves that behavior without allocating a
        // stream or forcing unloaded chunks to load.
        AABB probe = getBoundingBox().move(0D, Mth.clamp(configType.getMaxDepth(), 0, 64), 0D);
        boolean liquid = containsLoadedFluid(probe);
        underWaterCheckTick = tickCount;
        underWaterCached = liquid;
        return liquid;
    }

    /** Whether any loaded block inside the box holds a fluid. */
    private boolean containsLoadedFluid(@NotNull AABB box)
    {
        int minX = Mth.floor(box.minX);
        int minY = Mth.floor(box.minY);
        int minZ = Mth.floor(box.minZ);
        int maxX = Mth.floor(box.maxX - 1.0E-7D);
        int maxY = Mth.floor(box.maxY - 1.0E-7D);
        int maxZ = Mth.floor(box.maxZ - 1.0E-7D);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int blockY = minY; blockY <= maxY; blockY++)
        {
            for (int blockX = minX; blockX <= maxX; blockX++)
            {
                for (int blockZ = minZ; blockZ <= maxZ; blockZ++)
                {
                    cursor.set(blockX, blockY, blockZ);
                    if (level().isLoaded(cursor) && !level().getFluidState(cursor).isEmpty())
                        return true;
                }
            }
        }
        return false;
    }

    /** Compatibility flag used by carrier / vehicle-seat integrations. */
    public boolean canMountEntity()
    {
        return configType != null && configType.isCanMountEntity();
    }

    /** Uses the same shaped hull as carrying and dismounting; nearby aircraft alone do not qualify for servicing. */
    public boolean supportsCarrierService(Entity aircraft)
    {
        return canMountEntity() && !destroyed && collisionHelper != null && collisionHelper.supports(aircraft);
    }

    protected void handleInventoryReloadState()
    {
        DriveableData data = initializedData();
        if (!data.isInventoryChanged())
            return;
        int fingerprint = computeWeaponInventoryFingerprint();
        boolean ammunitionChanged = !weaponInventoryFingerprintInitialized || fingerprint != weaponInventoryFingerprint;
        weaponInventoryFingerprint = fingerprint;
        weaponInventoryFingerprintInitialized = true;
        data.setInventoryChanged(false);
        if (!ammunitionChanged)
            return;
        // Restocking a bank that feeds mounted guns holds the crew up for a
        // reload, the slowest round now aboard setting how long. A bank firing the
        // vehicle's own ordnance is left alone here: chambering a round is what
        // costs it a reload, and loadOrdnance charges and announces that itself.
        // Only a bank whose own ammunition changed reloads, so loading shells or a
        // passenger's belt does not stop the coaxial gun.
        if (gunBankAmmoTracked)
        {
            noteGunBankRestock(false);
            noteGunBankRestock(true);
        }
    }

    private void noteGunBankRestock(boolean secondary)
    {
        if (!isGunBank(secondary))
            return;
        int index = secondary ? 1 : 0;
        AmmoSelection selection = gunBankSelection(secondary);
        if (selection == null)
            return;
        ItemStack ammo = selection.stack();
        if (ammo.getItem() == gunBankAmmoItem[index] && ShootableItem.getTotalRounds(ammo) <= gunBankAmmoRounds[index])
            return;
        beginBankReload(secondary, initializedType().reloadTime(secondary, magazineSize(ammo, initializedType().reloadRounds(secondary))) * loadedReloadTimeMultiplier());
        GunType gunType = selection.gunType();
        String sound = gunBankReloadSound(secondary, gunType);
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(this, gunType == null ? ModCommonConfig.get().reloadSoundRange() : gunType.getReloadSoundRange(), sound, false);
    }

    /**
     * A bank of mounted guns reloads with the gun's own sound. Failing that it
     * takes only a sound named for that bank: the shared {@code ReloadSound} and
     * {@code ShootReloadSound} belong to the vehicle's main gun, and a coaxial
     * machine gun should never sound like a shell being loaded.
     */
    @Nullable
    private String gunBankReloadSound(boolean secondary, @Nullable GunType gunType)
    {
        DriveableType type = initializedType();
        return StringUtils.firstNonBlank(gunType == null ? null : gunType.getReloadSound(null), secondary ? type.getReloadSoundSecondary() : type.getReloadSoundPrimary());
    }

    /** The ammunition a gun bank is currently feeding from, or null when it has none. */
    @Nullable
    private AmmoSelection gunBankSelection(boolean secondary)
    {
        for (ShootPoint point : mountedShootPoints(secondary))
        {
            AmmoSelection selection = selectAmmo(point, EnumWeaponType.GUN, secondary);
            if (selection != null && !selection.stack().isEmpty())
                return selection;
        }
        return null;
    }

    /** Snapshots each gun bank's ammunition after the tick's shots, so a restock can be told from firing. */
    private void recordGunBankAmmo()
    {
        for (int index = 0; index < 2; index++)
        {
            AmmoSelection selection = isGunBank(index == 1) ? gunBankSelection(index == 1) : null;
            gunBankAmmoItem[index] = selection == null ? null : selection.stack().getItem();
            gunBankAmmoRounds[index] = selection == null ? 0 : ShootableItem.getTotalRounds(selection.stack());
        }
        gunBankAmmoTracked = true;
    }

    /**
     * Weapon-bank cooldowns are kept as ticks-and-a-fraction so a bank may fire
     * faster than once per tick, but they are published to the client as whole
     * ticks remaining, which is all the HUD counts down.
     */
    private void setPrimaryShootDelay(float delay)
    {
        primaryShootDelay = delay;
    }

    private void setSecondaryShootDelay(float delay)
    {
        secondaryShootDelay = delay;
    }

    /** Starts a reload, which takes a ship's crew longer the more of it has fallen. */
    private void beginBankReload(boolean secondary, float reloadTicks)
    {
        holdBank(secondary, reloadTicks * crewReloadFactor());
    }

    /**
     * Holds a bank up for a reload: the cooldown that gates firing, and alongside
     * it the reload portion of that cooldown, which is what the crew is shown.
     */
    protected void holdBank(boolean secondary, float reloadTicks)
    {
        int index = secondary ? 1 : 0;
        bankReloadTicks[index] = Math.max(bankReloadTicks[index], reloadTicks);
        bankReloadBegan[index] = true;
        if (secondary)
            setSecondaryShootDelay(Math.max(secondaryShootDelay, reloadTicks));
        else
            setPrimaryShootDelay(Math.max(primaryShootDelay, reloadTicks));
    }

    /** Publishes what the driver's HUD reports about each bank. Server side; only changes go out. */
    private void publishBankState()
    {
        setIfChanged(DATA_PRIMARY_RELOAD_TICKS, bankHudReloadTicks(false));
        setIfChanged(DATA_SECONDARY_RELOAD_TICKS, bankHudReloadTicks(true));
        publishMagazine(false, DATA_PRIMARY_MAGAZINE_LEFT, DATA_PRIMARY_MAGAZINE_SIZE);
        publishMagazine(true, DATA_SECONDARY_MAGAZINE_LEFT, DATA_SECONDARY_MAGAZINE_SIZE);
    }

    /**
     * What a bank reports to the HUD, which is a different question for each kind
     * of bank.
     *
     * <p>
     * Ordnance counts down to its next reload, because that is what a crew
     * firing a magazine wants to know. A mounted gun reports everything left in
     * its ammunition slot against what went in at the last restock, matching the
     * seat guns and deployed guns it is the same weapon as.
     */
    private void publishMagazine(boolean secondary, EntityDataAccessor<Integer> left, EntityDataAccessor<Integer> size)
    {
        int index = secondary ? 1 : 0;
        if (isGunBank(secondary))
        {
            int rounds = gunBankRounds(secondary);
            if (rounds > entityData.get(left))
                bankMagazineCapacity[index] = rounds;
            setIfChanged(size, bankMagazineCapacity[index]);
            // Creative firing deliberately does not damage the ammunition item,
            // but it still advances the bank's magazine and triggers reloads.
            // Clamp the physical item count by that logical magazine count so
            // both creative and survival HUDs show the same shots remaining.
            int magazineLeft = Math.max(0, bankMagazineCapacity[index] - bankRoundsFired[index]);
            setIfChanged(left, Math.min(rounds, magazineLeft));
            return;
        }
        int magazine = bankMagazineSize(secondary);
        setIfChanged(size, magazine);
        setIfChanged(left, magazine <= 0 ? 0 : Math.max(0, magazine - bankRoundsFired[index]));
    }

    /** Everything the ammunition slot feeding a bank's mounted guns still holds. */
    private int gunBankRounds(boolean secondary)
    {
        for (ShootPoint point : mountedShootPoints(secondary))
        {
            AmmoSelection selection = selectAmmo(point, EnumWeaponType.GUN, secondary);
            if (selection != null && !selection.stack().isEmpty())
                return ShootableItem.getTotalRounds(selection.stack());
        }
        return 0;
    }

    private void setIfChanged(EntityDataAccessor<Integer> accessor, int value)
    {
        if (entityData.get(accessor) != value)
            entityData.set(accessor, value);
    }

    /**
     * What a full magazine of a bank holds, or zero when the bank has nothing to
     * fire and so has no magazine to report.
     */
    private int bankMagazineSize(boolean secondary)
    {
        if (configType == null || driveableData == null)
            return 0;
        if (isOrdnanceBank(secondary))
        {
            int index = secondary ? 1 : 0;
            if (loadedOrdnanceSlot[index] < 0)
                return 0;
            return magazineSize(ordnanceIn(secondary, loadedOrdnanceSlot[index]), configType.reloadRounds(secondary));
        }
        if (!isGunBank(secondary))
            return 0;
        for (ShootPoint point : mountedShootPoints(secondary))
        {
            AmmoSelection selection = selectAmmo(point, EnumWeaponType.GUN, secondary);
            if (selection != null && !selection.stack().isEmpty())
                return magazineSize(selection.stack(), configType.reloadRounds(secondary));
        }
        return 0;
    }

    /**
     * Restores what each bank had chambered. A vehicle saved mid-reload comes back
     * with its cooldown intact, so the wait is not something a crew can skip by
     * leaving and returning.
     */
    private void readOrdnanceLoadingState(CompoundTag tag)
    {
        int[] slots = tag.getIntArray(NBT_LOADED_ORDNANCE_SLOT);
        for (int index = 0; index < loadedOrdnanceSlot.length; index++)
            loadedOrdnanceSlot[index] = index < slots.length ? slots[index] : -1;
        int[] fired = tag.getIntArray(NBT_ORDNANCE_ROUNDS_FIRED);
        for (int index = 0; index < bankRoundsFired.length; index++)
            bankRoundsFired[index] = index < fired.length ? Math.max(0, fired[index]) : 0;
        weaponSlotLoadOrder = tag.getIntArray(NBT_WEAPON_SLOT_LOAD_ORDER).clone();
        weaponSlotLoadSequence = Math.max(0, tag.getInt(NBT_WEAPON_SLOT_LOAD_SEQUENCE));
    }

    /**
     * Whether this bank fires the vehicle's own ordnance, which is what the
     * loading rules below govern. A bank firing mounted guns feeds from the gun's
     * own ammunition slot and has nothing to chamber.
     */
    protected boolean isOrdnanceBank(boolean secondary)
    {
        if (configType == null)
            return false;
        EnumWeaponType weapon = configType.weaponType(secondary);
        return weapon != EnumWeaponType.NONE && weapon != EnumWeaponType.GUN;
    }

    /** Whether this bank fires mounted guns, which keep their own timings. */
    protected boolean isGunBank(boolean secondary)
    {
        return configType != null && configType.weaponType(secondary) == EnumWeaponType.GUN;
    }

    private static AmmoBank ordnanceBankFor(EnumWeaponType weapon)
    {
        return weapon == EnumWeaponType.BOMB || weapon == EnumWeaponType.MINE ? AmmoBank.BOMB : AmmoBank.MISSILE;
    }

    private int ordnanceSlotCount(AmmoBank bank)
    {
        DriveableData data = initializedData();
        return bank == AmmoBank.BOMB ? data.getNumBombSlots() : data.getNumMissileSlots();
    }

    /** Whether the given slot of a bank's magazine holds something that bank could chamber. */
    private boolean canChamber(boolean secondary, int slot)
    {
        return slot == ISSUED_SLOT ? !issuedOrdnance(secondary).isEmpty() : holdsOrdnance(secondary, slot);
    }

    /** Whether a round this bank could chamber really lies in the given slot. */
    private boolean holdsOrdnance(boolean secondary, int slot)
    {
        EnumWeaponType weapon = initializedType().weaponType(secondary);
        AmmoBank bank = ordnanceBankFor(weapon);
        return slot >= 0 && slot < ordnanceSlotCount(bank) && validAmmo(getWeaponSlot(bank, slot), weapon);
    }

    /** What the given slot of a bank's magazine holds, or the bank's default round for {@link #ISSUED_SLOT}. */
    private ItemStack ordnanceIn(boolean secondary, int slot)
    {
        return slot == ISSUED_SLOT ? issuedOrdnance(secondary) : getWeaponSlot(ordnanceBankFor(initializedType().weaponType(secondary)), slot);
    }

    /** The default round of a bank firing the vehicle's own ordnance, or nothing while its operator has to load it. */
    private ItemStack issuedOrdnance(boolean secondary)
    {
        DriveableType type = initializedType();
        EnumWeaponType weapon = type.weaponType(secondary);
        if (!isOrdnanceBank(secondary) || ordnanceSlotCount(ordnanceBankFor(weapon)) <= 0 || !issuesAmmunitionTo(getOperator()))
            return ItemStack.EMPTY;
        ItemStack round = issuedAmmunition.forBank(type, secondary);
        return validAmmo(round, weapon) ? round : ItemStack.EMPTY;
    }

    /** What a mounted gun fires for this user: what its slot holds, or its default round for one who needs none loaded. */
    private ItemStack gunRound(ItemStack loaded, @Nullable GunType gunType, @Nullable Entity user)
    {
        if (gunType == null || validGunAmmo(loaded, gunType) || !issuesAmmunitionTo(user))
            return loaded;
        ItemStack round = issuedAmmunition.forGun(initializedType(), gunType);
        return validGunAmmo(round, gunType) ? round : loaded;
    }

    protected boolean issuesAmmunitionTo(@Nullable Entity user)
    {
        return !level().isClientSide && SparedAmmunition.issues(user);
    }

    /**
     * Records the order the weapon slots were filled in, so a bank with nothing
     * chambered can load the round that went aboard first. Slots that fill in the
     * same tick are ranked by slot number, because this walks them in that order.
     */
    private void trackWeaponSlotLoadOrder()
    {
        DriveableData data = initializedData();
        int slots = data.getCargoInventoryStart();
        if (weaponSlotLoadOrder.length != slots)
            weaponSlotLoadOrder = Arrays.copyOf(weaponSlotLoadOrder, slots);
        for (int slot = 0; slot < slots; slot++)
        {
            if (data.getItem(slot).isEmpty())
                weaponSlotLoadOrder[slot] = 0;
            else if (weaponSlotLoadOrder[slot] == 0)
                weaponSlotLoadOrder[slot] = ++weaponSlotLoadSequence;
        }
    }

    private int loadOrderOf(AmmoBank bank, int slot)
    {
        DriveableData data = initializedData();
        int absolute = (bank == AmmoBank.BOMB ? data.getBombInventoryStart() : data.getMissileInventoryStart()) + slot;
        return absolute >= 0 && absolute < weaponSlotLoadOrder.length ? weaponSlotLoadOrder[absolute] : 0;
    }

    /**
     * The round a bank reloads after a shot or an emptied slot: the round type it was firing, from its current slot while
     * that holds any, otherwise from the slot of that type that went aboard first. Only once that type has run out does it
     * move on to whatever went aboard first, so firing never changes the round the crew chose. An operator who needs no
     * ammunition gets the default round once nothing is left aboard.
     */
    private int sameRoundSlot(boolean secondary)
    {
        int index = secondary ? 1 : 0;
        Item round = chamberedOrdnanceItem[index];
        if (round == null)
            return oldestOrIssuedSlot(secondary);
        AmmoBank bank = ordnanceBankFor(initializedType().weaponType(secondary));
        int current = loadedOrdnanceSlot[index];
        if (holdsOrdnance(secondary, current) && getWeaponSlot(bank, current).getItem() == round)
            return current;
        int best = -1;
        int bestOrder = Integer.MAX_VALUE;
        for (int slot = 0; slot < ordnanceSlotCount(bank); slot++)
        {
            if (!canChamber(secondary, slot) || getWeaponSlot(bank, slot).getItem() != round)
                continue;
            int order = loadOrderOf(bank, slot);
            if (best < 0 || order > 0 && order < bestOrder)
            {
                best = slot;
                bestOrder = order > 0 ? order : bestOrder;
            }
        }
        return best >= 0 ? best : oldestOrIssuedSlot(secondary);
    }

    private int oldestOrIssuedSlot(boolean secondary)
    {
        int slot = oldestChamberableSlot(secondary);
        return slot < 0 && canChamber(secondary, ISSUED_SLOT) ? ISSUED_SLOT : slot;
    }

    /** The round this bank should chamber next: the one that went aboard first. */
    private int oldestChamberableSlot(boolean secondary)
    {
        AmmoBank bank = ordnanceBankFor(initializedType().weaponType(secondary));
        int best = -1;
        int bestOrder = Integer.MAX_VALUE;
        for (int slot = 0; slot < ordnanceSlotCount(bank); slot++)
        {
            if (!canChamber(secondary, slot))
                continue;
            int order = loadOrderOf(bank, slot);
            if (order > 0 && order < bestOrder)
            {
                best = slot;
                bestOrder = order;
            }
            else if (best < 0)
                best = slot;
        }
        return best;
    }

    /**
     * The next chamberable slot holding a different round from the one loaded, so switching ammunition
     * never reloads the same shell type from another slot.
     *
     * @return the slot, or -1 when every other chamberable slot holds the loaded round
     */
    private int nextOtherRoundSlot(boolean secondary, int from)
    {
        AmmoBank bank = ordnanceBankFor(initializedType().weaponType(secondary));
        int count = ordnanceSlotCount(bank);
        Item loaded = canChamber(secondary, from) ? ordnanceIn(secondary, from).getItem() : null;
        for (int step = 1; step <= count; step++)
        {
            int slot = Math.floorMod(from + step, count);
            if (slot != from && canChamber(secondary, slot) && getWeaponSlot(bank, slot).getItem() != loaded)
                return slot;
        }
        return -1;
    }

    /** Puts a round in the breech without charging anything for it. */
    private void chamberOrdnance(boolean secondary, int slot)
    {
        int index = secondary ? 1 : 0;
        loadedOrdnanceSlot[index] = slot;
        bankRoundsFired[index] = 0;
        // A default round leaves no trace of itself in what the crew chose to fire.
        if (slot >= 0 && slot != ISSUED_SLOT)
            chamberedOrdnanceItem[index] = ordnanceIn(secondary, slot).getItem();
    }

    /**
     * Chambers a bank's next round and makes the crew wait out the reload.
     *
     * <p>
     * Loading is what costs the reload time, so this is the single place that
     * charges it: the first round aboard, the round after a magazine runs out and
     * a round the crew swaps to all pay the same price.
     */
    private void loadOrdnance(boolean secondary, int slot)
    {
        loadOrdnance(secondary, slot, false);
    }

    /**
     * @param restart
     *            replace whatever reload is running with a fresh one for the new round, as a crew changing rounds
     *            mid-reload does, instead of keeping the longer of the two
     */
    private void loadOrdnance(boolean secondary, int slot, boolean restart)
    {
        DriveableType type = initializedType();
        chamberOrdnance(secondary, slot);
        if (slot < 0)
            return;

        float reload = type.reloadTime(secondary, magazineSize(ordnanceIn(secondary, slot), type.reloadRounds(secondary)));
        if (restart)
        {
            int index = secondary ? 1 : 0;
            bankReloadTicks[index] = 0F;
            if (secondary)
                setSecondaryShootDelay(0F);
            else
                setPrimaryShootDelay(0F);
        }
        beginBankReload(secondary, reload);

        String sound = type.reloadSound(secondary);
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().reloadSoundRange(), sound, false);
    }

    /** Keeps a bank's chambered round honest: reloads when what it held is gone. */
    void tickOrdnanceLoading(boolean secondary)
    {
        if (!isOrdnanceBank(secondary))
            return;
        int index = secondary ? 1 : 0;
        // A round that is really aboard goes before the default one.
        if (canChamber(secondary, loadedOrdnanceSlot[index]) && (loadedOrdnanceSlot[index] != ISSUED_SLOT || oldestChamberableSlot(secondary) < 0))
            return;
        int next = sameRoundSlot(secondary);
        if (next < 0)
        {
            loadedOrdnanceSlot[index] = -1;
            bankRoundsFired[index] = 0;
            return;
        }
        loadOrdnance(secondary, next);
    }

    /**
     * How many rounds a weapon puts out between reloads: whichever is smaller of
     * the magazine the vehicle states and what the loaded item itself holds.
     */
    private static int magazineSize(ItemStack loaded, int declaredReloadRounds)
    {
        int perItem = Math.max(1, ShootableItem.getMaxRounds(loaded));
        return declaredReloadRounds > 0 ? Math.min(declaredReloadRounds, perItem) : perItem;
    }

    /**
     * Whether a weapon that has just fired now owes a reload.
     *
     * <p>
     * Two things can call for one: the magazine has put out every round it
     * holds, or the item being fired ran out early, which a partly spent belt
     * does. Counting rounds rather than watching the item is what keeps this
     * honest in creative, where the item is never consumed at all - a creative
     * gunner reloads on exactly the schedule everyone else does.
     */
    private static boolean magazineSpent(int roundsFired, int magazineSize, ItemStack fired)
    {
        return roundsFired >= magazineSize || !ShootableItem.hasRoundsLeft(fired);
    }

    /**
     * Counts a round out of a bank firing the vehicle's own ordnance and reloads
     * once its magazine is spent.
     */
    private void countOrdnanceRound(boolean secondary)
    {
        DriveableType type = initializedType();
        if (!isOrdnanceBank(secondary))
            return;
        int index = secondary ? 1 : 0;
        ItemStack chambered = loadedOrdnanceSlot[index] < 0 ? ItemStack.EMPTY : ordnanceIn(secondary, loadedOrdnanceSlot[index]);
        int size = magazineSize(chambered, type.reloadRounds(secondary));
        if (!magazineSpent(++bankRoundsFired[index], size, chambered))
            return;
        loadOrdnance(secondary, sameRoundSlot(secondary));
    }

    /**
     * Swaps the bank's chambered round for the next different round type, in slot order.
     *
     * <p>
     * Swapping a shell means working one out of the breech and another in, so
     * it costs a fresh reload; swapping again interrupts that reload and starts
     * another, and a crew may keep changing its mind for as long as it is willing
     * to keep waiting. Bombs and missiles are selected rather than loaded - they
     * are already on their racks - so choosing a different one costs nothing.
     */
    public void switchLoadedOrdnance()
    {
        if (configType == null || driveableData == null || level().isClientSide)
            return;
        boolean secondary = switchableOrdnanceBank();
        if (!isOrdnanceBank(secondary))
            return;
        int index = secondary ? 1 : 0;
        int next = nextOtherRoundSlot(secondary, loadedOrdnanceSlot[index]);
        if (next < 0)
            return;
        if (configType.weaponType(secondary) == EnumWeaponType.SHELL)
            loadOrdnance(secondary, next, true);
        else
            chamberOrdnance(secondary, next);
    }

    /** The heaviest {@code ReloadTimeMultiplier} among the rounds currently in the weapon inventory. */
    private float loadedReloadTimeMultiplier()
    {
        if (driveableData == null)
            return 1F;
        float factor = 1F;
        int end = Math.min(driveableData.getCargoInventoryStart(), driveableData.getContainerSize());
        for (int slot = 0; slot < end; slot++)
        {
            ItemStack stack = driveableData.getItem(slot);
            if (stack.getItem() instanceof ShootableItem shootableItem)
                factor = Math.max(factor, shootableItem.getConfigType().getReloadTimeMultiplier());
        }
        return factor;
    }

    protected int computeWeaponInventoryFingerprint()
    {
        if (driveableData == null)
            return 0;
        int result = 1;
        int end = Math.min(driveableData.getCargoInventoryStart(), driveableData.getContainerSize());
        for (int slot = 0; slot < end; slot++)
        {
            ItemStack stack = driveableData.getItem(slot);
            result = 31 * result + (stack.isEmpty() ? 0 : stack.getItem().hashCode());
            result = 31 * result + stack.getCount();
            result = 31 * result + stack.getDamageValue();
            result = 31 * result + ItemStackData.copy(stack).hashCode();
        }
        return result;
    }

    protected int computeRenderInventoryFingerprint()
    {
        if (driveableData == null)
            return 0;
        int result = 31 * (31 + driveableData.getPaintjobID()) + driveableData.saveAttachments().hashCode();
        for (int index = 0; index < driveableData.getRenderSlotCount(); index++)
        {
            ItemStack stack = driveableData.getItem(driveableData.getRenderSlotIndex(index));
            result = 31 * result + (stack.isEmpty() ? 0 : stack.getItem().hashCode());
            result = 31 * result + stack.getCount();
            result = 31 * result + stack.getDamageValue();
            result = 31 * result + ItemStackData.copy(stack).hashCode();
        }
        return result;
    }

    /** Paintjob selected on the authoritative entity and replicated with vanilla entity data. */
    public int getPaintjobId()
    {
        return entityData.get(DATA_PAINTJOB_ID);
    }

    private void syncRenderInventoryState()
    {
        if (driveableData == null || !renderInventoryCache.needsRefresh(driveableData, driveableData.getInventoryRevision(), 0, 0, tickCount))
            return;
        int paintjobId = driveableData.getPaintjobID();
        if (entityData.get(DATA_PAINTJOB_ID) != paintjobId)
            entityData.set(DATA_PAINTJOB_ID, paintjobId);

        int fingerprint = computeRenderInventoryFingerprint();
        if (renderInventoryFingerprintInitialized && fingerprint == renderInventoryFingerprint)
            return;
        renderInventoryFingerprint = fingerprint;
        renderInventoryFingerprintInitialized = true;
        PacketHandler.sendToTracking(new PacketDriveableRenderState(this), this);
    }

    public void applyRenderInventoryNetworkState(int paintjobId, int[] slots, ItemStack[] stacks, CompoundTag attachments)
    {
        if (!level().isClientSide || driveableData == null || slots == null || stacks == null || slots.length != stacks.length || slots.length > DriveableData.MAX_RENDER_SYNC_SLOTS)
            return;
        driveableData.setPaintjobID(paintjobId);
        driveableData.applyAttachments(attachments);
        entityData.set(DATA_PAINTJOB_ID, paintjobId);
        for (int index = 0; index < slots.length; index++)
            driveableData.applyRenderSlot(slots[index], stacks[index]);
        renderInventoryFingerprint = computeRenderInventoryFingerprint();
        renderInventoryFingerprintInitialized = true;
    }

    protected void acknowledgeInternalWeaponInventoryChange()
    {
        weaponInventoryFingerprint = computeWeaponInventoryFingerprint();
        weaponInventoryFingerprintInitialized = true;
        initializedData().setInventoryChanged(false);
    }

    /** Whether a bank has a weapon that may fire now, and someone to fire it. Whether it is loaded is another matter. */
    private boolean mayFireBank(boolean secondary)
    {
        if (!canFireWeaponBank(secondary) || getOperator() == null && getControllingEntity() == null)
            return false;
        DriveableType type = initializedType();
        EnumWeaponType weapon = type.weaponType(secondary);
        return weapon != EnumWeaponType.NONE && weaponEnabled(weapon) && !mountedShootPoints(secondary).isEmpty();
    }

    /** Whether a shoot point is there now: always, unless an attachment brings it that is not mounted. */
    private boolean isPointMounted(@Nullable ShootPoint point)
    {
        return point != null && (!point.needsAttachment() || getMountedAttachments().brings(point));
    }

    /** The shoot points a bank has now, with those of the attachments it carries. */
    private List<ShootPoint> mountedShootPoints(boolean secondary)
    {
        List<ShootPoint> points = configType == null ? List.of() : configType.shootPoints(secondary);
        return points.stream().allMatch(this::isPointMounted) ? points : points.stream().filter(this::isPointMounted).toList();
    }

    /** @return whether a bank has a weapon at all now; the racks of an aircraft may all be attachments it does not carry */
    public boolean hasMountedWeapon(boolean secondary)
    {
        return !mountedShootPoints(secondary).isEmpty();
    }

    /** Whether any intact shoot point of a bank has a round to fire. */
    private boolean hasLoadedShootPoint(boolean secondary)
    {
        EnumWeaponType weapon = initializedType().weaponType(secondary);
        for (ShootPoint point : mountedShootPoints(secondary))
        {
            if (point == null || !isPartIntact(point.getRootPos().getPart()))
                continue;
            AmmoSelection selection = selectAmmo(point, weapon, secondary);
            if (selection != null && ShootableItem.hasRoundsLeft(selection.stack()))
                return true;
        }
        return false;
    }

    protected boolean fireWeaponBank(boolean secondary)
    {
        if (!mayFireBank(secondary))
            return false;
        LivingEntity operator = getOperator();
        DriveableType type = initializedType();
        EnumWeaponType weapon = type.weaponType(secondary);
        List<ShootPoint> points = type.shootPoints(secondary);
        if (PlatformEvents.postCancellable(new GunFiredEvent(this)))
            return false;
        // The indices count all points, mounted or not: the clients draw the shots by them.
        int[] selected = IntStream.range(0, points.size()).filter(index -> isPointMounted(points.get(index))).toArray();
        if (type.alternate(secondary))
        {
            int mounted = selected.length;
            int index = secondary ? secondaryShootPointIndex : primaryShootPointIndex;
            selected = new int[]{selected[Math.floorMod(index, mounted)]};
            if (secondary)
                secondaryShootPointIndex = (index + 1) % mounted;
            else
                primaryShootPointIndex = (index + 1) % mounted;
        }
        boolean independent = type.firesIndependently(secondary);
        GunCadence cadence = gunCadences[secondary ? 1 : 0];

        List<FiredMuzzle> fired = new ArrayList<>();
        for (int index : selected)
        {
            ShootPoint point = points.get(index);
            if (point == null || !isPartIntact(point.getRootPos().getPart()) || independent && !cadence.isReady(index))
                continue;
            // A twin or quad mount fired from one point takes its barrels in turn.
            int barrel = nextBarrel(secondary, index, point.getBarrelCount());
            if (fireFromPoint(point, barrel, weapon, secondary, operator))
            {
                shootPointBarrelIndices[secondary ? 1 : 0][index] = (barrel + 1) % point.getBarrelCount();
                fired.add(new FiredMuzzle(index, barrel));
                if (independent)
                    cadence.charge(index, type.gunDelay(point) * crewReloadFactor());
            }
        }
        if (!fired.isEmpty())
        {
            recordWeaponHeat(fired.size());
            playBankEffects(secondary, fired);
            sendShotShakes(type, secondary, bankEffectPosition(secondary, fired));
            for (FiredMuzzle muzzle : fired)
                noteLineOfFire(getShootOrigin(points.get(muzzle.pointIndex()), muzzle.barrel()), getShootDirection(points.get(muzzle.pointIndex()), secondary));
            if (weapon == EnumWeaponType.SHELL)
            {
                beginRecoil();
                entityData.set(DATA_SHELL_SHOTS, entityData.get(DATA_SHELL_SHOTS) + 1);
                onShellFired();
            }
            if (type.isIt1() && weapon == EnumWeaponType.MISSILE)
                beginIT1Reload();
        }
        return !fired.isEmpty();
    }

    /** One shoot point of a bank, and the barrel of it, that a shot left from. */
    protected record FiredMuzzle(int pointIndex, int barrel)
    {}

    /** The barrel a bank's point fires from next, growing the bank's record of them as needed. */
    private int nextBarrel(boolean secondary, int pointIndex, int barrelCount)
    {
        int bank = secondary ? 1 : 0;
        if (pointIndex >= shootPointBarrelIndices[bank].length)
            shootPointBarrelIndices[bank] = Arrays.copyOf(shootPointBarrelIndices[bank], pointIndex + 1);
        return Math.floorMod(shootPointBarrelIndices[bank][pointIndex], barrelCount);
    }

    protected boolean weaponEnabled(EnumWeaponType weapon)
    {
        if ((FlansMod.teamsManager.isPacifism() || FlansMod.teamsManager.getRoundRuleRuntime().blocksCombat(this)))
            return false;
        return switch (weapon)
        {
            case BOMB, MINE -> FlansMod.teamsManager.isBombsEnabled();
            case SHELL -> FlansMod.teamsManager.isShellsEnabled();
            case GUN -> FlansMod.teamsManager.isBulletsEnabled();
            default -> true;
        };
    }

    protected boolean fireFromPoint(ShootPoint point, int barrel, EnumWeaponType weapon, boolean secondary, @Nullable LivingEntity attacker)
    {
        AmmoSelection selection = selectAmmo(point, weapon, secondary);
        if (selection == null || !ShootableItem.hasRoundsLeft(selection.stack()))
            return false;
        if (!(selection.stack().getItem() instanceof ShootableItem item))
            return false;

        ShootableType shootableType = item.getConfigType();
        FireableGun fireable = resolveFireableGun(selection, secondary);
        int numShots = selection.gunType() != null ? selection.gunType().getNumBullets(null, shootableType) : shootableType.getNumBullets();

        Vec3 origin = getShootOrigin(point, barrel);
        Vec3 direction = getShootDirection(point, secondary);
        if (shootableType instanceof BulletType bullet)
            direction = applyFireControl(direction, fireable, bullet, attacker, selection.stack(), weapon);
        boolean creative = SparedAmmunition.spares(attacker) || issuedAmmunition.contains(selection.stack());
        ShootingHandler handler = () ->
        {
            if (!creative)
                consumeAmmo(selection);
        };
        if (isDropped(point, weapon, shootableType))
            ShootingHelper.dropWeapon(level(), fireable, shootableType, numShots, origin, direction, this, attacker, ShootableItem.getRoundsFired(selection.stack()), handler);
        else
            ShootingHelper.fireWeapon(level(), fireable, shootableType, numShots, origin, direction, this, attacker, ShootableItem.getRoundsFired(selection.stack()), handler);
        if (selection.gunType() == null)
            countOrdnanceRound(secondary);
        // Guns that fire independently have a belt each, and one that is through does not stop the others.
        else if (!initializedType().firesIndependently(secondary))
            chargeGunBankReload(secondary, selection.gunType(), selection.stack());
        return true;
    }

    /** Whether a round falls from a point rather than being fired: a bomb bank drops all it has, but for the rockets in a launcher that an attachment brings. */
    private static boolean isDropped(ShootPoint point, EnumWeaponType weapon, ShootableType round)
    {
        return weapon == EnumWeaponType.BOMB && !(point.needsAttachment() && round instanceof BulletType bullet && bullet.getWeaponType() == EnumWeaponType.MISSILE);
    }

    /**
     * Fire-control correction of a weapon bank's launch direction for the shot about to leave it. Server side.
     *
     * @return the direction to fire along: unchanged unless the driveable has a fire control that corrects it
     */
    protected Vec3 applyFireControl(Vec3 direction, FireableGun fireable, BulletType bullet, @Nullable LivingEntity attacker, ItemStack ammo, EnumWeaponType weapon)
    {
        return direction;
    }

    /**
     * Counts a round out of a bank firing mounted guns and makes it wait out a
     * reload once its magazine is spent. The item that was fired is what decides
     * this, not the slot, which may already hold a fresh magazine pulled from
     * cargo. The gun's own reload sound plays whoever owns the timings.
     */
    private void chargeGunBankReload(boolean secondary, GunType gunType, ItemStack fired)
    {
        DriveableType type = initializedType();
        int index = secondary ? 1 : 0;
        int size = magazineSize(fired, type.reloadRounds(secondary));
        if (!magazineSpent(++bankRoundsFired[index], size, fired))
            return;
        bankRoundsFired[index] = 0;
        beginBankReload(secondary, type.reloadTime(secondary, size));

        String sound = gunBankReloadSound(secondary, gunType);
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(this, gunType.getReloadSoundRange(), sound, false);
    }

    /**
     * The weapon side of a shot fired from a weapon bank.
     *
     * <p>
     * The velocity handed over here is only what the vehicle itself supplies: ammunition that
     * declares a {@code MuzzleVelocity} of its own overrides it, and the vehicle takes that velocity
     * back only by declaring an {@code AmmoMuzzleVelocity} for that round. See
     * {@link FiredShot#getMuzzleVelocity()} for the full precedence.
     */
    protected FireableGun resolveFireableGun(AmmoSelection selection, boolean secondary)
    {
        return resolveFireableGun(selection.gunType(), secondary);
    }

    /**
     * Display context for ammunition fired from a weapon bank, built exactly as {@link #fireFromPoint} builds the shot.
     *
     * @param gunType
     *            the pilot gun mounted on the bank, or null for the vehicle's own ordnance
     */
    public AmmoStatContext getBankAmmoStatContext(@Nullable GunType gunType, boolean secondary, ShootableType ammo)
    {
        int numBullets = gunType != null ? gunType.getNumBullets(null, ammo) : ammo.getNumBullets();
        return new AmmoStatContext(() -> resolveFireableGun(gunType, secondary), this, numBullets);
    }

    /** Display context for ammunition fired from a passenger seat's gun, as {@link #tickPassengerGuns} fires it. */
    public AmmoStatContext getPassengerAmmoStatContext(GunType gunType, ShootableType ammo)
    {
        return new AmmoStatContext(() -> new FireableGun(gunType), this, gunType.getNumBullets(null, ammo));
    }

    /** The weapon side of a shot from a weapon bank, for display; see {@link #resolveFireableGun(GunType, boolean)}. */
    public FireableGun getWeaponBankFireableGun(@Nullable GunType gunType, boolean secondary)
    {
        return resolveFireableGun(gunType, secondary);
    }

    /** Ticks between shots of a weapon bank, as the bank is actually fired. */
    public float getWeaponBankShootDelay(boolean secondary)
    {
        return getConfiguredShootDelay(secondary);
    }

    /** Trigger state for autonomous controllers; server thread. */
    public WeaponTriggerState getDriverTriggerState(boolean secondary)
    {
        var apiMode = switch (getWeaponBankFireMode(secondary))
        {
            case SEMIAUTO -> WeaponTriggerState.Mode.SEMIAUTOMATIC;
            case BURST -> WeaponTriggerState.Mode.BURST;
            default -> WeaponTriggerState.Mode.HELD;
        };
        return new WeaponTriggerState(apiMode, (secondary ? secondaryBurstRemaining : primaryBurstRemaining) > 0);
    }

    public EnumFireMode getWeaponBankFireMode(boolean secondary)
    {
        DriveableType type = initializedType();
        return secondary ? type.getModeSecondary() : type.getModePrimary();
    }

    protected FireableGun resolveFireableGun(@Nullable GunType gunType, boolean secondary)
    {
        DriveableType type = initializedType();
        float damageMultiplier = secondary ? type.getDamageMultiplierSecondary() : type.getDamageMultiplierPrimary();
        boolean pureGunType = type.isReadWeaponsFromGunTypes();

        if (gunType == null)
        {
            // Shells and other bank-fired ordnance: the vehicle is the weapon. Its BulletSpeed is a
            // fallback only, and the default keeps such rounds flying as projectiles rather than hitscan.
            float speed = type.getBulletSpeed() > 0F ? type.getBulletSpeed() : BulletType.DEFAULT_BULLET_SPEED;
            return new FireableGun(type, Math.max(0F, damageMultiplier), Math.max(0F, type.getBulletSpread()), speed, EnumSpreadPattern.CIRCLE);
        }

        FireableGun fireable = createFireableGun(gunType, pureGunType, type);
        if (!pureGunType)
            fireable.multiplyDamage(damageMultiplier);

        return fireable;
    }

    @NotNull
    private static FireableGun createFireableGun(@NotNull GunType gunType, boolean pureGunType, DriveableType type)
    {
        FireableGun fireable = new FireableGun(gunType);

        // A ranging gun spots for the main armament, so it borrows the vehicle's ballistics instead of
        // the mounted gun's - still only as the fallback the ammunition may override.
        if (!pureGunType && type.isRangingGun() && type.getBulletSpeed() > 0F)
            fireable = new FireableGun(fireable.getType(), fireable.getDamage(), fireable.getSpread(), type.getBulletSpeed(), fireable.getBulletSpeedMultiplier(), fireable.getSpreadPattern());
        return fireable;
    }

    @Nullable
    protected AmmoSelection selectAmmo(ShootPoint point, EnumWeaponType weapon, boolean secondary)
    {
        DriveableType type = initializedType();
        DriveableData data = initializedData();
        if (point.getRootPos() instanceof PilotGun pilotGun)
        {
            int pilotIndex = type.getPilotGuns().indexOf(pilotGun);
            if (pilotIndex < 0)
                return null;
            int slot = type.getNumPassengerGunners() + pilotIndex;
            if (slot < 0 || slot >= data.getNumAmmoSlots())
                return null;
            GunType gunType = pilotGun.getType();
            ItemStack stack = gunRound(data.getAmmo(slot), gunType, getOperator());
            if (!validGunAmmo(stack, gunType))
                return null;
            return new AmmoSelection(AmmoBank.AMMO, slot, stack, gunType);
        }

        if (weapon == EnumWeaponType.GUN)
            return selectGunBankAmmo(type, data);

        // The vehicle's own ordnance fires what the crew has chambered, not simply
        // whatever sits in the lowest slot.
        AmmoBank bank = ordnanceBankFor(weapon);
        int slot = loadedOrdnanceSlot[secondary ? 1 : 0];
        if (!canChamber(secondary, slot))
            return null;
        return new AmmoSelection(bank, slot, ordnanceIn(secondary, slot), null);
    }

    /** The first loaded gun of a bank, or its first gun with a default round when none is loaded and the operator needs none loaded. */
    @Nullable
    private AmmoSelection selectGunBankAmmo(DriveableType type, DriveableData data)
    {
        AmmoSelection issued = null;
        int firstPilotSlot = type.getNumPassengerGunners();
        for (int slot = firstPilotSlot; slot < firstPilotSlot + type.getPilotGuns().size(); slot++)
        {
            if (data.isAmmoSlotIdle(slot))
                continue;
            ItemStack loaded = data.getAmmo(slot);
            GunType gunType = type.getGunTypeForAmmoSlot(slot);
            if (validGunAmmo(loaded, gunType))
                return new AmmoSelection(AmmoBank.AMMO, slot, loaded, gunType);
            ItemStack round = issued == null ? gunRound(ItemStack.EMPTY, gunType, getOperator()) : ItemStack.EMPTY;
            if (!round.isEmpty())
                issued = new AmmoSelection(AmmoBank.AMMO, slot, round, gunType);
        }
        return issued;
    }

    /**
     * Ammunition for one of the vehicle's own weapon banks. This stays restricted to {@link BulletType}
     * because {@code WeaponType}, which decides the bank a round belongs to, is declared on the
     * ammunition itself and grenade rounds do not carry one.
     */
    protected boolean validAmmo(ItemStack stack, EnumWeaponType requested)
    {
        if (stack.isEmpty() || !(stack.getItem() instanceof ShootableItem item) || !(item.getConfigType() instanceof BulletType bulletType))
            return false;
        return ShootableItem.hasRoundsLeft(stack) && initializedType().isValidAmmo(bulletType)
            && (bulletType.getWeaponType() == requested || requested == EnumWeaponType.GUN && bulletType.getWeaponType() == EnumWeaponType.NONE);
    }

    /**
     * A gun mounted on this driveable accepts exactly what the same gun accepts in a player's hands,
     * so grenade rounds load into a mounted launcher just as they do into a held one. The vehicle's own
     * weapon banks are narrower - see {@link #validAmmo(ItemStack, EnumWeaponType)}.
     */
    protected boolean validGunAmmo(ItemStack stack, @Nullable GunType gunType)
    {
        if (stack.isEmpty() || gunType == null || !(stack.getItem() instanceof ShootableItem item))
            return false;
        return ShootableItem.hasRoundsLeft(stack) && gunType.getAmmoTypes().contains(item.getConfigType());
    }

    protected void consumeAmmo(AmmoSelection selection)
    {
        ItemStack stack = selection.stack();
        // Read before consuming: a fully spent single-round stack reports air.
        Item ammoItem = stack.getItem();
        if (!ShootableItem.consumeRound(stack))
            return;
        boolean depleted = !ShootableItem.hasRoundsLeft(stack);
        if (depleted)
            stack = ItemStack.EMPTY;
        setWeaponSlot(selection.bank(), selection.slot(), stack);
        if (depleted)
            refillWeaponSlot(selection.bank(), selection.slot(), ammoItem);
        acknowledgeInternalWeaponInventoryChange();
    }

    /**
     * Loads one more item of the ammunition a weapon slot just used up: from the driveable's cargo first,
     * then from the driver's inventory. Server-side only, and only into a slot that is actually empty.
     */
    protected void refillWeaponSlot(AmmoBank bank, int slot, Item ammoItem)
    {
        if (level().isClientSide || driveableData == null || ammoItem == Items.AIR || !ModCommonConfig.autoRefillVehicleAmmo() || !getWeaponSlot(bank, slot).isEmpty())
            return;

        int cargoStart = driveableData.getCargoInventoryStart();
        ItemStack refill = takeOneAmmoItem(driveableData, cargoStart, cargoStart + driveableData.getNumCargoSlots(), ammoItem);
        if (refill.isEmpty() && getControllingEntity() instanceof Player driver)
            refill = takeOneAmmoItem(driver.getInventory(), 0, driver.getInventory().items.size(), ammoItem);
        if (!refill.isEmpty())
            setWeaponSlot(bank, slot, refill);
    }

    private ItemStack getWeaponSlot(AmmoBank bank, int slot)
    {
        DriveableData data = initializedData();
        return switch (bank)
        {
            case AMMO -> data.getAmmo(slot);
            case BOMB -> data.getBomb(slot);
            case MISSILE -> data.getMissile(slot);
        };
    }

    private void setWeaponSlot(AmmoBank bank, int slot, ItemStack stack)
    {
        DriveableData data = initializedData();
        switch (bank)
        {
            case AMMO -> data.setAmmo(slot, stack);
            case BOMB -> data.setBomb(slot, stack);
            case MISSILE -> data.setMissile(slot, stack);
        }
    }

    /** Splits a single loaded item of this ammunition off the first matching stack in the given slot range. */
    private static ItemStack takeOneAmmoItem(Container container, int start, int end, Item ammoItem)
    {
        for (int index = start; index < end; index++)
        {
            ItemStack stack = container.getItem(index);
            if (!stack.is(ammoItem) || !ShootableItem.hasRoundsLeft(stack))
                continue;
            ItemStack one = stack.split(1);
            container.setItem(index, stack.isEmpty() ? ItemStack.EMPTY : stack);
            return one;
        }
        return ItemStack.EMPTY;
    }

    /** Where a shoot point's muzzle is now: the middle of a multi-barrel mount's barrels. */
    protected Vec3 getShootOrigin(ShootPoint point)
    {
        return getShootOrigin(point, point.getOffPos());
    }

    /** Where one barrel of a shoot point ends now; a single-barrel point has only barrel zero. */
    protected Vec3 getShootOrigin(ShootPoint point, int barrel)
    {
        return getShootOrigin(point, point.getBarrelOffPos(barrel));
    }

    private Vec3 getShootOrigin(ShootPoint point, com.flansmod.common.vector.Vector3f offPos)
    {
        Vec3 root = attachmentModelLocal(point.getRootPos().getPosition());
        Vec3 offset = attachmentModelLocal(offPos);
        EnumDriveablePart part = point.getRootPos().getPart();
        if (!isTurretMountedPart(part))
            return modelLocalToWorld(root.add(offset));

        // Root and offset together describe the actual muzzle point. Rotating
        // only the offset leaves the root yaw-only and makes the projectile
        // origin detach from the barrel as its pitch changes.
        Vec3 muzzle = root.add(offset);
        return modelLocalToWorld(turretPointToLocal(muzzle, getTurretYaw(), getTurretPitch(), shootPointPitchPivotLocal(point)));
    }

    /**
     * The point a turret shoot point pitches round: the barrel section it is
     * built on, which for a roof machine gun is not the main gun's trunnion.
     */
    @Nullable
    private Vec3 shootPointPitchPivotLocal(@NotNull ShootPoint point)
    {
        Vec3 raw = rawShootPointPitchPivot(point);
        return raw == null ? null : modelPivotToLocal(raw);
    }

    /** The client-reported pivot for one shoot point, as the model gives it. */
    @Nullable
    private Vec3 rawShootPointPitchPivot(@NotNull ShootPoint point)
    {
        if (configType == null)
            return null;
        for (int bank = 0; bank < 2; bank++)
        {
            List<ShootPoint> points = configType.shootPoints(bank == 1);
            Vec3[] pivots = modelShootPointPitchPivots[bank];
            for (int index = 0; index < points.size() && index < pivots.length; index++)
            {
                if (points.get(index) == point)
                    return pivots[index];
            }
        }
        return null;
    }

    /** Returns the model-aligned muzzle position for client-side diagnostics. */
    public Vec3 getDebugShootOrigin(@NotNull ShootPoint point)
    {
        return getShootOrigin(point);
    }

    /** As {@link #getDebugShootOrigin(ShootPoint)}, for one barrel of a multi-barrel point. */
    public Vec3 getDebugShootOrigin(@NotNull ShootPoint point, int barrel)
    {
        return getShootOrigin(point, barrel);
    }

    /** Returns the direction paired with a diagnostic muzzle position. */
    public Vec3 getDebugShootDirection(@NotNull ShootPoint point, boolean secondary)
    {
        return getShootDirection(point, secondary);
    }

    protected Vec3 getShootDirection(ShootPoint point, boolean secondary)
    {
        DriveableType type = initializedType();
        boolean fixed = secondary ? type.isFixedSecondaryFire() : type.isFixedPrimaryFire();
        com.flansmod.common.vector.Vector3f fixedAngle = secondary ? type.getSecondaryFireAngle() : type.getPrimaryFireAngle();
        EnumDriveablePart part = point.getRootPos().getPart();
        if (fixed)
        {
            Vec3 localDirection = attachmentModelLocal(fixedAngle);
            if (localDirection.lengthSqr() < 1.0E-8D)
                localDirection = attachmentModelLocal(new Vec3(1D, 0D, 0D));
            if (isTurretMountedPart(part))
            {
                localDirection = rotateTurretLocalDirection(localDirection, getTurretYaw(), getTurretPitch());
            }
            return modelLocalDirectionToWorld(localDirection).normalize();
        }
        if (type.isPilotAimed(secondary) && part != EnumDriveablePart.BARREL && getOperator() instanceof Player pilot && ofRiddenEntity(pilot.getVehicle()) == this)
            return pilot.getLookAngle();
        // A gun on a numbered turret stays where it is on the hull but fires where the driver aims, as in the legacy mod.
        if (EnumDriveablePart.isTurretPart(part))
            return aimedDirection(getTurretYaw(), getTurretPitch());
        return modelLocalDirectionToWorld(configuredModelLocal(new Vec3(1D, 0D, 0D))).normalize();
    }

    protected static boolean isTurretMountedPart(@Nullable EnumDriveablePart part)
    {
        return EnumDriveablePart.isTurretMounted(part);
    }

    /**
     * Apply the legacy vehicle model's barrel-pitch-then-turret-yaw hierarchy
     * to a vector that has already been converted to the driveable-local basis.
     */
    protected static Vec3 rotateTurretLocalDirection(@NotNull Vec3 vector, float yaw, float pitch)
    {
        return LegacyDriveableCoordinates.rotateTurretLocal(vector, yaw, pitch);
    }

    protected static Vec3 rotateBarrelPitchLocal(@NotNull Vec3 vector, float pitch)
    {
        return LegacyDriveableCoordinates.rotateBarrelPitchLocal(vector, pitch);
    }

    protected static Vec3 rotateTurretYawLocal(@NotNull Vec3 vector, float yaw)
    {
        return LegacyDriveableCoordinates.rotateTurretYawLocal(vector, yaw);
    }

    protected Vec3 turretPointToWorld(@NotNull Vec3 point, float yaw, float pitch)
    {
        Vec3 local = turretPointToLocal(point, yaw, pitch);
        return modelLocalToWorld(local);
    }

    private Vec3 turretPointToLocal(@NotNull Vec3 point, float yaw, float pitch)
    {
        return turretPointToLocal(point, yaw, pitch, null);
    }

    /** As above, pitching round {@code partPivot} when the point's own barrel section is known. */
    private Vec3 turretPointToLocal(@NotNull Vec3 point, float yaw, float pitch, @Nullable Vec3 partPivot)
    {
        if (configType == null)
            return point;
        Vec3 turretPivot = attachmentModelLocal(configType.getTurretOrigin());
        Vec3 barrelPivot = modelBarrelPitchPivot == null ? null : modelPivotToLocal(modelBarrelPitchPivot);
        Vec3 defaultPivot = barrelPivot != null ? barrelPivot : turretPivot;
        Vec3 pitchPivot = partPivot != null ? partPivot : defaultPivot;

        // The renderer pitches each barrel around its own model pivot first,
        // then yaws the complete turret around TurretOrigin.
        Vec3 pitched = rotateBarrelPitchLocal(point.subtract(pitchPivot), pitch).add(pitchPivot);
        Vec3 rotated = rotateTurretYawLocal(pitched.subtract(turretPivot), yaw).add(turretPivot);
        Vec3 configuredOffset = attachmentModelLocal(configType.getTurretOriginOffset());
        Vec3 originOffset = rotateTurretYawLocal(configuredOffset, yaw);
        return rotated.add(originOffset);
    }

    /**
     * Supplies the pitch pivot extracted from the client-side vehicle model:
     * blocks, as the model reports it, before ModelScale.
     */
    public void setModelBarrelPitchPivot(@Nullable Vec3 legacyPivot)
    {
        if (legacyPivot == null || ModelPivots.isPlausible(legacyPivot))
            modelBarrelPitchPivot = legacyPivot;
    }

    /**
     * Supplies, for each point of one weapon bank in bank order, the pivot of
     * the barrel section the point is built on, or {@code null} for the main gun's.
     */
    public void setModelShootPointPitchPivots(boolean secondary, @Nullable Vec3[] legacyPivots)
    {
        Vec3[] pivots = legacyPivots == null ? new Vec3[0] : legacyPivots.clone();
        for (int index = 0; index < pivots.length; index++)
        {
            if (pivots[index] != null && !ModelPivots.isPlausible(pivots[index]))
                pivots[index] = null;
        }
        modelShootPointPitchPivots[secondary ? 1 : 0] = pivots;
    }

    /** Supplies the registered gun-model pivot for one passenger seat. */
    public void setModelPassengerGunAimPivot(int seatIndex, @Nullable Vec3 legacyPivot)
    {
        if (seatIndex <= 0 || seatIndex >= modelPassengerGunAimPivots.length)
            return;
        if (legacyPivot == null || ModelPivots.isPlausible(legacyPivot))
            modelPassengerGunAimPivots[seatIndex] = legacyPivot;
    }

    /**
     * A seat gun's pivot in the same model-local frame as its mounted GunOrigin,
     * or {@code null} when neither a client nor the measured model supplies one.
     * Clients only report the gun they sit at, so the guns a captain fires from
     * the central control turn round the pivot measured while the content loaded.
     */
    @Nullable
    private Vec3 passengerGunPivotLocal(int seatIndex)
    {
        Vec3 pivot = seatIndex > 0 && seatIndex < modelPassengerGunAimPivots.length ? modelPassengerGunAimPivots[seatIndex] : null;
        if (pivot != null)
            return modelPivotToLocal(pivot);
        SeatInfo info = configType == null ? null : configType.getSeat(seatIndex);
        return info == null || info.getGunPivot() == null ? null : attachmentModelLocal(info.getGunPivot());
    }

    /**
     * A pivot read off the model, in the same model-local frame as the attachment
     * points turning round it. The renderer draws the model scaled by ModelScale
     * while type-file points are authored at that size, so the pivot is scaled alike.
     */
    private Vec3 modelPivotToLocal(@NotNull Vec3 legacyPivot)
    {
        float modelScale = configType == null ? 1F : Math.max(1.0E-4F, configType.getModelScale());
        return attachmentModelLocal(LegacyDriveableCoordinates.modelPixelsToTypeFile(legacyPivot.scale(modelScale), this instanceof Plane));
    }

    protected Vec3 aimedDirection(float yaw, float pitch)
    {
        Vec3 legacyForward = configuredModelLocal(new Vec3(1D, 0D, 0D));
        return modelLocalDirectionToWorld(rotateTurretLocalDirection(legacyForward, yaw, localAimPitch(pitch))).normalize();
    }

    /**
     * An aim pitch as the local pitch rotation needs it. Aim pitch is positive
     * downwards, and the rotation turns a ground vehicle's forward down for a
     * positive angle. An aircraft's forward is the opposite local direction,
     * which the same rotation turns up, so its sense is flipped
     * (as {@link LegacyDriveableCoordinates#renderedForwardPitch} does for the view).
     */
    protected float localAimPitch(float pitch)
    {
        return this instanceof Plane ? -pitch : pitch;
    }

    public int getWeaponHeat()
    {
        return entityData.get(DATA_WEAPON_HEAT);
    }

    public boolean isWeaponOverheated()
    {
        return entityData.get(DATA_WEAPON_OVERHEATED);
    }

    /** @return the deflector shield on its hull, or null when it has none or is a wreck */
    @Nullable
    public DriveableDeflector getDeflector()
    {
        return destroyed || getWreckAge() >= 0 ? null : deflector;
    }

    private void publishDeflector()
    {
        if (deflector != null && !level().isClientSide)
            entityData.set(DATA_DEFLECTOR, deflector.getState().pack());
    }

    private void publishWeaponHeat()
    {
        entityData.set(DATA_WEAPON_HEAT, weaponHeat.getHeat());
        entityData.set(DATA_WEAPON_OVERHEATED, weaponHeat.locked(initializedType().getOverheatLimit()));
    }

    private void recordWeaponHeat(int rounds)
    {
        DriveableType type = initializedType();
        if (weaponHeat.fired(rounds, type.getOverheatLimit(), type.getOverheatPenalty()) && StringUtils.isNotBlank(type.getOverheatSound()))
            PacketPlaySound.sendSoundPacket(this, 15D, type.getOverheatSound(), false);
        publishWeaponHeat();
    }

    /** The fancy camera kick, and the Labjac {@code cannonRecoil} punch for those close by, of a shot from the bank. */
    private void sendShotShakes(DriveableType type, boolean secondary, Vec3 from)
    {
        DriveableType.ScreenShake shake = type.screenShake(secondary);
        if (shake != null)
            PacketHandler.sendToAllAround(new PacketDriveableScreenShake(shake), from, type.getFancyScreenShakeRange(), level().dimension());
        int recoilPunch = type.cannonRecoilShake(secondary);
        if (recoilPunch > 0)
            PacketHandler.sendToAllAround(new PacketDriveableShakePunch(from, 0D, recoilPunch), from, DriveableType.CANNON_RECOIL_RANGE, level().dimension());
    }

    /** Plays the near and the distant shot of every kind of gun that fired, in a bank whose guns fire independently. */
    private void playGunSounds(boolean secondary, List<FiredMuzzle> fired)
    {
        List<ShootPoint> points = initializedType().shootPoints(secondary);
        Vec3 from = bankEffectPosition(secondary, fired);
        fired.stream().map(muzzle -> points.get(muzzle.pointIndex()).getRootPos()).filter(PilotGun.class::isInstance).map(gun -> ((PilotGun) gun).getType()).filter(Objects::nonNull).distinct()
            .forEach(gun ->
            {
                String shot = gun.getShootSound(null, false);
                if (StringUtils.isNotBlank(shot))
                    playShotSoundAt(from, gun.getGunSoundRange(), shot, true);
                if (StringUtils.isNotBlank(gun.getDistantShootSound()) && gun.getDistantSoundRange() > 0)
                    playShotSoundAt(from, gun.getDistantSoundRange(), gun.getDistantShootSound(), false);
            });
    }

    /** Whether only guns and launchers of attachments fired. They sound like themselves, since the driveable's own sound cannot suit both a bomb rack and a rocket tube. */
    private static boolean firedFromAttachments(DriveableType type, boolean secondary, List<FiredMuzzle> fired)
    {
        List<ShootPoint> points = type.shootPoints(secondary);
        return !fired.isEmpty() && fired.stream().map(muzzle -> points.get(muzzle.pointIndex()))
            .allMatch(point -> !point.getAttachment().isEmpty() && point.getRootPos() instanceof PilotGun gun && gun.getType() != null && StringUtils.isNotBlank(gun.getType().getShootSound(null, false)));
    }

    protected void playBankEffects(boolean secondary, List<FiredMuzzle> fired)
    {
        DriveableType type = initializedType();
        Vec3 from = bankEffectPosition(secondary, fired);
        String distantSound = secondary ? type.getDistantShootSoundSecondary() : type.getDistantShootSoundPrimary();
        if (StringUtils.isNotBlank(distantSound) && type.getDistantSoundRange() > 0)
            playShotSoundAt(from, type.getDistantSoundRange(), distantSound, false);
        ShotSound shot = shotSound(secondary);
        if (type.firesIndependently(secondary) || firedFromAttachments(type, secondary, fired))
            playGunSounds(secondary, fired);
        else if (StringUtils.isNotBlank(shot.name()))
        {
            if (!launchSoundPlayed[secondary ? 1 : 0])
                playShotSound(secondary, from);
            // The fork's simple screen shake rode on the shot sound, fading out to its range.
            int punch = type.simpleScreenShake(secondary);
            if (punch > 0)
                PacketHandler.sendToAllAround(new PacketDriveableShakePunch(from, shot.range(), punch), from, shot.range(), level().dimension());
        }
        if (fired.isEmpty())
            return;
        // The same shot event drives both authored particles and the flash at each fired barrel.
        PacketHandler.sendToAllAround(
            new PacketDriveableBankFired(getId(), secondary, fired.stream().mapToInt(FiredMuzzle::pointIndex).toArray(), fired.stream().mapToInt(FiredMuzzle::barrel).toArray()), from, shotEffectRange(),
            level().dimension());
    }

    /** The sound of a bank's shot and how far it is heard. */
    private record ShotSound(@Nullable String name, double range)
    {}

    private ShotSound shotSound(boolean secondary)
    {
        DriveableType type = initializedType();
        if (type.isReadWeaponsFromGunTypes() && isGunBank(secondary))
        {
            AmmoSelection selection = gunBankSelection(secondary);
            GunType gun = selection == null ? type.getPilotGunType(secondary) : selection.gunType();
            if (gun != null)
                return new ShotSound(gun.getShootSound(null, false), gun.getGunSoundRange());
        }
        return new ShotSound(type.shootSound(secondary), ModCommonConfig.get().gunFireSoundRange());
    }

    private void playShotSound(boolean secondary, Vec3 from)
    {
        ShotSound shot = shotSound(secondary);
        if (StringUtils.isBlank(shot.name()))
            return;
        playShotSoundAt(from, shot.range(), shot.name(), true);
        // Labjac loudCannon and earRape play the shot over again, each copy heard further, as the fork did.
        for (int copy = 1; copy <= 2 * initializedType().getLoudCannonLevel(); copy++)
            playShotSoundAt(from, shot.range() + 5D * copy, shot.name(), false);
    }

    /**
     * Draws the particles of a weapon bank that fired from the given shoot points, on this client.
     *
     * @param barrels
     *            the barrel of each point that fired, index for index; missing entries are barrel zero
     */
    public void spawnBankParticles(boolean secondary, int[] pointIndices, int[] barrels)
    {
        if (!level().isClientSide || configType == null)
            return;
        List<DriveableType.ShootParticle> particles = secondary ? configType.getShootParticlesSecondary() : configType.getShootParticlesPrimary();
        List<ShootPoint> points = configType.shootPoints(secondary);
        for (int fired = 0; fired < pointIndices.length; fired++)
        {
            int pointIndex = pointIndices[fired];
            if (pointIndex < 0 || pointIndex >= points.size())
                continue;
            ShootPoint point = points.get(pointIndex);
            int barrel = fired < barrels.length ? barrels[fired] : 0;
            Vec3 origin = getShootOrigin(point, barrel);
            spawnBankShotEffects(secondary, point, origin);
            EnumDriveablePart part = point.getRootPos().getPart();
            for (DriveableType.ShootParticle particle : particles)
            {
                Vec3 localDirection = configuredModelLocal(new Vec3(particle.x(), particle.y(), particle.z()));
                if (EnumDriveablePart.isTurretPart(part))
                    localDirection = rotateTurretLocalDirection(localDirection, getTurretYaw(), getTurretPitch());
                Vec3 direction = modelLocalDirectionToWorld(localDirection);
                ClientHooks.RENDER.spawnParticle(particle.name(), origin.x, origin.y, origin.z, direction.x, direction.y, direction.z, 1F);
            }
        }
    }

    private void spawnBankShotEffects(boolean secondary, ShootPoint point, Vec3 origin)
    {
        EnumWeaponType weapon = configType.weaponType(secondary);
        if (weapon == EnumWeaponType.GUN || weapon == EnumWeaponType.SHELL)
            ClientHooks.RENDER.weaponShotEffects(point.getRootPos() instanceof PilotGun gun ? gun.getType().getShortName() : "", origin, getDebugShootDirection(point, secondary), 1F,
                weapon == EnumWeaponType.SHELL);
    }

    /** Client visuals at the same fired barrel and aim used by the passenger projectile. */
    public void spawnPassengerParticles(int seatIndex, int barrel)
    {
        if (!level().isClientSide || configType == null)
            return;
        Seat seat = getSeat(seatIndex);
        SeatInfo info = configType.getSeat(seatIndex);
        if (seat == null || info == null || info.getGunType() == null || barrel < 0 || barrel >= info.getGunBarrelCount())
            return;
        Vec3 origin = getPassengerShootOrigin(seat, info, barrel);
        ClientHooks.RENDER.weaponShotEffects(info.getGunType().getShortName(), origin, getPassengerShootDirection(seatIndex), 1F, false);
        for (DriveableType.ShootParticle particle : configType.getShootParticlesPassenger(seatIndex))
        {
            Vec3 localDirection = configuredModelLocal(new Vec3(particle.x(), particle.y(), particle.z()));
            Vec3 direction = modelLocalDirectionToWorld(rotateTurretLocalDirection(localDirection, seat.getHullAimYaw(), localAimPitch(seat.getAimPitch())));
            Vec3 localOffset = configuredModelLocal(new Vec3(particle.forward(), particle.up(), 0D));
            Vec3 position = origin.add(modelLocalDirectionToWorld(rotateTurretLocalDirection(localOffset, seat.getHullAimYaw(), localAimPitch(seat.getAimPitch()))));
            ClientHooks.RENDER.spawnParticle(particle.name(), position.x, position.y, position.z, direction.x, direction.y, direction.z, 1F);
        }
    }

    protected void tickPassengerGuns()
    {
        centralGuns.tick(getOperator());
        centralGuns.findAimedPoint(this);
        loadLinesOfFire();
        for (int index = 0; index < seats.length; index++)
        {
            passengerShootDelay[index] = ShotCooldown.tick(passengerShootDelay[index]);
            passengerReloadTicks[index] = Math.max(0F, passengerReloadTicks[index] - 1F);
            Seat seat = seats[index];
            SeatInfo info = seat == null ? null : seat.getSeatInfo();
            GunType gun = info == null ? null : info.getGunType();
            if (passengerAmmoTracked)
                notePassengerRestock(index, gun, passengerGunAmmo(seat, info, gun));
            if (seat != null && info != null && gun != null && (isPartIntact(info.getPart()) || ModCommonConfig.gunsInDestroyedPartsWork()))
                operatePassengerGun(seat, info, gun, index);

            // Read back after firing, so the HUD and the next restock check both
            // see what the gun really has left this tick.
            ItemStack ammo = passengerGunAmmo(seat, info, gun);
            if (seat != null)
                publishSeatGunState(seat, gun, ammo, index);
            passengerAmmoItem[index] = ammo.isEmpty() ? null : ammo.getItem();
            passengerAmmoRounds[index] = ShootableItem.getTotalRounds(ammo);
        }
        passengerAmmoTracked = true;
    }

    /** Keeps the chunks loaded that the guns of a large hull fire from, as long as players man them, and those along their lines while they fire. */
    private void loadLinesOfFire()
    {
        if (!hasLargeHull() || !LineOfFireLoader.isDue(tickCount) || !(level() instanceof ServerLevel serverLevel))
            return;
        for (Seat seat : seats)
        {
            SeatInfo info = seat == null ? null : seat.getSeatInfo();
            if (info != null && info.getGunType() != null)
                addLinesOfFire(seat, info);
        }
        if (getOperator() instanceof Player)
            Stream.concat(mountedShootPoints(false).stream(), mountedShootPoints(true).stream()).forEach(point -> lineOfFire.addMuzzle(getShootOrigin(point, 0)));
        lineOfFire.load(serverLevel, getId());
    }

    /** Adds a seat's gun that a player fires, from the seat or from the controls. */
    private void addLinesOfFire(Seat seat, SeatInfo info)
    {
        Vec3 aimed = seat.getRiddenByEntity() == null ? centralGuns.getAimedPoint() : null;
        if (aimed == null && !(seat.getRiddenByEntity() instanceof Player))
            return;
        boolean firing = aimed != null && centralGuns.isTriggerHeld(getOperator());
        for (int barrel = 0; barrel < info.getGunBarrelCount(); barrel++)
        {
            Vec3 muzzle = getPassengerShootOrigin(seat, info, barrel);
            if (firing)
                lineOfFire.addLine(muzzle, aimed.add(aimed.subtract(muzzle).normalize().scale(LINE_OVERSHOOT)));
            else
                lineOfFire.addMuzzle(muzzle);
        }
    }

    /** Notes a shot of a large hull, so that the chunks ahead of it stay loaded while it fires on. */
    private void noteLineOfFire(Vec3 muzzle, Vec3 direction)
    {
        if (hasLargeHull())
            lineOfFire.addLine(muzzle, muzzle.add(direction.scale(Rangefinder.MAX_RANGE)));
    }

    /** What a seat's gun would fire for its occupant: mostly what sits in its ammunition slot; nothing when the seat mounts none. */
    private ItemStack passengerGunAmmo(@Nullable Seat seat, @Nullable SeatInfo info, @Nullable GunType gun)
    {
        int ammoSlot = info == null ? -1 : info.getGunnerID();
        if (gun == null || ammoSlot < 0)
            return ItemStack.EMPTY;
        return gunRound(initializedData().getAmmo(ammoSlot), gun, seat == null ? null : seat.getRiddenByEntity());
    }

    /**
     * Holds a seat gun up for a reload when its ammunition slot is restocked, as a
     * driver's gun bank is: loading a belt into an empty gun, or topping it up, is
     * what the reload stands for. Firing never counts, since the snapshot this is
     * compared with is taken after each tick's shots.
     */
    private void notePassengerRestock(int index, @Nullable GunType gun, ItemStack ammo)
    {
        if (ammo.isEmpty())
            return;
        int rounds = ShootableItem.getTotalRounds(ammo);
        if (ammo.getItem() == passengerAmmoItem[index] && rounds <= passengerAmmoRounds[index])
            return;
        // The capacity to count down from is what went into the slot at this
        // restock, so a gunner reads 247/300 of the belt they actually have.
        passengerMagazineCapacity[index] = rounds;
        if (gun != null && validGunAmmo(ammo, gun))
            beginPassengerReload(index, gun, magazineSize(ammo, 0));
    }

    /** A seat gun answers to its occupant's trigger, and with nobody in the seat or as a shared gun to the driver's {@link CentralGunControl}. */
    private void operatePassengerGun(Seat seat, SeatInfo info, GunType gun, int index)
    {
        if (seat.getRiddenByEntity() != null)
        {
            boolean driverFires = centralGuns.firesShared(this, seat);
            tickPassengerGunFire(seat, info, gun, index, driverFires || seat.isInputDown(DriveableInput.PRIMARY_FIRE),
                driverFires && passengerBurstRemaining[index] <= 0 || seat.isInputRising(DriveableInput.PRIMARY_FIRE));
            return;
        }
        if (centralGuns.operate(this, seat))
        {
            // The guns come to bear one after another while the key is held, so each keeps firing as fast as it can, whatever its mode.
            tickPassengerGunFire(seat, info, gun, index, true, passengerBurstRemaining[index] <= 0);
            return;
        }
        passengerHeldTicks[index] = 0;
        passengerBurstRemaining[index] = 0;
    }

    /** Fires a seat gun for as long as its trigger and its cadence allow this tick. */
    private void tickPassengerGunFire(Seat seat, SeatInfo info, GunType gun, int index, boolean held, boolean rising)
    {
        passengerHeldTicks[index] = held ? passengerHeldTicks[index] + 1 : 0;
        EnumFireMode mode = gun.getFireMode(null);
        if (mode == EnumFireMode.BURST && rising)
            passengerBurstRemaining[index] = Math.max(1, gun.getNumBurstRounds());
        // A seat gun keeps the cadence its GunType declares, sub-tick rates
        // included, so a mounted minigun fires as fast here as it does in
        // a player's hands.
        while (ShotCooldown.isReady(passengerShootDelay[index]) && shouldFire(mode, held, rising, passengerHeldTicks[index], passengerBurstRemaining[index]))
        {
            float before = passengerShootDelay[index];
            if (!firePassengerGun(seat, info, gun, index))
                break;
            // A shot that began a reload already set the wait, which a single-round gun may have shortened.
            if (passengerRoundsFired[index] != 0)
                passengerShootDelay[index] = Math.max(passengerShootDelay[index], ShotCooldown.charge(before, gun.getShootDelay(null)));
            if (mode == EnumFireMode.BURST && passengerBurstRemaining[index] > 0)
                --passengerBurstRemaining[index];
            if (mode == EnumFireMode.SEMIAUTO)
                break;
        }
    }

    /**
     * Tells a seat what its gunner's HUD should say: what is loaded, how much the
     * gun has left to fire and how long until it may fire again. A seat mounting
     * no gun reports -1 rounds, which is how the HUD knows to say nothing at all.
     */
    private void publishSeatGunState(Seat seat, @Nullable GunType gun, ItemStack ammo, int index)
    {
        if (gun == null || seat.getSeatInfo() == null || seat.getSeatInfo().getGunnerID() < 0)
        {
            seat.setGunState(-1, 0, 0, Component.empty());
            return;
        }
        int rounds = ShootableItem.getTotalRounds(ammo);
        if (!passengerAmmoTracked)
            passengerMagazineCapacity[index] = rounds;
        // Creative firing never consumes the item, but it still counts rounds
        // towards the next reload. Clamping by that count lets a creative gunner
        // watch the belt run down as a survival one does, which is how the
        // driver's gun banks already report.
        int magazineLeft = Math.max(0, passengerMagazineCapacity[index] - passengerRoundsFired[index]);
        int reloadTicks = ShotCooldown.hudReloadTicks(passengerReloadTicks[index], passengerShootDelay[index], gun.getShootDelay(null));
        seat.setGunState(Math.min(rounds, magazineLeft), passengerMagazineCapacity[index], reloadTicks,
            ammo.isEmpty() ? Component.empty() : ammo.getHoverName());
    }

    /** Who answers for a seat gun's shot: its gunner, or whoever is at the controls for an empty seat or a shared gun that only they fire. */
    @Nullable
    private LivingEntity seatGunAttacker(Seat seat)
    {
        boolean driverAlone = centralGuns.firesShared(this, seat) && !seat.isInputDown(DriveableInput.PRIMARY_FIRE);
        return !driverAlone && seat.getRiddenByEntity() instanceof LivingEntity gunner ? gunner : getOperator();
    }

    /** One shot from a seat gun. Returns false when the seat had nothing to fire. */
    private boolean firePassengerGun(Seat seat, SeatInfo info, GunType gun, int index)
    {
        if (isSeatGunLocked(index) || isFollowingHook() || configType != null && weaponHeat.locked(configType.getOverheatLimit()) || ticksRepairing > 0 || !epicShipWeaponsAllowed())
            return false;
        DriveableData data = initializedData();
        int ammoSlot = info.getGunnerID();
        if (ammoSlot < 0)
            return false;
        ItemStack ammo = passengerGunAmmo(seat, info, gun);
        if (!validGunAmmo(ammo, gun) || !(ammo.getItem() instanceof ShootableItem shootable))
            return false;
        if (PlatformEvents.postCancellable(new GunFiredEvent(this)))
            return false;

        ShootableType shootableType = shootable.getConfigType();
        FireableGun fireable = new FireableGun(gun);
        LivingEntity attacker = seatGunAttacker(seat);
        // A twin or quad seat gun takes its barrels in turn, keeping the gun's own cadence.
        int barrel = index < passengerBarrelIndices.length ? Math.floorMod(passengerBarrelIndices[index], info.getGunBarrelCount()) : 0;
        if (index < passengerBarrelIndices.length)
            passengerBarrelIndices[index] = (barrel + 1) % info.getGunBarrelCount();
        Vec3 origin = getPassengerShootOrigin(seat, info, barrel);
        Vec3 direction = passengerShotDirection(seat, info, origin);
        boolean creative = SparedAmmunition.spares(attacker) || issuedAmmunition.contains(ammo);
        ShootingHelper.fireWeapon(level(), fireable, shootableType, gun.getNumBullets(null, shootableType), origin, direction, this, attacker, ShootableItem.getRoundsFired(ammo), () ->
        {
            if (!creative)
            {
                Item ammoItem = ammo.getItem();
                ShootableItem.consumeRound(ammo);
                boolean depleted = !ShootableItem.hasRoundsLeft(ammo);
                data.setAmmo(ammoSlot, depleted ? ItemStack.EMPTY : ammo);
                if (depleted)
                    refillWeaponSlot(AmmoBank.AMMO, ammoSlot, ammoItem);
                acknowledgeInternalWeaponInventoryChange();
            }
        });
        String sound = gun.getShootSound(null, !ShootableItem.hasRoundsLeft(ammo));
        Vec3 heardFrom = shotEffectPosition(origin);
        playSeatGunSounds(gun, sound, heardFrom);
        PacketHandler.sendToAllAround(new PacketDriveablePassengerFired(getId(), index, barrel), heardFrom, shotEffectRange(), level().dimension());
        noteLineOfFire(origin, direction);
        recordWeaponHeat(1);
        reloadPassengerGun(index, gun, ammo);
        return true;
    }

    /**
     * Counts a round out of a seat gun and makes its gunner wait out the gun's
     * reload once the magazine is spent, exactly as the same gun would in their
     * hands; see {@link GunHandlingTiming#reloadWait}.
     */
    private void reloadPassengerGun(int index, GunType gun, ItemStack fired)
    {
        if (index < 0 || index >= passengerShootDelay.length || index >= passengerRoundsFired.length)
            return;
        if (!magazineSpent(++passengerRoundsFired[index], magazineSize(fired, 0), fired))
            return;
        beginPassengerReload(index, gun, magazineSize(fired, 0));
    }

    /** Makes a seat gun's crew wait out the gun's reload; see {@link GunHandlingTiming#reloadWait}. */
    private void beginPassengerReload(int index, GunType gun, int magazineRounds)
    {
        passengerRoundsFired[index] = 0;
        float reload = GunHandlingTiming.reloadWait(gun.getReloadTime(), gun.getShootDelay(null), magazineRounds);
        passengerShootDelay[index] = Math.max(passengerShootDelay[index], reload);
        passengerReloadTicks[index] = Math.max(passengerReloadTicks[index], reload);
        String reloadSound = gun.getReloadSound(null);
        if (StringUtils.isNotBlank(reloadSound))
        {
            Vec3 gunPosition = getPassengerGunCentre(index);
            playShotSoundAt(shotEffectPosition(gunPosition == null ? position() : gunPosition), gun.getReloadSoundRange(), reloadSound, false);
        }
    }

    /**
     * Where a shot is heard and seen from: the middle of the driveable, but the gun itself on a large hull, whose middle
     * may be hundreds of blocks away.
     */
    private Vec3 shotEffectPosition(Vec3 muzzle)
    {
        return hasLargeHull() ? muzzle : position();
    }

    /** As {@link #shotEffectPosition}, for the muzzles of a bank that fired, or all of them before the shot. */
    private Vec3 bankEffectPosition(boolean secondary, List<FiredMuzzle> fired)
    {
        if (!hasLargeHull())
            return position();
        List<ShootPoint> points = initializedType().shootPoints(secondary);
        Stream<Vec3> origins = fired.isEmpty() ? points.stream().map(this::getShootOrigin) : fired.stream().map(muzzle -> getShootOrigin(points.get(muzzle.pointIndex()), muzzle.barrel()));
        List<Vec3> muzzles = origins.toList();
        return muzzles.isEmpty() ? position() : muzzles.stream().reduce(Vec3.ZERO, Vec3::add).scale(1D / muzzles.size());
    }

    /** How far away players are told of a shot, in blocks. The crew of a large hull sees guns fire at its other end. */
    private double shotEffectRange()
    {
        return hasLargeHull() ? Rangefinder.MAX_RANGE + configType.getHullReach() : 128D;
    }

    private void playSeatGunSounds(GunType gun, @Nullable String shot, Vec3 from)
    {
        if (StringUtils.isNotBlank(shot))
            playShotSoundAt(from, gun.getGunSoundRange(), shot, true);
        if (StringUtils.isNotBlank(gun.getDistantShootSound()) && gun.getDistantSoundRange() > 0)
            playShotSoundAt(from, gun.getDistantSoundRange(), gun.getDistantShootSound(), false);
    }

    private void playShotSoundAt(Vec3 position, double range, String sound, boolean distort)
    {
        PacketPlaySound.sendSoundPacket(position, range, level().dimension(), sound, distort, this);
    }

    /** The middle of the muzzles of a passenger's gun, or of its whole battery; null for a seat without one. */
    @Nullable
    public Vec3 getPassengerGunCentre(int seatIndex)
    {
        Seat seat = getSeat(seatIndex);
        SeatInfo info = configType == null ? null : configType.getSeat(seatIndex);
        if (seat == null || info == null || info.getGunType() == null)
            return null;
        Vec3 sum = Vec3.ZERO;
        int barrels = info.getGunBarrelCount();
        for (int barrel = 0; barrel < barrels; barrel++)
            sum = sum.add(getPassengerShootOrigin(seat, info, barrel));
        return sum.scale(1D / barrels);
    }

    /** Where a shot of a passenger's gun goes: along the gun, but from the guns of a battery, which stand apart, to the one point they aim at together. */
    private Vec3 passengerShotDirection(Seat seat, SeatInfo info, Vec3 muzzle)
    {
        Vec3 direction = aimedDirection(seat.getHullAimYaw(), seat.getAimPitch());
        Vec3 centre = info.isBattery() ? getPassengerGunCentre(seat.getSeatIndex()) : null;
        if (centre == null)
            return direction;
        Vec3 aimed = seat.getRiddenByEntity() == null ? centralGuns.getAimedPoint() : null;
        if (aimed == null)
            aimed = new Rangefinder().aimedPoint(this, centre, direction);
        return converge(muzzle, centre, direction, centre.distanceTo(aimed));
    }

    /** The direction from one gun of a battery to the point the battery aims at, far enough away for no shot to leave its barrel at a visible angle. */
    static Vec3 converge(Vec3 muzzle, Vec3 centre, Vec3 direction, double range)
    {
        double distance = Math.max(range, MIN_CONVERGENCE * muzzle.distanceTo(centre));
        return centre.add(direction.scale(distance)).subtract(muzzle).normalize();
    }

    /**
     * Current muzzle position of one barrel of a passenger's gun, shared by
     * firing and debug rendering; a single gun has only barrel zero.
     */
    @Nullable
    public Vec3 getPassengerShootOrigin(int seatIndex, int barrel)
    {
        Seat seat = getSeat(seatIndex);
        SeatInfo info = configType == null ? null : configType.getSeat(seatIndex);
        return seat == null || info == null || info.getGunType() == null ? null : getPassengerShootOrigin(seat, info, barrel);
    }

    /** Current passenger firing direction for client-side diagnostics. */
    @Nullable
    public Vec3 getPassengerShootDirection(int seatIndex)
    {
        Seat seat = getSeat(seatIndex);
        SeatInfo info = configType == null ? null : configType.getSeat(seatIndex);
        return seat == null || info == null || info.getGunType() == null ? null : aimedDirection(seat.getHullAimYaw(), seat.getAimPitch());
    }

    /**
     * Muzzle position of a passenger's gun.
     *
     * <p>
     * GunOrigin is authored in the same legacy frame as the seat it belongs
     * to, so it takes the same basis conversion. Skipping the lateral mirror
     * put every passenger gun on the wrong side of the hull, which is the
     * long-standing "GunOrigin is not positioned correctly" fault.
     * </p>
     *
     * <p>
     * GunOrigin is where the muzzle sits with the gun at rest. Once the
     * model's pivot for the gun is known, the muzzle is carried round that
     * pivot by the seat's aim, exactly as the drawn gun is, so a GunOrigin
     * placed on the pivot itself still fires from one fixed point. Without a
     * pivot the point stays fixed, which is the legacy behaviour.
     * </p>
     *
     * <p>
     * Each barrel of a twin or quad gun sits at its own offset from GunOrigin
     * and turns round the same pivot, so the barrels keep their places as the gun aims.
     * With {@code SeparateGunMounts} each turns in a mount of its own instead.
     * </p>
     */
    private Vec3 getPassengerShootOrigin(@NotNull Seat seat, @NotNull SeatInfo info, int barrel)
    {
        Vec3 muzzle = gunOriginModelLocal(info.getGunOrigin(barrel));
        if (HandheldGunMount.isMounted(info))
        {
            Vec3 aimed = HandheldGunMount.aim(muzzle, attachmentModelLocal(info.getHandheldGun().getPivot()), attachmentModelLocal(info.getHandheldGun().getAxis()), seat.getAimYaw(),
                localAimPitch(seat.getAimPitch()));
            return modelLocalToWorld(isTurretFramedSeat(seat) ? turretPointToLocal(aimed, getTurretYaw(), 0F) : aimed);
        }
        Vec3 pivot = passengerGunPivotLocal(seat.getSeatIndex());
        if (info.getAuthoredBarrels() > 0)
            pivot = gunOriginModelLocal(info.getGunOrigin());
        if (pivot == null)
            return modelLocalToWorld(muzzle);
        pivot = info.mountOf(pivot.add(attachmentModelLocal(info.getBatteryOffset(barrel))), muzzle);

        // Aircraft draw seat guns turned half round from their rest pose
        // (ModelDriveable.registeredGunAngles), so an aircraft gun rests aiming aft.
        float restYaw = this instanceof Plane ? 180F : 0F;
        Vec3 aimed = LegacyDriveableCoordinates.aimAroundPivot(muzzle, pivot, restYaw, seat.getAimYaw(), localAimPitch(seat.getAimPitch()));
        // A vehicle draws the guns on its turret inside the turret transform and
        // their aim is relative to the turret, so the whole aimed gun rides it round.
        if (isTurretFramedSeat(seat))
            aimed = turretPointToLocal(aimed, getTurretYaw(), 0F);
        return modelLocalToWorld(aimed);
    }

    /**
     * World position an authored {@code GunOrigin} resolves to with the gun at
     * rest. Exposed so diagnostics can place a marker on a candidate value that
     * no seat holds yet.
     */
    public Vec3 getGunOriginWorldPosition(@NotNull com.flansmod.common.vector.Vector3f gunOrigin)
    {
        return modelLocalToWorld(gunOriginModelLocal(gunOrigin));
    }

    /** A GunOrigin in the model-local frame, lifted by the legacy mounted-gunner offset. */
    private Vec3 gunOriginModelLocal(@NotNull com.flansmod.common.vector.Vector3f gunOrigin)
    {
        return attachmentModelLocal(gunOrigin).add(0D, PASSENGER_GUN_MOUNTED_OFFSET, 0D);
    }

    protected enum AmmoBank
    {
        AMMO, BOMB, MISSILE
    }
    protected record AmmoSelection(AmmoBank bank, int slot, ItemStack stack, @Nullable GunType gunType)
    {}

    protected void updateLifetime()
    {
        if (hasDriveableOccupant())
            ticksSinceUsed = 0;
        else
            ++ticksSinceUsed;
        int lifeSeconds = getLifetimeSeconds();
        if (lifeSeconds > 0 && ticksSinceUsed > lifeSeconds * 20 && !DriveableUseRules.isKept(this))
        {
            suppressDrops = true;
            discard();
        }
    }

    protected int getLifetimeSeconds()
    {
        if (this instanceof Plane)
            return FlansMod.teamsManager.getPlaneLife();
        if (this instanceof Mecha)
            return FlansMod.teamsManager.getMechaLife();
        return FlansMod.teamsManager.getVehicleLife();
    }

    public void markUsed()
    {
        ticksSinceUsed = 0;
    }

    protected void updatePartState()
    {
        if (driveableData == null)
            return;
        for (DriveablePart part : driveableData.getParts().values())
        {
            boolean wasDestroyed = part.isDestroyed();
            part.tick();
            if (!wasDestroyed && part.isDestroyed() || part.isDestroyed() && !destroyedParts.contains(part.getType()))
                onPartDestroyed(part.getType());
            updatePartEnvironment(part);
        }
    }

    private void updatePartEnvironment(DriveablePart part)
    {
        CollisionBox box = part.getBox();
        if (box == null)
            return;
        Vec3 centre = partFrameToWorld(boxCentre(box));
        BlockPos position = BlockPos.containing(centre);
        if (part.isOnFire())
        {
            if (level().getFluidState(position).is(FluidTags.WATER) || level().isRaining() && random.nextInt(40) == 0)
                part.extinguish();
        }
        else if (level().getFluidState(position).is(FluidTags.LAVA))
            part.damage(0F, true);
    }

    /**
     * World position of a point given as shares of a part box's extent, following the turret for turret-mounted
     * parts as the model draws them.
     *
     * @param fx
     *            share along the box's width, from 0 to 1, like {@code fy} and {@code fz}
     */
    public Vec3 partPointToWorld(@NotNull DriveablePart part, double fx, double fy, double fz)
    {
        CollisionBox box = part.getBox();
        if (box == null)
            return position();
        AABB bounds = partBoxModelLocal(box);
        Vec3 local = new Vec3(Mth.lerp(fx, bounds.minX, bounds.maxX), Mth.lerp(fy, bounds.minY, bounds.maxY), Mth.lerp(fz, bounds.minZ, bounds.maxZ));
        Vec3 hull = DriveableProjectileCollision.partPointToHullLocal(local, part.getType(), getTurretYaw(), getTurretPitch(), getCollisionTurretPivot(), getCollisionTurretOffset());
        return modelLocalToWorld(hull);
    }

    protected static Vec3 boxCentre(CollisionBox box)
    {
        com.flansmod.common.vector.Vector3f centre = box.getCentre();
        return new Vec3(centre.x, centre.y, centre.z);
    }

    protected void syncChangedPartState()
    {
        if (level().isClientSide || driveableData == null || isRemoved())
            return;
        List<DriveablePart> changed = new ArrayList<>();
        for (DriveablePart part : driveableData.getParts().values())
        {
            int ordinal = part.getType().ordinal();
            byte flags = (byte) ((part.isOnFire() ? 1 : 0) | (part.isDead() ? 2 : 0));
            if (!partSyncInitialized || Float.floatToIntBits(syncedPartHealth[ordinal]) != Float.floatToIntBits(part.getHealth()) || syncedPartFireTicks[ordinal] != part.getFireTime()
                || syncedPartFlags[ordinal] != flags)
            {
                changed.add(part);
                syncedPartHealth[ordinal] = part.getHealth();
                syncedPartFireTicks[ordinal] = part.getFireTime();
                syncedPartFlags[ordinal] = flags;
            }
        }
        partSyncInitialized = true;
        if (!changed.isEmpty())
            // Everyone who can see the driveable, not just those within 192 blocks: a client that
            // missed a change would keep stale part health and draw the wrong fire and smoke.
            PacketHandler.sendToTracking(new PacketDriveableDamage(getId(), changed), this);
    }

    /**
     * Wears every part down to a share of its hit points, as a wreck that can still be repaired: no part is destroyed by
     * it. The next tick sends the parts to clients. Server side.
     */
    public void wearDown(float share)
    {
        if (level().isClientSide || !Float.isFinite(share))
            return;
        float kept = Mth.clamp(share, 0F, 1F);
        for (DriveablePart part : initializedData().getParts().values())
        {
            if (part.getMaxHealth() <= 0F || part.isDestroyed())
                continue;
            float target = Math.max(1F, part.getMaxHealth() * kept);
            if (part.getHealth() > target)
                part.wear(part.getHealth() - target);
        }
    }

    /** Send the saved server state to a newly tracking player, even if no part changed this tick. */
    public void sendPartStateTo(@NotNull ServerPlayer player)
    {
        if (!level().isClientSide && driveableData != null)
            PacketHandler.sendTo(new PacketDriveableDamage(getId(), new ArrayList<>(driveableData.getParts().values())), player);
    }

    /** Applies a validated server snapshot without running destructive gameplay effects on the client. */
    public void applyPartNetworkState(int[] ordinals, float[] health, int[] fireTicks, byte[] flags)
    {
        if (!level().isClientSide || driveableData == null || ordinals == null || health == null || fireTicks == null || flags == null)
            return;
        int count = Math.min(Math.min(ordinals.length, health.length), Math.min(fireTicks.length, flags.length));
        EnumDriveablePart[] values = EnumDriveablePart.values();
        List<EnumDriveablePart> shotOff = new ArrayList<>();
        for (int index = 0; index < count; index++)
        {
            int ordinal = ordinals[index];
            if (ordinal < 0 || ordinal >= values.length || !Float.isFinite(health[index]))
                continue;
            DriveablePart part = driveableData.getPart(values[ordinal]);
            if (part == null)
                continue;
            boolean wasDestroyed = part.isDestroyed();
            part.applyNetworkState(health[index], Math.max(0, fireTicks[index]), (flags[index] & 1) != 0, (flags[index] & 2) != 0);
            if (part.isDestroyed())
                destroyedParts.add(part.getType());
            else
            {
                destroyedParts.remove(part.getType());
                cosmeticallyDetached.remove(part.getType());
            }
            if (partStateReceived && !wasDestroyed && part.isDestroyed() && part.getType() != EnumDriveablePart.CORE)
                shotOff.add(part.getType());
        }
        if (isWreck())
            // A turret the cook-off has thrown off already flies on its own; the server only confirms its loss.
            shotOff.removeIf(this::isThrownOff);
        // The first state a client is sent is how the driveable already was, not something happening now.
        partStateReceived = true;
        if (!shotOff.isEmpty())
            ClientHooks.RENDER.onDriveablePartsDestroyed(this, shotOff);
    }

    /**
     * Runs the engine sounds on the client, where they can be looped by the sound engine and follow
     * the vehicle.
     * <p>
     * Sending a fresh sound from the server once per repetition, as this used to do, left the sound
     * behind at the position the vehicle had when the packet was sent, and started each repetition a
     * network round trip late, so a moving vehicle could outrun its own engine sound. Everything this
     * needs is already synchronised: {@link #isEngineHeard()} follows {@link #isEngineActive()}, which carries {@code FLAG_ENGINE} and
     * {@link #getThrottle()} its own data value, so the client reaches the same state on its own.
     */
    protected void tickEngineSounds()
    {
        if (configType == null)
            return;

        boolean engineActive = isEngineHeard();
        // The server already requires a rider (or autonomous command) to keep the engine active.
        // Remote clients may not have resolved the driver seat yet, so use the synced engine flag.
        boolean active = engineActive;
        boolean loaded = isEngineLoadedWithoutThrottle();
        // Each switch between the driving and idle loops starts the new one from its beginning, so a throttle
        // that drops to zero for a moment, as an NPC driver's or a helicopter collective's often does, keeps
        // the driving loop instead of cutting to idle and back.
        if (active && (Math.abs(getThrottle()) > 0.001F || loaded))
            engineLoopHoldTicks = ENGINE_LOOP_HOLD_TICKS;
        else if (!active)
            engineLoopHoldTicks = 0;
        else if (engineLoopHoldTicks > 0)
            --engineLoopHoldTicks;
        boolean throttled = active && engineLoopHoldTicks > 0;

        if (startSoundTicks > 0)
            --startSoundTicks;

        if (engineActive && !wasEngineActive && !runsOnWithoutDriver() && StringUtils.isNotBlank(configType.getEngineStartupSound()))
        {
            ClientHooks.SOUND.playEntitySound(this, configType.getEngineStartupSound(), Math.max(1, configType.getStartSoundRange()));
            startSoundTicks = Math.max(1, configType.getEngineStartupSoundLength());
        }
        if (!engineActive)
            startSoundTicks = 0;
        wasEngineActive = engineActive;

        // The engine and idle loops share a channel because they never play together, so switching
        // between them replaces the running loop instead of layering a second one on top.
        String engineLoop = null;
        boolean varyPitch = false;
        if (throttled)
        {
            engineLoop = configType.getEngineSound();
            varyPitch = true;
        }
        else if (active)
        {
            engineLoop = configType.getEngineIdleLoopSound();
            if (configType.usesEngineSoundAsIdleLoop())
                varyPitch = true;
        }
        if (startSoundTicks > 0)
            engineLoop = null;
        ClientHooks.SOUND.setLoopingEntitySound(this, SOUND_CHANNEL_ENGINE, engineLoop, Math.max(1, configType.getEngineSoundRange()), varyPitch);

        String reverseLoop = active && getThrottle() < -0.05F ? configType.getBackSound() : null;
        ClientHooks.SOUND.setLoopingEntitySound(this, SOUND_CHANNEL_REVERSE, reverseLoop, Math.max(1, configType.getBackSoundRange()), false);
    }

    /** Whether the engine can be heard, which for some goes on without anybody aboard. */
    public boolean isEngineHeard()
    {
        return isEngineActive();
    }

    /** Whether the engine runs with or without a driver now, so that nothing is heard of it starting or stopping when one comes or leaves. */
    protected boolean runsOnWithoutDriver()
    {
        return false;
    }

    /**
     * Whether the engine is working although the throttle is closed, such as a tracked vehicle
     * pivoting on the spot, so the driving loop plays instead of the idle loop. Client side only.
     */
    protected boolean isEngineLoadedWithoutThrottle()
    {
        return false;
    }

    protected void updateRiderVisibility()
    {
        if (configType == null)
            return;
        List<Entity> currentRiders = new ArrayList<>(getPassengers());
        for (Seat seat : seats)
        {
            if (seat != null)
                currentRiders.addAll(seat.getPassengers());
        }
        for (Entity rider : currentRiders)
        {
            if (isRiderHiddenByDriveable(rider) && !rider.isInvisible())
            {
                ridersHiddenByDriveable.put(rider.getUUID(), rider);
                rider.setInvisible(true);
            }
        }
        ridersHiddenByDriveable.entrySet().removeIf(entry ->
        {
            Entity rider = entry.getValue();
            if (isRiderHiddenByDriveable(rider) && currentRiders.contains(rider) && rider.isAlive())
                return false;
            if (!rider.isRemoved())
                rider.setInvisible(false);
            return true;
        });
    }

    /** Whether the rider sits in a driveable that hides its occupants, including their armor and held items. */
    public static boolean isRiderHiddenByDriveable(Entity rider)
    {
        Entity vehicle = rider.getVehicle();
        Driveable driveable = vehicle instanceof Seat seat ? seat.getDriveable() : null;
        if (driveable == null && vehicle instanceof Driveable direct)
            driveable = direct;
        if (driveable == null)
            return false;
        DriveableType type = driveable.getConfigType();
        int seatIndex = vehicle instanceof Seat seat && seat.getSeatInfo() != null ? seat.getSeatInfo().getId() : 0;
        return type != null && type.hidesOccupants(driveable.isDoorOpen(), seatIndex);
    }

    protected void restoreRiderVisibility()
    {
        for (Entity rider : ridersHiddenByDriveable.values())
        {
            if (!rider.isRemoved())
                rider.setInvisible(false);
        }
        ridersHiddenByDriveable.clear();
    }

    public int getLockOnTargetId()
    {
        return entityData.get(DATA_LOCK_TARGET);
    }

    @Nullable
    public Entity getLockOnTarget()
    {
        if (lockOnTarget != null && lockOnTarget.isAlive() && lockOnTarget.getId() == getLockOnTargetId())
            return lockOnTarget;
        lockOnTarget = level().getEntity(getLockOnTargetId());
        return lockOnTarget != null && lockOnTarget.isAlive() ? lockOnTarget : null;
    }

    protected void updateLockOnTargeting()
    {
        LivingEntity controller = getOperator();
        if (configType == null || !hasLockOnCapability() || controller == null)
        {
            clearLockOnTarget();
            return;
        }
        if (lockOnSoundDelay > 0)
            --lockOnSoundDelay;
        if (tickCount % 5 != 0)
        {
            if (!isValidLockOnTarget(lockOnTarget, controller, false))
                clearLockOnTarget();
            return;
        }

        double range = Mth.clamp(configType.getMaxRangeLockOn(), 1, 512);
        Vec3 origin = getSeatWorldPosition(0);
        Vec3 look = getDriverAimDirection();
        double minimumDot = Math.cos(Math.toRadians(Mth.clamp(configType.getCanLockOnAngle(), 0, 180)));
        boolean earlyInfrared = loadsEarlyInfraredMissile();
        Entity best = null;
        double bestScore = -Double.MAX_VALUE;
        for (Entity candidate : level().getEntities(this, getBoundingBox().inflate(range), entity -> entity.isAlive() && !isPartOfThis(entity) && matchesLockOnCategory(entity)))
        {
            if (!isValidLockOnTarget(candidate, controller, true))
                continue;
            Vec3 toTarget = targetCentre(candidate).subtract(origin);
            double distanceSquared = toTarget.lengthSqr();
            if (distanceSquared < 1.0E-6D || distanceSquared > range * range)
                continue;
            double dot = look.dot(toTarget.normalize());
            if (dot < minimumDot || earlyInfrared && !InfraredSeeker.seesExhaust(look, ImmersiveVehicles.targetVelocity(candidate)))
                continue;
            double score = dot * 4D - Math.sqrt(distanceSquared) / range;
            if (score > bestScore)
            {
                bestScore = score;
                best = candidate;
            }
        }
        if (best != null && !hasLineOfSight(origin, targetCentre(best), controller))
            best = null;

        if (best != lockOnTarget)
            lockOnSoundDelay = 0;
        lockOnTarget = best;
        entityData.set(DATA_LOCK_TARGET, best == null ? -1 : best.getId());
        if (best != null && lockOnSoundDelay <= 0)
        {
            if (StringUtils.isNotBlank(configType.getLockOnSound()))
                PacketPlaySound.sendSoundPacket(controller, ModCommonConfig.get().vehicleLockOnSoundRange(), configType.getLockOnSound(), false);
            if (best instanceof Driveable target && target.getConfigType() != null && StringUtils.isNotBlank(target.getConfigType().getLockingOnSound()))
                PacketPlaySound.sendSoundPacket(target, Math.max(1, target.getConfigType().getLockedOnSoundRange()), target.getConfigType().getLockingOnSound(), false);
            lockOnSoundDelay = Math.max(1, configType.getLockOnSoundTime());
        }
    }

    /** Whether either bank has an early heat seeker loaded, which only locks on from behind, as in the Labjac fork. */
    private boolean loadsEarlyInfraredMissile()
    {
        for (boolean secondary : new boolean[]{false, true})
        {
            AmmoSelection selection = selectDriverWeaponAmmo(secondary);
            if (selection != null && selection.stack().getItem() instanceof ShootableItem item && item.getConfigType() instanceof BulletType bullet && bullet.isEarlyInfrared())
                return true;
        }
        return false;
    }

    protected boolean hasLockOnCapability()
    {
        return configType != null
            && (configType.isLockOnToPlanes() || configType.isLockOnToVehicles() || configType.isLockOnToMechas() || configType.isLockOnToPlayers() || configType.isLockOnToLivings());
    }

    protected boolean matchesLockOnCategory(Entity entity)
    {
        return configType != null && (configType.isLockOnToMechas() && entity instanceof Mecha || configType.isLockOnToVehicles() && (entity instanceof Vehicle || ModUtils.isVehicleLike(entity))
            || configType.isLockOnToPlanes() && (entity instanceof Plane || ModUtils.isPlaneLike(entity)) || configType.isLockOnToPlayers() && entity instanceof Player
            || configType.isLockOnToLivings() && entity instanceof LivingEntity);
    }

    protected boolean isValidLockOnTarget(@Nullable Entity target, LivingEntity controller, boolean checkRange)
    {
        if (target == null || !target.isAlive() || target.level() != level() || target == controller || !matchesLockOnCategory(target) || target instanceof Driveable driveable && driveable.isWreck())
            return false;
        if (target instanceof Player player && player.isSpectator())
            return false;
        if (target instanceof Driveable driveable && driveable.isVarFlare())
            return false;
        double range = configType == null ? 1D : Mth.clamp(configType.getMaxRangeLockOn(), 1, 512);
        return !checkRange || target.distanceToSqr(this) <= range * range;
    }

    protected boolean hasLineOfSight(Vec3 origin, Vec3 target, Entity controller)
    {
        BlockHitResult hit = level().clip(new ClipContext(origin, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, controller));
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(origin) + 1D >= target.distanceToSqr(origin);
    }

    protected Vec3 getDriverAimDirection()
    {
        return aimedDirection(getTurretYaw(), getTurretPitch());
    }

    protected static Vec3 targetCentre(Entity target)
    {
        return ImmersiveVehicles.targetPoint(target, target.position().add(0D, target.getBbHeight() * 0.5D, 0D));
    }

    protected void clearLockOnTarget()
    {
        lockOnTarget = null;
        if (entityData.get(DATA_LOCK_TARGET) != -1)
            entityData.set(DATA_LOCK_TARGET, -1);
    }

    /** A round got through to a part, took this many hit points off it and left it standing. Server side. */
    protected void onPartPenetrated(EnumDriveablePart part, float damage)
    {}

    protected void onPartDestroyed(EnumDriveablePart part)
    {
        if (!destroyedParts.add(part))
            return;
        // A wreck has already given up its parts and its blast.
        if (destroyed)
            return;
        killTurretCrew(part);
        dropDestroyedPartRecipe(part);
        if (configType != null)
        {
            DriveableExplosion explosion = configType.getPartDeathExplosions().get(part);
            if (explosion != null && explosion.explosionRadius() > 0F)
                createExplosion(explosion, getPartWorldCentre(part));
        }
        // A wreck keeps the parts still on it, so it is left as it died; their recipe parts are recovered all the same.
        boolean wreck = part == EnumDriveablePart.CORE && leavesWreck();
        for (EnumDriveablePart child : part.getChildren())
        {
            DriveablePart childPart = driveableData == null ? null : driveableData.getPart(child);
            if (childPart == null || childPart.isDestroyed())
                continue;
            if (wreck)
                dropDestroyedPartRecipe(child);
            else
            {
                childPart.damage(Math.max(1F, childPart.getMaxHealth()), false);
                onPartDestroyed(child);
            }
        }
        if (part == EnumDriveablePart.CORE)
            destroyDriveable();
    }

    /**
     * The crew of a destroyed driveable or turret die at the hands of its last attacker, who is credited, as in the Labjac fork.
     * Where the game refuses that attacker the hit, as between team mates, they die all the same.
     */
    private void killCrewMember(Entity passenger)
    {
        // A vehicle it carried comes off and falls.
        if (passenger instanceof Vehicle)
            return;
        if (!passenger.hurt(crewKillSource(), Float.MAX_VALUE))
            passenger.hurt(level().damageSources().generic(), Float.MAX_VALUE);
    }

    private DamageSource crewKillSource()
    {
        if (lastAtkEntity instanceof Player player && player != getControllingEntity())
            return level().damageSources().playerAttack(player);
        if (lastAtkEntity instanceof LivingEntity living && !(lastAtkEntity instanceof Player))
            return level().damageSources().mobAttack(living);
        return level().damageSources().generic();
    }

    /** Those seated inside a turret, the driver included, die with it rather than being thrown clear. */
    protected void killTurretCrew(EnumDriveablePart turret)
    {
        if (level().isClientSide)
            return;
        for (Seat seat : seats)
        {
            if (seat == null || seat.getSeatInfo() == null || !EnumDriveablePart.isSeatInTurret(seat.getSeatInfo().getPart(), turret))
                continue;
            for (Entity passenger : List.copyOf(seat.getPassengers()))
            {
                passenger.stopRiding();
                killCrewMember(passenger);
            }
        }
    }

    protected void dropDestroyedPartRecipe(EnumDriveablePart partType)
    {
        if (suppressDrops || level().isClientSide || configType == null || driveableData == null)
            return;
        DriveablePart part = driveableData.getPart(partType);
        if (part == null)
            return;
        Vec3 dropPosition = getPartWorldCentre(partType);
        for (ItemStack required : configType.getItemsRequired(part, driveableData.getEngine()))
        {
            if (required.isEmpty())
                continue;
            ItemStack drop = required.copy();
            Entity item = new net.minecraft.world.entity.item.ItemEntity(level(), dropPosition.x, dropPosition.y, dropPosition.z, drop);
            item.setDeltaMovement(getDeltaMovement().scale(0.25D).add((random.nextDouble() - 0.5D) * 0.1D, random.nextDouble() * 0.1D, (random.nextDouble() - 0.5D) * 0.1D));
            level().addFreshEntity(item);
        }
    }

    /** Makes the seats and wheels it lacks. It does so on its first tick, and whoever boards it before then calls this. */
    public void ensureProxyEntities()
    {
        if (level().isClientSide || configType == null || !isAlive())
            return;
        resizeProxyArrays();
        for (int index = 0; index < seats.length; index++)
        {
            Seat seat = seats[index];
            if (seat != null && seat.isAlive() && seat.level() == level() && seat.getParentId() == getId())
                continue;
            SeatInfo info = configType.getSeat(index);
            if (info == null)
                continue;
            seat = new Seat(level(), this, index, info);
            restoreSeatAim(seat, index);
            seats[index] = seat;
            level().addFreshEntity(seat);
        }
        for (int index = 0; index < wheels.length; index++)
        {
            Wheel wheel = wheels[index];
            if (configType.getWheelPosition(index) == null)
            {
                if (wheel != null && !wheel.isRemoved())
                    wheel.discard();
                wheels[index] = null;
                continue;
            }
            if (wheel != null && wheel.isAlive() && wheel.level() == level() && wheel.getParentId() == getId())
                continue;
            wheel = new Wheel(level(), this, index);
            wheels[index] = wheel;
            level().addFreshEntity(wheel);
        }
    }

    public void registerSeatProxy(@NotNull Seat seat)
    {
        int index = seat.getSeatIndex();
        if (index < 0)
            return;
        if (index >= seats.length)
            seats = Arrays.copyOf(seats, index + 1);
        Seat existing = seats[index];
        if (existing == null || existing.isRemoved() || existing == seat || existing.getId() > seat.getId())
            seats[index] = seat;
    }

    public void registerWheelProxy(@NotNull Wheel wheel)
    {
        int index = wheel.getWheelIndex();
        if (index < 0)
            return;
        if (index >= wheels.length)
            wheels = Arrays.copyOf(wheels, index + 1);
        Wheel existing = wheels[index];
        if (existing == null || existing.isRemoved() || existing == wheel || existing.getId() > wheel.getId())
            wheels[index] = wheel;
    }

    protected void updateProxyPositions()
    {
        for (Seat seat : seats)
        {
            if (seat != null && seat.isAlive())
            {
                Vec3 p = getSeatWorldPosition(seat.getSeatIndex());
                seat.setPos(p.x, p.y, p.z);
            }
        }
        for (Wheel wheel : wheels)
        {
            if (wheel != null && wheel.isAlive())
            {
                Vec3 p = getWheelWorldPosition(wheel.getWheelIndex());
                wheel.setPos(p.x, p.y, p.z);
            }
        }
    }

    public Vec3 getSeatWorldPosition(int index)
    {
        SeatInfo info = configType == null ? null : configType.getSeat(index);
        if (info == null)
            return position().add(0D, getBbHeight() * 0.5D, 0D);
        Vec3 localPosition = getSeatLocalPosition(info, getTurretYaw(), getTurretPitch(), 1F);
        return modelLocalToWorld(localPosition);
    }

    /** Complete rider anchor, including the vanilla/legacy feet offset in model space. */
    public Vec3 getRiderWorldPosition(int index, double ridingOffset)
    {
        return getSeatWorldPosition(index).add(modelLocalDirectionToWorld(new Vec3(0D, ridingOffset, 0D)));
    }

    /** Render-time seat anchor using the exact same transform as the model. */
    public Vec3 getInterpolatedSeatWorldPosition(int index, float partialTick)
    {
        float partial = Mth.clamp(partialTick, 0F, 1F);
        Vec3 root = new Vec3(Mth.lerp(partial, xo, getX()), Mth.lerp(partial, yo, getY()), Mth.lerp(partial, zo, getZ()));
        SeatInfo info = configType == null ? null : configType.getSeat(index);
        if (info == null)
            return root.add(0D, getBbHeight() * 0.5D, 0D);

        float yaw = Mth.rotLerp(partial, prevYaw, getYaw());
        float pitch = Mth.rotLerp(partial, prevPitch, getPitch());
        float roll = Mth.rotLerp(partial, prevRoll, getRoll());
        float turretYaw = Mth.rotLerp(partial, prevTurretYaw, getTurretYaw());
        float turretPitch = Mth.rotLerp(partial, prevTurretPitch, getTurretPitch());
        Vec3 localPosition = getSeatLocalPosition(info, turretYaw, turretPitch, partial);
        return root.add(modelLocalDirectionToWorld(localPosition, yaw, pitch, roll));
    }

    /** Render-time rider anchor whose feet remain fixed relative to a banking aircraft. */
    public Vec3 getInterpolatedRiderWorldPosition(int index, double ridingOffset, float partialTick)
    {
        float partial = Mth.clamp(partialTick, 0F, 1F);
        float yaw = Mth.rotLerp(partial, prevYaw, getYaw());
        float pitch = Mth.rotLerp(partial, prevPitch, getPitch());
        float roll = Mth.rotLerp(partial, prevRoll, getRoll());
        return getInterpolatedSeatWorldPosition(index, partial).add(modelLocalDirectionToWorld(new Vec3(0D, ridingOffset, 0D), yaw, pitch, roll));
    }

    /** Optics anchors use the same authored attachment basis and interpolation as seats and guns. */
    public Vec3 getInterpolatedOpticsPosition(Seat seat, float partialTick)
    {
        var optics = seat.getOptics();
        if (optics == null || !optics.isHasCamera())
            return getInterpolatedRiderWorldPosition(seat.getSeatIndex(), 1.12D, partialTick);
        float partial = Mth.clamp(partialTick, 0F, 1F);
        Vec3 local = attachmentModelLocal(optics.getCamera());
        if (optics.isDriverDefinition())
            local = turretPointToLocal(local, Mth.rotLerp(partial, prevTurretYaw, getTurretYaw()), 0F);
        else if (seat.getSeatInfo() != null && isTurretMountedPart(seat.getSeatInfo().getPart()))
            local = turretPointToLocal(local, Mth.rotLerp(partial, prevTurretYaw, getTurretYaw()),
                seat.getSeatInfo().getPart() == EnumDriveablePart.BARREL ? Mth.rotLerp(partial, prevTurretPitch, getTurretPitch()) : 0F);
        return interpolatedModelPoint(local, partial);
    }

    /** @return where a point fixed to the hull is between this tick and the last one */
    protected Vec3 interpolatedModelPoint(Vec3 local, float partial)
    {
        Vec3 root = new Vec3(Mth.lerp(partial, xo, getX()), Mth.lerp(partial, yo, getY()), Mth.lerp(partial, zo, getZ()));
        return root.add(modelLocalDirectionToWorld(local, Mth.rotLerp(partial, prevYaw, getYaw()), Mth.rotLerp(partial, prevPitch, getPitch()), Mth.rotLerp(partial, prevRoll, getRoll())));
    }

    /**
     * Basis conversion for a point authored as an attachment on the driveable:
     * seat positions and their rotated offsets, passenger gun origins, the
     * driveable's own shoot points, and TurretOrigin with TurretOriginOffset,
     * which legacy Flan's authored in the same frame as the seats and guns they
     * carry round. Aircraft take the model-facing half-turn, everything else
     * the lateral mirror.
     *
     * <p>
     * The mirror is the part that is easy to lose, because most content is
     * symmetric about the centreline and so cannot show it. Where content is
     * asymmetric it is unambiguous: the Hellcat authors its turret machine gun
     * at {@code GunOrigin 1 6 18 -11} and the model draws that gun at model Z
     * {@code +11}. Anything skipping the mirror lands on the wrong side of the
     * hull by twice its lateral offset.
     * </p>
     */
    private Vec3 attachmentModelLocal(@NotNull Vec3 legacy)
    {
        Vec3 local = rotateLegacyModelVector(legacy);
        return this instanceof Plane ? LegacyDriveableCoordinates.applyPlaneModelFacing(local) : mirrorAroundLocalZAxis(local);
    }

    protected Vec3 attachmentModelLocal(@NotNull com.flansmod.common.vector.Vector3f legacy)
    {
        return attachmentModelLocal(new Vec3(legacy.x, legacy.y, legacy.z));
    }

    private Vec3 getSeatLocalPosition(@NotNull SeatInfo info, float turretYaw, float turretPitch, float partialTick)
    {
        Vec3 localPosition = attachmentModelLocal(info.getPosition());
        com.flansmod.common.vector.Vector3f turnAxis = HandheldGunMount.isMounted(info) ? info.getHandheldGun().getAxis() : info.getTurnAxis();
        Seat circlingSeat = turnAxis == null ? null : getSeat(info.getId());
        if (circlingSeat != null)
            localPosition = HandheldGunMount.follow(localPosition, attachmentModelLocal(turnAxis), info.getYawCentre(), circlingSeat.getInterpolatedAimYaw(partialTick));
        if (isTurretMountedPart(info.getPart()))
            localPosition = turretPointToLocal(localPosition, turretYaw, info.getPart() == EnumDriveablePart.BARREL ? turretPitch : 0F);

        Vec3 rotatedOffset = attachmentModelLocal(info.getRotatedOffset());
        if (rotatedOffset.lengthSqr() > 1.0E-8D)
        {
            float pitch = info.getPart() == EnumDriveablePart.BARREL ? turretPitch : 0F;
            rotatedOffset = rotateTurretLocalDirection(rotatedOffset, turretYaw, pitch);
            localPosition = localPosition.add(rotatedOffset);
        }
        return localPosition;
    }

    public Vec3 getWheelWorldPosition(int index)
    {
        DriveablePosition wheel = configType == null ? null : configType.getWheelPosition(index);
        if (wheel == null)
            return position();
        // WheelPosition uses the same legacy model coordinates as seats and
        // collision points. In particular, planes need their model-facing
        // half-turn; using the generic physics basis put their rear gear at
        // the nose and also rotated wheel anchors incorrectly with pitch.
        // Anchor heights stay unscaled: in 1.7.10 every wheel entity, plane or
        // vehicle, stood on the ground at its unscaled WheelPosition, and
        // ModelScale only scaled the rendered model around the origin. Models
        // were authored against that contact plane, so scaling it with the
        // model multiplies each model's authored height error by ModelScale.
        Vec3 local = configuredModelLocal(wheel.getPosition());
        double scale = modelScale();
        return modelLocalToWorld(new Vec3(local.x * scale, local.y + wheelAnchorLift(), local.z * scale));
    }

    /** Blocks added to every authored wheel anchor height. */
    protected double wheelAnchorLift()
    {
        return 0D;
    }

    /** A point in legacy type-file coordinates (blocks), scaled with the model, in world space. */
    public Vec3 legacyPointToWorld(@NotNull Vec3 legacy)
    {
        return modelLocalToWorld(configuredModelLocal(legacy).scale(modelScale()));
    }

    /** ModelScale as the renderer applies it, guarded against degenerate values. */
    protected double modelScale()
    {
        return configType == null ? 1D : Math.max(1.0E-4D, configType.getModelScale());
    }

    /**
     * Exit spot on top of ships and large hulls, or beside other driveables, preferring the seat being left.
     *
     * <p>
     * Candidates are tested against the shaped hulls as well as blocks:
     * a fixed offset probed only against blocks put riders of anything wider
     * than a few blocks inside their own hull, where they stayed stuck.
     * </p>
     */
    public Vec3 getSafeDismountPosition(@NotNull LivingEntity passenger, int seatIndex)
    {
        // Troops get out at the deployment point, the ramp or doors of the hold, as in the Labjac fork.
        if (configType != null && configType.isTroopHoldSeat(seatIndex))
        {
            Vec3 ramp = findDismountSpot(passenger, getSeatWorldPosition(seatIndex));
            if (ramp != null)
                return ramp;
        }
        Vec3 origin = position();
        // Nobody gets off beside an aircraft of several hundred blocks, and its middle is far from the seat.
        if (configType != null && (configType.isShip() || configType.isLargeHull()))
            return getShipDismountPosition(passenger, seatIndex);
        Vec3 right = getRightVector().multiply(1D, 0D, 1D);
        right = right.lengthSqr() < 1.0E-6D ? new Vec3(1D, 0D, 0D) : right.normalize();
        Vec3 forward = new Vec3(-right.z, 0D, right.x);
        Vec3 nearSide = getSeatWorldPosition(seatIndex).subtract(origin).dot(right) < 0D ? right.reverse() : right;

        BlockPos support = tieDown != null ? tieDown.support() : wheelSupport;
        EmplacementFrame frame = support == null ? EmplacementFrame.TERRAIN : EmplacementFrame.at(level(), support);
        double minDistance = Math.max(1.5D, (getBbWidth() + passenger.getBbWidth()) * 0.5D + 0.1D);
        for (Vec3 direction : new Vec3[]{nearSide, nearSide.reverse(), forward, forward.reverse()})
        {
            for (double distance = minDistance; distance <= MAX_DISMOUNT_DISTANCE; distance += DISMOUNT_DISTANCE_STEP)
            {
                Vec3 column = origin.add(direction.scale(distance));
                Vec3 spot = frame == EmplacementFrame.TERRAIN ? findDismountSpot(passenger, column) : frame.deckExit(passenger, column, support);
                if (frame != EmplacementFrame.TERRAIN && spot != null && !isClearOfHulls(passenger, spot))
                    continue;
                if (spot != null)
                    return spot;
            }
        }
        return origin.add(0D, getBbHeight() + 0.5D, 0D);
    }

    private Vec3 getShipDismountPosition(LivingEntity passenger, int seatIndex)
    {
        if (collisionHelper != null)
        {
            Vec3 deck = collisionHelper.findTopDismount(passenger, getSeatWorldPosition(seatIndex));
            if (deck != null)
                return deck;
            Vec3 aboveHull = collisionHelper.topDismountFallback();
            if (aboveHull != null)
                return aboveHull;
        }
        return position().add(0D, getBbHeight() + 0.5D, 0D);
    }

    @Nullable
    private Vec3 findDismountSpot(@NotNull LivingEntity passenger, @NotNull Vec3 column)
    {
        int baseY = Mth.floor(getY());
        for (int dy : DISMOUNT_HEIGHT_OFFSETS)
        {
            Vec3 spot = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), BlockPos.containing(column.x, (double) baseY + dy, column.z), true);
            if (spot != null && isClearOfHulls(passenger, spot))
                return spot;
        }
        // No floor in reach (water, or an aircraft over a drop): stay level with the driveable.
        Vec3 spot = new Vec3(column.x, getY(), column.z);
        return level().noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(spot)) && isClearOfHulls(passenger, spot) ? spot : null;
    }

    private boolean isClearOfHulls(@NotNull LivingEntity passenger, @NotNull Vec3 feet)
    {
        return !DriveableCollisionWorld.intersectsAnyHull(level(), passenger.getDimensions(Pose.STANDING).makeBoundingBox(feet));
    }

    @Nullable
    public Seat getSeat(int index)
    {
        return index >= 0 && index < seats.length ? seats[index] : null;
    }

    @Nullable
    public Wheel getWheel(int index)
    {
        return index >= 0 && index < wheels.length ? wheels[index] : null;
    }

    @Override
    @Nullable
    public Seat getSeat(LivingEntity living)
    {
        if (living.getVehicle() instanceof Seat seat && seat.getDriveable() == this)
            return seat;
        for (Seat seat : seats)
        {
            if (seat != null && seat.hasPassenger(living))
                return seat;
        }
        return null;
    }

    public boolean isControlledBy(Player player)
    {
        Seat seat = getSeat(player);
        return seat != null && isMovementController(seat) && seat.getRiddenByEntity() == player;
    }

    /** Whether this seat currently owns the driveable's movement controls. */
    public boolean isMovementController(@Nullable Seat seat)
    {
        return seat != null && seat.isDriverSeat();
    }

    /** Limits the input copied from a movement controller into the driveable itself. */
    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    protected int movementControlMask(@NotNull Seat seat, int mask)
    {
        return DriveableInput.sanitize(mask);
    }

    /** @return whether the player flies this driveable from afar, from its empty driver seat; see {@link Plane#isRemotelyPilotedBy} */
    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    public boolean isRemotelyPilotedBy(@Nullable Player player)
    {
        return false;
    }

    public void acceptInput(@NotNull ServerPlayer player, int mask, float aimYaw, float aimPitch, float flightPitch, float flightRoll, boolean mouseControl, int sequence)
    {
        Seat seat = getSeat(player);
        boolean remote = seat == null && isRemotelyPilotedBy(player);
        if (remote)
            seat = getDriverSeat();
        if (!isAlive() || isHeld() || player.level() != level() || !remote && (seat == null || player.distanceToSqr(seat) > MAX_INPUT_DISTANCE_SQUARED))
            return;
        if (seat == null || seat.getDriveable() != this || !seat.acceptInput(player, mask, aimYaw, aimPitch, sequence))
            return;

        markUsed();
        if (seat.isInputRising(DriveableInput.CHANGE_SEAT))
        {
            if (!remote)
                cycleSeat(player, seat);
            return;
        }
        if (!seat.isDriverSeat() && seat.isInputRising(DriveableInput.MENU))
            openPassengerGunInventoryMenu(player, seat);
        if (!isMovementController(seat))
        {
            if (seat.isInputRising(DriveableInput.REPAIR))
                useFireExtinguisher(player);
            return;
        }

        inputTimeout = 0;
        acceptControls(seat, player, movementControlMask(seat, mask), flightPitch, flightRoll, mouseControl);
    }

    /** Takes over the controls a player holds in the seat that flies or drives. */
    protected void acceptControls(@NotNull Seat seat, @NotNull ServerPlayer player, int mask, float flightPitch, float flightRoll, boolean mouseControl)
    {
        previousInputMask = getInputMask();
        setInputMask(mask);
        setFlightControls(flightPitch, flightRoll, mouseControl);
        if (seat.isDriverSeat())
        {
            setTurretAim(seat.getAimYaw(), seat.getAimPitch());
            int rising = mask & ~previousInputMask;
            handleRisingInputs(seat, player, rising);
        }
    }

    /**
     * Holds controls for a non-player driver, as a player's input does, replacing only the controls in {@code affected}.
     * Actions a player triggers by pressing a key once, such as starting the engine or getting out, are not automated.
     * Server side.
     *
     * @return whether the controls were taken: the seat controls this driveable, which is no wreck, and a living entity
     *         that is not a player sits in it
     */
    public boolean acceptAutomatedInput(@NotNull Seat seat, int mask, int affected)
    {
        if (level().isClientSide || !isAlive() || isWreck() || isHeld() || seat.getDriveable() != this || !isMovementController(seat) || !(seat.getRiddenByEntity() instanceof LivingEntity driver)
            || driver instanceof Player)
            return false;
        markUsed();
        // A new driver takes the stick centred, on the keys alone, whatever mouse flight its predecessor left.
        if (automatedDriver != driver)
            setFlightControls(0F, 0F, false);
        automatedDriver = driver;
        inputTimeout = 0;
        int current = getInputMask();
        // Only the controls set here move on, so setting the movement does not hide a trigger pressed just before.
        previousInputMask = previousInputMask & ~affected | current & affected;
        setInputMask(movementControlMask(seat, current & ~affected | mask & affected));
        return true;
    }

    /** Lets go of a player's controls once their packets stop coming, and of a non-player driver's once it is gone. */
    private void expireInput()
    {
        if (automatedDriver != null && getControllingEntity() != automatedDriver)
            releaseAutomatedControls();
        if (automatedDriver == null && ++inputTimeout > INPUT_TIMEOUT_TICKS && (getInputMask() != 0 || getFlightPitchControl() != 0F || getFlightRollControl() != 0F))
        {
            previousInputMask = getInputMask();
            setInputMask(0);
            setFlightControls(0F, 0F, isMouseControlEnabled());
        }
    }

    private void releaseAutomatedControls()
    {
        automatedDriver = null;
        previousInputMask = getInputMask();
        setInputMask(0);
        setFlightControls(0F, 0F, isMouseControlEnabled());
    }

    /** Turns the turret to the aim a non-player driver set on its seat, as a player driver's input does. Server side. */
    protected void applyAutomatedDriverAim(@NotNull Seat seat)
    {
        setTurretAim(seat.getAimYaw(), seat.getAimPitch());
    }

    /** @return the horizontal unit direction its driver's forward control moves the driveable in: where its front points */
    public Vec3 getDriveDirection()
    {
        return Vec3.directionFromRotation(0F, getEntityFacingYaw());
    }

    /** @return the unit direction the front of the model, a plane's nose, points in, pitch included */
    public Vec3 getFrontVector()
    {
        return modelLocalDirectionToWorld(configuredModelLocal(new Vec3(1D, 0D, 0D))).normalize();
    }

    /** @return the unit direction the roof of the model points in, roll included */
    public Vec3 getRoofVector()
    {
        return modelLocalDirectionToWorld(configuredModelLocal(new Vec3(0D, 1D, 0D))).normalize();
    }

    /**
     * @return where the weapon bank of the driver's primary or secondary trigger fires from now: its first shoot point,
     *         or null without one. Server side.
     */
    @Nullable
    public Vec3 getDriverWeaponOrigin(boolean secondary)
    {
        List<ShootPoint> points = mountedShootPoints(secondary);
        return points.isEmpty() ? null : getShootOrigin(points.get(0));
    }

    /** @return the direction the weapon bank of {@link #getDriverWeaponOrigin} fires along now, or null without one */
    @Nullable
    public Vec3 getDriverWeaponDirection(boolean secondary)
    {
        List<ShootPoint> points = mountedShootPoints(secondary);
        return points.isEmpty() ? null : getShootDirection(points.get(0), secondary);
    }

    /**
     * @return how the round the bank of the driver's trigger would fire now flies, resolved as {@link #fireFromPoint}
     *         resolves the shot, or null with no round of a bullet type loaded. Server side.
     */
    @Nullable
    public WeaponBallistics getDriverWeaponBallistics(boolean secondary)
    {
        EnumWeaponType weapon = configType == null ? EnumWeaponType.NONE : configType.weaponType(secondary);
        AmmoSelection selection = selectDriverWeaponAmmo(secondary);
        if (selection == null || !(selection.stack().getItem() instanceof ShootableItem item) || !(item.getConfigType() instanceof BulletType bullet))
            return null;
        double gravity = ModPhysics.gravity(ShootableType.FALL_SPEED_COEFFICIENT * bullet.getFallSpeed(), level());
        double drag = ModPhysics.dragRetention(bullet.getDragInAir(), level());
        if (isDropped(mountedShootPoints(secondary).get(0), weapon, bullet))
            return new WeaponBallistics(0D, gravity, drag, true);
        FiredShot shot = new FiredShot(resolveFireableGun(selection, secondary), bullet, this, getOperator(), ShootableItem.getRoundsFired(selection.stack()));
        float speed = shot.getMuzzleVelocity(false);
        Vec3 barrel = speed > 0F ? getDriverWeaponDirection(secondary) : null;
        if (barrel != null)
        {
            shot.setCarrierSpeed(ShotInheritance.carrierSpeed(this, barrel));
            speed = shot.getLaunchSpeed();
        }
        // A round with speed-dependent drag has no constant air drag besides it, as Bullet.applyDragAndGravity flies it.
        double quadraticDrag = shot.getQuadraticDrag(level());
        return new WeaponBallistics(Math.max(0F, speed), gravity, quadraticDrag > 0D ? 1D : drag, false, quadraticDrag);
    }

    /**
     * @return how far round where it goes off the round the bank of the driver's trigger would fire now reaches, or
     *         null with none loaded. Server side.
     */
    @Nullable
    public DetonationRadii getDriverWeaponDetonation(boolean secondary)
    {
        AmmoSelection selection = selectDriverWeaponAmmo(secondary);
        return selection == null ? null : ExternalProjectileSupport.detonationRadii(selection.stack()).orElse(null);
    }

    public Optional<AmmunitionArmor> getDriverWeaponArmor(boolean secondary)
    {
        AmmoSelection selection = selectDriverWeaponAmmo(secondary);
        if (selection == null || !(selection.stack().getItem() instanceof ShootableItem item) || !(item.getConfigType() instanceof BulletType bullet))
            return Optional.empty();
        FiredShot shot = new FiredShot(resolveFireableGun(selection, secondary), bullet, this, null, ShootableItem.getRoundsFired(selection.stack()));
        return Optional.of(ExternalProjectileSupport.armorPerformance(shot));
    }

    public Optional<AmmunitionArmor> getSeatGunArmor(Seat seat)
    {
        SeatInfo info = seat.getSeatInfo();
        GunType gun = info == null ? null : info.getGunType();
        if (gun == null || driveableData == null)
            return Optional.empty();
        ItemStack ammo = passengerGunAmmo(seat, info, gun);
        return ExternalProjectileSupport.armorPerformance(ammo, ShootableItem.getRoundsFired(ammo), gun, configType);
    }

    /**
     * @return whether the seat has weapons to fire and not one of them has a round for whoever sits there; false for a
     *         seat without weapons. Server side.
     */
    public boolean isOutOfAmmunition(Seat seat)
    {
        if (configType == null || driveableData == null || isWreck())
            return false;
        SeatInfo info = seat.getSeatInfo();
        GunType gun = info == null ? null : info.getGunType();
        boolean armed = gun != null && info.getGunnerID() >= 0;
        if (armed && validGunAmmo(passengerGunAmmo(seat, info, gun), gun))
            return false;
        if (!isMovementController(seat))
            return armed;
        for (boolean secondary : new boolean[]{false, true})
        {
            if (!takesAmmunition(secondary))
                continue;
            armed = true;
            EnumWeaponType weapon = configType.weaponType(secondary);
            if (mountedShootPoints(secondary).stream().anyMatch(point -> selectAmmo(point, weapon, secondary) != null))
                return false;
        }
        return armed;
    }

    /** Whether a bank has a weapon and a slot to load it from. */
    private boolean takesAmmunition(boolean secondary)
    {
        DriveableType type = initializedType();
        List<ShootPoint> points = mountedShootPoints(secondary);
        if (points.isEmpty())
            return false;
        if (isGunBank(secondary))
            return !type.getPilotGuns().isEmpty();
        return points.stream().anyMatch(point -> point.needsAttachment() && point.getRootPos() instanceof PilotGun) || isOrdnanceBank(secondary) && ordnanceSlotCount(ordnanceBankFor(type.weaponType(secondary))) > 0;
    }

    /**
     * @return whether the bank of the driver's trigger fires along the hull rather than with the turret, as a bow
     *         torpedo tube or a fixed forward gun does; false for a bank the driveable does not have
     */
    public boolean isDriverWeaponHullFixed(boolean secondary)
    {
        List<ShootPoint> points = mountedShootPoints(secondary);
        return !points.isEmpty() && !EnumDriveablePart.isTurretPart(points.get(0).getRootPos().getPart());
    }

    /** @return the round the bank of the driver's trigger would fire now, or null with none loaded. Server side. */
    @Nullable
    protected AmmoSelection selectDriverWeaponAmmo(boolean secondary)
    {
        List<ShootPoint> points = mountedShootPoints(secondary);
        EnumWeaponType weapon = configType == null ? EnumWeaponType.NONE : configType.weaponType(secondary);
        if (points.isEmpty() || weapon == EnumWeaponType.NONE || driveableData == null)
            return null;
        return selectAmmo(points.get(0), weapon, secondary);
    }

    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    protected void handleRisingInputs(@NotNull Seat seat, @NotNull Player player, int rising)
    {
        if (DriveableInput.isDown(rising, DriveableInput.EXIT))
        {
            if (configType != null && StringUtils.isNotBlank(configType.getExitSound()) && !runsOnWithoutDriver())
                PacketPlaySound.sendSoundPacket(this, Math.max(1, configType.getEngineSoundRange()), configType.getExitSound(), false);
            player.stopRiding();
        }
        if (DriveableInput.isDown(rising, DriveableInput.MENU) && player instanceof ServerPlayer serverPlayer)
            openDriveableMenu(serverPlayer);
        if (DriveableInput.isDown(rising, DriveableInput.TOGGLE_GEAR))
            toggleGear(player);
        if (DriveableInput.isDown(rising, DriveableInput.TOGGLE_DOOR))
            toggleDoor(player);
        if (DriveableInput.isDown(rising, DriveableInput.TOGGLE_MODE))
            toggleDriveableMode(player);
        if (DriveableInput.isDown(rising, DriveableInput.TOGGLE_ENGINE))
            toggleEngine();
        if (DriveableInput.isDown(rising, DriveableInput.TOGGLE_AIR_BRAKE))
            toggleAirBrake(player);
        if (DriveableInput.isDown(rising, DriveableInput.TOGGLE_AFTERBURNER))
            toggleAfterburner(player);
        if (DriveableInput.isDown(rising, DriveableInput.TRIM))
            setOrientation(getYaw(), 0F, 0F);
        if (DriveableInput.isDown(rising, DriveableInput.REPAIR) && seat.isDriverSeat())
            startRepair();
        if (DriveableInput.isDown(rising, DriveableInput.TOGGLE_RADAR) && seat.isDriverSeat())
            toggleRadar(player);
        if (DriveableInput.isDown(rising, DriveableInput.DOCK) && seat.isDriverSeat())
            toggleDocking(player);
        if (DriveableInput.isDown(rising, DriveableInput.FLARE))
            deployFlare();
        if (DriveableInput.isDown(rising, DriveableInput.SWITCH_AMMO))
            switchLoadedOrdnance();
    }

    /** Landing gear toggle. Driveables without retractable gear ignore it. */
    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    protected void toggleGear(@NotNull Player player)
    {
        setGearDeployed(!isGearDeployed());
    }

    /**
     * Parts stowed inside the hull, such as retracted landing gear, are not
     * exposed to bullets or repairs.
     */
    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    public boolean canHitPart(@Nullable EnumDriveablePart part)
    {
        return true;
    }

    /** Door toggle. Driveables without doors simply carry the flag. */
    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    protected void toggleDoor(@NotNull Player player)
    {
        setDoorOpen(!isDoorOpen());
    }

    /** Afterburner toggle. Only aircraft carry one, so the base driveable ignores the bind. */
    protected void toggleAfterburner(@NotNull Player player)
    {}

    /**
     * Air brake toggle. Only aircraft carry the surfaces, so the base driveable
     * ignores the bind entirely rather than tracking a flag nothing reads.
     */
    protected void toggleAirBrake(@NotNull Player player)
    {}

    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    protected void toggleDriveableMode(@NotNull Player player)
    {
        setDriveableMode(Math.floorMod(getDriveableMode() + 1, 2));
    }

    /** Applies a driver's engine intent; fuel and environment checks remain server-authoritative. */
    protected void toggleEngine()
    {
        if (!(this instanceof Vehicle || this instanceof Plane))
            return;
        boolean occupied = getControllingEntity() != null;
        boolean currentlyRequested = engineRequested || occupied && !driverWasPresent;
        engineRequested = !currentlyRequested;
        driverWasPresent = occupied;
        engineStarting = false;
        engineStartTicks = 0;
        if (!engineRequested)
        {
            setFlag(FLAG_ENGINE, false);
            setThrottle(0F);
        }
    }

    protected void deployFlare()
    {
        if (configType == null || !configType.isHasFlare() || flareDelay > 0 || ticksFlareUsing > 0)
            return;
        // TimeFlareUsing was specified in seconds by legacy content packs,
        // while FlareDelay is already expressed in ticks.
        ticksFlareUsing = (int) Math.min(Integer.MAX_VALUE, Math.max(1L, configType.getTimeFlareUsing() * 20L));
        flareDelay = Math.max(ticksFlareUsing, configType.getFlareDelay());
        setFlag(FLAG_FLARE, true);
        setFlag(FLAG_COUNTERMEASURE_RELOADING, true);
        if (StringUtils.isNotBlank(configType.getFlareSound()))
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().vehicleFlareSoundRange(), configType.getFlareSound(), false);
    }

    protected void updateFlares()
    {
        if (ticksFlareUsing <= 0)
        {
            setFlag(FLAG_FLARE, false);
            setFlag(FLAG_COUNTERMEASURE_RELOADING, flareDelay > 0);
            return;
        }
        --ticksFlareUsing;
        setFlag(FLAG_FLARE, true);
        setFlag(FLAG_COUNTERMEASURE_RELOADING, flareDelay > 0);
        if (tickCount % 2 == 0)
        {
            Vec3 behind = position().subtract(getForwardVector().scale(Math.max(1D, getBbWidth())));
            PacketHandler.sendToAllAround(new PacketParticle(FlanParticles.FM_FLARE, behind.x, behind.y, behind.z, 0D, -0.02D, 0D), behind, 128D, level().dimension());
        }
    }

    public boolean handleLegacyKey(@NotNull Seat seat, int key, @NotNull Player player)
    {
        if (seat.getRiddenByEntity() != player)
            return false;
        int input = DriveableInput.forLegacyKey(key);
        if (input == 0)
            return key == 10;
        if ((DriveableInput.EDGE_TRIGGERED_MASK & input) != 0 && seat.isDriverSeat())
            handleRisingInputs(seat, player, input);
        return true;
    }

    @Override
    public boolean pressKey(int key, Player player, boolean isOnEvent)
    {
        Seat seat = getSeat(player);
        return seat != null && seat.pressKey(key, player, isOnEvent);
    }

    @Override
    public boolean serverHandleKeyPress(int key, Player player)
    {
        Seat seat = getSeat(player);
        return seat != null && handleLegacyKey(seat, key, player);
    }

    @Override
    public void updateKeyHeldState(int key, boolean held)
    {
        int input = DriveableInput.forLegacyKey(key);
        if (input == 0)
            return;
        if (held)
            localInputMask |= input;
        else
            localInputMask &= ~input;
        setInputMask(localInputMask);
    }

    @Override
    public void onMouseMoved(double deltaX, double deltaY)
    {
        Seat driver = getDriverSeat();
        if (driver != null)
            driver.onMouseMoved(deltaX, deltaY);
    }

    /** Whether any seat still carries a rider, driver seat included. */
    protected boolean hasRider()
    {
        for (Seat seat : seats)
        {
            if (seat != null && seat.getFirstPassenger() != null)
                return true;
        }
        return false;
    }

    /** @return whoever the vehicle belongs to for the moment: its {@link #getOperator operator}, else the first living rider; null when nobody is aboard */
    @Nullable
    public LivingEntity getCrewLeader()
    {
        LivingEntity operator = getOperator();
        if (operator != null)
            return operator;
        for (Seat seat : seats)
            if (seat != null && seat.getFirstPassenger() instanceof LivingEntity rider)
                return rider;
        return null;
    }

    @Nullable
    public Seat getDriverSeat()
    {
        for (Seat seat : seats)
        {
            if (seat != null && seat.isDriverSeat())
                return seat;
        }
        return seats.length == 0 ? null : seats[0];
    }

    /** Moves a rider to the next free, intact seat in definition order. */
    public boolean cycleSeat(@NotNull ServerPlayer player, @NotNull Seat current)
    {
        if (current.getDriveable() != this || current.getRiddenByEntity() != player || seats.length < 2 || !FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ENTER))
            return false;
        int targetIndex = SeatCycle.nextAvailable(current.getSeatIndex(), seats.length, index ->
        {
            Seat candidate = seats[index];
            return isUsableSeat(candidate) && SeatOccupants.canEnter(candidate, player, false) && canPlayerUse(player, candidate.getUse());
        });
        if (targetIndex < 0)
            return false;
        if (PlatformEvents.postCancellable(new PlayerEnterSeatEvent(seats[targetIndex], player)))
            return false;
        if (!SeatOccupants.makeRoom(seats[targetIndex], player, false))
            return false;
        setInputMask(0);
        setFlightControls(0F, 0F, isMouseControlEnabled());
        return player.startRiding(seats[targetIndex], true);
    }

    @Override
    @Nullable
    public Entity getControllingEntity()
    {
        Seat driver = getDriverSeat();
        return driver == null ? null : driver.getRiddenByEntity();
    }

    /**
     * The one who fires the driver's weapons and answers for what they and the driveable itself hit: the living driver, or a
     * player flying it from afar.
     */
    @Nullable
    public LivingEntity getOperator()
    {
        return getControllingEntity() instanceof LivingEntity living ? living : null;
    }

    @Override
    public boolean isDead()
    {
        return isRemoved() || destroyed;
    }

    @Override
    public float getPlayerRoll()
    {
        return LegacyDriveableCoordinates.renderedViewRoll(getRoll(), this instanceof Plane);
    }

    @Override
    public float getPrevPlayerRoll()
    {
        return LegacyDriveableCoordinates.renderedViewRoll(prevRoll, this instanceof Plane);
    }

    @Override
    public float getCameraDistance()
    {
        return configType == null ? 4F : configType.getCameraDistance();
    }

    @Override
    @Nullable
    public LivingEntity getCamera()
    {
        return getControllingEntity() instanceof LivingEntity living ? living : null;
    }

    /** Used to stop self collision and friendly projectile hits. */
    public boolean isPartOfThis(@Nullable Entity entity)
    {
        if (entity == null)
            return false;
        if (entity == this)
            return true;
        if (hasPassenger(entity))
            return true;
        for (Seat seat : seats)
        {
            if (seat == entity || seat != null && seat.hasPassenger(entity))
                return true;
        }
        for (Wheel wheel : wheels)
        {
            if (wheel == entity)
                return true;
        }
        return false;
    }

    public boolean isPartIntact(@Nullable EnumDriveablePart part)
    {
        if (part == null || driveableData == null)
            return false;
        DriveablePart state = driveableData.getPart(part);
        return state != null && !state.isDestroyed();
    }

    @Override
    public boolean isPartDrawn(@Nullable EnumDriveablePart part)
    {
        if (part == null || cosmeticallyDetached.contains(part))
            return false;
        // A wreck has lost its core, but the burnt-out hull is still there to see.
        return part == EnumDriveablePart.CORE && isWreck() || isPartIntact(part);
    }

    @Override
    public float getPartTint(@Nullable EnumDriveablePart part)
    {
        DriveablePart state = part == null || driveableData == null ? null : driveableData.getPart(part);
        if (state == null)
            return isWreck() ? DamageVisualCurves.tint(1F, false, getWreckAge()) : 1F;
        float fraction = state.getMaxHealth() > 0F ? state.getHealth() / state.getMaxHealth() : 1F;
        return DamageVisualCurves.tint(fraction, state.isOnFire(), getWreckAge());
    }

    /**
     * Reports whether a part still occupies space in the world.
     *
     * <p>
     * A destroyed part has been shot off, so it no longer stops projectiles,
     * explosions or anything else until it is repaired. Parts without health
     * defined are structural only and always count as present.
     * </p>
     */
    public boolean isPartHitboxActive(@Nullable DriveablePart part)
    {
        return part != null && (part.getMaxHealth() <= 0F || !part.isDestroyed() || isWreckHull(part.getType()));
    }

    /**
     * Reports whether the part is the burnt-out hull of a wreck. The core is destroyed when the driveable dies, but its
     * hull is still there: it stops rounds and takes the blasts that break the wreck up.
     */
    public boolean isWreckHull(@Nullable EnumDriveablePart part)
    {
        return part == EnumDriveablePart.CORE && isWreck();
    }

    /** @return whether the part is solid to whoever walks into it or on it, which the hull of a wreck stays until the wreck is gone */
    public boolean isPartSolid(@Nullable EnumDriveablePart part)
    {
        return isPartIntact(part) || isWreckHull(part);
    }

    /** Damage penalty used by legacy vehicle acceleration and maximum throttle. */
    protected float getThrottleDamageNerf()
    {
        if (driveableData == null)
            return 0F;
        float engineNerf = destroyedPartFraction(EnumDriveablePart.getEngineRooms());
        float boilerNerf = destroyedPartFraction(EnumDriveablePart.getBoilerRooms());
        float nerf = Math.max(engineNerf, boilerNerf) * 0.8F;
        if (isDefinedAndDestroyed(EnumDriveablePart.STERN))
            nerf += 0.1F;
        if (isDefinedAndDestroyed(EnumDriveablePart.BOW))
            nerf += 0.1F;
        return Mth.clamp(nerf, 0F, 1F);
    }

    private float destroyedPartFraction(@NotNull List<EnumDriveablePart> parts)
    {
        DriveableData data = initializedData();
        int defined = 0;
        int destroyedCount = 0;
        for (EnumDriveablePart part : parts)
        {
            DriveablePart state = data.getPart(part);
            if (state == null || state.getMaxHealth() <= 0F)
                continue;
            ++defined;
            if (state.isDestroyed())
                ++destroyedCount;
        }
        return defined == 0 ? 0F : (float) destroyedCount / defined;
    }

    /** Whether a part with health of its own has been shot off; it also opens the hull face it carried. */
    public boolean isDefinedAndDestroyed(@NotNull EnumDriveablePart part)
    {
        DriveablePart state = initializedData().getPart(part);
        return state != null && state.getMaxHealth() > 0F && state.isDestroyed();
    }

    /** Called by the shooting pipeline after a precise part ray hit. */
    public ShootingHelper.HitData bulletHit(@Nullable FiredShot shot, BulletType bulletType, DriveableHit hit, ShootingHelper.HitData hitData)
    {
        if (bulletType == null || hit == null || driveableData == null || configType == null)
            return hitData;
        // The rounds of evil machines spare each other, as in the Labjac fork.
        if (configType.isEvilGolem() && shot != null && shot.getOwnerEntities().stream().anyMatch(EvilCrew::isEvilSource))
            return hitData;
        ProjectileTarget target = new ProjectileTarget(shot, bulletType);
        DriveableDeflector shield = getDeflector();
        HullDeflector.Outcome met = shield == null ? HullDeflector.Outcome.UNSHIELDED : shield.meet(target, shot, bulletType, hit, hitData);
        if (met.passed() <= 0F)
        {
            if (shot != null)
                shot.setSpentOnShield(true);
            return VehicleProjectileImpact.stop(hitData);
        }
        target.passedShare = met.passed();
        ShootingHelper.HitData result = VehicleProjectileImpact.hit(target, shot, bulletType, hit, hitData);
        // What a shield weakened gets no further than the hull.
        return met.passed() < 1F ? VehicleProjectileImpact.stop(result) : result;
    }

    /** @return its armour with that of the attachments it carries */
    public ResolvedVehicleArmor getResolvedArmor()
    {
        return driveableData == null ? initializedType().getResolvedArmor() : driveableData.getResolvedArmor();
    }

    private final class ProjectileTarget implements VehicleProjectileImpact.Target<DriveableHit>
    {
        private final FiredShot shot;
        private final BulletType bulletType;
        private float passedShare = 1F;

        private ProjectileTarget(@Nullable FiredShot shot, BulletType bulletType)
        {
            this.shot = shot;
            this.bulletType = bulletType;
        }

        @Override
        public float passedShare()
        {
            return passedShare;
        }

        @Override
        public DriveableType type()
        {
            return configType;
        }

        @Override
        public DriveablePart part(EnumDriveablePart part)
        {
            return driveableData.getPart(part);
        }

        @Override
        public boolean active(EnumDriveablePart part)
        {
            return isPartHitboxActive(part(part));
        }

        @Override
        public boolean finished()
        {
            return destroyed;
        }

        @Override
        public ResolvedVehicleArmor armor()
        {
            return getResolvedArmor();
        }

        @Override
        public boolean isScreen(EnumDriveablePart part)
        {
            return driveableData.getMountedAttachments().isScreen(part);
        }

        @Override
        public float piercedScreens(Set<DriveablePart> resolved, EnumDriveablePart struck, boolean shapedCharge)
        {
            return driveableData.getMountedAttachments().pierced(driveableData.getParts(), resolved, struck, shapedCharge);
        }

        @Override
        public List<DriveableHit> traceBehind(DriveableHit hit)
        {
            Vec3 direction = partDirectionToWorld(hit.getLocalProjectileDirection(), hit.getPart()).normalize();
            // The culling bounds include all authored boxes. Their summed side lengths exceed their diagonal.
            Vec3 motion = direction.scale(getBoundingBoxForCulling().getSize() * 3D);
            return attackFromBullet(hit.getHitPosition().add(direction.scale(1.0E-5D)), motion).stream().map(DriveableHit.class::cast).toList();
        }

        @Override
        public float apply(DriveableHit hit, VehicleProjectileImpact.Impact impact, float damage, Vec3 detonation, ShootingHelper.HitData data)
        {
            ResolvedArmorHit armorHit = impact.armor();
            boolean blocked = impact.blocked();
            ArmourImpactSounds.send(level(), hit.getHitPosition(), bulletType, impact.damage().penetration());
            ArmorImpactHandler.dispatch(shot, Driveable.this, hit.getPart().getShortName(), hit.getFacing().outwardNormal(), blocked);
            Vec3 normal = partDirectionToWorld(armorHit.virtualNormal(), hit.getPart());
            Vec3 motion = partDirectionToWorld(hit.getLocalProjectileDirection(), hit.getPart());
            ArmourImpactEffects.send(level(), hit.getHitPosition(), motion, normal, shot == null ? bulletType.getMass(0) : shot.getProjectileMass(), armorHit, blocked);
            return damagePartAndHandleImpact(hit, impact, damage, detonation);
        }

        private float damagePartAndHandleImpact(DriveableHit hit, VehicleProjectileImpact.Impact impact, float damage, Vec3 detonation)
        {
            // A wreck's hull only stops the round: there is nothing left to damage, and a warhead's blast breaks it up.
            if (level().isClientSide || isWreckHull(hit.getPart()))
                return 0F;

            ResolvedArmorHit armorHit = impact.armor();
            VehicleProjectileDamageResolver.Result resolvedDamage = impact.damage();
            boolean armourBlocked = impact.blocked();
            DriveablePart part = driveableData.getPart(hit.getPart());
            float previousHealth = part.getHealth();
            // A later part receives the existing budget after its own armour gate, never a fresh damage roll.
            part.damage(damage, bulletType.isSetEntitiesOnFire() && !armourBlocked);
            float appliedDamage = Math.max(0F, previousHealth - part.getHealth());
            if (shot != null && appliedDamage > 0F)
                killFeed.hurtBy(Driveable.this, shot.getDamageSource(level(), null));
            var debugPlayer = shot == null ? null : shot.getPlayerAttacker().orElse(null);
            if (armourBlocked)
                DriveableDamageDebug.reportArmorBlock(debugPlayer, Driveable.this, hit.getPart(), resolvedDamage.penetration().penetrationMm(), armorHit);
            else if (armorHit.isArmoured())
                DriveableDamageDebug.reportPenetration(debugPlayer, Driveable.this, hit.getPart(), appliedDamage, resolvedDamage.penetration().penetrationMm(), armorHit);
            else
                DriveableDamageDebug.reportDamage(debugPlayer, Driveable.this, hit.getPart(), appliedDamage);
            if (resolvedDamage.shapedCharge())
            {
                // The jet has already done the warhead's work on this part; its blast is left to the others.
                shapedChargeImpact = new ShapedChargeImpact(hit.getPart(), detonation, level().getGameTime());
                applyHeatSpall(shot, hit.getPart(), armorHit.isArmoured() ? resolvedDamage.penetration().overmatch() : 2F);
            }
            splashOverkill(hit.getPart(), damage);
            if (!part.isDestroyed())
            {
                if (!armourBlocked && appliedDamage > 0F)
                    onPartPenetrated(hit.getPart(), appliedDamage);
                return 0F;
            }
            onPartDestroyed(part.getType());
            return Math.max(0F, damage - previousHealth);
        }

        /** A round far too strong for the part it hits tears at the hull around it, so that a turret does not shield a ship. */
        private void splashOverkill(EnumDriveablePart hit, float damage)
        {
            DriveablePart part = driveableData.getPart(hit);
            if (destroyed || !configType.isEpicShip() || part == null)
                return;
            float splash = HullFlooding.overkillSplash(damage, part.getMaxHealth());
            if (splash <= 0F)
                return;
            for (EnumDriveablePart section : HullFlooding.splashedSections(hit))
            {
                DriveablePart hull = driveableData.getPart(section);
                if (hull == null || hull.getMaxHealth() <= 0F || hull.isDestroyed())
                    continue;
                hull.wear(splash);
                if (hull.isDestroyed())
                    onPartDestroyed(section);
            }
        }

        /** Spall from a HEAT jet hurts whoever sits in the part it went through. */
        private void applyHeatSpall(@Nullable FiredShot shot, EnumDriveablePart penetratedPart, float overmatch)
        {
            float spall = (float) ModCommonConfig.heatCrewSpallDamage() * VehicleProjectileDamageResolver.shapedChargeResidual(overmatch);
            if (spall <= 0F || !Float.isFinite(spall))
                return;
            DamageSource source = shot != null ? shot.getDamageSource(level(), null) : level().damageSources().explosion(null, null);
            for (Seat seat : seats)
            {
                if (seat == null || seat.getSeatInfo() == null || seat.getSeatInfo().getPart() != penetratedPart)
                    continue;
                if (seat.getRiddenByEntity() instanceof LivingEntity occupant)
                    occupant.hurt(source, spall);
            }
        }
    }

    /** Turns a direction in the armour frame of a part, as hits report it, into the world. */
    private Vec3 partDirectionToWorld(Vec3 direction, EnumDriveablePart part)
    {
        return modelLocalDirectionToWorld(DriveableProjectileCollision.partDirectionToHullLocal(armorFrameToModelLocal(direction), part, getTurretYaw(), getTurretPitch()));
    }

    /** Charge of a HEAT round in kg TNT, recovered from its legacy explosion when it declares no explosive mass. */
    public static float shapedChargeKg(@Nullable FiredShot shot, BulletType bulletType)
    {
        float charge = shot != null ? shot.getExplosiveMass() : bulletType.getExplosiveMass();
        if (charge > 0F && Float.isFinite(charge))
            return charge;
        FlanExplosion.Stats stats = shot != null ? bulletType.getExplosionStatsForShot(shot) : bulletType.getExplosionStats(null);
        return ExplosionVehicleDamageResolver.legacyTntEquivalentKg(stats.explosionRadius(), stats.explosionPower(),
            ModCommonConfig.get() == null ? ModCommonConfig.DEFAULT_CRATER_RADIUS_REFERENCE : ModCommonConfig.get().newDamageSystemExplosiveRadiusReference());
    }

    /**
     * Reports which part a HEAT jet went through at this detonation, once, so the warhead's blast skips the part
     * the jet has already damaged.
     */
    @Nullable
    public EnumDriveablePart consumeShapedChargeImpact(Vec3 detonation)
    {
        ShapedChargeImpact impact = shapedChargeImpact;
        shapedChargeImpact = null;
        if (impact == null || impact.gameTime() != level().getGameTime() || impact.point().distanceToSqr(detonation) > SHAPED_CHARGE_IMPACT_MATCH_DISTANCE_SQR)
            return null;
        return impact.part();
    }

    /** Precise ray trace against every configured local part box. */
    public List<BulletHit> attackFromBullet(Vec3 origin, Vec3 motion)
    {
        return attackFromBullet(origin, motion, false);
    }

    /**
     * Precise ray trace against every configured local part box.
     *
     * <p>
     * A part whose health has reached zero is blown off the driveable, so its
     * hitbox stops existing until the part is repaired: projectiles pass straight
     * through the hole. Repair tools pass {@code includeDestroyedParts} so a
     * player can still aim at the wreckage of the part they want back.
     * </p>
     */
    public List<BulletHit> attackFromBullet(Vec3 origin, Vec3 motion, boolean includeDestroyedParts)
    {
        if (driveableData == null || motion.lengthSqr() < 1.0E-12D)
            return Collections.emptyList();
        // Traced in the model-local frame so boxes sit where the model is drawn;
        // the hit is handed back in the frame armour facings use.
        Vec3 localOrigin = worldToModelLocal(origin);
        Vec3 localMotion = worldDirectionToModelLocal(motion);
        Vec3 turretPivot = getCollisionTurretPivot();
        Vec3 turretOffset = getCollisionTurretOffset();
        List<BulletHit> hits = new ArrayList<>();
        for (DriveablePart part : driveableData.getParts().values())
        {
            CollisionBox box = part.getBox();
            if (box == null || !canHitPart(part.getType()) || !includeDestroyedParts && !isPartHitboxActive(part))
                continue;
            DriveableProjectileCollision.LocalHit intersection = DriveableProjectileCollision.trace(partBoxModelLocal(box), localOrigin, localMotion, part.getType(), getTurretYaw(), getTurretPitch(),
                turretPivot, turretOffset);
            if (intersection == null)
                continue;
            Vec3 worldHit = origin.add(motion.scale(intersection.fraction()));
            Vec3 normal = armorFrameToModelLocal(intersection.outwardNormal());
            hits.add(new DriveableHit(this, part.getType(), intersection.fraction(), worldHit, armorFrameToModelLocal(intersection.position()),
                armorFrameToModelLocal(intersection.projectileDirection()), normal, EnumArmorFacing.fromOutwardNormal(normal)));
        }
        hits.sort(Comparator.naturalOrder());
        return hits;
    }

    public boolean damagePart(@Nullable EnumDriveablePart partType, float amount, @Nullable DamageSource source)
    {
        if (configType != null && configType.isEvilGolem() && source != null && EvilCrew.isEvilSource(source.getEntity()))
            return false;
        if (source != null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && VehicleMeleeDamage.isMelee(source))
        {
            amount = VehicleMeleeDamage.againstVehicle(source, amount);
            if (configType != null && VehicleMeleeDamage.belowThreshold(configType.getMeleeDamageThreshold(), amount))
                return false;
        }
        return damagePartAfterMelee(partType, amount, source);
    }

    /** Remembers who damaged it last. */
    protected void noteAttacker(@Nullable Entity attacker)
    {
        lastAtkEntity = attacker;
    }

    /** Damage already passed the melee threshold and weapon scaling, before shields or vulnerability are applied. */
    protected boolean damagePartAfterMelee(@Nullable EnumDriveablePart partType, float amount, @Nullable DamageSource source)
    {
        if (level().isClientSide || amount <= 0F || isHeld())
            return false;
        if (source != null && source.getEntity() instanceof Player player && !FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ATTACK))
            return false;
        if (wreckTicks >= 0)
            return absorbWreckDamage(amount, source);
        if (destroyed || driveableData == null)
            return false;
        EnumDriveablePart target = partType == null ? EnumDriveablePart.CORE : partType;
        DriveablePart part = driveableData.getPart(target);
        if (part == null || part.isDestroyed())
            return false;
        if (source != null)
        {
            noteAttacker(source.getEntity());
            killFeed.hurtBy(this, source);
        }
        boolean fire = source != null && source.is(DamageTypeTags.IS_FIRE);
        float previousHealth = part.getHealth();
        boolean newlyDestroyed = !part.isDestroyed() && part.damage(amount, fire);
        if (newlyDestroyed && target == EnumDriveablePart.CORE)
            blownApart = source != null && source.is(DamageTypeTags.IS_EXPLOSION) && amount >= part.getMaxHealth() * BREAK_UP_DAMAGE_SHARE;
        DriveableDamageDebug.reportDamage(DriveableDamageDebug.playerFrom(source), this, target, Math.max(0F, previousHealth - part.getHealth()));
        if (newlyDestroyed)
            onPartDestroyed(target);
        return true;
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount)
    {
        if (isInvulnerableTo(source))
            return false;
        // Other mods' blasts and TNT break a wreck up too.
        if (destroyed)
            return damagePart(EnumDriveablePart.CORE, amount, source);
        return hurtFromOutside(EnumDriveablePart.CORE, source, amount);
    }

    /**
     * Damage reaching the hull, or the seat or wheel standing in for {@code proxyPart}, from outside the shooting
     * pipeline: melee, the environment and the weapons of other mods.
     *
     * <p>
     * Another mod's shot is not a click, so it never picks the driveable up. It is ignored when fired from aboard,
     * from a seat that hides its occupant or at a crew the shooter may not harm, and otherwise meets the armour of the part it strikes.
     * </p>
     */
    public boolean hurtFromOutside(@NotNull EnumDriveablePart proxyPart, @NotNull DamageSource source, float amount)
    {
        if (isHeld())
            return false;
        if (!ForeignWeapons.isRanged(source))
            return tryPickupOnAttack(source) || damagePart(proxyPart, amount, source);
        if (sparesForeignShooter(source.getEntity()))
            return false;
        if (level().isClientSide || destroyed || configType == null || driveableData == null || !ModCommonConfig.foreignWeaponsMeetVehicleArmor())
            return damagePart(proxyPart, amount, source);
        return foreignShot(proxyPart, source, amount);
    }

    /**
     * Another mod's round that was traced onto this driveable and arrives with known ballistics.
     *
     * @param amount damage it deals where driveables do not take kinetic damage from mass and speed
     * @return whether it did damage
     */
    public boolean hurtByForeignRound(@NotNull DriveableHit hit, @NotNull DamageSource source, @NotNull ForeignMappings.WeaponProfile round, float amount)
    {
        if (level().isClientSide || isInvulnerableTo(source) || sparesForeignShooter(source.getEntity()))
            return false;
        if (destroyed || configType == null || driveableData == null || !ModCommonConfig.foreignWeaponsMeetVehicleArmor())
            return damagePart(destroyed ? EnumDriveablePart.CORE : hit.getPart(), amount, source);
        ResolvedArmorHit armor = getResolvedArmor().resolveHit(hit.getPart(), hit.getFacing(), hit.getLocalProjectileDirection(), ModCommonConfig.maxArmorImpactAngleDeg(), round.heat(),
            this::isDefinedAndDestroyed);
        ArmourImpactEffects.send(level(), hit.getHitPosition(), partDirectionToWorld(hit.getLocalProjectileDirection(), hit.getPart()), partDirectionToWorld(armor.virtualNormal(), hit.getPart()),
            round.massGrams(), armor, round.penetrationMm() < armor.effectiveArmorMm());
        // The blast of the same warhead then spares the part its jet went through, as with Flan's own.
        if (round.heat() && round.explosiveKg() > 0F && round.penetrationMm() >= armor.effectiveArmorMm())
            shapedChargeImpact = new ShapedChargeImpact(hit.getPart(), hit.getHitPosition(), level().getGameTime());
        return applyForeignShot(hit.getPart(), armor, round, false, source, amount);
    }

    /**
     * Burning fuel of another mod's flamethrower that splashes against a part. Armour that stops a shot of the same
     * damage keeps it out; otherwise the part catches fire when the damage is of a fire type.
     *
     * @return whether it did damage
     */
    public boolean hurtByForeignFlame(@NotNull DriveableHit hit, @NotNull DamageSource source, float amount)
    {
        if (level().isClientSide || isInvulnerableTo(source) || sparesForeignShooter(source.getEntity()))
            return false;
        if (destroyed || configType == null || driveableData == null || !ModCommonConfig.foreignWeaponsMeetVehicleArmor())
            return damagePart(destroyed ? EnumDriveablePart.CORE : hit.getPart(), amount, source);
        ResolvedArmorHit armor = getResolvedArmor().resolveHit(hit.getPart(), hit.getFacing(), hit.getLocalProjectileDirection(), ModCommonConfig.maxArmorImpactAngleDeg(), false,
            this::isDefinedAndDestroyed);
        return applyForeignShot(hit.getPart(), armor, null, false, source, amount);
    }

    /**
     * Another mod's shot whose flight is known but whose ballistics are not. It meets the armour of the part it strikes
     * by the damage it deals.
     *
     * @param shot its line of flight, through a point on or near the hull
     * @return whether it did damage
     */
    public boolean hurtByForeignShot(@NotNull ForeignWeapons.Shot shot, @NotNull DamageSource source, float amount)
    {
        return hurtByForeignShot(shot, source, amount, null);
    }

    /** The firing vehicle can supply the actual round independently of the shooter's held item. */
    public boolean hurtByForeignShot(@NotNull ForeignWeapons.Shot shot, @NotNull DamageSource source, float amount, @Nullable ForeignMappings.WeaponProfile round)
    {
        if (level().isClientSide || isHeld() || isInvulnerableTo(source) || sparesForeignShooter(source.getEntity()))
            return false;
        EnumDriveablePart nearest = findNearestPart(shot.origin()).orElse(EnumDriveablePart.CORE);
        if (destroyed || configType == null || driveableData == null || !ModCommonConfig.foreignWeaponsMeetVehicleArmor())
            return damagePart(destroyed ? EnumDriveablePart.CORE : nearest, amount, source);
        // The shooter may hold any gun while firing one of a vehicle, so the round is not looked up by it.
        return foreignShot(nearest, source, shot, round, amount);
    }

    /** Whether another mod's shot does nothing because of who fired it: someone aboard, out of sight in a seat or on the crew's side. */
    private boolean sparesForeignShooter(@Nullable Entity shooter)
    {
        return shooter != null && (isAboard(shooter) || isRiderHiddenByDriveable(shooter)) || shooter instanceof LivingEntity living && ShootingHelper.carriesFriend(seats, living);
    }

    /** Whether the entity rides this driveable, in one of its seats or directly. */
    public boolean isAboard(@NotNull Entity entity)
    {
        Entity mount = entity.getVehicle();
        return mount == this || mount instanceof Seat seat && seat.driveable == this;
    }

    /** Whether the projectile behind the damage already struck this tick; TACZ and Superb Warfare deliver one round as two hits. */
    private boolean isRepeatedForeignRound(DamageSource source)
    {
        Entity round = source.getDirectEntity();
        if (round == null || round == source.getEntity())
            return false;
        long now = level().getGameTime();
        boolean repeated = round.getId() == lastForeignRoundId && now == lastForeignRoundTime;
        lastForeignRoundId = round.getId();
        lastForeignRoundTime = now;
        return repeated;
    }

    /** Traces another mod's shot onto the part it strikes and lets through only what defeats that part's armour. */
    private boolean foreignShot(EnumDriveablePart proxyPart, DamageSource source, float amount)
    {
        ForeignWeapons.Shot shot = ForeignWeapons.trace(source).orElse(null);
        if (shot == null)
            return damagePartAfterMelee(proxyPart, amount, source);
        return foreignShot(proxyPart, source, shot, ForeignWeapons.profile(source), amount);
    }

    private boolean foreignShot(EnumDriveablePart proxyPart, DamageSource source, ForeignWeapons.Shot shot, @Nullable ForeignMappings.WeaponProfile weapon, float amount)
    {
        double reach = getBoundingBoxForCulling().getSize();
        Vec3 origin = shot.origin().subtract(shot.direction().scale(reach));
        Vec3 motion = shot.direction().scale(origin.distanceTo(position()) + reach * 3D);
        DriveableHit hit = attackFromBullet(origin, motion).stream().filter(DriveableHit.class::isInstance).map(DriveableHit.class::cast).findFirst().orElse(null);
        EnumDriveablePart part = hit == null ? proxyPart : hit.getPart();
        // A shot that struck a seat or wheel proxy without crossing a part box still arrives from its own direction.
        Vec3 localDirection = hit == null ? armorFrameToModelLocal(worldDirectionToModelLocal(shot.direction())) : hit.getLocalProjectileDirection();
        EnumArmorFacing facing = hit == null ? EnumArmorFacing.fromOutwardNormal(localDirection.reverse()) : hit.getFacing();
        // Kinetic damage comes from the round itself, so the second half of a split hit would count it twice.
        if (weapon != null && weapon.velocityMs() > 0F && amount > 0F && isRepeatedForeignRound(source))
            return false;
        ResolvedArmorHit armor = getResolvedArmor().resolveHit(part, facing, localDirection, ModCommonConfig.maxArmorImpactAngleDeg(), weapon != null && weapon.heat(),
            this::isDefinedAndDestroyed);
        return applyForeignShot(part, armor, weapon, shot.armourPiercing(), source, amount);
    }

    private boolean applyForeignShot(EnumDriveablePart part, ResolvedArmorHit armor, @Nullable ForeignMappings.WeaponProfile weapon, boolean armourPiercing, DamageSource source, float amount)
    {
        float damage = ForeignWeapons.damageOnPart(weapon, amount, armor, armourPiercing, configType.getResolvedHealth().enabled());
        if (damage <= 0F)
        {
            noteAttacker(source.getEntity());
            return false;
        }
        boolean hurt = damagePartAfterMelee(part, damage, source);
        DriveablePart struck = driveableData.getPart(part);
        if (hurt && !destroyed && struck != null && !struck.isDestroyed())
            onPartPenetrated(part, damage);
        return hurt;
    }

    /**
     * Picks the driveable up as an item when an eligible player strikes an
     * unoccupied one, and reports whether it did. Survival players require ground
     * support; creative players can also pick up floating ships and airborne craft.
     *
     * <p>
     * Seats and wheels are separate collision entities that forward damage
     * straight to a part, so a click that lands on one of them used to skip this
     * entirely. On a ground vehicle the hull is usually what gets hit; on an
     * aircraft the seat and undercarriage proxies cover most of what a player
     * can reach, which is why planes could not be picked up at all. Both proxies
     * now offer the pickup first, exactly as the hull does.
     */
    protected boolean tryPickupOnAttack(@Nullable DamageSource source)
    {
        if (source == null || destroyed || hasDriveableOccupant())
            return false;
        if (!(source.getEntity() instanceof Player player) || !canPlayerUse(player, DriveableUse.PICK_UP) || !level().isClientSide && DriveablePickupRules.refused(this, player))
            return false;
        if (!player.getAbilities().instabuild && (!isSupportedByGround() || !FlansMod.teamsManager.isSurvivalCanBreakVehicles()))
            return false;
        if (!level().isClientSide && FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_PICKUP))
            pickupAsItem(player);
        return true;
    }

    public Optional<EnumDriveablePart> findNearestPart(@NotNull Vec3 worldPoint)
    {
        if (driveableData == null)
            return Optional.empty();
        Vec3 local = partFrameToModelLocal(worldToModelLocal(worldPoint));
        return driveableData.getParts().values().stream().filter(part -> part.getBox() != null).min(Comparator.comparingDouble(part -> distanceSquaredToBox(local, part.getBox().asAabb())))
            .map(DriveablePart::getType);
    }

    /** Selects the nearest damageable collision surface. */
    public Optional<VehicleExplosionTarget> resolveExplosionTarget(@NotNull Vec3 worldPoint)
    {
        return resolveExplosionTargets(worldPoint).stream().findFirst();
    }

    /** @return whether a blast can reach the part: an intact part, or the hull of a wreck still standing */
    private boolean takesBlasts(DriveablePart part)
    {
        return part.canReceiveExplosionDamage() || isWreckHull(part.getType()) && part.getBox() != null;
    }

    /** One target per active part, ordered by distance from the detonation. */
    public List<VehicleExplosionTarget> resolveExplosionTargets(@NotNull Vec3 worldPoint)
    {
        if (driveableData == null || configType == null)
            return List.of();
        Vec3 hullLocalPoint = worldToModelLocal(worldPoint);
        Vec3 turretPivot = getCollisionTurretPivot();
        Vec3 turretOffset = getCollisionTurretOffset();
        List<VehicleExplosionTarget> targets = new ArrayList<>();
        for (DriveablePart part : driveableData.getParts().values())
        {
            if (part == null || !canHitPart(part.getType()) || !takesBlasts(part))
                continue;
            AABB box = partBoxModelLocal(part.getBox());
            DriveableProjectileCollision.ClosestSurface surface = DriveableProjectileCollision.closestSurface(box, hullLocalPoint, part.getType(), getTurretYaw(), getTurretPitch(), turretPivot,
                turretOffset);
            Vec3 hullSurface = DriveableProjectileCollision.partPointToHullLocal(surface.position(), part.getType(), getTurretYaw(), getTurretPitch(), turretPivot, turretOffset);
            Vec3 worldSurface = modelLocalToWorld(hullSurface);
            List<Vec3> samples = new ArrayList<>();
            for (Vec3 sample : DriveableProjectileCollision.explosionSurfaceSamples(box, surface))
            {
                Vec3 hullSample = DriveableProjectileCollision.partPointToHullLocal(sample, part.getType(), getTurretYaw(), getTurretPitch(), turretPivot, turretOffset);
                samples.add(modelLocalToWorld(hullSample));
            }
            targets.add(new VehicleExplosionTarget(part.getType(), EnumArmorFacing.fromOutwardNormal(armorFrameToModelLocal(surface.outwardNormal())), worldSurface, worldPoint.distanceTo(worldSurface),
                samples));
        }
        targets.sort(Comparator.comparingDouble(VehicleExplosionTarget::distanceMeters).thenComparing(target -> target.part().ordinal()));
        return targets;
    }

    private void startRepair()
    {
        if (level().isClientSide || destroyed || configType == null || !configType.isCanRepair() || !(this instanceof Vehicle || this instanceof Plane) || ticksRepairing > 0
            || !isStoppedForRepair() || !isGroundedForRepair())
            return;
        ticksRepairing = configType.isEpicShip() ? configType.getShipRepairTime() : configType.getRepairTime();
        setFlag(FLAG_REPAIR, true);
        setThrottle(0F);
    }

    private void tickRepairs()
    {
        if (driveableData == null || configType == null)
            return;
        setIfChanged(DATA_CREW, ShipCrew.living(driveableData.getParts().values()));
        repairs.tick(this, ticksRepairing > 0 && !configType.isEpicShip(), ticksRepairing > 0 && configType.isEpicShip());
        if (ticksRepairing > 0)
        {
            if (ticksRepairing % DriveableRepairs.SERVICE_TICKS == 0 && getControllingEntity() instanceof ServerPlayer player)
            {
                int others = repairNearby(player);
                int seconds = (ticksRepairing + 19) / 20;
                player.displayClientMessage(configType.getRepairRange() > 0F ? Component.translatable("gui.flansmodultimate.driveable.repairing_nearby", seconds, others)
                    : Component.translatable("gui.flansmodultimate.driveable.repairing", seconds), true);
            }
            if (--ticksRepairing == 0)
                onRepairFinished();
        }
        setFlag(FLAG_REPAIR, ticksRepairing > 0);
    }

    /** A recovery vehicle repairs the damaged ones around it that its driver may use, and says how many there are. */
    private int repairNearby(ServerPlayer driver)
    {
        float range = configType.getRepairRange();
        if (range <= 0F)
            return 0;
        List<Driveable> others = level().getEntitiesOfClass(Driveable.class, getBoundingBox().inflate(range),
            other -> other != this && other.acceptsFieldRepair() && other.canPlayerUseWithoutBinding(driver, DriveableUse.RIDE));
        others.forEach(other -> other.repairs.service());
        return others.size();
    }

    /** Whether it stands still with damage a field repair can mend. Ships have their own damage control. */
    private boolean acceptsFieldRepair()
    {
        return driveableData != null && configType != null && configType.isCanRepair() && !configType.isEpicShip() && !isWreck() && isStoppedForRepair() && isGroundedForRepair()
            && driveableData.getParts().values().stream().anyMatch(part -> part.isDestroyed() ? DriveableRepairs.canRebuild(this, part) : canRepairPart(part.getType()));
    }

    /** Called as a repair the driver started comes to its end. Server side. */
    protected void onRepairFinished()
    {
        // Most driveables have nothing left to do.
    }

    /**
     * Someone aboard presses the repair key, which fights a fire before it repairs. Server side.
     *
     * @return whether there was a fire to fight, so that no repair starts
     */
    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    protected boolean useFireExtinguisher(@NotNull Player player)
    {
        return false;
    }

    /** Operator repair bypasses part dependencies so even destroyed child parts are restored in one pass. */
    public boolean repairAllParts()
    {
        if (level().isClientSide || driveableData == null || destroyed)
            return false;
        for (DriveablePart part : driveableData.getParts().values())
        {
            part.repair(part.getMaxHealth());
            part.extinguish();
            part.replaceCrew();
        }
        destroyedParts.clear();
        return true;
    }

    public boolean repairFromTool(@NotNull Player player, int amount)
    {
        if (level().isClientSide || amount <= 0 || driveableData == null || !canPlayerUse(player, DriveableUse.RIDE))
            return false;
        Vec3 origin = player.getEyePosition();
        Vec3 motion = player.getLookAngle().scale(6D);
        EnumDriveablePart selected = attackFromBullet(origin, motion, true).stream().filter(DriveableHit.class::isInstance).map(DriveableHit.class::cast).map(DriveableHit::getPart)
            .filter(this::canRepairPart).findFirst().orElseGet(() -> findNearestDamagedPart(origin).orElse(null));
        if (selected == null)
            return false;
        return repairPart(selected, DriveableRepairRules.toolAmount(driveableData.getPart(selected).getMaxHealth(), amount));
    }

    /** Repairs the damaged part nearest a point, as a repair tool used from there would, for repairers that are no players. */
    public boolean repairNearestPart(Vec3 origin, int amount)
    {
        if (level().isClientSide || amount <= 0 || driveableData == null || destroyed)
            return false;
        return findNearestDamagedPart(origin).map(part -> repairPart(part, DriveableRepairRules.toolAmount(driveableData.getPart(part).getMaxHealth(), amount))).orElse(false);
    }

    /** The share of its hit points the driveable has left over every part that has any, or empty before its data is known. */
    public OptionalDouble getHealthShare()
    {
        if (driveableData == null)
            return OptionalDouble.empty();
        double health = 0D;
        double maximum = 0D;
        for (DriveablePart part : driveableData.getParts().values())
        {
            if (part.getMaxHealth() <= 0F)
                continue;
            health += Math.max(0F, part.getHealth());
            maximum += part.getMaxHealth();
        }
        return maximum <= 0D ? OptionalDouble.empty() : OptionalDouble.of(Math.min(1D, health / maximum));
    }

    private Optional<EnumDriveablePart> findNearestDamagedPart(Vec3 origin)
    {
        if (driveableData == null)
            return Optional.empty();
        return driveableData.getParts().values().stream().filter(part -> canRepairPart(part.getType())).min(Comparator.comparingDouble(part ->
        {
            CollisionBox box = part.getBox();
            Vec3 centre = box == null ? position() : partFrameToWorld(boxCentre(box));
            return centre.distanceToSqr(origin);
        })).map(DriveablePart::getType);
    }

    public boolean canRepairPart(@Nullable EnumDriveablePart part)
    {
        if (part == null || driveableData == null || destroyed)
            return false;
        DriveablePart state = driveableData.getPart(part);
        if (state == null || state.getMaxHealth() <= 0F || state.getHealth() >= state.getMaxHealth())
            return false;
        for (EnumDriveablePart parent : part.getParents())
        {
            if (!isPartIntact(parent))
                return false;
        }
        return true;
    }

    /** Repairs one part after validating its dependency chain. Inventory costs are owned by the caller. */
    public boolean repairPart(@Nullable EnumDriveablePart part, float amount)
    {
        if (level().isClientSide || amount <= 0F || !Float.isFinite(amount) || !canRepairPart(part))
            return false;
        DriveablePart state = initializedData().getPart(part);
        if (state == null || state.repair(amount) <= 0F)
            return false;
        state.extinguish();
        destroyedParts.remove(part);
        return true;
    }

    private static double distanceSquaredToBox(Vec3 point, AABB box)
    {
        double dx = Math.max(box.minX - point.x, Math.max(0D, point.x - box.maxX));
        double dy = Math.max(box.minY - point.y, Math.max(0D, point.y - box.maxY));
        double dz = Math.max(box.minZ - point.z, Math.max(0D, point.z - box.maxZ));
        return dx * dx + dy * dy + dz * dz;
    }

    protected boolean hasFuelForEngine()
    {
        return hasFuelForEngine(isFuelFree());
    }

    /** @param free whether it needs none */
    protected boolean hasFuelForEngine(boolean free)
    {
        if (configType != null && !configType.isWorksUnderWater() && isUnderWater())
            return false;
        if (configType == null || configType.getFuelTankSize() < 0F || !FlansMod.teamsManager.isVehiclesNeedFuel())
            return true;
        return getFuel() > 0F || free;
    }

    /** @return whether it flies or drives without fuel because of who controls it */
    protected boolean isFuelFree()
    {
        return getControllingEntity() instanceof Player player && player.getAbilities().instabuild;
    }

    protected float getEngineSpeed()
    {
        PartType engine = driveableData == null ? null : driveableData.getEngine();
        return engine == null ? 1F : Math.max(0.05F, engine.getEngineSpeed());
    }

    protected float getEnginePower()
    {
        PartType engine = driveableData == null ? null : driveableData.getEngine();
        return engine == null ? 10F : Math.max(0F, engine.getEnginePower());
    }

    protected void consumeFuel(float load)
    {
        if (level().isClientSide || driveableData == null || configType == null || configType.getFuelTankSize() < 0F || !FlansMod.teamsManager.isVehiclesNeedFuel() || isFuelFree())
            return;
        PartType engine = driveableData.getEngine();
        float consumption = engine == null ? 1F : Math.max(0F, engine.getFuelConsumption());
        setFuel(getFuel() - consumption * Math.max(0F, load) / 20F);
    }

    /** @return whether there is room in the tank, and fuel is needed at all */
    private boolean takesFuel()
    {
        return driveableData != null && configType != null && FlansMod.teamsManager.isVehiclesNeedFuel() && configType.getFuelTankSize() > 0F && getFuel() < getFuelCapacity();
    }

    /** Fills the tank from a container that is not its own, by the same rules as from its inventory. Server side. */
    void refuelFrom(Container container)
    {
        if (level().isClientSide || isWreck())
            return;
        fuelHyperdrive(container, 0, container.getContainerSize());
        if (!takesFuel())
            return;
        PartType engine = initializedData().getEngine();
        if (engine != null && engine.isUseRFPower())
        {
            refuelFromEnergyItems(engine, container);
            return;
        }
        for (int slot = 0; slot < container.getContainerSize(); slot++)
        {
            if (refuelFromSlot(container, slot))
                return;
        }
    }

    protected void refuelFromInventory()
    {
        if (driveableData == null || configType == null || !configType.isRefuelFromInventory())
            return;
        DriveableData data = initializedData();
        if (!fuelHyperdrive(data, data.getFuelSlot(), data.getFuelSlot() + 1))
            fuelHyperdrive(data, data.getCargoInventoryStart(), data.getCargoInventoryStart() + data.getNumCargoSlots());
        if (!takesFuel())
            return;
        PartType engine = data.getEngine();
        if (engine != null && engine.isUseRFPower())
        {
            refuelFromEnergyItems(engine, data);
            return;
        }
        if (refuelFromSlot(data, data.getFuelSlot()))
            return;

        int cargoStart = data.getCargoInventoryStart();
        int cargoEnd = cargoStart + data.getNumCargoSlots();
        for (int slot = cargoStart; slot < cargoEnd; slot++)
        {
            if (refuelFromSlot(data, slot))
                return;
        }
    }

    /** Puts one item of hyperdrive fuel from these slots into the hyperdrive if there is room for it. */
    private boolean fuelHyperdrive(Container container, int from, int to)
    {
        if (initializedType().getHyperdriveTankSize() <= 0)
            return false;
        for (int slot = from; slot < to; slot++)
        {
            ItemStack stack = container.getItem(slot);
            if (DriveableSupplies.fuelHyperdrive(this, stack, true))
            {
                container.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
                return true;
            }
        }
        return false;
    }

    /** Burns whatever is in this slot: a fuel part, or a container of liquid fuel. */
    private boolean refuelFromSlot(Container container, int slot)
    {
        return refuelFromFuelSlot(container, slot) || refuelFromFluidContainer(container, slot);
    }

    /**
     * Empties one bucket's worth of liquid fuel out of a container in this slot.
     *
     * <p>
     * Fuel is taken a bucket at a time and only when the tank has room for all of it, so a
     * part-filled tank never swallows a bucket for less than it is worth. The emptied
     * container is left behind, exactly where the full one was.
     * </p>
     */
    private boolean refuelFromFluidContainer(Container container, int slot)
    {
        ItemStack stack = container.getItem(slot);
        var handler = FluidContainerPlatform.handlerFor(stack);
        if (handler == null)
            return false;

        var held = FluidContainerPlatform.firstMatchingTank(handler, fluid -> FluidFuel.fuelPerBucket(fluid) > 0);
        if (held.isEmpty())
            return false;
        int fuelPerBucket = FluidFuel.fuelPerBucket(held.getFluid());

        int drawn = Math.min(held.getAmount(), FluidFuel.BUCKET);
        float gain = drawn * fuelPerBucket / (float) FluidFuel.BUCKET;
        if (getFuel() + gain > getFuelCapacity())
            return false;

        // Named explicitly so a multi-tank container cannot hand back a different liquid.
        var drained = FluidContainerPlatform.drain(handler, held, drawn);
        if (drained.isEmpty())
            return false;

        setFuel(getFuel() + drained.getAmount() * fuelPerBucket / (float) FluidFuel.BUCKET);
        returnEmptiedContainer(container, slot, stack, handler.getContainer());
        container.setChanged();
        return true;
    }

    /**
     * Puts the emptied container back where the full one came from.
     *
     * <p>
     * Buckets do not stack, so the usual case is a straight swap. A stackable container is
     * consumed one at a time and its empty stowed anywhere it fits, or dropped if the
     * driveable is full, rather than being destroyed.
     * </p>
     */
    private void returnEmptiedContainer(Container container, int slot, ItemStack original, ItemStack emptied)
    {
        if (original.getCount() <= 1)
        {
            container.setItem(slot, emptied);
            return;
        }

        original.shrink(1);
        container.setItem(slot, original);
        if (emptied.isEmpty())
            return;
        if (!InventoryHelper.addItemStackToContainer(container, emptied, false, true, false, container.getContainerSize()))
            spawnAtLocation(emptied);
    }

    /** Transfers fuel from one inventory slot, preserving partial-can damage and stack state. */
    private boolean refuelFromFuelSlot(Container container, int slot)
    {
        ItemStack stack = container.getItem(slot);
        if (!(stack.getItem() instanceof PartItem partItem) || partItem.getConfigType().getCategory() != PartType.Category.FUEL)
            return false;
        int capacity = Math.max(0, partItem.getConfigType().getFuel());
        if (capacity == 0)
            return false;
        int stored = Math.max(0, capacity - stack.getDamageValue());
        if (stored == 0)
        {
            stack.shrink(1);
            container.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
            return false;
        }
        int transfer = Math.min(stored, Math.max(1, Mth.ceil(getFuelCapacity() - getFuel())));
        setFuel(getFuel() + transfer);
        stack.setDamageValue(stack.getDamageValue() + transfer);
        if (stack.getDamageValue() >= capacity)
            stack.shrink(1);
        container.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
        return true;
    }

    private void refuelFromEnergyItems(@NotNull PartType engine, Container container)
    {
        int drawRate = Math.max(1, engine.getRfDrawRate());
        float tankCapacity = Math.max(0F, getFuelCapacity());
        for (int slot = 0; slot < container.getContainerSize() && getFuel() < tankCapacity; slot++)
        {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty())
                continue;
            var energy = ItemCapabilities.energy(stack);
            if (energy == null || !energy.canExtract())
                continue;

            double room = tankCapacity - getFuel();
            int roomLimitedDraw = (int) Math.min(drawRate, Math.ceil(room * drawRate / 2D));
            if (roomLimitedDraw <= 0)
                break;
            int extracted = Math.max(0, energy.extractEnergy(roomLimitedDraw, false));
            if (extracted == 0)
                continue;
            setFuel((float) Math.min(tankCapacity, getFuel() + 2D * extracted / drawRate));
            container.setChanged();
        }
    }

    /**
     * Purely visual, so each client spawns these from the replicated throttle, engine
     * and part state instead of the server streaming one packet per emission.
     */
    protected void emitConfiguredParticles()
    {
        if (!level().isClientSide || configType == null || (configType.getEmitters().isEmpty() && configType.getAfterburnEmitters().isEmpty()) || !ClientHooks.PLAYER.isLocalPlayerWithinSqr(this, EMITTER_PARTICLE_RANGE * EMITTER_PARTICLE_RANGE))
            return;
        if (configType.isEmittersRequireOccupant() && !hasDriveableOccupant())
            return;
        if ((this instanceof Vehicle || this instanceof Plane) && !isEngineActive())
            return;
        boolean burning = isAfterburnerBurning();
        // Legacy packs author afterburn exhaust as plain throttle emitters; with a simulated afterburner the switch and its throttle detent decide instead.
        boolean afterburnerGoverned = hasAfterburner();
        (burning ? java.util.stream.Stream.concat(configType.getEmitters().stream(), configType.getAfterburnEmitters().stream()) : configType.getEmitters().stream()).forEach(emitter ->
        {
            if (tickCount % emitter.getEmitRate() != 0 || !isPartIntact(emitter.getPart()))
                return;
            boolean governedExhaust = afterburnerGoverned && FlanParticles.FM_AFTERBURN.equals(emitter.getParticleType());
            if (governedExhaust && !burning)
                return;
            float throttle = getThrottle();
            if (!governedExhaust && (throttle < emitter.getMinThrottle() || throttle > emitter.getMaxThrottle()))
                return;

            DriveablePart partState = driveableData == null ? null : driveableData.getPart(emitter.getPart());
            if (partState == null || partState.getMaxHealth() <= 0F)
                return;
            float health = partState.getHealth() / partState.getMaxHealth();
            if (health < emitter.getMinHealth() || health > emitter.getMaxHealth())
                return;

            Vec3 localOrigin = new Vec3(emitter.getOrigin().x + (random.nextFloat() - 0.5F) * emitter.getExtents().x, emitter.getOrigin().y + (random.nextFloat() - 0.5F) * emitter.getExtents().y,
                emitter.getOrigin().z + (random.nextFloat() - 0.5F) * emitter.getExtents().z);
            Vec3 localVelocity = new Vec3(emitter.getVelocityVector().x, emitter.getVelocityVector().y, emitter.getVelocityVector().z);
            localOrigin = rotateLegacyModelVector(localOrigin);
            localVelocity = rotateLegacyModelVector(localVelocity);

            Vec3 origin;
            Vec3 direction;
            if (isTurretMountedPart(emitter.getPart()))
            {
                float pitch = emitter.getPart() == EnumDriveablePart.BARREL ? getTurretPitch() : 0F;
                origin = turretPointToWorld(localOrigin, getTurretYaw(), pitch);
                direction = modelLocalDirectionToWorld(rotateTurretLocalDirection(localVelocity, getTurretYaw(), pitch));
            }
            else
            {
                origin = modelLocalToWorld(localOrigin);
                direction = modelLocalDirectionToWorld(localVelocity);
            }
            // Carry the exhaust with the aircraft so fast flight does not separate it into isolated puffs.
            if (FlanParticles.FM_AFTERBURN.equals(emitter.getParticleType()))
            {
                Vec3 movement = position().subtract(xo, yo, zo);
                // Particles advance later in this tick; start at the previous anchor before inheriting that movement.
                origin = origin.subtract(movement);
                direction = direction.add(movement);
            }

            // Afterburner exhaust grows with the lever, full size at full throttle.
            float scale = governedExhaust || configType.getAfterburnEmitters().contains(emitter) ? Mth.clamp(throttle, 0F, 1F) : 1F;
            ClientHooks.RENDER.spawnParticle(emitter.getParticleType(), origin.x, origin.y, origin.z, direction.x, direction.y, direction.z, scale);
        });
    }

    public boolean hasDriveableOccupant()
    {
        if (!getPassengers().isEmpty())
            return true;
        for (Seat seat : seats)
        {
            if (seat != null && !seat.getPassengers().isEmpty())
                return true;
        }
        return false;
    }

    /** Convert legacy model X/Z coordinates to the modern driveable basis. */
    protected static Vec3 rotateLegacyModelVector(@NotNull Vec3 vector)
    {
        return LegacyDriveableCoordinates.toLocal(vector);
    }

    /**
     * Converts a type-file vector to the model-local facing used by this
     * driveable, without the lateral mirror that {@link #attachmentModelLocal}
     * applies.
     *
     * <p>
     * Kept for the points where the mirror would be wrong or pointless: the
     * synthetic forward vector, whose lateral component is zero either way; and
     * wheel anchors, which come in symmetric sets and whose left/right lever arms are derived
     * in this same basis by {@code applyWheelContactPhysics}. Mirroring wheels
     * alone would inverse the roll response on side slopes while moving nothing
     * a player can see.
     * </p>
     */
    protected Vec3 configuredModelLocal(@NotNull Vec3 legacy)
    {
        Vec3 local = LegacyDriveableCoordinates.toLocal(legacy);
        return this instanceof Plane ? LegacyDriveableCoordinates.applyPlaneModelFacing(local) : local;
    }

    private Vec3 configuredModelLocal(@NotNull com.flansmod.common.vector.Vector3f legacy)
    {
        Vec3 local = LegacyDriveableCoordinates.toLocal(legacy);
        return this instanceof Plane ? LegacyDriveableCoordinates.applyPlaneModelFacing(local) : local;
    }

    /** Mirrors a legacy-derived seat point across the driveable's local Z axis. */
    private static Vec3 mirrorAroundLocalZAxis(@NotNull Vec3 vector)
    {
        return new Vec3(-vector.x, vector.y, vector.z);
    }

    public boolean bindOrCheckKey(@NotNull Player player, @NotNull ItemStack keyStack)
    {
        if (!(keyStack.getItem() instanceof ToolItem tool) || !tool.getConfigType().isKey())
            return false;
        String expected = getUUID().toString();
        String key = ItemStackData.copy(keyStack).getString(NBT_KEY_ID);
        if (StringUtils.isBlank(key))
        {
            if (locked && ownerId != null && !ownerId.equals(player.getUUID()) && !player.getAbilities().instabuild)
                return false;
            ItemStackData.update(keyStack, tag -> tag.putString(NBT_KEY_ID, expected));
            locked = true;
            if (ownerId == null)
                ownerId = player.getUUID();
            return true;
        }
        return expected.equals(key);
    }

    public boolean canPlayerAccess(@NotNull Player player)
    {
        if (!locked || player.getAbilities().instabuild || ownerId != null && ownerId.equals(player.getUUID()))
            return true;
        return bindOrCheckKey(player, player.getMainHandItem()) || bindOrCheckKey(player, player.getOffhandItem());
    }

    /** Reads entry access without binding a blank key or changing ownership, for deployment availability queries. */
    public boolean canPlayerAccessWithoutBinding(@NotNull Player player)
    {
        return !locked || player.getAbilities().instabuild || ownerId != null && ownerId.equals(player.getUUID()) || hasMatchingKey(player.getMainHandItem())
            || hasMatchingKey(player.getOffhandItem());
    }

    /** Whether the player may use this driveable: other mods are asked first, then the lock. The client only knows the lock. */
    public boolean canPlayerUse(@NotNull Player player, @NotNull DriveableUse use)
    {
        DriveableUseRule.Answer answer = askUseRules(player, use);
        return answer == DriveableUseRule.Answer.ALLOW || answer == DriveableUseRule.Answer.UNDECIDED && canPlayerAccess(player);
    }

    /** {@link #canPlayerUse} without binding a blank key or changing ownership. */
    public boolean canPlayerUseWithoutBinding(@NotNull Player player, @NotNull DriveableUse use)
    {
        DriveableUseRule.Answer answer = askUseRules(player, use);
        return answer == DriveableUseRule.Answer.ALLOW || answer == DriveableUseRule.Answer.UNDECIDED && canPlayerAccessWithoutBinding(player);
    }

    private DriveableUseRule.Answer askUseRules(Player player, DriveableUse use)
    {
        if (isHeld())
            return DriveableUseRule.Answer.DENY;
        return level().isClientSide ? DriveableUseRule.Answer.UNDECIDED : DriveableUseRules.ask(this, player, use);
    }

    private boolean hasMatchingKey(ItemStack stack)
    {
        return stack.getItem() instanceof ToolItem tool && tool.getConfigType().isKey() && getUUID().toString().equals(ItemStackData.copy(stack).getString(NBT_KEY_ID));
    }

    public boolean canPlayerAccessInventory(@NotNull Player player)
    {
        if (!player.isAlive() || !canPlayerUse(player, DriveableUse.CARGO))
            return false;
        // Seats of large driveables, such as a titan's cockpit, sit far beyond reach
        // of the hull origin, so the reach limit only applies to players outside.
        if (getSeat(player) == null && player.distanceToSqr(this) > INVENTORY_REACH_SQUARED)
            return false;
        // An aircraft without in-flight inventory access only opens parked on the ground.
        return !(configType instanceof PlaneType plane && !plane.isInvInflight() && (!onGround() || Math.abs(getThrottle()) >= 0.1F));
    }

    public Container getDriveableInventory()
    {
        return driveableData;
    }

    /** Opens the inventory window this driveable uses by default. */
    public boolean openDriveableMenu(@NotNull ServerPlayer player)
    {
        return openDriveableInventoryMenu(player);
    }

    /** Opens the paged driveable inventory window, even for driveables with a window of their own. */
    public boolean openDriveableInventoryMenu(@NotNull ServerPlayer player)
    {
        return openDriveableInventoryMenu(player, DriveableInventoryMenu.Page.MENU);
    }

    /** Opens the paged driveable inventory window directly on one of its pages. */
    public boolean openDriveableInventoryMenu(@NotNull ServerPlayer player, DriveableInventoryMenu.Page page)
    {
        if (!canPlayerAccessInventory(player) || driveableData == null || configType == null)
            return false;
        MenuPlatform.open(player, new SimpleMenuProvider((containerId, inventory, ignored) -> new DriveableInventoryMenu(containerId, inventory, this, page), ModUtils.getDisplayName(configType)),
            buffer -> buffer.writeVarInt(getId()).writeVarInt(page.ordinal()).writeVarInt(-1));
        return true;
    }

    /** Opens only the ammunition slot belonging to the passenger's current gunner seat. */
    public boolean openPassengerGunInventoryMenu(@NotNull ServerPlayer player, @NotNull Seat seat)
    {
        if (!canPlayerAccessInventory(player) || driveableData == null || configType == null || seat.getDriveable() != this || seat.getRiddenByEntity() != player || seat.isDriverSeat())
            return false;
        SeatInfo info = configType.getSeat(seat.getSeatIndex());
        if (info == null || info.getGunType() == null || info.getGunnerID() < 0 || info.getGunnerID() >= driveableData.getNumAmmoSlots())
            return false;

        int seatIndex = seat.getSeatIndex();
        MenuPlatform.open(player, new SimpleMenuProvider((containerId, inventory, ignored) -> new DriveableInventoryMenu(containerId, inventory, this, DriveableInventoryMenu.Page.GUNS, seatIndex),
            ModUtils.getDisplayName(configType)), buffer -> buffer.writeVarInt(getId()).writeVarInt(DriveableInventoryMenu.Page.GUNS.ordinal()).writeVarInt(seatIndex));
        return true;
    }

    @Override
    @NotNull
    public InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand)
    {
        ItemStack held = player.getItemInHand(hand);
        if (this instanceof Plane plane && plane.isRemoteDrone() && RemoteDroneLink.isController(held))
            return plane.interactWithController(player, held);
        if (held.getItem() instanceof ToolItem tool && tool.getConfigType().isKey())
            return InteractionResult.sidedSuccess(level().isClientSide || bindOrCheckKey(player, held));
        if (isWreck() || ToolItem.isHoldingRepairTool(player))
            return InteractionResult.PASS;
        if (!canPlayerUse(player, DriveableUse.RIDE) || player.isSpectator() || !FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ENTER))
            return InteractionResult.PASS;
        if (level().isClientSide)
            return InteractionResult.SUCCESS;

        if (mountAttachment(player, held) || toggleTieDown(player, hand))
            return InteractionResult.CONSUME;

        // A seat proxy can be hidden behind the much larger vehicle hitbox.
        // Continue the click ray through that hitbox so clicking a passenger
        // position does not silently fall back to the driver seat.
        Seat target = findTargetedSeat(player);
        if (target != null && !SeatOccupants.canEnter(target, player, false))
            return InteractionResult.CONSUME;
        if (target == null)
            target = findPreferredAvailableSeat(player);
        if (target == null)
            return InteractionResult.PASS;
        return target.tryEnter(player) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /** @return what is mounted on it, with the boxes and armour that adds */
    public MountedAttachments getMountedAttachments()
    {
        return driveableData == null ? MountedAttachments.NONE : driveableData.getMountedAttachments();
    }

    /** Puts a held attachment onto the vehicle if it fits there. Runs on both sides. */
    boolean mountAttachment(Player player, ItemStack held)
    {
        return driveableData != null && !player.isSpectator() && !isWreck() && FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ENTER)
            && VehicleAttachments.mount(player, driveableData, held);
    }

    boolean toggleTieDown(Player player, InteractionHand hand)
    {
        if (level().isClientSide || hand != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !player.getItemInHand(hand).isEmpty()
            || player.isSpectator() || isWreck() || !canPlayerUse(player, DriveableUse.DRIVE) || !FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ENTER))
            return false;
        boolean aircraft = this instanceof Plane;
        if (!aircraft && !(this instanceof Vehicle && getConfigType() instanceof VehicleType type && !type.getWheelPositions().isEmpty()))
            return false;
        // Tracks and hulls have no wheels to chock, so they are lashed down.
        boolean wheeled = !aircraft && getConfigType() instanceof VehicleType type && !type.isTracked() && !type.isShip();
        String groundMessage = wheeled ? "chocks." : "lashing.";
        String message = "message.flansmodultimate.driveable." + (aircraft ? "tie_down." : groundMessage);
        if (tieDown != null)
        {
            clearTieDown();
            player.displayClientMessage(Component.translatable(message + "released"), true);
            return true;
        }
        if (wheelSupport == null)
            return false;
        EmplacementFrame frame = EmplacementFrame.at(level(), wheelSupport);
        if (frame.deckId() == null)
            return false;
        if ((aircraft && !isGearDeployed()) || Math.abs(getThrottle()) > PARKED_THROTTLE || getDeltaMovement().lengthSqr() > 0.0004D)
        {
            player.displayClientMessage(Component.translatable(message + "stop"), true);
            return true;
        }
        secure(frame);
        player.displayClientMessage(Component.translatable(message + "secured"), true);
        return true;
    }

    private void secure(EmplacementFrame frame)
    {
        boolean aircraft = this instanceof Plane;
        DriveableAttitude attitude = aircraft ? attitudeAt(getYaw(), getPitch(), getRoll()) : DriveableAttitude.of(getEntityFacingYaw(), getPitch(), getRoll());
        tieDown = DeckTieDown.capture(frame, wheelSupport, position(), attitude);
        setFlag(FLAG_TIED_DOWN, true);
    }

    /** Secures the driveable where it stands if its wheels are on a moving deck. Server side. */
    protected boolean secureToDeck()
    {
        if (tieDown != null || wheelSupport == null)
            return false;
        EmplacementFrame frame = EmplacementFrame.at(level(), wheelSupport);
        if (frame.deckId() == null)
            return false;
        secure(frame);
        return true;
    }

    /** Whether the wheels stand on a moving deck. */
    protected boolean onMovingDeck()
    {
        return wheelSupport != null && EmplacementFrame.at(level(), wheelSupport).deckId() != null;
    }

    protected void releaseTieDown()
    {
        if (tieDown != null)
            clearTieDown();
    }

    protected boolean followTieDown()
    {
        if (tieDown == null)
            return false;
        EmplacementFrame frame = EmplacementFrame.at(level(), tieDown.support());
        if (!tieDown.deck().equals(frame.deckId()) || level().isEmptyBlock(tieDown.support()))
        {
            clearTieDown();
            return false;
        }
        DriveableAttitude pose = tieDown.worldAttitude(frame);
        setPos(frame.worldPosition(tieDown.position()));
        boolean aircraft = this instanceof Plane;
        setOrientation(LegacyDriveableCoordinates.driveableYawFromRenderedForward(pose.heading(), aircraft), aircraft ? -pose.pitch() : pose.pitch(), aircraft ? -pose.roll() : pose.roll());
        setDeltaMovement(Vec3.ZERO);
        setThrottle(0F);
        if (!level().isClientSide)
            VehicleDeckContact.load(this, tieDown.support());
        return true;
    }

    /** The deck block a secured driveable is tied to, in its deck's grid. */
    @Nullable
    public BlockPos tieDownSupport()
    {
        return tieDown == null ? null : tieDown.support();
    }

    /** Where a secured driveable stands, in its deck's grid. */
    @Nullable
    public Vec3 tieDownPosition()
    {
        return tieDown == null ? null : tieDown.position();
    }

    /**
     * Follows a tie-down whose blocks were moved to another grid, where {@code turn} maps the old grid's
     * directions. Blocks that left for the open world release the driveable where it stands.
     */
    public void moveTieDown(@Nullable UUID deck, BlockPos support, Vec3 position, UnaryOperator<Vec3> turn)
    {
        if (tieDown == null)
            return;
        if (deck == null)
            clearTieDown();
        else
            tieDown = new DeckTieDown(deck, support.immutable(), position, turn.apply(tieDown.front()), turn.apply(tieDown.roof()));
    }

    private void clearTieDown()
    {
        tieDown = null;
        setFlag(FLAG_TIED_DOWN, false);
        clearWheelContact();
    }

    @Nullable
    private Seat findTargetedSeat(@NotNull Player player)
    {
        Vec3 rayStart = player.getEyePosition();
        Vec3 rayEnd = rayStart.add(player.getLookAngle().scale(6D));
        Seat closest = null;
        double closestDistance = Double.MAX_VALUE;
        for (Seat seat : seats)
        {
            if (!isUsableSeat(seat))
                continue;
            // Slightly widen the logical proxy while retaining separation
            // between neighbouring seats and preserving ray-depth ordering.
            AABB target = seat.getBoundingBox().inflate(0.3D);
            Optional<Vec3> intersection = target.contains(rayStart) ? Optional.of(rayStart) : target.clip(rayStart, rayEnd);
            if (intersection.isEmpty())
                continue;
            double distance = rayStart.distanceToSqr(intersection.get());
            if (distance < closestDistance)
            {
                closest = seat;
                closestDistance = distance;
            }
        }
        return closest;
    }

    @Nullable
    private Seat findPreferredAvailableSeat(Player player)
    {
        Seat fallback = null;
        for (Seat seat : seats)
        {
            if (isUsableSeat(seat) && SeatOccupants.canEnter(seat, player, false) && canPlayerUse(player, seat.getUse()))
            {
                fallback = seat;
                if (seat.isDriverSeat())
                    break;
            }
        }
        return fallback;
    }

    /**
     * Seats a rider that was put on the hull itself, as a mob-mounting tool or the {@code /ride} command does, in the first
     * free seat, the driver's first. The hull carries nobody: left on it, the rider would sit on top of the driveable,
     * away from every seat, and could neither drive nor man a gun. Server thread.
     *
     * @return whether a seat took the rider
     */
    public boolean seatHullRider(@NotNull LivingEntity rider)
    {
        for (Seat seat : seats)
        {
            if (isUsableSeat(seat) && !seat.isAircraftSpot() && !seat.isVehicleSpot() && seat.getPassengers().isEmpty() && rider.startRiding(seat, true))
                return true;
        }
        return false;
    }

    public boolean isUsableSeat(@Nullable Seat seat)
    {
        return !destroyed && seat != null && seat.isAlive() && isPartIntact(seat.getSeatInfo() == null ? EnumDriveablePart.CORE : seat.getSeatInfo().getPart());
    }

    @Override
    public boolean isPickable()
    {
        return isAlive();
    }

    @Override
    public ItemStack getPickedResult(HitResult target)
    {
        if (configType == null)
            return ItemStack.EMPTY;
        ItemStack result = ModUtils.getItemStack(configType).orElse(ItemStack.EMPTY);
        if (!result.isEmpty() && getPaintjobId() != 0)
            configType.applyPaintjobToStack(result, configType.getPaintjob(getPaintjobId()));
        if (result.isEmpty())
            return result;
        if (driveableData != null && driveableData.saveAttachments().size() > 0)
            ItemStackData.update(result, tag -> tag.merge(driveableData.saveAttachments()));
        // Match the creative-tab stack so vanilla Pick Item finds the painted variant.
        return DriveableData.fillUpNew(configType, result);
    }

    public ItemStack createDropStack()
    {
        if (configType == null || driveableData == null)
            return ItemStack.EMPTY;
        ItemStack result = sourceStack.isEmpty() ? ModUtils.getItemStack(configType).orElse(ItemStack.EMPTY) : sourceStack.copy();
        if (result.isEmpty())
            return ItemStack.EMPTY;
        result.setCount(1);
        return driveableData.copyToStack(result);
    }

    protected void pickupAsItem(Player player)
    {
        ItemStack stack = createDropStack();
        if (!stack.isEmpty() && !player.getInventory().add(stack))
            spawnAtLocation(stack, 0.25F);
        suppressDrops = true;
        DriveableUseRules.pickedUp(this, player);
        discard();
    }

    /**
     * The blast of the driveable's death. A ground vehicle or ship that can carry ammunition gives the authored one in full
     * only with a full load. Where the pack authored no damage for it, the explosives aboard hurt those nearby instead.
     */
    private void explodeOnDeath()
    {
        if (level().isClientSide || configType == null)
            return;
        boolean byAmmunition = configType.ammoDetonates() && carriesAmmunition() && AmmoDetonation.decidesBlast(getDamageClass());
        boolean authored = configType.isExplosionWhenDestroyed() && configType.getDeathExplosionRadius() > 0F;
        float share = byAmmunition ? AmmoDetonation.blastShare(wreckLoad) : 1F;
        if (authored)
        {
            createExplosion(new DriveableExplosion(configType.getDeathFireRadius() * share, configType.getDeathExplosionRadius() * share, configType.isDeathExplosionBreaksBlocks(),
                configType.getDeathExplosionDamageVsLiving() * share, configType.getDeathExplosionDamageVsPlayer() * share, configType.getDeathExplosionDamageVsPlane() * share,
                configType.getDeathExplosionDamageVsVehicle() * share), position());
        }
        if (byAmmunition && !(authored && configType.hasDeathExplosionDamage()))
            ammunitionAboard().detonate(this, lastAtkEntity instanceof LivingEntity living ? living : null, getPartWorldCentre(EnumDriveablePart.CORE));
    }

    protected void destroyDriveable()
    {
        if (destroyed)
            return;
        destroyed = true;
        restoreRiderVisibility();
        if (!level().isClientSide)
            killFeed.announce(this);
        dropCarriedVehicles();
        // Read before the cargo is dropped: what was aboard decides the blast, how it burns and whether it cooks off.
        wreckLoad = currentLoad();
        explodeOnDeath();
        if (configType != null && level() instanceof ServerLevel serverLevel)
            configType.getDeathBlasts().forEach(blast -> blast.play(serverLevel, position()));
        for (Seat seat : seats)
        {
            if (seat == null)
                continue;
            for (Entity passenger : List.copyOf(seat.getPassengers()))
            {
                passenger.stopRiding();
                killCrewMember(passenger);
            }
        }
        for (Entity passenger : List.copyOf(getPassengers()))
        {
            passenger.stopRiding();
            killCrewMember(passenger);
        }
        if (!suppressDrops)
            dropContents();
        if (lastAtkEntity instanceof ServerPlayer attacker)
        {
            try
            {
                FlansMod.teamsManager.getStats(attacker).recordVehicleDestroyed();
            }
            catch (RuntimeException ignored)
            {
                // Teams data is optional outside a running server/round.
            }
        }
        if (!becomeWreck())
        {
            // Gone at once: tell those watching first, so they still see how it died.
            PacketHandler.sendToTracking(new PacketDriveableDestroyed(getId(), false, wreckLoad.pack()), this);
            discard();
        }
    }

    // Wrecks

    /** Converts a newly spawned replacement into an inert wreck without another death explosion or item drops. Server thread only. */
    public boolean makeReplacementWreck()
    {
        if (!becomeWreck())
            return false;
        destroyed = true;
        return true;
    }

    /** @return whether this driveable stays as a wreck once destroyed: wrecks are on and its type does not opt out */
    protected boolean leavesWreck()
    {
        return getWreckLifetimeTicks() > 0 && (configType == null || !configType.isNoWreck());
    }

    /** @return ticks this driveable's wreck lasts: the server's wreck lifetime, shortened by its type's own; 0 when wrecks are off */
    public int getWreckLifetimeTicks()
    {
        int serverLifetime = ModCommonConfig.driveableWreckLifetimeTicks();
        return configType == null ? serverLifetime : configType.wreckLifetimeTicks(serverLifetime);
    }

    /** @return whether this driveable's wreck burns and smokes, which its type can turn off */
    public boolean hasWreckSmoke()
    {
        return configType == null || configType.isWreckSmoke();
    }

    /**
     * Leaves the destroyed driveable where it died as a wreck: it cannot be entered or driven, keeps its collision,
     * falls or sinks under its own weight and burns out until its lifetime is over. Server side.
     *
     * @return false when wrecks are turned off, and the driveable should be removed at once
     */
    protected boolean becomeWreck()
    {
        if (level().isClientSide || isRemoved() || !leavesWreck())
            return false;
        wreckTicks = 0;
        FlansMod.teamsManager.stampWreck(this);
        wreckLanded = onGround() || isInWater();
        seedWreckTumble();
        // An aircraft that dies in the air comes down as an airframe; anything else, or one torn apart, tumbles.
        wreckCrashMode = wreckLanded || !ModCommonConfig.realisticAircraftDamageEnabled() ? CrashMode.TUMBLE : fallingWreckMode();
        wreckCrashRotation = Vec3.ZERO;
        if (wreckCrashMode != CrashMode.TUMBLE)
        {
            wreckSpinYaw = 0F;
            wreckSpinPitch = 0F;
            wreckSpinRoll = 0F;
        }
        // The wreck burns as a whole from here on; its parts no longer burn away one by one.
        if (driveableData != null)
            driveableData.getParts().values().forEach(DriveablePart::extinguish);
        setThrottle(0F);
        setInputMask(0);
        setFlightControls(0F, 0F, false);
        setFlag(FLAG_ENGINE, false);
        clearLockOnTarget();
        entityData.set(DATA_WRECK_LOAD, wreckLoad.pack());
        entityData.set(DATA_WRECK_AGE, 0);
        wreckStageSent = DamageVisualCurves.fireStage(0, getWreckLifetimeTicks());
        return true;
    }

    /**
     * Sets the wreck tumbling with whatever was carrying it when it died. One destroyed standing still does not move;
     * one shot down in the air goes over with its own momentum, and a helicopter that has lost its tail rotor spins
     * about its mast as it comes down.
     */
    private void seedWreckTumble()
    {
        if (wreckLanded || getShipWreck() != null)
        {
            wreckSpinYaw = 0F;
            wreckSpinPitch = 0F;
            wreckSpinRoll = 0F;
            return;
        }
        double speed = getDeltaMovement().length();
        RandomSource random = level().random;
        float yawWeight = getDamageClass() == DriveableDamageClass.HELICOPTER ? 2.5F : 1F;
        wreckSpinYaw = WreckPhysics.tumbleFrom(speed, spread(random)) * yawWeight;
        wreckSpinPitch = WreckPhysics.tumbleFrom(speed, spread(random));
        wreckSpinRoll = WreckPhysics.tumbleFrom(speed, spread(random));
    }

    /** @return a signed random from -1 to 1, biased away from nothing happening at all */
    private static double spread(RandomSource random)
    {
        double value = random.nextDouble() * 2D - 1D;
        return Math.copySign(0.25D + 0.75D * Math.abs(value), value);
    }

    /** @return whether the wreck still has anything left to roll on, which lets it run on rather than plough to a stop */
    private boolean hasWreckRunningGear()
    {
        if (driveableData == null || configType == null)
            return false;
        for (DriveablePart part : driveableData.getParts().values())
        {
            if (!part.isDestroyed() && configType.getPartDamageKind(part.getType()) == PartDamageKind.RUNNING_GEAR)
                return true;
        }
        return false;
    }

    /**
     * @return a side fixed by the wreck's identity, so the way its turret slumps and a filling hull lists is the same
     *         for everyone watching and across a reload
     */
    @Override
    public boolean isWreckMirrored()
    {
        return (getUUID().getLeastSignificantBits() & 1L) != 0L;
    }

    /** @return whether the driveable is a wreck, on either side */
    public boolean isWreck()
    {
        return level().isClientSide ? clientWreckAge >= 0 : wreckTicks >= 0;
    }

    /** @return ticks since the driveable was wrecked, or -1 while it still works */
    @Override
    public int getWreckAge()
    {
        return level().isClientSide ? clientWreckAge : wreckTicks;
    }

    /** @return how the machine dies, from its type */
    public DriveableDamageClass getDamageClass()
    {
        return DriveableDamageClass.of(configType);
    }

    /** @return what was aboard when the driveable was destroyed, on either side */
    public WreckLoad getWreckLoad()
    {
        if (!level().isClientSide)
            return wreckLoad;
        return announcedLoad != null ? announcedLoad : WreckLoad.unpack(entityData.get(DATA_WRECK_LOAD));
    }

    /** Takes the load a death without a wreck was announced with, before its effects are played. Client only. */
    public void announceDeathLoad(@NotNull WreckLoad load)
    {
        if (level().isClientSide)
            announcedLoad = load;
    }

    /** @return the ammunition in the cargo and the weapon slots */
    protected AmmunitionAboard ammunitionAboard()
    {
        return driveableData == null ? AmmunitionAboard.NONE : AmmunitionAboard.of(driveableData.getInventory());
    }

    /** @return the ammunition and fuel aboard right now. Server side. */
    protected WreckLoad currentLoad()
    {
        return WreckLoad.of(ammunitionAboard().charges(), fuelShare());
    }

    /** @return whether the driveable has weapons that are loaded with ammunition */
    protected boolean carriesAmmunition()
    {
        return configType != null && configType.ammoSlots() + configType.getNumBombSlots() + configType.getNumMissileSlots() > 0;
    }

    /** @return the share of the tank still full, where a type that carries no tank always has something to burn */
    private float fuelShare()
    {
        float capacity = getFuelCapacity();
        return capacity <= 0F ? 1F : Mth.clamp(getFuel() / capacity, 0F, 1F);
    }

    /**
     * Counts a blast against the wreck. A wreck takes as much explosive damage as its hull had hit points before it is
     * blown apart, which clears a blocked road. Only explosives break a wreck up; nothing else hurts it any more.
     * Server side.
     *
     * @return whether the blast counted against the wreck
     */
    private boolean absorbWreckDamage(float amount, @Nullable DamageSource source)
    {
        if (source == null || !source.is(DamageTypeTags.IS_EXPLOSION) || isRemoved() || !Float.isFinite(amount) || amount <= 0F)
            return false;
        wreckDamage += amount;
        DriveablePart core = driveableData == null ? null : driveableData.getPart(EnumDriveablePart.CORE);
        float integrity = core == null || core.getMaxHealth() <= 0F ? 100F : core.getMaxHealth();
        if (wreckDamage >= integrity)
        {
            PacketHandler.sendToTracking(new PacketDriveableDestroyed(getId(), true, wreckLoad.pack()), this);
            suppressDrops = true;
            discard();
            return true;
        }
        shoveWreck(amount / integrity, source.getSourcePosition());
        return true;
    }

    /**
     * Throws the wreck about with a blast that did not quite break it up. A burnt-out hull is still only a hull: a
     * heavy round beside it lifts it, shoves it and sets it tumbling rather than leaving it standing untouched.
     *
     * @param share
     *            how much of what it takes to break the wreck up this blast was
     * @param from
     *            where the blast went off, or {@code null} when that is not known
     */
    private void shoveWreck(float share, @Nullable Vec3 from)
    {
        double force = Mth.clamp(share, 0D, 1D) * MAX_WRECK_SHOVE;
        if (force < 0.02D)
            return;
        Vec3 away = from == null ? Vec3.ZERO : position().subtract(from);
        // Straight up for a blast underneath the wreck, otherwise away from it and lifted.
        Vec3 push = away.horizontalDistanceSqr() < 1.0E-4D ? new Vec3(0D, 1D, 0D) : away.normalize().multiply(1D, 0D, 1D).add(0D, 0.6D, 0D).normalize();
        ShipWreck ship = getShipWreck();
        if (ship != null)
        {
            // It is shaken, but far too heavy to be thrown about.
            setDeltaMovement(getDeltaMovement().add(push.multiply(1D, wreckLanded ? 0D : 1D, 1D).scale(force * Math.min(1D, SHOVED_SHIP_LENGTH / ship.length()))));
            hasImpulse = true;
            return;
        }
        setDeltaMovement(getDeltaMovement().add(push.scale(force)));
        hasImpulse = true;
        wreckLanded = false;
        RandomSource random = level().random;
        wreckSpinYaw = WreckPhysics.clampSpin(wreckSpinYaw + WreckPhysics.tumbleFrom(force, spread(random)));
        wreckSpinPitch = WreckPhysics.clampSpin(wreckSpinPitch + WreckPhysics.tumbleFrom(force, spread(random)));
        wreckSpinRoll = WreckPhysics.clampSpin(wreckSpinRoll + WreckPhysics.tumbleFrom(force, spread(random)));
    }

    private void receiveWreckAge(int age)
    {
        boolean news = clientWreckAge < 0 && age >= 0 && tickCount > 2;
        // The client counts on by itself between the server's occasional updates, so only a real gap is corrected.
        if (age < 0 || clientWreckAge < 0 || Math.abs(clientWreckAge - age) > 40)
            clientWreckAge = age;
        // Hand the existing visual pose back to server interpolation before another queued driving step can move it.
        if (age >= 0 && prediction != null)
            endPrediction();
        if (news)
            ClientHooks.RENDER.onDriveableWrecked(this);
    }

    /** Stops drawing a part a destruction effect has thrown off, until the server sends it back repaired. Client only. */
    public void detachCosmetically(@NotNull EnumDriveablePart part)
    {
        if (level().isClientSide)
            cosmeticallyDetached.add(part);
    }

    /** @return whether a destruction effect has thrown the part off, by itself or with the turret it sits on. Client only. */
    private boolean isThrownOff(EnumDriveablePart part)
    {
        return cosmeticallyDetached.contains(part) || EnumDriveablePart.isTurretMounted(part) && cosmeticallyDetached.contains(EnumDriveablePart.TURRET);
    }

    /** Takes the turret off the wreck once the cook-off has thrown it, so that it stays off for everyone who comes by later. Server side. */
    private void loseThrownTurret()
    {
        if (driveableData == null || configType == null || wreckTicks > TurretToss.LAST_TICK)
            return;
        // Clients decide on the load as it was sent to them.
        WreckLoad load = WreckLoad.unpack(entityData.get(DATA_WRECK_LOAD));
        List<DriveablePart> standing = driveableData.getParts().values().stream().filter(part -> !part.isDestroyed()).toList();
        for (EnumDriveablePart part : TurretToss.of(configType, load, getUUID()).partsLost(configType, wreckTicks, standing))
        {
            DriveablePart lost = driveableData.getPart(part);
            lost.wear(lost.getMaxHealth());
            destroyedParts.add(part);
        }
    }

    /** The wreck's own small tick: it ages, tumbles, settles and sinks, and is removed once its lifetime is over. Server side. */
    protected void tickWreck()
    {
        ++wreckTicks;
        int lifetime = getWreckLifetimeTicks();
        syncWreckAge(lifetime);
        // A wreck that has burnt out is gone. One lying on the sea bed stays for its own lifetime like any other.
        if (lifetime <= 0 || wreckTicks >= lifetime)
        {
            suppressDrops = true;
            discard();
            return;
        }
        loseThrownTurret();
        if (wreckImpactCooldown > 0)
            --wreckImpactCooldown;
        boolean water = isInWater();
        ShipWreck ship = water ? null : getShipWreck();
        if (ship != null)
        {
            tickShipWreck(ship);
            return;
        }
        // The ground the wreck was resting on at the start of the tick, which both the slide and the settling read.
        WreckGround ground = !water && onGround() ? sampleWreckGround() : null;
        double fallSpeed = -getDeltaMovement().y;
        boolean flying = isWreckFlying(water, ground);
        Vec3 velocity = wreckVelocity(water, flying, ground);
        velocity = hullContacts.resolve(collisionHelper, velocity);
        leaveHulls();
        setDeltaMovement(velocity);
        move(MoverType.SELF, velocity);
        if (hullContacts.settle(false))
            setOnGround(true);
        if (verticalCollision)
            setDeltaMovement(getDeltaMovement().multiply(0.6D, 0D, 0.6D));
        boolean contact = onGround() || water || verticalCollision;
        // A wreck blown back into the air, or one that rolls off a ledge after settling, comes down again.
        if (contact && (!wreckLanded || wreckImpactCooldown <= 0 && fallSpeed > WreckPhysics.MIN_IMPACT_FALL_SPEED))
            landWreck(fallSpeed, water);
        turnWreck(flying && !contact, contact, water, ground);
        if (collisionHelper != null)
            collisionHelper.tick(this);
        updateProxyPositions();
        syncChangedPartState();
    }

    /** @return how this ship goes down, or {@code null} for anything that repulsors do not hold up */
    @Nullable
    protected ShipWreck getShipWreck()
    {
        ShipWreck known = shipWreck;
        shipWreck = ShipWreck.of(this, known);
        // One that lay on the ground already, such as one loaded with the world, does not crash again.
        if (shipWreck != null && shipWreck != known && wreckLanded)
            shipWreck.markStruck();
        return shipWreck;
    }

    /** Forgets how a crippled ship was turning, once it can be flown again. */
    protected void steadyShip()
    {
        if (shipWreck != null)
            shipWreck.steady();
    }

    /** A dead ship sinks out of the sky and ploughs into the ground, which it strikes with one part of its keel after the other. */
    private void tickShipWreck(ShipWreck ship)
    {
        double fallSpeed = -getDeltaMovement().y;
        List<Vec3> impacts = new ArrayList<>();
        Vec3 velocity = ship.settle(getDeltaMovement(), 0.08D * ModCommonConfig.gravityFactor(level()), impacts);
        velocity = hullContacts.resolveLevel(collisionHelper, velocity);
        setDeltaMovement(velocity);
        // Its keel finds the ground by itself; the small collision box at its middle would only hold it up in the wrong place.
        setPos(position().add(velocity));
        hullContacts.settle(ship.isTouching());
        setOnGround(ship.isLying());
        // A small ship strikes as a whole, a large one goes on crashing as its hull comes down.
        for (Vec3 impact : impacts)
        {
            if (!wreckLanded || hasLargeHull())
                landWreck(fallSpeed, false, impact);
        }
        if (collisionHelper != null)
            collisionHelper.tick(this);
        updateProxyPositions();
        syncChangedPartState();
    }

    /** @return whether the wreck is still coming down through the air as an airframe, rather than tumbling, resting or sinking */
    private boolean isWreckFlying(boolean water, @Nullable WreckGround ground)
    {
        return !water && ground == null && !wreckLanded && wreckCrashMode != CrashMode.TUMBLE;
    }

    private Vec3 wreckVelocity(boolean water, boolean flying, @Nullable WreckGround ground)
    {
        if (water)
            return sinkWreck(getDeltaMovement());
        return flying ? flyWreck(getDeltaMovement()) : settleWreck(getDeltaMovement(), ground);
    }

    /**
     * Sends the wreck's age. Clients count the age on by themselves between these, which keeps their fire, smoke and
     * thermal signature in step cheaply, but only within a stage: a boundary the server never sent would be crossed
     * seconds late, so the tick the fire changes is always sent as well.
     */
    private void syncWreckAge(int lifetime)
    {
        int stage = DamageVisualCurves.fireStage(wreckTicks, lifetime);
        if (wreckTicks % WRECK_AGE_SYNC_INTERVAL != 0 && stage == wreckStageSent)
            return;
        wreckStageSent = stage;
        entityData.set(DATA_WRECK_AGE, wreckTicks);
    }

    /** Holed and without power, every hull goes down: as fast as its own flotation lets it, listing as it fills. */
    private Vec3 sinkWreck(Vec3 velocity)
    {
        double sink = WreckPhysics.sinkSpeed(configType == null ? 0F : configType.getBuoyancy(), configType != null && configType.isFloatOnWater());
        double drag = ModPhysics.dragRetention(WreckPhysics.waterDragRetention(), level());
        return new Vec3(velocity.x * drag, Math.max(velocity.y * drag - sink * 0.12D, -sink), velocity.z * drag);
    }

    /**
     * On land a wreck falls under its own weight and drags to a stop, as far as what is left of its running gear lets
     * it roll, and slides on any slope steep enough to overcome that.
     */
    private Vec3 settleWreck(Vec3 velocity, @Nullable WreckGround ground)
    {
        double gravity = 0.08D * ModCommonConfig.gravityFactor(level());
        boolean grounded = ground != null;
        double drag = ModPhysics.dragRetention(grounded ? WreckPhysics.groundDragRetention(hasWreckRunningGear()) : 0.98D, level());
        Vec3 settled = new Vec3(velocity.x * drag, velocity.y - gravity, velocity.z * drag);
        return grounded ? settled.add(ground.slide(gravity)) : settled;
    }

    /**
     * An aircraft that died in the air comes down as an airframe: its tail keeps its nose into the wind, what is left
     * of its wings bends its path, and what it has lost rolls or spins it, as {@link AircraftCrashPhysics} works out.
     */
    private Vec3 flyWreck(Vec3 velocity)
    {
        double gravity = 0.08D * ModCommonConfig.gravityFactor(level());
        CrashMotion next = AircraftCrashPhysics.step(new CrashMotion(velocity, wreckCrashRotation), attitudeAt(getYaw(), getPitch(), getRoll()), wreckCrashMode, fallingWreckLift(), gravity,
            isWreckMirrored());
        wreckCrashRotation = next.rotation();
        return next.velocity();
    }

    private void turnWreck(boolean falling, boolean contact, boolean water, @Nullable WreckGround ground)
    {
        if (falling)
            turnFallingWreck();
        else
            tickWreckAttitude(contact, water, ground);
    }

    /** Turns a falling aircraft wreck by this tick's turn. */
    private void turnFallingWreck()
    {
        AircraftCrashPhysics.Angles turned = AircraftCrashPhysics.turn(this::attitudeAt, new AircraftCrashPhysics.Angles(getYaw(), getPitch(), getRoll()), wreckCrashRotation);
        orientWreck(turned.yaw(), turned.pitch(), turned.roll());
    }

    /** @return how this driveable comes down if it dies in the air: it tumbles, unless it is an aircraft */
    protected CrashMode fallingWreckMode()
    {
        return CrashMode.TUMBLE;
    }

    /** @return the share of its lift a falling wreck still has */
    protected float fallingWreckLift()
    {
        return 0F;
    }

    /**
     * @return where the driveable's front and roof point at the given angles; an aircraft answers with its flight axes,
     *         which its model may face differently from its hull
     */
    protected DriveableAttitude attitudeAt(float yaw, float pitch, float roll)
    {
        return new DriveableAttitude(localDirectionToWorld(new Vec3(1D, 0D, 0D), yaw, pitch, roll), localDirectionToWorld(new Vec3(0D, 1D, 0D), yaw, pitch, roll));
    }

    /**
     * Turns the wreck: a tumbling one goes over with the momentum it was thrown by, and one on the ground is laid
     * along the slope it has come to rest on rather than kept at the attitude it happened to die at.
     */
    private void tickWreckAttitude(boolean contact, boolean water, @Nullable WreckGround ground)
    {
        if (isTumbling())
        {
            // The entity's pitch cannot pass the vertical, so a tumble pitching that far goes back the other way.
            // Only a tumble heading further out is turned round, so one that began beyond it still comes back.
            float nextPitch = getPitch() + wreckSpinPitch;
            if (Math.abs(nextPitch) > WreckPhysics.MAX_SPIN_PITCH && Math.abs(nextPitch) > Math.abs(getPitch()))
                wreckSpinPitch = -wreckSpinPitch;
            setOrientation(getYaw() + wreckSpinYaw, getPitch() + wreckSpinPitch, getRoll() + wreckSpinRoll);
            wreckSpinYaw = WreckPhysics.dampSpin(wreckSpinYaw, contact);
            wreckSpinPitch = WreckPhysics.dampSpin(wreckSpinPitch, contact);
            wreckSpinRoll = WreckPhysics.dampSpin(wreckSpinRoll, contact);
            return;
        }
        if (water)
            listWreck();
        else if (getDamageClass() == DriveableDamageClass.MECHA)
            collapseWreck();
        else if (ground != null)
            layWreck(ground);
    }

    /**
     * Lays the wreck along the ground it has come to rest on, so a hull on a hillside sits on the hillside rather
     * than perfectly level, and a downed aircraft comes to rest on its belly instead of keeping the dive or the bank
     * it died in.
     */
    private void layWreck(WreckGround ground)
    {
        boolean invert = this instanceof Plane;
        float pitch = getPitch();
        float roll = getRoll();
        if (ground.hasLengthwise())
            pitch = Mth.approachDegrees(pitch, ground.pitch(invert), WreckPhysics.SETTLE_DEGREES);
        if (ground.hasAthwart())
            roll = Mth.approachDegrees(roll, ground.roll(invert), WreckPhysics.SETTLE_DEGREES);
        orientWreck(getYaw(), pitch, roll);
    }

    /**
     * The ground under a wreck: the surface heights found ahead of, behind and to either side of it, the distances
     * between those samples, and the hull axes they were taken along.
     */
    private record WreckGround(double aheadHeight, double behindHeight, double leftHeight, double rightHeight, double length, double width, Vec3 forwardAxis, Vec3 rightAxis)
    {
        private boolean hasLengthwise()
        {
            return Double.isFinite(aheadHeight) && Double.isFinite(behindHeight);
        }

        private boolean hasAthwart()
        {
            return Double.isFinite(leftHeight) && Double.isFinite(rightHeight);
        }

        /** @return the attitude along the hull that puts both ends on the ground, clamped as a slope a wreck can lie on */
        private float pitch(boolean invert)
        {
            return Mth.clamp(SuspensionPhysics.supportAngle(aheadHeight - behindHeight, length, 0D, invert), -WreckPhysics.MAX_SETTLE_ANGLE, WreckPhysics.MAX_SETTLE_ANGLE);
        }

        private float roll(boolean invert)
        {
            return Mth.clamp(SuspensionPhysics.supportAngle(rightHeight - leftHeight, width, 0D, invert), -WreckPhysics.MAX_SETTLE_ANGLE, WreckPhysics.MAX_SETTLE_ANGLE);
        }

        /** @return the pull the wreck feels down the slope it is resting on, in blocks a tick squared */
        private Vec3 slide(double gravity)
        {
            double alongHull = hasLengthwise() ? WreckPhysics.slideAcceleration(WreckPhysics.gradient(aheadHeight, behindHeight, length), gravity) : 0D;
            double acrossHull = hasAthwart() ? WreckPhysics.slideAcceleration(WreckPhysics.gradient(rightHeight, leftHeight, width), gravity) : 0D;
            if (alongHull == 0D && acrossHull == 0D)
                return Vec3.ZERO;
            // A positive gradient means the ground falls away behind, or to the left, so the wreck slides that way.
            return forwardAxis.scale(-alongHull).add(rightAxis.scale(-acrossHull));
        }
    }

    /** Samples the ground under both ends and both sides of the wreck's hull. Server side. */
    @Nullable
    private WreckGround sampleWreckGround()
    {
        Vec3 forward = horizontalAxis(getForwardVector());
        Vec3 right = horizontalAxis(getRightVector());
        if (forward == null || right == null)
            return null;
        Vec3 footprint = wreckFootprint();
        Vec3 centre = position();
        double ahead = groundSurfaceY(centre.add(forward.scale(footprint.x)));
        double behind = groundSurfaceY(centre.subtract(forward.scale(footprint.x)));
        double starboard = groundSurfaceY(centre.add(right.scale(footprint.z)));
        double port = groundSurfaceY(centre.subtract(right.scale(footprint.z)));
        return new WreckGround(ahead, behind, port, starboard, footprint.x * 2D, footprint.z * 2D, forward, right);
    }

    /** @return the vector flattened onto the horizontal and normalised, or {@code null} when it points straight up */
    @Nullable
    private static Vec3 horizontalAxis(Vec3 vector)
    {
        Vec3 flat = new Vec3(vector.x, 0D, vector.z);
        return flat.lengthSqr() < 1.0E-6D ? null : flat.normalize();
    }

    /**
     * @return how far the wreck's hull reaches ahead of its position in {@code x} and to its right in {@code z}, in
     *         blocks, measured from the core box it is drawn with where there is one
     */
    private Vec3 wreckFootprint()
    {
        double fallback = Math.max(0.6D, getBbWidth() * 0.5D);
        DriveablePart core = driveableData == null ? null : driveableData.getPart(EnumDriveablePart.CORE);
        CollisionBox box = core == null ? null : core.getBox();
        if (box == null)
            return new Vec3(fallback, 0D, fallback);
        Vec3 forward = getForwardVector();
        Vec3 right = getRightVector();
        Vec3 centre = position();
        double alongHull = 0D;
        double acrossHull = 0D;
        // The box is authored in a frame of its own, so its corners are measured in world space rather than assumed.
        for (int corner = 0; corner < 8; corner++)
        {
            Vec3 at = partFrameToWorld(new Vec3(box.getX() + (corner & 1) * box.getWidth(), box.getY() + ((corner >> 1) & 1) * box.getHeight(), box.getZ() + ((corner >> 2) & 1) * box.getDepth()))
                .subtract(centre);
            alongHull = Math.max(alongHull, Math.abs(at.dot(forward)));
            acrossHull = Math.max(acrossHull, Math.abs(at.dot(right)));
        }
        return new Vec3(Math.max(fallback, alongHull), 0D, Math.max(fallback, acrossHull));
    }

    /** @return the height of the ground under the point, or {@code NaN} when there is none within reach */
    private double groundSurfaceY(Vec3 at)
    {
        Vec3 from = at.add(0D, WRECK_GROUND_SEARCH, 0D);
        Vec3 to = at.subtract(0D, WRECK_GROUND_SEARCH, 0D);
        BlockHitResult hit = clipTerrain(from, to, ClipContext.Fluid.NONE);
        return hit == null ? Double.NaN : hit.getLocation().y;
    }

    /** A filling hull goes over and down by the bow or the stern, the way it does rather than the way it died. */
    private void listWreck()
    {
        boolean starboard = isWreckMirrored();
        float roll = WreckPhysics.listAngle(getRoll(), starboard);
        float pitch = WreckPhysics.trimAngle(getPitch(), !starboard);
        orientWreck(getYaw(), pitch, roll);
    }

    /** Topples a wrecked mecha over its feet, the way a walker with nothing left holding it up comes down. */
    private void collapseWreck()
    {
        float fallen = DamageVisualCurves.collapse(wreckTicks);
        float side = isWreckMirrored() ? 1F : -1F;
        float pitch = DamageVisualCurves.mechaCollapseDegrees(fallen) * side;
        float roll = 12F * fallen * -side;
        // Fast enough never to hold the fall itself back, and slow enough that one that tumbled in first eases over
        // into the pose it ends up in rather than snapping into it.
        orientWreck(getYaw(), Mth.approachDegrees(getPitch(), pitch, MECHA_COLLAPSE_DEGREES_PER_TICK), Mth.approachDegrees(getRoll(), roll, MECHA_COLLAPSE_DEGREES_PER_TICK));
    }

    /** Sets the wreck's attitude only when it has actually changed, so a settled wreck costs nothing to keep. */
    private void orientWreck(float yaw, float pitch, float roll)
    {
        if (Math.abs(Mth.wrapDegrees(yaw - getYaw())) < WRECK_ORIENTATION_EPSILON && Math.abs(pitch - getPitch()) < WRECK_ORIENTATION_EPSILON
            && Math.abs(Mth.wrapDegrees(roll - getRoll())) < WRECK_ORIENTATION_EPSILON)
            return;
        setOrientation(yaw, pitch, roll);
    }

    private boolean isTumbling()
    {
        return wreckSpinYaw != 0F || wreckSpinPitch != 0F || wreckSpinRoll != 0F;
    }

    /**
     * The falling wreck strikes the ground or the water. An aircraft that died in the air goes in burning, and
     * anything heavy enough coming down fast enough crushes what is under it and leaves the ground marked.
     */
    private void landWreck(double fallSpeed, boolean water)
    {
        landWreck(fallSpeed, water, position());
    }

    private void landWreck(double fallSpeed, boolean water, Vec3 at)
    {
        boolean firstImpact = !wreckLanded;
        wreckLanded = true;
        wreckImpactCooldown = WRECK_IMPACT_COOLDOWN;
        float severity = WreckPhysics.impactSeverity(fallSpeed);
        if (severity <= 0F)
            return;
        crushUnderWreck(severity);
        float radius = Math.max(3F, getBbWidth() * 1.5F);
        if (getDamageClass().flies())
        {
            if (firstImpact && configType != null)
            {
                DriveableCrashExplosion.Blast blast = DriveableCrashExplosion.evaluate(configType.getDeathExplosionRadius(), severity, wreckLoad.fuel());
                if (blast.happens())
                    createExplosion(new DriveableExplosion(water ? 0F : Math.max(configType.getDeathFireRadius(), blast.fireRadius()), blast.radius(),
                        configType.isDeathExplosionBreaksBlocks(), configType.getDeathExplosionDamageVsLiving(), configType.getDeathExplosionDamageVsPlayer(),
                        configType.getDeathExplosionDamageVsPlane(), configType.getDeathExplosionDamageVsVehicle()), at);
            }
            if (level() instanceof ServerLevel server)
                AircraftCrashEffects.crash(server, at, hasLargeHull() ? LARGE_HULL_FIREBALL : radius, water, getId(), hasLargeHull() ? configType.getHullReach() : 0D);
            return;
        }
        // Not a fireball: a burnt-out hull coming down is dust, a scorched patch and a great deal of noise.
        if (!water)
        {
            PacketHandler.sendToTracking(new PacketDriveableImpact(getId(), position(), radius * (0.4F + 0.6F * severity), severity), this);
            breakGroundUnderWreck(fallSpeed);
        }
        String sound = water ? FlansModSounds.SOUND_IMPACT_WATER : FlansModSounds.SOUND_IMPACT_METAL;
        PacketPlaySound.sendSoundPacket(position(), 64D * (0.5D + severity), level().dimension(), sound, false, this);
    }

    /** Anything caught under a wreck coming down is crushed, as it is by a working driveable landing on it. */
    private void crushUnderWreck(float severity)
    {
        float damage = WreckPhysics.crushDamage(severity, shouldSquashEntities());
        if (damage <= 0F)
            return;
        AABB under = getBoundingBox().inflate(0.5D, 0.25D, 0.5D);
        DamageSource source = FlanDamageSources.vehicleImpact(this, null);
        for (Entity entity : level().getEntities(this, under, candidate -> candidate instanceof LivingEntity && candidate.isAlive() && !isPartOfThis(candidate)))
            entity.hurt(source, damage);
    }

    /** A wreck going in hard breaks up the soft ground it lands on, where the operator allows collisions to. */
    private void breakGroundUnderWreck(double fallSpeed)
    {
        if (!ModCommonConfig.driveableCollisionsBreakBlocks() || !(level() instanceof ServerLevel))
            return;
        BlockPos below = BlockPos.containing(getX(), getBoundingBox().minY - 0.1D, getZ());
        breakCollisionBlock(below, fallSpeed);
    }

    protected Vec3 getPartWorldCentre(EnumDriveablePart partType)
    {
        DriveablePart part = driveableData == null ? null : driveableData.getPart(partType);
        CollisionBox box = part == null ? null : part.getBox();
        return box == null ? position() : partFrameToWorld(boxCentre(box));
    }

    protected void createExplosion(DriveableExplosion settings, Vec3 centre)
    {
        createExplosion(settings, centre, lastAtkEntity instanceof LivingEntity living ? living : null, settings.breaksBlocks() && FlansMod.teamsManager.isDriveablesBreakBlocks());
    }

    /**
     * @param cause
     *            who the blast's victims are credited to
     * @param breaksBlocks
     *            whether it breaks blocks, the server's rules already applied
     */
    protected void createExplosion(DriveableExplosion settings, Vec3 centre, @Nullable LivingEntity cause, boolean breaksBlocks)
    {
        if (level().isClientSide || settings.explosionRadius() <= 0F)
            return;

        DamageStats blast = createBlastDamageStats(settings);
        DamageStats fragments = new DamageStats();
        fragments.setDamage(0F);
        fragments.calculate();

        float power = configType == null ? 1F : Math.max(0F, configType.getDeathExplosionPower());
        FlanExplosion.Stats stats = new FlanExplosion.Stats(settings.explosionRadius(), power, settings.explosionRadius() * 1.5F, blast, settings.explosionRadius(), 0F, fragments);
        // Drawn as a fire explosion whatever the type's fire radius: fuel and ammunition going up
        // burn, even when the wreck is not configured to set anything alight.
        new FlanExplosion(level(), this, cause, centre.x, centre.y, centre.z, stats, settings.fireRadius() > 0F, true, breaksBlocks, 8, 4, false);
    }

    @NotNull
    private static DamageStats createBlastDamageStats(DriveableExplosion settings)
    {
        DamageStats blast = new DamageStats();
        blast.setDamage(settings.damageVsVehicle());
        blast.setDamageVsLiving(settings.damageVsLiving());
        blast.setDamageVsPlayer(settings.damageVsPlayer());
        blast.setDamageVsVehicles(settings.damageVsVehicle());
        blast.setDamageVsPlanes(settings.damageVsPlane());
        blast.setReadDamage(true);
        blast.setReadDamageVsLiving(true);
        blast.setReadDamageVsPlayer(true);
        blast.setReadDamageVsVehicles(true);
        blast.setReadDamageVsPlanes(true);
        blast.calculate();
        return blast;
    }

    public void dropContents()
    {
        if (driveableData == null)
            return;
        for (ItemStack stack : driveableData.getInventory())
        {
            if (!stack.isEmpty())
                spawnAtLocation(stack.copy(), 0.5F);
        }
        driveableData.clearContent();
    }

    @Override
    protected void onEntityAdded()
    {
        super.onEntityAdded();
        DriveableType type = getConfigType();
        // Later, as the chunk this was saved in is still being loaded.
        if (type != null && level() instanceof ServerLevel serverLevel && !DriveableEntityChange.matches(this, type))
            serverLevel.getServer().tell(new TickTask(serverLevel.getServer().getTickCount(), () -> DriveableEntityChange.replace(this, serverLevel)));
    }

    @Override
    public void remove(@NotNull RemovalReason reason)
    {
        restoreRiderVisibility();
        hullContacts.leave();
        if (collisionHelper != null)
            collisionHelper.unregister();
        for (Seat seat : seats)
        {
            if (seat != null && !seat.isRemoved())
                seat.discard();
        }
        for (Wheel wheel : wheels)
        {
            if (wheel != null && !wheel.isRemoved())
                wheel.discard();
        }
        super.remove(reason);
    }

    public Vec3 getForwardVector()
    {
        return ModUtils.getDirectionFromPitchAndYaw(getPitch(), getYaw()).normalize();
    }

    public Vec3 getRightVector()
    {
        Vec3 horizontalRight = ModUtils.getDirectionFromPitchAndYaw(0F, getYaw() - 90F).normalize();
        Vec3 up = getForwardVector().cross(horizontalRight).normalize();
        double roll = getRoll() * Mth.DEG_TO_RAD;
        return horizontalRight.scale(Math.cos(roll)).add(up.scale(Math.sin(roll))).normalize();
    }

    public Vec3 getUpVector()
    {
        Vec3 forward = getForwardVector();
        Vec3 horizontalRight = ModUtils.getDirectionFromPitchAndYaw(0F, getYaw() - 90F).normalize();
        Vec3 up = forward.cross(horizontalRight).normalize();
        double roll = getRoll() * Mth.DEG_TO_RAD;
        return up.scale(Math.cos(roll)).subtract(horizontalRight.scale(Math.sin(roll))).normalize();
    }

    /**
     * Model-local pivot that turret-mounted part boxes rotate around, the same
     * one {@link #turretPointToLocal} turns shoot points round.
     */
    public Vec3 getCollisionTurretPivot()
    {
        return configType == null || configType.getTurretOrigin() == null ? Vec3.ZERO : attachmentModelLocal(configType.getTurretOrigin());
    }

    /** Model-local offset that turret-mounted part boxes carry, yawed with the turret. */
    public Vec3 getCollisionTurretOffset()
    {
        return configType == null || configType.getTurretOriginOffset() == null ? Vec3.ZERO : attachmentModelLocal(configType.getTurretOriginOffset());
    }

    /**
     * Converts between the frame part boxes are stored in and the model-local
     * frame the model is drawn from; the conversion is its own inverse.
     *
     * <p>
     * Boxes are stored as {@link LegacyDriveableCoordinates#toLocal} of the
     * type file, and are authored in the model's own geometry coordinates on
     * every driveable. Geometry coordinates land on the drawn model after the lateral mirror alone: unlike shoot
     * points, an aircraft's boxes are not written in its flight-facing basis
     * ({@link LegacyDriveableCoordinates#modelPixelsToTypeFile}), so they take no
     * half-turn. Posing boxes with the movement basis instead left them mirrored
     * on ground vehicles and, on aircraft, tilting round the wrong axis as the
     * airframe pitched and rolled.
     * </p>
     */
    public Vec3 partFrameToModelLocal(@NotNull Vec3 vector)
    {
        return mirrorAroundLocalZAxis(vector);
    }

    /**
     * Converts between the frame armour facings are named in, with the front at -Z and the right at +X, and the
     * model-local frame; the conversion is its own inverse. Most driveables have their boxes in that frame already.
     */
    public Vec3 armorFrameToModelLocal(@NotNull Vec3 vector)
    {
        return partFrameToModelLocal(vector);
    }

    /** A part box in the model-local frame; see {@link #partFrameToModelLocal}. */
    public AABB partBoxModelLocal(@NotNull CollisionBox box)
    {
        return partBoxToModelLocal(box);
    }

    /** {@link #partBoxModelLocal} for a type's box when there is no entity, as for a driveable seen from afar. */
    public static AABB partBoxToModelLocal(@NotNull CollisionBox box)
    {
        AABB bounds = box.asAabb();
        Vec3 min = mirrorAroundLocalZAxis(new Vec3(bounds.minX, bounds.minY, bounds.minZ));
        Vec3 max = mirrorAroundLocalZAxis(new Vec3(bounds.maxX, bounds.maxY, bounds.maxZ));
        return new AABB(min, max);
    }

    /** World position of a point in the part-box frame, where the drawn model has it. */
    public Vec3 partFrameToWorld(@NotNull Vec3 partPoint)
    {
        return modelLocalToWorld(partFrameToModelLocal(partPoint));
    }

    /** Inverse of {@link #modelLocalToWorld}. */
    public Vec3 worldToModelLocal(@NotNull Vec3 world)
    {
        return worldDirectionToModelLocal(world.subtract(position()));
    }

    /** Inverse of {@link #modelLocalDirectionToWorld}, which is orthogonal, so its transpose. */
    public Vec3 worldDirectionToModelLocal(@NotNull Vec3 worldDirection)
    {
        return new Vec3(worldDirection.dot(modelLocalDirectionToWorld(new Vec3(1D, 0D, 0D))), worldDirection.dot(modelLocalDirectionToWorld(new Vec3(0D, 1D, 0D))),
            worldDirection.dot(modelLocalDirectionToWorld(new Vec3(0D, 0D, 1D))));
    }

    public Vec3 localToWorld(double x, double y, double z)
    {
        return position().add(localDirectionToWorld(new Vec3(x, y, z)));
    }

    public Vec3 localDirectionToWorld(@NotNull Vec3 local)
    {
        return getForwardVector().scale(local.x).add(getUpVector().scale(local.y)).add(getRightVector().scale(local.z));
    }

    /** Converts a model-authored point using the same rotation order as DriveableRenderer. */
    public Vec3 modelLocalToWorld(@NotNull Vec3 local)
    {
        return position().add(modelLocalDirectionToWorld(local));
    }

    /** Render-time place of a model-authored point, with the same transform as the model. */
    public Vec3 modelLocalToWorld(@NotNull Vec3 local, float partialTick)
    {
        Vec3 root = new Vec3(Mth.lerp(partialTick, xo, getX()), Mth.lerp(partialTick, yo, getY()), Mth.lerp(partialTick, zo, getZ()));
        return root.add(modelLocalDirectionToWorld(local, Mth.rotLerp(partialTick, prevYaw, getYaw()), Mth.rotLerp(partialTick, prevPitch, getPitch()),
            Mth.rotLerp(partialTick, prevRoll, getRoll())));
    }

    public Vec3 modelLocalDirectionToWorld(@NotNull Vec3 local)
    {
        return modelLocalDirectionToWorld(local, getYaw(), getPitch(), getRoll());
    }

    private static Vec3 modelLocalDirectionToWorld(@NotNull Vec3 local, float yaw, float pitch, float roll)
    {
        return LegacyDriveableCoordinates.modelLocalToWorldDirection(local, yaw, pitch, roll);
    }

    protected static Vec3 localDirectionToWorld(@NotNull Vec3 local, float yaw, float pitch, float roll)
    {
        Vec3 forward = ModUtils.getDirectionFromPitchAndYaw(pitch, yaw).normalize();
        Vec3 horizontalRight = ModUtils.getDirectionFromPitchAndYaw(0F, yaw - 90F).normalize();
        Vec3 vertical = forward.cross(horizontalRight).normalize();
        double rollRadians = roll * Mth.DEG_TO_RAD;
        Vec3 right = horizontalRight.scale(Math.cos(rollRadians)).add(vertical.scale(Math.sin(rollRadians))).normalize();
        Vec3 up = vertical.scale(Math.cos(rollRadians)).subtract(horizontalRight.scale(Math.sin(rollRadians))).normalize();
        return forward.scale(local.x).add(up.scale(local.y)).add(right.scale(local.z));
    }

    public Vec3 worldToLocal(@NotNull Vec3 world)
    {
        return worldDirectionToLocal(world.subtract(position()));
    }

    public Vec3 worldDirectionToLocal(@NotNull Vec3 worldDirection)
    {
        return new Vec3(worldDirection.dot(getForwardVector()), worldDirection.dot(getUpVector()), worldDirection.dot(getRightVector()));
    }

    /**
     * Applies the operator's absolute speed ceiling, in km/h, to a velocity.
     *
     * <p>
     * Unlike the movement clamp below this is a real speed limit rather than
     * an integration guard: it is per-vehicle-class, configurable, and scales
     * the whole vector so the direction of travel is preserved. It is inert
     * while the driveable is slower than the configured ceiling, which at the
     * default of 10000 km/h means always.
     */
    protected static Vec3 enforceSpeedCap(@NotNull Vec3 velocity, double capKmh)
    {
        double scale = VehiclePhysicsUnits.speedCapScale(velocity.length(), capKmh);
        return scale >= 1D ? velocity : velocity.scale(scale);
    }

    /** @return the most blocks this driveable moves in a tick along each axis */
    protected double movementClamp(ResolvedVehiclePhysics physics)
    {
        return ModCommonConfig.forceLegacyMovement(physics.category()) ? VehiclePhysicsConstants.LEGACY_MOVEMENT_CLAMP_BLOCKS_PER_TICK : physics.movementClampBlocksPerTick();
    }

    protected void moveWithCollisions(Vec3 velocity)
    {
        if (!Double.isFinite(velocity.x) || !Double.isFinite(velocity.y) || !Double.isFinite(velocity.z))
            velocity = Vec3.ZERO;
        // A safety bound against runaway integration, not a top speed. Legacy
        // driveables keep the historical eight blocks per tick exactly; only a
        // type running the real-world profile gets the raised ceiling, which is
        // high enough for jets and low enough to bound the collision sweep.
        double maximum = configType == null ? VehiclePhysicsConstants.LEGACY_MOVEMENT_CLAMP_BLOCKS_PER_TICK : movementClamp(configType.getResolvedPhysics());
        velocity = new Vec3(Mth.clamp(velocity.x, -maximum, maximum), Mth.clamp(velocity.y, -maximum, maximum), Mth.clamp(velocity.z, -maximum, maximum));
        // Impacts are judged on the motion that was asked for, not on what the probes left of it
        Vec3 requested = velocity;
        boolean extremityContact = false;
        if (usesTerrainProbes())
        {
            guardTurnAgainstTerrain();
            velocity = DriveableTerrainProbes.clampHorizontal(velocity, terrainProbes(), this::probeInTerrain, (probe, motion) -> Entity.collideBoundingBox(this, motion, probe, level(), List.of()));
            extremityContact = DriveableTerrainProbes.blocked(requested, velocity);
        }
        double hullTravel = clipMovingHull(velocity);
        if (hullTravel < 1D)
        {
            extremityContact = true;
            velocity = velocity.scale(hullTravel);
        }
        velocity = hullContacts.resolve(collisionHelper, velocity);
        leaveHulls();
        setDeltaMovement(velocity);
        // Vanilla only steps a collision body that rests on the ground itself,
        // which one held clear of the terrain by its suspension never does. The
        // wheel probes alone lift the hull by the average of all wheels, so a
        // ledge met by a single wheel at an angle stalled it. Wheels on the
        // ground are what lets the body step; move() recomputes onGround.
        if (!onGround() && EntityPlatform.stepHeight(this) > 0F && hasWheelContact() && stepsOnWheelContact())
            setOnGround(true);
        moveBody(velocity);
        // A wheel or crewed seat stopped at a wall is a collision like the body striking it
        if (extremityContact)
            horizontalCollision = true;
        standOnHulls();
        sweepCollisionPointImpacts(requested);
        handleCollisionConsequences(requested);
        if (horizontalCollision)
            setDeltaMovement(getDeltaMovement().multiply(0.2D, 1D, 0.2D));
        if (verticalCollision)
            setDeltaMovement(getDeltaMovement().multiply(1D, 0.2D, 1D));
    }

    /** Takes it out of the hulls of ships that got into it, as far as the terrain lets it. */
    private void leaveHulls()
    {
        Vec3 out = hullContacts.takePush();
        if (out.lengthSqr() > 0D)
            DriveableCollisionWorld.moveIgnoringHulls(this, out.x, out.y, out.z);
    }

    /** Notes the ship it stands on after a movement, and what an impact on a hull does. */
    private void standOnHulls()
    {
        if (hullContacts.settle(hasWheelContact()))
        {
            setOnGround(true);
            resetFallDistance();
        }
        HullContacts.Impact impact = hullContacts.getImpact();
        if (impact != null && !level().isClientSide && !destroyed && driveableData != null)
            strikeHull(impact);
    }

    /** What an impact on the hull of a ship does to the two of them. Server side. */
    protected void strikeHull(@NotNull HullContacts.Impact impact)
    {
        damageStruckHull(impact, 0F);
        DriveablePart part = driveableData.getPart(impact.ownPart());
        if (part != null && !part.isDestroyed())
            damagePart(impact.ownPart(), part.getMaxHealth() * DriveableImpactDamage.blockStrikeHealthFraction(HULL_HARDNESS, impact.closing()), damageSources().flyIntoWall());
    }

    /** Damages the part of the ship that was hit, and passes on the momentum to one that is not too large to feel it. */
    protected final void damageStruckHull(@NotNull HullContacts.Impact impact, float bonus)
    {
        Driveable hull = impact.hull();
        DriveablePart part = hull.driveableData == null ? null : hull.driveableData.getPart(impact.hullPart());
        if (part != null && !part.isDestroyed())
        {
            float damage = Math.min(Plane.ramDamage(impact.closing() * 20D, (float) getImpulseMassKg(), true, bonus), part.getMaxHealth() * MAX_HULL_STRIKE);
            hull.damagePartAfterMelee(impact.hullPart(), damage, FlanDamageSources.vehicleImpact(this, getControllingEntity()));
        }
        if (!hull.hasLargeHull() || hasLargeHull())
        {
            VehicleImpulsePhysics.CollisionImpulse impulse = VehicleImpulsePhysics.collision(getImpulseMassKg(), hull.getImpulseMassKg(), impact.closing(),
                VehiclePhysicsConstants.DRIVEABLE_COLLISION_RESTITUTION);
            hull.applyResolvedImpulse(impact.normal().scale(-impulse.otherDelta()));
        }
        if (level() instanceof ServerLevel server)
        {
            Vec3 at = impact.place();
            boolean hard = impact.closing() > HARD_HULL_STRIKE;
            OutsideViews.showParticles(server, hard ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0D, 0D, 0D, 0D);
            server.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, hard ? 8F : 3F, hard ? 0.7F : 1.1F);
        }
    }

    protected final HullContacts hullContacts()
    {
        return hullContacts;
    }

    /** Moves the collision body as far as the terrain lets it. */
    protected void moveBody(@NotNull Vec3 velocity)
    {
        move(MoverType.SELF, velocity);
    }

    /** @return how high a ledge it gets over without being stopped, in blocks */
    protected double stepReach()
    {
        return EntityPlatform.stepHeight(this);
    }

    /**
     * Whether this tick's movement keeps the wheels and occupied seats out of terrain. The body box only
     * covers the middle of a large driveable; see {@link DriveableTerrainProbes}.
     */
    protected boolean usesTerrainProbes()
    {
        return configType != null;
    }

    /**
     * Boxes at the intact wheels and the occupied seats, above the height the driveable can step, which
     * must stay out of terrain.
     */
    protected List<AABB> terrainProbes()
    {
        List<AABB> probes = new ArrayList<>();
        if (configType == null)
            return probes;
        double stepLift = DriveableTerrainProbes.stepLift(stepReach());
        for (int index = 0; index < configType.getWheelPositions().size(); index++)
        {
            DriveablePosition wheel = configType.getWheelPosition(index);
            if (wheel != null && isPartIntact(wheel.getPart()))
                probes.add(DriveableTerrainProbes.wheelProbe(getWheelWorldPosition(index), stepLift));
        }
        for (int index = 0; index < seats.length; index++)
        {
            Seat seat = seats[index];
            if (seat != null && seat.isAlive() && !seat.getPassengers().isEmpty())
                probes.add(DriveableTerrainProbes.seatProbe(getSeatWorldPosition(index), getY() + stepLift));
        }
        return probes;
    }

    protected boolean probeInTerrain(@NotNull AABB probe)
    {
        return level().getBlockCollisions(this, probe).iterator().hasNext();
    }

    /**
     * Cancels this tick's turn when it would swing a wheel or a crewed seat into terrain, as the 1.7.10
     * wheel entities could not be turned into a wall either. A probe that was already in terrain does not
     * prevent turning, so a driveable can always turn its way out.
     */
    protected void guardTurnAgainstTerrain()
    {
        float yaw = getYaw();
        if (Math.abs(Mth.wrapDegrees(yaw - prevYaw)) < 1.0E-4F)
            return;
        int inTerrain = DriveableTerrainProbes.countInTerrain(terrainProbes(), this::probeInTerrain);
        if (inTerrain == 0)
            return;
        setOrientation(prevYaw, getPitch(), getRoll());
        if (DriveableTerrainProbes.countInTerrain(terrainProbes(), this::probeInTerrain) >= inTerrain)
            setOrientation(yaw, getPitch(), getRoll());
    }

    protected Vec3 applyGravityAndBuoyancy(@NotNull Vec3 velocity, double gravity)
    {
        return applyGravityAndBuoyancy(velocity, gravity, 0D);
    }

    /**
     * As above, for a caller whose own motion step already applied {@code carriedWeight} of gravity this tick. The
     * restoring responses carry that weight while the hull floats; the legacy constant lift was authored against it.
     */
    protected Vec3 applyGravityAndBuoyancy(@NotNull Vec3 velocity, double gravity, double carriedWeight)
    {
        if (isFloatingOnWater())
        {
            double ceiling = Mth.clamp(configType.getBuoyancy(), 0F, 0.25F);
            double carried = MarineDraftPhysics.carriedVelocity(velocity.y, carriedWeight);
            ResolvedVehiclePhysics physics = configType.getResolvedPhysics();
            Float draft = configType.getModelDraftM();
            if (draft != null && !ModCommonConfig.forceLegacyMovement(physics.category()))
            {
                // A declared draft turns flotation into a restoring response that
                // settles the hull at its real waterline. A model without an
                // authored core box must keep its legacy wheel waterline:
                // the compact entity box does not describe its keel.
                double bottom = flotationHullBottomY();
                double surface = Double.isFinite(bottom) ? findWaterSurfaceY(new Vec3(getX(), bottom, getZ())) : Double.NaN;
                if (Double.isFinite(surface))
                {
                    double corrected = MarineDraftPhysics.verticalVelocity(carried, bottom, surface, draft, ceiling);
                    double drag = ModPhysics.dragRetention(GroundPropulsionPhysics.flotationHorizontalDrag(physics.hasMarineProfile()), level());
                    return applyEpicShipFlotation(new Vec3(velocity.x, corrected, velocity.z).multiply(drag, 1D, drag));
                }
            }
            double waterlineDepth = legacyWaterlineDepth();
            if (Double.isFinite(waterlineDepth))
            {
                double corrected = MarineDraftPhysics.waterlineVelocity(carried, waterlineDepth, ceiling);
                double drag = ModPhysics.dragRetention(0.92D, level());
                return applyEpicShipFlotation(new Vec3(velocity.x, corrected, velocity.z).multiply(drag, 1D, drag));
            }
            double lift = this instanceof Plane ? ceiling * Math.max(1, submergedFlotationWheels()) : ceiling;
            Vec3 floating = velocity.add(0D, lift, 0D).multiply(ModPhysics.dragRetention(0.92D, level()), ModPhysics.dragRetention(0.8D, level()), ModPhysics.dragRetention(0.92D, level()));
            return applyEpicShipFlotation(floating);
        }
        return velocity.add(0D, -Math.max(0D, gravity), 0D);
    }

    /** Water contact at the authored keel or legacy wheel anchors, without loading chunks. */
    protected boolean isFloatingOnWater()
    {
        if (configType == null || !configType.isFloatOnWater())
            return false;
        ResolvedVehiclePhysics physics = configType.getResolvedPhysics();
        if (physics.draftM() != null && !ModCommonConfig.forceLegacyMovement(physics.category()))
        {
            double bottom = flotationHullBottomY();
            if (Double.isFinite(bottom) && flotationPointInWater(new Vec3(getX(), bottom, getZ())))
                return true;
        }
        boolean bodyContact = configType.getWheelPositions().isEmpty() || (configType.isSinkable() && epicShipDamage().sinking());
        return submergedFlotationWheels() > 0 || (bodyContact && isInWater()) || Double.isFinite(legacyWaterlineDepth());
    }

    /**
     * How far the point a hull without a draft floats on is below the water surface: the lowest intact wheel
     * anchor, or the box bottom of a hull without wheels. Negative just above the surface, and NaN once clear of
     * it or where the legacy lift still applies, namely forced legacy movement or a definition with no buoyancy.
     */
    private double legacyWaterlineDepth()
    {
        ResolvedVehiclePhysics physics = configType.getResolvedPhysics();
        if (configType.getBuoyancy() <= 0F || ModCommonConfig.forceLegacyMovement(physics.category()))
            return Double.NaN;
        Vec3 waterline = configType.getWheelPositions().isEmpty() ? new Vec3(getX(), getBoundingBox().minY, getZ()) : null;
        for (int index = 0; index < configType.getWheelPositions().size(); index++)
        {
            DriveablePosition wheel = configType.getWheelPosition(index);
            if (wheel == null || !isPartIntact(wheel.getPart()))
                continue;
            Vec3 anchor = getWheelWorldPosition(index);
            if (this instanceof Vehicle)
                anchor = anchor.add(0D, -configType.getFloatOffset(), 0D);
            if (waterline == null || anchor.y < waterline.y)
                waterline = anchor;
        }
        if (waterline == null)
            return Double.NaN;
        Vec3 probe = waterline.add(0D, -VehiclePhysicsConstants.LEGACY_WATERLINE_BAND_BLOCKS, 0D);
        return flotationPointInWater(probe) ? findWaterSurfaceY(probe) - waterline.y : Double.NaN;
    }

    public boolean isEpicShipAtSea()
    {
        return EpicShipPhysics.atSea(position(), this::flotationPointInWater);
    }

    private boolean epicShipWeaponsAllowed()
    {
        return configType == null || !configType.isEpicShip() || isEpicShipAtSea();
    }

    protected void applyEpicShipThrottleLimits()
    {
        // A submarine without naval damage is moved as a broken hull once a section is gone, and makes no more way than one.
        if (!configType.isEpicShip() && isNavalHull())
            setThrottle(0F);
        if (!configType.isEpicShip() && !configType.isCrewEngine())
            return;
        float limit = configType.isCrewEngine() ? getCrewShare() : 1F;
        if (configType.isEpicShip())
            limit = Math.min(limit, EpicShipPhysics.throttleLimit(epicShipDamage(), epicShipMachinery(), isEpicShipAtSea(), findFlotationWaterSurfaceY() - getY()));
        setThrottle(Mth.clamp(getThrottle(), -limit, limit));
    }

    private float epicShipMachinery()
    {
        return EpicShipPhysics.machinery(epicShipPart(EnumDriveablePart.ENGINE), epicShipPart(EnumDriveablePart.STEERING), configType.isRudderJams());
    }

    /** @return how well the rudder still answers, from 0 to 1: a ship's weakens with its steering gear, as in the Labjac fork */
    protected float rudderShare()
    {
        return configType.isEpicShip() ? EpicShipPhysics.rudderShare(epicShipPart(EnumDriveablePart.STEERING), configType.isRudderJams()) : 1F;
    }

    /** Men a ship carries when fully crewed; 0 for a machine without a crew to lose. */
    public int getCrewComplement()
    {
        return driveableData == null ? 0 : ShipCrew.complement(driveableData.getParts().values());
    }

    /** Men left of a ship's crew. Either side. */
    public int getCrewAboard()
    {
        if (driveableData == null)
            return 0;
        if (!level().isClientSide)
            return ShipCrew.living(driveableData.getParts().values());
        int synced = entityData.get(DATA_CREW);
        return synced < 0 ? getCrewComplement() : synced;
    }

    private float getCrewShare()
    {
        return ShipCrew.share(getCrewAboard(), getCrewComplement());
    }

    private float crewReloadFactor()
    {
        return configType == null || !configType.isEpicShip() ? 1F : ShipCrew.reloadFactor(getCrewShare(), getCrewComplement());
    }

    /** Whether neither weapon bank is reloading or waiting for its next shot. Server side. */
    public boolean areWeaponBanksReady()
    {
        return primaryShootDelay <= 0F && secondaryShootDelay <= 0F;
    }

    private EpicShipPhysics.Damage epicShipDamage()
    {
        EpicShipPhysics.PartHealth buoyancy = epicShipPart(EnumDriveablePart.BUOYANCY);
        EpicShipPhysics.PartHealth bow = epicShipPart(EnumDriveablePart.BOW);
        EpicShipPhysics.PartHealth stern = epicShipPart(EnumDriveablePart.STERN);
        EpicShipPhysics.PartHealth port = epicShipSide(EnumDriveablePart.LEFT, EnumDriveablePart.PORT);
        EpicShipPhysics.PartHealth starboard = epicShipSide(EnumDriveablePart.RIGHT, EnumDriveablePart.STARBOARD);
        EpicShipPhysics.PartHealth midsection = epicShipPart(EnumDriveablePart.MIDSECTION);
        return configType.isFloodingList() ? EpicShipPhysics.listingDamage(buoyancy, bow, stern, port, starboard, midsection)
            : EpicShipPhysics.damage(buoyancy, bow, stern, port, starboard, midsection);
    }

    private EpicShipPhysics.PartHealth epicShipPart(EnumDriveablePart part)
    {
        DriveablePart state = driveableData.getPart(part);
        return state == null ? new EpicShipPhysics.PartHealth(0F, 0F) : new EpicShipPhysics.PartHealth(state.getHealth(), state.getMaxHealth());
    }

    private EpicShipPhysics.PartHealth epicShipSide(EnumDriveablePart legacy, EnumDriveablePart naval)
    {
        EpicShipPhysics.PartHealth part = epicShipPart(legacy);
        return part.maximum() > 0F ? part : epicShipPart(naval);
    }

    private Vec3 applyEpicShipFlotation(Vec3 healthy)
    {
        if (!isNavalHull())
            return healthy;
        EpicShipPhysics.Damage damage = epicShipDamage();
        double waterline = getY();
        double anchor = configType.getLowestWheelAnchor();
        if (Double.isFinite(anchor))
            waterline += anchor - (this instanceof Vehicle ? configType.getFloatOffset() : 0D);
        Float draft = configType.getModelDraftM();
        double bottom = flotationHullBottomY();
        if (draft != null && Double.isFinite(bottom) && !ModCommonConfig.forceLegacyMovement(configType.getResolvedPhysics().category()))
            waterline = bottom + draft;
        boolean deep = findFlotationWaterSurfaceY() > waterline + 1D;
        double vertical = EpicShipPhysics.verticalVelocity(getDeltaMovement().y, healthy.y, deep, damage);
        settleNavalHull(damage);
        return new Vec3(healthy.x, vertical, healthy.z);
    }

    /** What is left of the way a submerged hull is steered up or down once it takes on water or breaks. */
    protected Vec3 applyDivingFlooding(Vec3 ordered)
    {
        if (!isNavalHull())
            return ordered;
        EpicShipPhysics.Damage damage = epicShipDamage();
        settleNavalHull(damage);
        return new Vec3(ordered.x, EpicShipPhysics.divingVelocity(getDeltaMovement().y, ordered.y, damage), ordered.z);
    }

    /** Whether the hull lies in water, also one whose origin is above the surface. */
    public boolean isAfloat()
    {
        return isInWater() || isFloatingOnWater();
    }

    private void settleNavalHull(EpicShipPhysics.Damage damage)
    {
        setOrientation(getYaw(), EpicShipPhysics.pitch(getPitch(), damage), EpicShipPhysics.roll(getRoll(), damage));
    }

    /** Whether the naval rules move the hull: always that of an {@code EpicShip}, and that of another submarine once it is broken. */
    protected boolean isNavalHull()
    {
        return configType.isEpicShip() || configType.isSinkable() && epicShipDamage().hullLost();
    }

    private void finishSinking()
    {
        if (!configType.isSinkable() || level().isClientSide || isRemoved() || destroyed || driveableData == null)
            return;
        EpicShipPhysics.Damage damage = epicShipDamage();
        // A hull that flies is not lost to the sea.
        boolean timeOver = (isAfloat() || onGround()) && repairs.getFlooding().tickLost(damage);
        if (timeOver || damage.sinking() && EpicShipPhysics.shouldDestroy(damage, sinkingDepth()))
            destroyDriveable();
    }

    /** How deep the origin is under water. The keel of a deep hull lies too far down to find the surface from there. */
    private double sinkingDepth()
    {
        double surface = findWaterSurfaceY(position());
        return (Double.isFinite(surface) ? surface : findFlotationWaterSurfaceY()) - getY();
    }

    private double findFlotationWaterSurfaceY()
    {
        double bottom = flotationHullBottomY();
        double surface = Double.isFinite(bottom) ? findWaterSurfaceY(new Vec3(getX(), bottom, getZ())) : Double.NaN;
        if (Double.isFinite(surface))
            return surface;
        for (int index = 0; index < configType.getWheelPositions().size(); index++)
        {
            if (configType.getWheelPosition(index) == null)
                continue;
            Vec3 anchor = getWheelWorldPosition(index);
            if (this instanceof Vehicle)
                anchor = anchor.add(0D, -configType.getFloatOffset(), 0D);
            surface = findWaterSurfaceY(anchor);
            if (Double.isFinite(surface))
                return surface;
        }
        return findWaterSurfaceY(new Vec3(getX(), getBoundingBox().minY, getZ()));
    }

    private boolean flotationPointInWater(Vec3 point)
    {
        BlockPos pos = BlockPos.containing(point);
        if (!level().isLoaded(pos))
            return false;
        FluidState fluid = level().getFluidState(pos);
        return fluid.is(FluidTags.WATER) && point.y < pos.getY() + fluid.getHeight(level(), pos);
    }

    private int submergedFlotationWheels()
    {
        int count = 0;
        for (int index = 0; index < configType.getWheelPositions().size(); index++)
        {
            DriveablePosition wheel = configType.getWheelPosition(index);
            if (wheel == null || !isPartIntact(wheel.getPart()))
                continue;
            // 1.7.10 sampled water at wheel entities, with FloatOffset only
            // applied by vehicles. The root collision box is not the waterline.
            Vec3 anchor = getWheelWorldPosition(index);
            if (this instanceof Vehicle)
                anchor = anchor.add(0D, -configType.getFloatOffset(), 0D);
            if (flotationPointInWater(anchor))
                count++;
        }
        return count;
    }

    /** Authored keel height, or NaN when the model has no usable core box. */
    protected double flotationHullBottomY()
    {
        CollisionBox core = configType.getHealth().get(EnumDriveablePart.CORE);
        if (core == null || core.getWidth() <= 0F || core.getHeight() <= 0F || core.getDepth() <= 0F)
            return Double.NaN;
        return MarineDraftPhysics.hullBottomY(partBoxModelLocal(core), modelScale(), this::modelLocalToWorld);
    }

    /**
     * World Y of the water surface directly above the hull, or {@code NaN} when
     * none is found within the bounded, chunk-guarded probe range.
     */
    private double findWaterSurfaceY(Vec3 bottom)
    {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int startY = Mth.floor(bottom.y);
        double surface = Double.NaN;
        for (int offset = 0; offset <= VehiclePhysicsConstants.DRAFT_SURFACE_PROBE_BLOCKS; offset++)
        {
            cursor.set(Mth.floor(bottom.x), startY + offset, Mth.floor(bottom.z));
            if (!level().isLoaded(cursor))
                return surface;
            FluidState fluid = level().getFluidState(cursor);
            if (!fluid.is(FluidTags.WATER))
                return surface;
            surface = (double) startY + offset + fluid.getHeight(level(), cursor);
        }
        return surface;
    }

    /**
     * Samples the terrain below the configured wheels and applies an
     * over-damped suspension response before the root entity moves. Wheel
     * proxies remain cheap visual / damage entities; collision sampling uses
     * the real block shapes, so slabs and other partial blocks remain smooth.
     */
    protected Vec3 applyWheelContactPhysics(@NotNull Vec3 velocity, boolean alignToTerrain)
    {
        return applyWheelContactPhysics(velocity, alignToTerrain, 0D);
    }

    /**
     * As above, told how much gravity was applied to {@code velocity} earlier in
     * this tick so the suspension can hold the driveable up without the standing
     * error a proportional response would otherwise need.
     */
    protected Vec3 applyWheelContactPhysics(@NotNull Vec3 velocity, boolean alignToTerrain, double appliedGravity)
    {
        boolean wasSupported = wheelSupport != null;
        wheelSupport = null;
        groundedWheelCount = 0;
        wheelSurface = SurfaceTraction.Sample.FIRM;
        if (configType == null || configType.getWheelPositions().isEmpty())
            return velocity;
        EnumDriveType surfaceDriveType = configType.getResolvedPhysics().driveType();
        float offRoadSpeed = configType instanceof VehicleType vehicle ? vehicle.getTerrainPenalty() : 1F;
        double surfaceGripSum = 0D;
        double surfaceSpeedSum = 0D;
        float spring = Mth.clamp(configType.getWheelSpringStrength(), 0F, 1F);
        float step = Mth.clamp(configType.getWheelStepHeight(), 0F, 2.5F);
        // Horizontal anchor spacing follows the scaled model. Anchor heights do
        // not: see getWheelWorldPosition.
        double scale = modelScale();
        double suspensionDroop = 0.35D + (1D - spring) * 0.2D;
        double maximumCompression = Math.max(0.15D, step + 0.1D);
        // A legacy wheel was an independently falling collision entity. Keep
        // probing far enough below high-mounted tail gear to reproduce that
        // behaviour while another wheel is supporting the driveable.
        double poseProbeDroop = suspensionDroop + wheelMountHeightRange() + step + 0.45D;
        ResolvedVehiclePhysics resolvedPhysics = configType.getResolvedPhysics();

        // The tilt looks ahead; a wheel the terrain ahead does not carry is still carried by what it stands on.
        WheelTerrainSampler sampler = new WheelTerrainSampler(this::clipWheelTerrain,
            new WheelTerrainSampler.Reach(step + 0.6D, poseProbeDroop + 0.45D, wheelGroundClearance(), maximumCompression, poseProbeDroop, suspensionDroop), wheelPrediction(velocity, resolvedPhysics),
            false);
        BlockPos support = null;
        for (int index = 0; index < configType.getWheelPositions().size(); index++)
        {
            DriveablePosition definition = configType.getWheelPosition(index);
            if (definition == null || !isPartIntact(definition.getPart()) || !isWheelDown(index))
                continue;
            Vec3 local = LegacyDriveableCoordinates.toLocal(definition.getPosition()).scale(scale);
            BlockHitResult carrying = sampler.add(getWheelWorldPosition(index), LegacyDriveableCoordinates.legacyForwardCoordinate(local), LegacyDriveableCoordinates.legacyRightCoordinate(local),
                definition.getPosition().y);
            if (carrying != null)
            {
                if (support == null)
                    support = carrying.getBlockPos();
                BlockState ground = level().getBlockState(carrying.getBlockPos());
                SurfaceTraction.Sample wheelSample = SurfaceTraction.offRoad(SurfaceTraction.sample(SurfaceTraction.classify(ground), surfaceDriveType), ground, offRoadSpeed);
                surfaceGripSum += wheelSample.grip();
                surfaceSpeedSum += wheelSample.speedFactor();
            }
        }
        standOn(support, wasSupported, velocity);
        groundedWheelCount = sampler.grounded();
        if (groundedWheelCount == 0)
            return velocity;
        wheelSurface = SurfaceTraction.average(surfaceGripSum, surfaceSpeedSum, groundedWheelCount);

        double correctedY = SuspensionPhysics.dampVerticalVelocity(velocity.y, sampler.meanError(), spring, velocity.horizontalDistance(), appliedGravity);

        if (alignToTerrain)
        {
            // Support found at only one end (the other wheels over a drop deeper than the probe) eases the
            // driveable level instead of freezing whatever angle it had at that moment.
            boolean inverted = this instanceof Plane;
            float limit = ModCommonConfig.forceLegacyMovement(resolvedPhysics.category()) ? SuspensionPhysics.DEFAULT_TERRAIN_ANGLE : resolvedPhysics.terrainAngleLimitDegrees();
            float pitch = SuspensionPhysics.smoothTerrainAngle(getPitch(), sampler.pitchTarget(inverted, limit), spring);
            float roll = configType.isCanRoll() ? SuspensionPhysics.smoothTerrainAngle(getRoll(), sampler.rollTarget(inverted, limit), spring) : getRoll();
            setOrientation(getYaw(), pitch, roll);
        }
        return new Vec3(velocity.x, correctedY, velocity.z);
    }

    /** Takes what carries the driveable this tick, and lets a moving deck below it carry it along. */
    protected void standOn(@Nullable BlockPos support, boolean wasSupported, Vec3 velocity)
    {
        wheelSupport = support;
        if (support == null)
            return;
        VehicleDeckContact.apply(this, support);
        if (!level().isClientSide)
        {
            if (!wasSupported)
                VehicleDeckContact.touchdown(this, support, velocity);
            VehicleDeckContact.load(this, support);
        }
    }

    /** @return how far apart in height the anchors of the intact wheels are authored; 0 without any */
    private double wheelMountHeightRange()
    {
        double minimum = Double.POSITIVE_INFINITY;
        double maximum = Double.NEGATIVE_INFINITY;
        for (DriveablePosition definition : configType.getWheelPositions())
        {
            if (definition != null && isPartIntact(definition.getPart()))
            {
                minimum = Math.min(minimum, definition.getPosition().y);
                maximum = Math.max(maximum, definition.getPosition().y);
            }
        }
        return Double.isFinite(minimum) ? maximum - minimum : 0D;
    }

    /**
     * How far ahead of the wheels the terrain is probed. The historical 1.5 block look-ahead is correct only up to
     * about 108 km/h. A type on the real-world profile probes as far as it can actually travel in a tick; legacy
     * types keep the historical value.
     */
    protected static Vec3 wheelPrediction(Vec3 velocity, ResolvedVehiclePhysics physics)
    {
        double cap = ModCommonConfig.forceLegacyMovement(physics.category())
            ? VehiclePhysicsConstants.LEGACY_WHEEL_PREDICTION_BLOCKS
            : physics.wheelPredictionBlocks(ModCommonConfig.realisticSpeedScale(physics.category()));
        Vec3 prediction = new Vec3(velocity.x, 0D, velocity.z);
        double length = prediction.length();
        return length > cap ? prediction.scale(cap / length) : prediction;
    }

    /** The collision a wheel probe meets first, or null where it meets none. */
    @Nullable
    private BlockHitResult clipWheelTerrain(Vec3 from, Vec3 to)
    {
        return clipTerrain(from, to, ClipContext.Fluid.NONE);
    }

    /** The collision, or the surface of the fluids asked for, that a line meets first, or null where it meets none. */
    @Nullable
    protected BlockHitResult clipTerrain(Vec3 from, Vec3 to, ClipContext.Fluid fluid)
    {
        return hullContacts.clip(from, to, clipBlocks(from, to, fluid));
    }

    @Nullable
    private BlockHitResult clipBlocks(Vec3 from, Vec3 to, ClipContext.Fluid fluid)
    {
        BlockHitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, fluid, this));
        if (hit.getType() != HitResult.Type.BLOCK)
            return null;
        EmplacementFrame frame = EmplacementFrame.at(level(), hit.getBlockPos());
        if (frame != EmplacementFrame.TERRAIN)
            return new BlockHitResult(frame.worldPosition(hit.getLocation()), hit.getDirection(), hit.getBlockPos(), hit.isInside());
        return hit;
    }

    /** See {@link DriveableType#getWheelGroundClearance()}. */
    protected double wheelGroundClearance()
    {
        return configType == null ? 0D : configType.getWheelGroundClearance();
    }

    protected boolean hasWheelContact()
    {
        return groundedWheelCount > 0;
    }

    /** Whether wheel contact alone lets the collision body step up a ledge. */
    protected boolean stepsOnWheelContact()
    {
        return false;
    }

    /** Forgets the last wheel contact sample, for a tick that does not take one. */
    protected void clearWheelContact()
    {
        wheelSupport = null;
        groundedWheelCount = 0;
        wheelSurface = SurfaceTraction.Sample.FIRM;
    }

    /**
     * Whether the driveable is resting on the world at all.
     *
     * <p>
     * Vanilla's {@code onGround} is only true when the collision body itself
     * lands, which a driveable held clear of the terrain by its own suspension
     * never does. Anything asking "is this thing on the ground" wants both.
     */
    public boolean isSupportedByGround()
    {
        return onGround() || hasWheelContact();
    }

    protected boolean isNearGround(int distance)
    {
        BlockPos.MutableBlockPos cursor = blockPosition().mutable();
        int depth = Math.max(1, Math.min(PlaneType.MAX_LANDING_SOUND_HEIGHT, distance));
        for (int offset = 0; offset <= depth; offset++)
        {
            cursor.set(getBlockX(), Mth.floor(getBoundingBox().minY) - offset, getBlockZ());
            if (hasCollisionAt(cursor))
                return true;
        }
        return hullContacts.isAbove(depth);
    }

    /** Whether the block at the position has a collision shape for this driveable, i.e. something it could rest on. */
    private boolean hasCollisionAt(BlockPos pos)
    {
        return !level().getBlockState(pos).getCollisionShape(level(), pos, CollisionContext.of(this)).isEmpty();
    }

    protected boolean shouldSquashEntities()
    {
        return false;
    }

    /**
     * Weighs every velocity change this driveable did not make itself since its
     * last tick against its mass: explosions of any origin, melee knockback,
     * flowing water and pushes from other mods alike. Runs on the server, which
     * owns driveable motion; clients only interpolate it.
     */
    private void absorbExternalImpulses()
    {
        Vec3 current = getDeltaMovement();
        if (ModCommonConfig.forceLegacyVehicleKnockback())
        {
            externalImpulses.settle(current);
            return;
        }
        if (isAnchored())
        {
            setDeltaMovement(externalImpulses.reject(current));
            return;
        }
        Vec3 absorbed = externalImpulses.absorb(current, getImpulseMassKg(), ModCommonConfig.vehicleKnockbackReferenceMassKg());
        if (absorbed != current)
            setDeltaMovement(absorbed);
    }

    /** Whether knockback and collisions leave it where it stands */
    protected boolean isAnchored()
    {
        return false;
    }

    @Override
    public double getImpulseMassKg()
    {
        return configType == null ? ModCommonConfig.fallbackImpulseMassKg(null) : configType.getImpulseMass().massKg() + getMountedAttachments().massKg();
    }

    @Override
    public void applyResolvedImpulse(@NotNull Vec3 impulse)
    {
        if (isAnchored())
            return;
        setDeltaMovement(getDeltaMovement().add(impulse));
        externalImpulses.addResolvedImpulse(impulse);
    }

    /**
     * Holds a grounded driveable to at least {@code decelerationMs2} of
     * horizontal slowing this tick and brings it to rest once it is crawling,
     * so a push leaves a parked or idling vehicle standing after a short slide
     * instead of coasting away. Afloat, airborne or on the legacy knockback
     * switch, the movement model's own result stands.
     */
    protected Vec3 applyMinimumGroundDeceleration(@NotNull Vec3 before, @NotNull Vec3 after, double decelerationMs2)
    {
        if (ModCommonConfig.forceLegacyVehicleKnockback() || isInWater() || !isSupportedByGround())
            return after;
        return VehicleImpulsePhysics.enforceMinimumDeceleration(before, after, VehiclePhysicsUnits.metresPerSecondSquaredToBlocksPerTickSquared(decelerationMs2),
            VehiclePhysicsConstants.GROUND_REST_SPEED_BLOCKS_PER_TICK);
    }

    /**
     * Resolves contact with other driveables and AA guns as an inelastic
     * collision along the line between their centres, weighed by both masses.
     *
     * <p>
     * Apart from those of ships, hulls do not collide as solids, so this stops a
     * jeep from shoving a tank aside and a tank from stopping for a jeep. It runs
     * at any speed, since a vehicle creeping below the impact threshold would
     * otherwise drive into the other hull, and only while the two are closing,
     * so vehicles resting against each other exchange nothing.
     */
    private void resolveHeavyContacts()
    {
        Vec3 velocity = getDeltaMovement();
        double horizontalSpeed = velocity.horizontalDistance();

        if (horizontalSpeed < VehiclePhysicsConstants.MIN_DRIVEABLE_CONTACT_SPEED_BLOCKS_PER_TICK)
            return;

        double reach = Math.min(1.5D, horizontalSpeed + 0.25D);
        AABB contactBox = getBoundingBox().inflate(reach, 0.25D, reach);
        double selfMass = getImpulseMassKg();
        for (Entity entity : level().getEntities(this, contactBox, candidate -> candidate instanceof IMassiveEntity && candidate.isAlive() && !isPartOfThis(candidate) && !isHitchedTo(candidate)))
        {
            // The hulls of ships meet as solids.
            if (entity instanceof Driveable other && hullContacts.isResolvedWith(other))
                continue;
            Vec3 normal = new Vec3(entity.getX() - getX(), 0D, entity.getZ() - getZ());
            if (normal.lengthSqr() < 1.0E-6D)
                normal = new Vec3(velocity.x, 0D, velocity.z);
            normal = normal.normalize();
            IMassiveEntity other = (IMassiveEntity) entity;
            double closingSpeed = getDeltaMovement().subtract(entity.getDeltaMovement()).dot(normal);
            VehicleImpulsePhysics.CollisionImpulse impulse = VehicleImpulsePhysics.collision(selfMass, other.getImpulseMassKg(), closingSpeed, VehiclePhysicsConstants.DRIVEABLE_COLLISION_RESTITUTION);
            if (impulse.isNone())
                continue;
            setDeltaMovement(getDeltaMovement().add(normal.scale(impulse.selfDelta())));
            other.applyResolvedImpulse(normal.scale(impulse.otherDelta()));
        }
    }

    /** Bodies whose contact is resolved by momentum exchange: other heavy entities, and the seats and wheels that follow their hulls. */
    private static boolean isHeavyContactBody(Entity entity)
    {
        return entity instanceof IMassiveEntity || entity instanceof Seat || entity instanceof Wheel;
    }

    protected void handleCollisionConsequences(@NotNull Vec3 requestedVelocity)
    {
        // Pushing, damaging and squashing others is the server's; a predicting client only moves.
        if (configType == null || level().isClientSide)
            return;
        boolean legacyKnockback = ModCommonConfig.forceLegacyVehicleKnockback();
        if (!legacyKnockback)
            resolveHeavyContacts();
        if (requestedVelocity.lengthSqr() < 0.0025D)
            return;
        double horizontalSpeed = requestedVelocity.horizontalDistance();
        // Striking a wall deliberately costs the hull nothing here. The legacy
        // CollisionDamage keys describe what a driveable does to whoever it runs
        // into, not what the impact does to itself, and
        // DriveableCollisionHelper.applyConfiguredImpactDamage already applies
        // them that way. Reading them a second time as self-damage wrote off the
        // many pack vehicles that pair a small authored core with a large
        // CollisionDamageTimes, so a kerb detonated them. What a crash does to
        // the hull is the authored collision points meeting blocks, which
        // sweepCollisionPointImpacts resolves against each part's own health.
        boolean squash = shouldSquashEntities();
        double squashMassKg = squash ? getImpulseMassKg() : 0D;
        AABB impactBox = getBoundingBox().inflate(Math.min(1.5D, horizontalSpeed + 0.25D), 0.25D, Math.min(1.5D, horizontalSpeed + 0.25D));
        for (Entity entity : level().getEntities(this, impactBox, candidate -> candidate.isAlive() && !isPartOfThis(candidate) && !isHitchedTo(candidate)))
        {
            // Projectiles use their own hit tracing, not the driveable's coarse entity push.
            // Pushing a newly dropped bomb here reverses its inherited aircraft velocity.
            if (entity instanceof Shootable || entity instanceof Projectile)
                continue;
            if (DriveableCollisionBypass.isEnabled(entity))
                continue;
            // Shaped collision resolves these entities against actual hull
            // surfaces. Applying this old coarse AABB push as well dislodges
            // anything already supported by a deck, even while parked.
            if (collisionHelper != null && collisionHelper.hasGeometry() && DriveableCollisionWorld.collidesWithHulls(entity))
                continue;
            if (!legacyKnockback && isHeavyContactBody(entity))
                continue;
            if (squash && entity instanceof LivingEntity && horizontalSpeed > EntityTypePropertySupport.SQUASH_SPEED)
                entity.hurt(level().damageSources().flyIntoWall(), (float) VehicleSquashDamage.damage(squashMassKg, horizontalSpeed));
            Vec3 push = entity.position().subtract(position());
            if (push.horizontalDistanceSqr() < 1.0E-6D)
                push = getForwardVector();
            entity.push(push.x * 0.2D, Math.min(0.25D, horizontalSpeed * 0.1D), push.z * 0.2D);
        }
    }

    /**
     * Traces every configured collision point along the path it actually
     * travelled this tick and damages whatever struck a block.
     *
     * <p>
     * Ported from the legacy {@code checkForCollisions}. A driveable's entity
     * box is deliberately compact - at most four blocks across, centred on the
     * core - so a wingtip, a nose or a tail reaches well outside it. Only
     * sweeping the authored points registers a wing clipping a hillside at all,
     * and only sweeping them from where they were rather than testing where they
     * are catches an aircraft fast enough to cross a block in one tick.
     */
    protected void sweepCollisionPointImpacts(@NotNull Vec3 impactVelocity)
    {
        if (level().isClientSide || destroyed || configType == null || driveableData == null)
            return;
        double speed = impactVelocity.length();
        if (speed < DriveableImpactDamage.MIN_IMPACT_SPEED || configType.getCollisionPoints().isEmpty())
            return;
        // Reach a little past the sweep: the move has already been stopped short
        // by whatever was struck, leaving the point resting just shy of it.
        Vec3 overshoot = impactVelocity.normalize().scale(0.2D);
        for (DriveablePosition point : configType.getCollisionPoints())
        {
            if (point == null)
                continue;
            DriveablePart part = driveableData.getPart(point.getPart());
            if (part == null || part.isDestroyed() || part.getMaxHealth() <= 0F)
                continue;
            Vec3 local = LegacyDriveableCoordinates.toLocal(point.getPosition());
            Vec3 from = previousLocalToWorld(local);
            // A point that began the tick inside terrain is being dragged, not
            // driven into it, and must not grind the part away while taxiing.
            if (level().getBlockState(BlockPos.containing(from)).blocksMotion())
                continue;
            Vec3 to = localToWorld(local.x, local.y, local.z).add(overshoot);
            // Blocks without collision, such as barbed wire, stop no trace and are flattened in passing.
            BlockPos reached = BlockPos.containing(to);
            BlockState passed = level().getBlockState(reached);
            if (isCrushableBlock(passed) && !passed.blocksMotion())
                breakCollisionBlock(reached, speed);
            BlockHitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hit.getType() != HitResult.Type.BLOCK)
                continue;
            BlockPos blockPos = hit.getBlockPos();
            if (EmplacementFrame.at(level(), blockPos) != EmplacementFrame.TERRAIN)
                continue;
            BlockState state = level().getBlockState(blockPos);
            float fraction = DriveableImpactDamage.blockStrikeHealthFraction(state.getDestroySpeed(level(), blockPos), speed);
            if (fraction <= 0F)
                continue;
            float damage = part.getMaxHealth() * fraction;
            // Legacy broke the block only when the part survived the strike; a
            // part-killing strike instead produced a small impact explosion at
            // the authored collision point. Configured part/core explosions are
            // deliberately separate and may make the resulting crash larger.
            boolean survives = damage < part.getHealth();
            damagePart(point.getPart(), damage, level().damageSources().flyIntoWall());
            if (survives)
                breakCollisionBlock(blockPos, speed);
            else
            {
                Vec3 centre = hit.getLocation();
                level().explode(this, centre.x, centre.y, centre.z, 1F, false, Level.ExplosionInteraction.NONE);
                if (destroyed)
                    return;
            }
        }
    }

    private double clipMovingHull(Vec3 motion)
    {
        var clipper = VehicleDeckContact.getHullClipper();
        if (clipper == null || destroyed || configType == null || driveableData == null || tieDown != null)
            return 1D;
        VehicleDeckContact.Strike nearest = null;
        DriveablePart struck = null;
        for (DriveablePosition point : configType.getCollisionPoints())
        {
            if (point == null)
                continue;
            DriveablePart part = driveableData.getPart(point.getPart());
            if (part == null || part.isDestroyed() || part.getMaxHealth() <= 0F)
                continue;
            Vec3 local = LegacyDriveableCoordinates.toLocal(point.getPosition());
            var hit = clipper.clip(this, previousLocalToWorld(local), localToWorld(local.x, local.y, local.z), motion);
            if (hit != null && (nearest == null || hit.fraction() < nearest.fraction()))
            {
                nearest = hit;
                struck = part;
            }
        }
        if (nearest == null)
            return 1D;
        if (!level().isClientSide)
        {
            VehicleDeckContact.react(this, nearest);
            BlockPos pos = nearest.block();
            float fraction = DriveableImpactDamage.blockStrikeHealthFraction(level().getBlockState(pos).getDestroySpeed(level(), pos), nearest.closingSpeed());
            if (fraction > 0F)
            {
                float damage = struck.getMaxHealth() * fraction;
                boolean survives = damage < struck.getHealth();
                damagePart(struck.getType(), damage, level().damageSources().flyIntoWall());
                if (survives)
                    breakCollisionBlock(pos, nearest.closingSpeed());
                else
                {
                    Vec3 centre = nearest.worldPoint();
                    level().explode(this, centre.x, centre.y, centre.z, 1F, false, Level.ExplosionInteraction.NONE);
                }
            }
        }
        return nearest.fraction();
    }

    /** The world position a hull-local point occupied at the start of this tick. */
    protected Vec3 previousLocalToWorld(@NotNull Vec3 local)
    {
        return new Vec3(xo, yo, zo).add(localDirectionToWorld(local, prevYaw, prevPitch, prevRoll));
    }

    protected void breakCollisionBlock(@NotNull BlockPos pos, double collisionSpeed)
    {
        if (!ModCommonConfig.driveableCollisionsBreakBlocks() || !(level() instanceof ServerLevel serverLevel))
            return;
        BlockState state = serverLevel.getBlockState(pos);
        float hardness = state.getDestroySpeed(serverLevel, pos);
        boolean tooSolid = hardness > Math.max(0.5D, collisionSpeed * 8D) || serverLevel.getBlockEntity(pos) != null;
        if (state.isAir() || hardness < 0F || (tooSolid && !isCrushableBlock(state)))
            return;
        ModUtils.destroyBlock(serverLevel, pos, getControllingEntity(), true);
    }

    private static boolean isCrushableBlock(BlockState state)
    {
        return state.getBlock() instanceof IFlanBlock<?> block && block.getConfigType() instanceof PackBlockType type && type.isCrushable();
    }

    /** Executes a bounded, permission-checked legacy harvester pass. */
    protected void harvestConfiguredBlocks()
    {
        if (level().isClientSide || tickCount % 3 != 0 || configType == null || driveableData == null || !configType.isHarvestBlocks() || !isPartIntact(EnumDriveablePart.HARVESTER)
            || !FlansMod.teamsManager.isDriveablesBreakBlocks())
            return;
        if (!(level() instanceof ServerLevel serverLevel) || !(getControllingEntity() instanceof Player player))
            return;

        com.flansmod.common.vector.Vector3f size = configType.getHarvestBoxSize();
        com.flansmod.common.vector.Vector3f offset = configType.getHarvestBoxPos();
        double sx = Math.min(8D, Math.abs(size.z));
        double sy = Math.min(8D, Math.abs(size.y));
        double sz = Math.min(8D, Math.abs(size.x));
        if (sx < 0.01D || sy < 0.01D || sz < 0.01D)
            return;
        Vec3 localCentre = LegacyDriveableCoordinates.toLocal(new Vec3(offset.x + size.x * 0.5D, offset.y + size.y * 0.5D, offset.z + size.z * 0.5D));
        Vec3 centre = localToWorld(localCentre.x, localCentre.y, localCentre.z);
        Vec3 extent = new Vec3(Math.abs(getForwardVector().x) * sx + Math.abs(getUpVector().x) * sy + Math.abs(getRightVector().x) * sz,
            Math.abs(getForwardVector().y) * sx + Math.abs(getUpVector().y) * sy + Math.abs(getRightVector().y) * sz,
            Math.abs(getForwardVector().z) * sx + Math.abs(getUpVector().z) * sy + Math.abs(getRightVector().z) * sz).scale(0.5D);
        AABB bounds = new AABB(centre.subtract(extent), centre.add(extent));
        int processed = 0;
        for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(bounds.minX), Mth.floor(bounds.minY), Mth.floor(bounds.minZ), Mth.floor(bounds.maxX), Mth.floor(bounds.maxY), Mth.floor(bounds.maxZ)))
        {
            if (++processed > 128)
                break;
            if (!serverLevel.mayInteract(player, pos))
                continue;
            BlockState state = serverLevel.getBlockState(pos);
            if (state.isAir() || state.getDestroySpeed(serverLevel, pos) < 0F || !canHarvestState(state))
                continue;
            BlockEntity blockEntity = serverLevel.getBlockEntity(pos);
            if (blockEntity != null)
                continue; // Never silently consume container contents or machines.

            if (configType.isCollectHarvest())
            {
                List<ItemStack> drops = Block.getDrops(state, serverLevel, pos, null, player, ItemStack.EMPTY);
                if (!ModUtils.destroyBlock(serverLevel, pos, player, false))
                    continue;
                for (ItemStack drop : drops)
                {
                    ItemStack remainder = insertIntoCargo(drop.copy());
                    if (!remainder.isEmpty())
                        Block.popResource(serverLevel, pos, remainder);
                }
            }
            else
                ModUtils.destroyBlock(serverLevel, pos, player, configType.isDropHarvest());
        }
    }

    protected boolean canHarvestState(@NotNull BlockState state)
    {
        if (configType == null || configType.getMaterialsHarvested().isEmpty())
            return true;
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().toLowerCase(java.util.Locale.ROOT);
        for (String raw : configType.getMaterialsHarvested())
        {
            String token = raw.toLowerCase(java.util.Locale.ROOT).replace("minecraft:", "").replace("material.", "");
            if (path.contains(token) || state.getTags().anyMatch(tag -> tag.location().getPath().contains(token)))
                return true;
            if (token.equals("wood") && (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS)))
                return true;
            if (token.equals("leaves") && state.is(BlockTags.LEAVES))
                return true;
        }
        return false;
    }

    protected ItemStack insertIntoCargo(@NotNull ItemStack incoming)
    {
        if (driveableData == null || incoming.isEmpty())
            return incoming;
        for (int slot = 0; slot < driveableData.getNumCargoSlots() && !incoming.isEmpty(); slot++)
        {
            ItemStack existing = driveableData.getCargo(slot);
            if (existing.isEmpty())
            {
                int moved = Math.min(incoming.getCount(), incoming.getMaxStackSize());
                ItemStack placed = incoming.copy();
                placed.setCount(moved);
                driveableData.setCargo(slot, placed);
                incoming.shrink(moved);
            }
            else if (ItemStackData.isSameItemSameData(existing, incoming) && existing.getCount() < existing.getMaxStackSize())
            {
                int moved = Math.min(incoming.getCount(), existing.getMaxStackSize() - existing.getCount());
                existing.grow(moved);
                driveableData.setCargo(slot, existing);
                incoming.shrink(moved);
            }
        }
        return incoming;
    }

    /** The entity types stand for every driveable, so messages name the item it was placed from instead. */
    @NotNull
    @Override
    protected Component getTypeName()
    {
        return configType == null ? super.getTypeName() : ModUtils.getDisplayName(configType);
    }

    @Override
    @NotNull
    public EntityDimensions getDimensions(@NotNull Pose pose)
    {
        DriveablePart core = driveableData == null ? null : driveableData.getPart(EnumDriveablePart.CORE);
        CollisionBox box = core == null ? null : core.getBox();
        if (box == null)
            return super.getDimensions(pose);
        // Entity collision remains intentionally compact. Precise hits use the
        // rotated per-part boxes and culling uses the wider detection radius.
        float width = Mth.clamp(Math.max(box.getWidth(), box.getDepth()), 0.5F, 4F);
        float height = Mth.clamp(box.getHeight(), 0.5F, 6F);
        return EntityDimensions.scalable(width, height);
    }

    @Override
    @NotNull
    public AABB getBoundingBoxForCulling()
    {
        float radius = configType == null ? 8F : Mth.clamp(configType.getBulletDetectionRadius() + 2F, 4F, 64F);
        if (configType != null)
        {
            // Include all authored part boxes, even when a part is destroyed or
            // the client has not received its mutable state yet. Rotation can put
            // either horizontal corner on the far side of a large model.
            AABB bounds = configType.getBounds().orElse(null);
            if (bounds != null)
            {
                // Definitions give the boxes in blocks whatever the scale. The scale leaves room for models that reach past them, which a large hull does not need
                double scale = hasLargeHull() ? 1D : Math.abs(configType.getModelScale());
                double farX = Math.max(Math.abs(bounds.minX), Math.abs(bounds.maxX)) * scale;
                double farZ = Math.max(Math.abs(bounds.minZ), Math.abs(bounds.maxZ)) * scale;
                double farY = Math.max(Math.abs(bounds.minY), Math.abs(bounds.maxY)) * scale;
                radius = (float) Math.max(radius, Math.max(Math.hypot(farX, farZ), farY) + 4D);
            }
        }
        return new AABB(getX() - radius, getY() - radius, getZ() - radius, getX() + radius, getY() + radius, getZ() + radius);
    }

    /**
     * Beyond the vanilla distance, a driveable stays drawn up to where a far-terrain renderer's proxy takes
     * over (see {@link DistantRenderRange}), so it does not vanish between the two.
     */
    @Override
    public boolean shouldRenderAtSqrDistance(double distSq)
    {
        // Its centre can be out of sight while its hull fills the view, so it is drawn for as long as the server sends it
        if (hasLargeHull())
            return true;
        double configuredDistance = EntityDistancePolicy.renderDistance(this, false);
        if (distSq < configuredDistance * configuredDistance)
            return true;
        double distance = DistantRenderRange.driveableRenderDistance();
        return distance > 0D && distSq < distance * distance;
    }

    /** Whether this is a large hull; see {@link DriveableType#isLargeHull}. */
    public boolean hasLargeHull()
    {
        return configType != null && configType.isLargeHull();
    }

    /**
     * A client keeps interpolating a driveable outside its loaded chunks, where it can still be drawn;
     * vanilla would freeze it there. Server ticking stays bound to loaded chunks.
     */
    @Override
    public boolean isAlwaysTicking()
    {
        return level().isClientSide;
    }

    public static Optional<Driveable> spawn(@NotNull Level level, @NotNull DriveableType type, double x, double y, double z, float yaw, @Nullable Player placer, @Nullable ItemStack sourceStack)
    {
        if (level.isClientSide || !validSpawnCoordinate(x) || !validSpawnCoordinate(y) || !validSpawnCoordinate(z) || !Float.isFinite(yaw))
            return Optional.empty();
        Driveable entity = create(level, type, x, y, z, yaw, placer, sourceStack == null ? ItemStack.EMPTY : sourceStack);
        if (entity == null || !level.getWorldBorder().isWithinBounds(entity.blockPosition()) || !level.noCollision(entity, entity.getBoundingBox()))
            return Optional.empty();
        return level.addFreshEntity(entity) ? Optional.of(entity) : Optional.empty();
    }

    @Nullable
    public static Driveable create(@NotNull Level level, @NotNull DriveableType type, double x, double y, double z, float yaw, @Nullable Player placer, @NotNull ItemStack sourceStack)
    {
        if (type instanceof PlaneType planeType)
            return new Plane(level, planeType, x, y, z, yaw, placer, sourceStack);
        if (type instanceof VehicleType vehicleType)
            return new Vehicle(level, vehicleType, x, y, z, yaw, placer, sourceStack);
        if (type instanceof MechaType mechaType)
            return new Mecha(level, mechaType, x, y, z, yaw, placer, sourceStack);
        return null;
    }

    private static boolean validSpawnCoordinate(double coordinate)
    {
        return Double.isFinite(coordinate) && Math.abs(coordinate) <= MAX_SPAWN_COORDINATE;
    }
}
