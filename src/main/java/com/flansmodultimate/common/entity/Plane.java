package com.flansmodultimate.common.entity;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.*;
import com.flansmodultimate.api.driveables.*;
import com.flansmodultimate.api.driveables.AutopilotEnd;
import com.flansmodultimate.api.driveables.AutopilotGoal;
import com.flansmodultimate.api.driveables.AutopilotGoals;
import com.flansmodultimate.api.driveables.LandingPlaces;
import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.autopilot.CrashPrevention;
import com.flansmodultimate.common.driveables.autopilot.ControlTakeover;
import com.flansmodultimate.common.driveables.collision.CollisionBox;
import com.flansmodultimate.common.driveables.collision.DriveableSearch;
import com.flansmodultimate.common.driveables.collision.HullContacts;
import com.flansmodultimate.common.driveables.companion.CompanionOrder;
import com.flansmodultimate.common.driveables.companion.CompanionRules;
import com.flansmodultimate.common.driveables.damage.*;
import com.flansmodultimate.common.driveables.physics.*;
import com.flansmodultimate.common.driveables.visual.PlaneVisual;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.guns.ProjectileChunkLoader;
import com.flansmodultimate.common.item.PlaneItem;
import com.flansmodultimate.common.outside.OutsideViews;
import com.flansmodultimate.common.physics.DimensionPhysics;
import com.flansmodultimate.common.physics.ModPhysics;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import com.flansmodultimate.common.raytracing.hits.BulletHit;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.DriveableMobilityProfiles;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.driveable.PacketRemoteDroneFeedLost;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.client.effects.PacketManoeuvreSound;
import com.flansmodultimate.network.client.effects.PacketParticle;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import com.flansmodultimate.util.ModUtils;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.*;

/** Server-authoritative flight runtime supporting fixed wing, helicopter, VTOL and six-DOF craft. */
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Plane extends Driveable implements PlaneVisual
{
    private float afterburnerSpool;
    private int stukaSoundDelay;
    /** Ticks the pilot of a secured carrier aircraft has held the throttle forward. Server side. */
    private int catapultHoldTicks;
    /** Ticks left of a catapult stroke. Server side; clients follow {@link #FLAG_CATAPULT}. */
    private int catapultTicks;
    /** An arrested landing is under way, so the aircraft is secured when it stops. */
    private boolean arrested;
    private static final Vec3 MODEL_FLIGHT_FORWARD = LegacyDriveableCoordinates.applyPlaneModelFacing(LegacyDriveableCoordinates.toLocal(new Vec3(1D, 0D, 0D)));
    private static final Vec3 MODEL_FLIGHT_UP = LegacyDriveableCoordinates.toLocal(new Vec3(0D, 1D, 0D));
    /** Legacy gear toggle required clear air three blocks below the plane. */
    private static final int GEAR_TOGGLE_CLEARANCE = 3;
    /** Legacy landing automation scanned ten blocks below the plane. */
    private static final int LANDING_APPROACH_CLEARANCE = 10;
    /** Legacy automatic doors scanned three blocks below the plane. */
    private static final int DOOR_CLEARANCE = 3;
    /** Visual engine idle speed; it does not contribute thrust or consume throttle-based fuel. */
    private static final float IDLE_ENGINE_ANIMATION_THROTTLE = 0.08F;
    /** Slowest the visible rotor disc turns while the governor holds it at speed. */
    private static final float GOVERNED_ROTOR_ANIMATION_IDLE = 0.6F;
    /** Rudder deflection forced on a SpinWithoutTail plane once its tail is gone. */
    private static final float SPIN_WITHOUT_TAIL_FLAP_YAW = 15F;
    /** 1.7.10 stopped counting a lost tail or wing here and doubled the core wear instead. */
    private static final int SHOOT_DOWN_TICK_CAP = 1500;
    /** How far the shoot-down fire and explosions are sent, as in 1.7.10. */
    private static final double SHOOT_DOWN_EFFECT_RANGE = 150D;
    /** Most blocks a rotor strike examines in one tick; a disc buried that deep is already lost. */
    private static final int MAX_ROTOR_STRIKE_BLOCKS = 64;
    /** Rotor health lost in one tick above which a strike is loud rather than a rustle of chopped leaves. */
    private static final float LOUD_ROTOR_STRIKE = 0.1F;
    /** Chance that an aircraft blown apart in the air also loses its tail or a wing, which comes away as a piece of its own. */
    private static final float BREAK_UP_CHANCE = 0.6F;
    /** Most pieces of blade a single rotor strike sheds. */
    private static final int MAX_BLADE_FRAGMENTS = 8;
    /** Main gear parts a belly landing is judged by. */
    private static final List<EnumDriveablePart> MAIN_GEAR = List.of(EnumDriveablePart.CORE_WHEEL, EnumDriveablePart.LEFT_WING_WHEEL, EnumDriveablePart.RIGHT_WING_WHEEL);
    /** Share of a windmilling rotor's lift a dead helicopter's wreck keeps. */
    private static final float WRECK_ROTOR_LIFT = 0.3F;
    private static final String NBT_HOVER_ALTITUDE = "hover_altitude";
    private static final String NBT_FREE_FLIGHT = "FreeFlight";
    private static final String NBT_HOVERING = "hovering";
    private static final String NBT_HOVER_VELOCITY = "hover_velocity";
    private static final String NBT_FLOWN_BY_PILOT = "flown_by_pilot";
    /** Mouse stick deflection, in flap degrees, from which the pilot of a hovering aircraft is turning it. */
    private static final float HOVER_TURN_THRESHOLD = 0.5F;
    /** Ticks an aircraft may take to start its engine and lift off, which itself takes about fifty. */
    private static final int LIFT_OFF_TICKS = 200;
    /** Ticks a landed aircraft may be without ground, as over a bump, before it catches itself in hover. */
    private static final int GROUNDLESS_TICKS = 10;
    /** The same for one that walks, which steps down a few blocks without its hover. */
    private static final int WALK_GROUNDLESS_TICKS = 20;
    /** Share of the full throttle whose fuel it takes to walk. */
    private static final float WALK_FUEL_LOAD = 0.15F;
    /** Speed in blocks per tick from which it does. */
    private static final double WALK_FUEL_SPEED = 0.02D;
    /** Change of the share to which the legs are taken from standing into walking, in a tick. */
    private static final float WALK_POSE_STEP = 0.1F;
    /** Change in a tick of how high the feet are lifted. */
    private static final float WALK_LIFT_STEP = 0.2F;
    /** Ticks a predicting client trusts its own hover state before it takes over the server's. */
    private static final int HOVER_PREDICTION_TICKS = 20;
    /** Lever position a climb out of the hover burns fuel for. */
    private static final float HOVER_CLIMB_LEVER = 0.5F;
    /** Controls that turn the aircraft. */
    private static final int TURNING_MASK = DriveableInput.LEFT | DriveableInput.RIGHT | DriveableInput.ASCEND | DriveableInput.DESCEND | DriveableInput.ROLL_LEFT | DriveableInput.ROLL_RIGHT;
    /** Height a helicopter's hover hold keeps it at, or NaN while the hold is off. Synced so the predicting client holds it too. */
    private static final EntityDataAccessor<Float> DATA_HOVER_ALTITUDE = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.FLOAT);
    /** What a {@code HasHover} aircraft does about hovering, a {@link HoverFlight.State}. */
    private static final EntityDataAccessor<Integer> DATA_HOVER = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.INT);
    /** The air below a hovering hull, a {@link HoverFlight.Clearance}, measured by the server since a client may lack the chunks. */
    private static final EntityDataAccessor<Integer> DATA_HOVER_CLEARANCE = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.INT);
    /** Ticks left of a catapult launch, synced so the pilot's client leaves the launch to the server. */
    private static final EntityDataAccessor<Integer> DATA_CATAPULT_TICKS = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.INT);
    /** The server's {@link #climbBoost}, which the pilot's client takes over when its own is far off. */
    private static final EntityDataAccessor<Float> DATA_CLIMB_BOOST = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.FLOAT);
    private static final double CLIMB_BOOST_TOLERANCE = 1.5D;
    /** Ticks after which an aircraft that falls apart where there is no ground to strike has blown up. */
    private static final float SPACE_CRASH_TICKS = 100F;
    /** The round a Labjac {@code missileVisible} aircraft shows under its wings, or empty. */
    private static final EntityDataAccessor<String> DATA_WING_STORE = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.STRING);
    /** The player flying this {@code RemoteDrone} aircraft through a linked controller, if any. Synced so their client follows it. */
    private static final EntityDataAccessor<Optional<UUID>> DATA_REMOTE_PILOT = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.OPTIONAL_UUID);
    /** What the autopilot shows its pilot, and so whether it flies. */
    private static final EntityDataAccessor<Optional<Component>> DATA_AUTOPILOT = SynchedEntityData.defineId(Plane.class, EntityDataSerializers.OPTIONAL_COMPONENT);
    private static final String NBT_COMPANION_ORDER = "companion_order";
    /** How much further a turn goes after the key is let go, as the flaps come back a tenth each tick. */
    private static final float FLAP_COAST = 9F;
    private static final String NBT_REMOTE_OWNER = "remote_drone_owner";
    private static final String NBT_TARGET_FLIGHT = "target_flight";
    /** Mouse flight's stick deflection, in flap degrees, that commands a quadcopter's full yaw or pitch rate. */
    private static final float QUADCOPTER_MOUSE_RANGE = 20F;
    /** Ticks between two looks at what the wings carry. */
    private static final int WING_STORE_INTERVAL = 10;
    /** How far past its top speed a supersonic aircraft may be driven, as a share of it. */
    private static final double SUPERSONIC_NEVER_EXCEED = 1.2D;
    /** The Labjac sonic boom: at most every seven seconds, from an afterburning aircraft above this speed, heard in a ring around it. */
    private static final int SONIC_BOOM_INTERVAL = 140;
    private static final double SONIC_BOOM_SPEED = 1.7D;
    private static final float SONIC_BOOM_THROTTLE = 0.5F;
    private static final double SONIC_BOOM_NEAR = 15D;
    private static final double SONIC_BOOM_FAR = 120D;
    private static final String SONIC_BOOM_FALLBACK = "minecraft:entity.lightning_bolt.thunder";
    /** The Labjac fork's ramming: an aircraft above this speed within this reach of a vehicle's seat rams it, once in so many ticks. */
    private static final double RAM_MIN_MPH = 20D;
    private static final double RAM_REACH = 2D;
    private static final int RAM_INTERVAL = 40;
    private static final float RAM_MAX_DAMAGE = 31999F;
    /** Largest share of its health a part of a large ship loses when it runs into another one. */
    private static final float MAX_LARGE_HULL_LOSS = 0.35F;
    private static final double MPH_PER_BLOCK_PER_TICK = 20D * 2.23694D;
    /** Ticks between two refusals to land on a deck that is too weak for the aircraft. */
    private static final int DOCK_REFUSAL_INTERVAL = 60;
    /** Steam puffs the catapult blows out each tick of its stroke. */
    private static final int CATAPULT_STEAM_PUFFS = 3;
    /** What a practice target cannot fly its figure without. */
    private static final List<EnumDriveablePart> VITAL_PARTS = List.of(EnumDriveablePart.AIRFRAME, EnumDriveablePart.LEFT_WING, EnumDriveablePart.RIGHT_WING, EnumDriveablePart.TAIL,
        EnumDriveablePart.BLADES);
    private static final int VTOL_FORWARD_FLIGHT = 1;
    private static final double ABOARD_SOUND_RANGE = 16D;

    @Getter
    protected float propellerAngle;
    @Getter
    protected float prevPropellerAngle;
    @Getter
    protected float rotorAngle;
    @Getter
    protected float prevRotorAngle;
    private double rotorPhase;
    private double previousRotorPhase;
    private float rotorSpeed;
    private float rotorAnimationSpeed;
    @Getter
    protected float flapYaw;
    @Getter
    protected float flapPitchLeft;
    @Getter
    protected float flapPitchRight;
    @Getter
    protected float prevFlapYaw;
    @Getter
    protected float prevFlapPitchLeft;
    @Getter
    protected float prevFlapPitchRight;
    private float angularYaw;
    private float angularPitch;
    private float angularRoll;
    /** The Labjac G-meter's last reading, from the turn the airframe made at its airspeed; 1 in level flight. */
    @Getter
    private float gLoad = 1F;
    /** Whether the airframe was last driven past the speed it may never exceed. */
    @Getter
    private boolean overspeed;
    /** Ticks until this aircraft can boom again. Server side. */
    private int sonicBoomCooldown;
    /** Ticks until this aircraft can ram again. Server side. */
    private int ramCooldown;
    /** Latches the one automatic door opening per landing, as in 1.7.10. */
    private boolean doorsAutoOpened;
    /** Prevents automatic closing from overriding a later manual reopen. */
    private boolean doorsAutoCloseApplied;
    private int crashImpactCooldown;
    /** Progressive throttle lever state. Transient, and tracked per side. */
    private final ThrottleLeverRamp throttleRamp = new ThrottleLeverRamp();
    /** Articulated skeleton of a legacy Valkyrie type. Client-side visual state. */
    @Getter @Nullable
    private ValkyrieAnimation valkyrieAnimation;
    /** Progress of the NewFlightControl shoot-down sequence. Transient, as in 1.7.10. */
    private int shootDownTicks;
    /** A tail or wing has been lost during the current shoot-down sequence. */
    private boolean lostFlightSurface;
    /** The turn a crippled aircraft that can no longer be flown makes each tick, as a world-space rotation vector in degrees. */
    private Vec3 crashRotation = Vec3.ZERO;
    /** Downward velocity this tick's flight step applied as weight, which the water carries while the hull floats. */
    private double flightWeight;
    /** Climb the way out of the atmosphere adds to what the flight model makes, in blocks per tick. */
    private double climbBoost;
    /** Where the nose pointed in the last tick the climb was looked at, and how fast it has turned lately, in degrees per tick. */
    @Nullable
    private Vec3 climbNose;
    private double climbTurn;
    /** The hover state this client predicts ahead of the server, or null while it follows the server's. Client side. */
    @Nullable
    private HoverFlight.State predictedHover;
    private int predictedHoverTicks;
    /** Server side. */
    private final HoverManoeuvreSounds manoeuvreSounds = new HoverManoeuvreSounds();
    /** Client side. */
    private final FlybyWatch flybyWatch = new FlybyWatch();
    /** Whether a player's throttle decides on the climb of the hover, which it does from its middle on. Tracked per side. */
    private boolean hoverLeverManned;
    /** Whether the throttle stays where it is until its keys are let go. Tracked per side. */
    private boolean hoverLeverStopped;
    /** Whether somebody in the pilot's seat flew the aircraft, which hovers in the air once they left. Server side. */
    private boolean flownByPilot;
    /** Whether the pilot chose to roll, so that standing still is not taken for having landed. Server side. */
    private boolean taxiing;
    /** Ticks a landed aircraft has had no ground below it. */
    private int groundlessTicks;
    /** Direction from the middle of the aircraft to its left legs, as it was in the last tick. */
    @Nullable
    private Vec3 walkSide;
    private double leftWalk;
    private double prevLeftWalk;
    private double rightWalk;
    private double prevRightWalk;
    private float walkPose;
    private float prevWalkPose;
    private float walkLift;
    private float prevWalkLift;
    /** Height the aircraft stood at when it began to lift off. */
    private double liftOffFrom;
    /** Ticks since then, after which it gives up rising. */
    private int liftOffTicks;
    /** Catapult charge wound up while parked on a carrier spot. Server side and transient, as in the fork. */
    private int catapultCharge;
    /** Rendered heading of the aircraft relative to the machine it is parked on, in degrees. Server side. */
    private float parkedYawOffset;
    /** Set for an aircraft just placed, which looks for a carrier spot beside it once, as in the fork. Transient. */
    private boolean placedFresh;
    /** Game time before which a refusal to land on a deck is not repeated. Server side. */
    private long nextDockRefusal;
    /** Whether the pilot has been told the dock key reaches a free spot, so the hint shows once per approach. Server side. */
    private boolean dockHintShown;
    /** Whether the pilot knows that the engine gets no air here. */
    private boolean toldAirless;
    private final CargoHoist cargoHoist = new CargoHoist(this);
    /** Thrust a quadcopter drone's held sticks have built up. */
    private final QuadcopterPhysics.State quadcopterState = new QuadcopterPhysics.State();
    /** The player whose controller was linked to this remote drone last; only they can fly it. Server side, saved. */
    @Nullable
    private UUID remoteOwner;
    /** Where the airframe's centre was before this tick's move, for the kamikaze fuse. Server side. */
    @Nullable
    private Vec3 kamikazeSweepStart;
    private boolean kamikazeSweepFromGround;
    private boolean kamikazeDetonated;
    /** Whether this aircraft was sent up as a practice target, which it stays once shot down. Server side, saved. */
    @Getter
    private boolean targetAircraft;
    /** The figure a practice target flies by itself; null for any other aircraft and once it is shot down. Server side, saved. */
    @Nullable
    private TargetFlight targetFlight;
    /** Flies this aircraft while it is set. Server side, not saved. */
    @Nullable
    private PlaneAutopilot autopilot;
    /** Watches the ground ahead for the pilot. Server side. */
    @Nullable
    private PlaneCrashPrevention crashPrevention;
    private double speedBefore;
    /** Whether whoever sent it on its way with the autopilot did so without using fuel. Server side. */
    @Getter
    private boolean freeFlight;
    /** What it does for its owner by itself, once asked for. Server side. */
    @Nullable
    private PlaneCompanion companion;

    public Plane(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    public Plane(Level level, PlaneType type, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack)
    {
        this(FlansModEntities.planeEntity.get(), level, type, x, y, z, yaw, placer, sourceStack);
    }

    /** Placement constructor for subclasses registered under their own entity type. */
    protected Plane(EntityType<?> entityType, Level level, PlaneType type, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack)
    {
        super(entityType, level, type, x, y, z, yaw, placer, sourceStack);
        setOrientation(yaw, getInitialPlacementPitch(), 0F);
        setDriveableMode(type.getMode() == EnumPlaneMode.VTOL ? 0 : type.getMode().ordinal());
        // HasGear means retractable gear. Fixed landing gear is still always down.
        setGearDeployed(true);
        placedFresh = true;
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        super.defineEntityData(data);
        data.define(DATA_HOVER_ALTITUDE, Float.NaN);
        data.define(DATA_HOVER, HoverFlight.State.FLYING.ordinal());
        data.define(DATA_HOVER_CLEARANCE, HoverFlight.Clearance.FAR.ordinal());
        data.define(DATA_CATAPULT_TICKS, 0);
        data.define(DATA_CLIMB_BOOST, 0F);
        data.define(DATA_WING_STORE, "");
        data.define(DATA_REMOTE_PILOT, Optional.empty());
        data.define(DATA_AUTOPILOT, Optional.empty());
    }

    /** Labjac {@code missileVisible}: picks the store the clients draw under the wings, a few times a second. */
    private void tickWingStore(PlaneType type)
    {
        if (level().isClientSide || !type.isMissileVisible() || driveableData == null || tickCount % WING_STORE_INTERVAL != 0)
            return;
        String store = WingStores.visibleStore(driveableData);
        if (!store.equals(entityData.get(DATA_WING_STORE)))
            entityData.set(DATA_WING_STORE, store);
    }

    /**
     * Labjac ramming: an aircraft flying into a vehicle hurts it by the energy it carries, a ship on its bow, stern or sides and
     * anything else on its core, and itself as much. Aircraft do not ram one another, and landing on a carrier is no ram.
     */
    private void tickRamming(PlaneType type)
    {
        if (level().isClientSide)
            return;
        if (ramCooldown > 0)
        {
            ramCooldown--;
            return;
        }
        double speed = getDeltaMovement().length();
        if (speed * MPH_PER_BLOCK_PER_TICK <= RAM_MIN_MPH || getCatapultTicks() > 0 || getParkingSpot() != null || landingOnDeck(type))
            return;
        AABB reach = new AABB(position(), position()).inflate(RAM_REACH);
        List<Seat> struck = level().getEntitiesOfClass(Seat.class, reach,
            seat -> seat.getDriveable() instanceof Vehicle vehicle && vehicle.getVehicle() == null && !hullContacts().isResolvedWith(vehicle));
        if (struck.isEmpty())
            return;
        ramCooldown = RAM_INTERVAL;
        ram(type, (Vehicle) struck.get(0).getDriveable(), speed * 20D);
    }

    private boolean landingOnDeck(PlaneType type)
    {
        return type.isCarrierLandable() && getThrottle() < 0.2F && (isGearDeployed() || !type.isHasGear());
    }

    private void ram(PlaneType type, Vehicle victim, double speedMs)
    {
        float massKg = type.getResolvedPhysics().massKg() > 0F ? flightMassKg(type.getResolvedPhysics()) : type.getMass();
        boolean ship = victim.getConfigType() != null && victim.getConfigType().isEpicShip();
        float damage = ramDamage(speedMs, massKg, ship, type.getRamBonusDamage());
        if (damage <= 0F)
            return;
        EnumDriveablePart struck = ship ? firstPart(victim, EnumDriveablePart.BOW, EnumDriveablePart.STERN, EnumDriveablePart.LEFT, EnumDriveablePart.RIGHT) : EnumDriveablePart.CORE;
        victim.damagePartAfterMelee(struck, damage, ramSource());
        damagePartAfterMelee(ship ? EnumDriveablePart.CORE : firstPart(this, EnumDriveablePart.AIRFRAME, EnumDriveablePart.CORE), damage, null);
        if (level() instanceof ServerLevel server)
        {
            OutsideViews.showParticles(server, damage > 250F ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, getX(), getY(), getZ(), 1, 0D, 0D, 0D, 0D);
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 8F, 0.7F);
        }
    }

    /**
     * @return what an aircraft of this mass ramming at this speed does to a ship or another vehicle, and itself, in the fork's
     *         own energy scale: a ship takes ten times the share of the energy, over a fifth of the divisor. The bonus is
     *         added as it is, below the same cap.
     */
    static float ramDamage(double speedMs, float massKg, boolean ship, float bonus)
    {
        if (!Double.isFinite(speedMs) || !Float.isFinite(massKg) || massKg <= 0F)
            return 0F;
        double energy = speedMs * speedMs * (ship ? 0.5D : 0.05D) * massKg / 1000D;
        return (float) Math.min(RAM_MAX_DAMAGE, energy / (ship ? 40D : 200D) + bonus);
    }

    /** @return the first of these parts the driveable has, or the last one named */
    private static EnumDriveablePart firstPart(Driveable driveable, EnumDriveablePart... parts)
    {
        for (EnumDriveablePart part : parts)
            if (driveable.getDriveableData() != null && driveable.getDriveableData().getPart(part) != null)
                return part;
        return parts[parts.length - 1];
    }

    /** The ram is the pilot's doing, so a vehicle it destroys is theirs. */
    private DamageSource ramSource()
    {
        LivingEntity pilot = getOperator();
        if (pilot instanceof Player player)
            return damageSources().playerAttack(player);
        return pilot != null ? damageSources().mobAttack(pilot) : damageSources().flyIntoWall();
    }

    /** Labjac G overstress and sonic boom, on the server. */
    private void tickFlightLimits(PlaneType type)
    {
        if (level().isClientSide)
            return;
        if (type.getHealth().containsKey(EnumDriveablePart.AIRFRAME) && isPartIntact(EnumDriveablePart.AIRFRAME) && driveableData != null)
        {
            DriveablePart airframe = driveableData.getParts().get(EnumDriveablePart.AIRFRAME);
            float damage = AircraftOverload.overstressDamage(gLoad, type.overloadLimit(), airframe == null ? 0F : airframe.getMaxHealth());
            if (damage > 0F)
            {
                damagePart(EnumDriveablePart.AIRFRAME, damage, null);
                if (level() instanceof ServerLevel server)
                    OutsideViews.showParticles(server, ParticleTypes.EXPLOSION, getX(), getY() + 1D, getZ(), 1, 0D, 0D, 0D, 0D);
            }
        }
        tickSonicBoom(type);
    }

    private void tickSonicBoom(PlaneType type)
    {
        if (sonicBoomCooldown > 0)
        {
            sonicBoomCooldown--;
            return;
        }
        if (!isAfterburnerBurning() || getThrottle() <= SONIC_BOOM_THROTTLE || getDeltaMovement().length() <= SONIC_BOOM_SPEED || !(level() instanceof ServerLevel server))
            return;
        sonicBoomCooldown = SONIC_BOOM_INTERVAL;
        String sound = type.getSonicBoomSound();
        if (sound == null || sound.isBlank() || FlansMod.getSoundEvent(sound).isEmpty())
            sound = SONIC_BOOM_FALLBACK;
        // The crew is inside the cone, so only those around it hear the boom.
        for (ServerPlayer player : server.players())
        {
            double distance = player.distanceTo(this);
            if (distance > SONIC_BOOM_NEAR && distance <= SONIC_BOOM_FAR)
                PacketHandler.sendTo(new PacketPlaySound(position(), SONIC_BOOM_FAR, sound, false, false, null), player);
        }
    }

    /** @return the share of control authority the Labjac G-meter leaves the pilot; all of it in a helicopter */
    private float overloadAuthority(PlaneType type)
    {
        return getPlaneMode() == EnumPlaneMode.HELI ? 1F : AircraftOverload.controlAuthority(gLoad, type.overloadLimit());
    }

    /** Reads the G-meter from the turn just made, in flight only. */
    private void measureOverload(PlaneType type, Vec3 velocity)
    {
        gLoad = getPlaneMode() == EnumPlaneMode.HELI || isSupportedByGround() ? 1F
            : AircraftOverload.gLoad((float) VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(velocity.length()), angularYaw, angularPitch, angularRoll, type.topSpeedMph(),
                isLandingFlapsDeployed());
    }

    /** An airframe past its never-exceed speed shudders on every axis, alike on the server and the predicting client. */
    private void applyOverspeedShudder(double speed, double neverExceed)
    {
        overspeed = speed > neverExceed && neverExceed > 0D;
        if (!overspeed)
            return;
        RandomSource random = RandomSource.create(getId() * 31L + tickCount);
        axes.rotateLocalPitch(AircraftOverload.shudderDegrees(speed, neverExceed, random));
        axes.rotateLocalYaw(AircraftOverload.shudderDegrees(speed, neverExceed, random));
        axes.rotateLocalRoll(AircraftOverload.shudderDegrees(speed, neverExceed, random));
    }

    /** @return the short name of the round drawn under the wings, or an empty string for none */
    public String getWingStore()
    {
        return entityData.get(DATA_WING_STORE);
    }

    /** Boxes of planes are turned to face the way they fly, with the nose at +Z, while armour has the front at -Z. */
    @Override
    public Vec3 armorFrameToModelLocal(@NotNull Vec3 vector)
    {
        return partFrameToModelLocal(new Vec3(-vector.x, vector.y, -vector.z));
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        boolean heldHeight = tag.contains(NBT_HOVER_ALTITUDE, Tag.TAG_ANY_NUMERIC);
        entityData.set(DATA_HOVER_ALTITUDE, heldHeight && hasHoverHold() ? tag.getFloat(NBT_HOVER_ALTITUDE) : Float.NaN);
        // Until hovering was a state of its own, any aircraft left standing in the air was held at a height.
        boolean hovering = tag.getBoolean(NBT_HOVERING) || heldHeight && !hasHoverHold();
        entityData.set(DATA_HOVER, (hovering ? HoverFlight.State.LEVELLING : HoverFlight.State.FLYING).ordinal());
        ListTag velocity = tag.getList(NBT_HOVER_VELOCITY, Tag.TAG_DOUBLE);
        if (hovering && velocity.size() == 3)
            setDeltaMovement(velocity.getDouble(0), velocity.getDouble(1), velocity.getDouble(2));
        flownByPilot = tag.getBoolean(NBT_FLOWN_BY_PILOT);
        freeFlight = tag.getBoolean(NBT_FREE_FLIGHT);
        remoteOwner = tag.hasUUID(NBT_REMOTE_OWNER) ? tag.getUUID(NBT_REMOTE_OWNER) : null;
        PlaneCompanion ordered = getCompanion();
        if (ordered != null)
            ordered.setOrder(CompanionOrder.byName(tag.getString(NBT_COMPANION_ORDER)));
        if (tag.contains(NBT_TARGET_FLIGHT, Tag.TAG_COMPOUND))
            becomeTarget(TargetFlight.load(tag.getCompound(NBT_TARGET_FLIGHT)));
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);
        if (isHoverHoldEngaged())
            tag.putFloat(NBT_HOVER_ALTITUDE, entityData.get(DATA_HOVER_ALTITUDE));
        if (getHoverState() != HoverFlight.State.FLYING && !hasLanded() && !isWalking())
        {
            tag.putBoolean(NBT_HOVERING, true);
            // Minecraft saves the speed too, but drops whatever is above ten blocks per tick when it loads an entity.
            ListTag velocity = new ListTag();
            for (double part : new double[]{getDeltaMovement().x, getDeltaMovement().y, getDeltaMovement().z})
                velocity.add(DoubleTag.valueOf(part));
            tag.put(NBT_HOVER_VELOCITY, velocity);
        }
        // Whoever leaves the game in flight is gone before the next tick could notice.
        if (flownByPilot && !isSupportedByGround())
            tag.putBoolean(NBT_FLOWN_BY_PILOT, true);
        if (freeFlight)
            tag.putBoolean(NBT_FREE_FLIGHT, true);
        if (remoteOwner != null)
            tag.putUUID(NBT_REMOTE_OWNER, remoteOwner);
        if (companion != null && companion.getOrder() != CompanionOrder.NONE)
            tag.putString(NBT_COMPANION_ORDER, companion.getOrder().name());
        if (targetAircraft)
            tag.put(NBT_TARGET_FLIGHT, targetFlight == null ? new CompoundTag() : targetFlight.save());
    }

    /** @return whether this aircraft is a Labjac {@code RemoteDrone}, flown from afar through a linked controller */
    public boolean isRemoteDrone()
    {
        PlaneType type = getPlaneType();
        return type != null && type.isRemoteDrone();
    }

    /** @return the player flying this remote drone now, or null */
    @Nullable
    public UUID getRemotePilotId()
    {
        return entityData.get(DATA_REMOTE_PILOT).orElse(null);
    }

    @Override
    public boolean isRemotelyPilotedBy(@Nullable Player player)
    {
        return player != null && isRemoteDrone() && player.getUUID().equals(getRemotePilotId());
    }

    /** A remote drone's pilot fires its weapons from afar and answers for what it hits, as the owner of a companion does that fights for them. */
    @Override
    @Nullable
    public LivingEntity getOperator()
    {
        LivingEntity seated = super.getOperator();
        if (seated == null && companion != null)
            return companion.getFightingOwner();
        UUID pilot = seated == null && isRemoteDrone() ? getRemotePilotId() : null;
        return pilot == null ? seated : level().getPlayerByUUID(pilot);
    }

    /** Where this remote drone's pilot sees from: its pilot seat. */
    public Vec3 getRemoteViewOrigin()
    {
        Seat driver = getDriverSeat();
        return driver != null ? driver.position() : position();
    }

    /** Where this remote drone's pilot looks: out of its nose, as the remote camera does. */
    public Vec3 getRemoteViewDirection()
    {
        return RemoteDroneLink.viewDirection(getYaw(), getPitch(), getRoll());
    }

    /** A remote pilot and the autopilot fly the aircraft as one in its seat would, and a practice target flies itself. */
    @Override
    protected boolean isUnderCommand()
    {
        return super.isUnderCommand() || targetFlight != null || isAutopilotActive() || isRemoteDrone() && getRemotePilotId() != null || companion != null && companion.isBusy();
    }

    // Companion

    /** @return what it does for its owner by itself, or null for an aircraft that does nothing. Server side */
    @Nullable
    PlaneCompanion getCompanion()
    {
        PlaneType type = getPlaneType();
        if (companion == null && type != null && type.isCompanion() && !level().isClientSide && !targetAircraft)
            companion = new PlaneCompanion(this, type);
        return companion;
    }

    /** @return whether it is on its way to its owner, with or without anybody aboard. Server side */
    public boolean isComingToOwner()
    {
        return companion != null && companion.isComing();
    }

    @Override
    protected void noteAttacker(@Nullable Entity attacker)
    {
        super.noteAttacker(attacker);
        if (companion != null)
            companion.attackedBy(attacker);
    }

    /** Stands up to walk, if it stands on the ground. */
    void beginWalk()
    {
        if (!hasLanded())
            return;
        setHoverState(HoverFlight.State.WALKING);
        setThrottle(0F);
    }

    void stopWalk()
    {
        if (isWalking())
            setHoverState(HoverFlight.State.LANDED);
    }

    /** @return how many degrees it still turns to the right while it walks once the turn key is let go */
    float walkingTurnLeft(PlaneType type)
    {
        return FLAP_COAST * DriveableControlPhysics.realSteeringYawDelta(walkingTurnRate(type), flapYaw, true, true, 0D, 1D);
    }

    /** One that fights for its owner points its weapons at the enemy, since nobody turns its nose up and down for it. */
    @Override
    protected Vec3 getShootDirection(ShootPoint point, boolean secondary)
    {
        Vec3 barrel = super.getShootDirection(point, secondary);
        Vec3 aim = companionAim();
        return aim == null ? barrel : CompanionRules.bend(barrel, aim.subtract(getShootOrigin(point)));
    }

    @Override
    protected Vec3 getDriverAimDirection()
    {
        Vec3 aim = companionAim();
        return aim == null ? super.getDriverAimDirection() : aim.subtract(getSeatWorldPosition(0)).normalize();
    }

    @Nullable
    private Vec3 companionAim()
    {
        return companion == null || companion.getFightingOwner() == null ? null : companion.getAim();
    }

    /**
     * Sends up an aircraft that flies a set figure by itself until it is shot down, to practise on. Server side.
     *
     * @return false when it cannot be placed there
     */
    public static boolean spawnTarget(ServerLevel level, PlaneType type, Vec3 position, TargetFlight flight)
    {
        BlockPos block = BlockPos.containing(position);
        if (!Level.isInSpawnableBounds(block) || !level.getWorldBorder().isWithinBounds(block))
            return false;
        Plane plane = new Plane(level, type, position.x, position.y, position.z, 0F, null, ItemStack.EMPTY);
        plane.becomeTarget(flight);
        plane.takeAttitude(flight.current());
        return level.noCollision(plane, plane.getBoundingBox()) && level.addFreshEntity(plane);
    }

    private void becomeTarget(@Nullable TargetFlight flight)
    {
        targetAircraft = true;
        targetFlight = flight;
        placedFresh = false;
        // Nobody built it, so shooting it down must not pay out its parts.
        suppressDrops = true;
    }

    private void takeAttitude(TargetFlight.Step step)
    {
        setOrientation(LegacyDriveableCoordinates.driveableYawFromRenderedForward(step.heading(), true), LegacyDriveableCoordinates.driveablePitchFromRenderedForward(step.pitch(), true), -step.bank());
    }

    /**
     * A practice target follows its figure, whatever its flight model could do, as long as it is fit to fly. Once it is not,
     * it is left to its own flight physics, which bring it down like any other aircraft without a pilot.
     *
     * @return whether the figure moved the aircraft this tick
     */
    private boolean flyTargetFigure(PlaneType type)
    {
        if (!targetAircraft || !(level() instanceof ServerLevel server))
            return false;
        if (hasRider())
        {
            // Whoever climbs in has an ordinary aircraft from here on.
            targetFlight = null;
            targetAircraft = false;
            suppressDrops = false;
            return false;
        }
        if (targetFlight == null || !isFitToFly(type))
        {
            targetFlight = null;
            return false;
        }
        TargetFlight.Step step = targetFlight.advance();
        if (targetFlight.leadsAway() && !server.isPositionEntityTicking(BlockPos.containing(position().add(step.motion()))))
        {
            // It would hang in the air at the edge of the simulated world, with nobody near to shoot it.
            discard();
            return true;
        }
        markUsed();
        advanceAnimations();
        setFuel(getFuelCapacity());
        setThrottle(1F);
        if (type.isHasGear())
            setGearDeployed(false);
        if (type.getMode() == EnumPlaneMode.VTOL)
            setDriveableMode(VTOL_FORWARD_FLIGHT);
        takeAttitude(step);
        moveWithCollisions(step.motion());
        handleGroundImpact(type, step.motion());
        if (horizontalCollision || verticalCollision)
            targetFlight = null;
        return true;
    }

    private boolean isFitToFly(PlaneType type)
    {
        return !isEngineDisabled() && !isEngineShotOut() && !isInWater() && hasWorkingPropeller(type) && !uncontrollableCrash(type).falling() && VITAL_PARTS.stream().noneMatch(this::isPartDestroyed);
    }

    /** A remote drone's pilot is the one who has to be seated in it for it to be flown from afar. */
    private boolean isPilotSeatFree()
    {
        Seat driver = getDriverSeat();
        return driver != null && driver.getRiddenByEntity() == null;
    }

    /**
     * Right-clicking this remote drone with a controller links the controller to it, and makes its user the only one who can fly it.
     */
    public InteractionResult interactWithController(@NotNull Player player, @NotNull ItemStack controller)
    {
        if (level().isClientSide)
            return InteractionResult.SUCCESS;
        RemoteDroneLink.Outcome outcome = linkController(player, controller);
        if (outcome == RemoteDroneLink.Outcome.LINKED)
            player.displayClientMessage(Component.translatable(outcome.translationKey(), ModUtils.getDisplayName(getPlaneType())), true);
        else
            player.displayClientMessage(Component.translatable(outcome.translationKey()), true);
        return InteractionResult.CONSUME;
    }

    private RemoteDroneLink.Outcome linkController(@NotNull Player player, @NotNull ItemStack controller)
    {
        if (!isRemoteDrone() || !isAlive() || isWreck())
            return RemoteDroneLink.Outcome.LOST;
        if (!canPlayerUse(player, DriveableUse.DRIVE))
            return RemoteDroneLink.Outcome.NOT_OWNER;
        UUID pilot = getRemotePilotId();
        if (pilot != null && !pilot.equals(player.getUUID()))
            return RemoteDroneLink.Outcome.OCCUPIED;
        remoteOwner = player.getUUID();
        RemoteDroneLink.link(controller, this);
        return RemoteDroneLink.Outcome.LINKED;
    }

    /** Starts flying this remote drone from the linked controller in the player's main hand. Server side. */
    public RemoteDroneLink.Outcome startRemoteFlight(@NotNull ServerPlayer player, @NotNull ItemStack controller)
    {
        if (!RemoteDroneLink.isLinkedTo(controller, this))
            return RemoteDroneLink.Outcome.NOT_LINKED;
        if (!isRemoteDrone() || !isAlive() || isWreck())
            return RemoteDroneLink.Outcome.LOST;
        if (remoteOwner != null && !remoteOwner.equals(player.getUUID()) || !canPlayerUseWithoutBinding(player, DriveableUse.DRIVE))
            return RemoteDroneLink.Outcome.NOT_OWNER;
        UUID pilot = getRemotePilotId();
        if (pilot != null && !pilot.equals(player.getUUID()) || !isPilotSeatFree() || player.isPassenger())
            return RemoteDroneLink.Outcome.OCCUPIED;
        if (player.level() != level())
            return RemoteDroneLink.Outcome.NO_SIGNAL;
        if (pilot == null)
        {
            entityData.set(DATA_REMOTE_PILOT, Optional.of(player.getUUID()));
            EntityTrackingPins.pin(player, this);
            // The pilot's view moves to the drone, wherever it is: chunks and entities are sent from around it from now on.
            RemoteDroneViews.begin(player, this);
            player.serverLevel().getChunkSource().move(player);
        }
        RemoteDroneLink.refreshEntityId(controller, this);
        return RemoteDroneLink.Outcome.STARTED;
    }

    /**
     * Server side, every tick: keeps the remote flight going while its pilot can still fly, the ground ahead of it loaded, the pilot's
     * view on the drone and their own body loaded and ticking where they stand.
     */
    private void tickRemoteFlight()
    {
        UUID pilotId = getRemotePilotId();
        if (pilotId == null || !(level() instanceof ServerLevel serverLevel))
            return;
        ServerPlayer pilot = serverLevel.getServer().getPlayerList().getPlayer(pilotId);
        RemoteDroneLink.Outcome loss = remoteFlightLoss(pilot, serverLevel);
        if (loss != null)
        {
            endRemoteFlight(pilot, loss);
            return;
        }
        RemoteDroneLink.refreshEntityId(pilot.getMainHandItem(), this);
        ProjectileChunkLoader.loadAhead(serverLevel, this, getDeltaMovement());
        ProjectileChunkLoader.loadAhead(serverLevel, pilot, Vec3.ZERO);
        // The pilot stands still, so nothing else moves their view along with the drone.
        serverLevel.getChunkSource().move(pilot);
    }

    /** @return why the remote flight cannot go on, or null while it can */
    @Nullable
    private RemoteDroneLink.Outcome remoteFlightLoss(@Nullable ServerPlayer pilot, @NotNull ServerLevel serverLevel)
    {
        if (pilot == null || !pilot.isAlive() || pilot.isSpectator() || pilot.level() != serverLevel || pilot.isPassenger() || !RemoteDroneLink.isLinkedTo(pilot.getMainHandItem(), this))
            return RemoteDroneLink.Outcome.ENDED;
        return !isRemoteDrone() || !isAlive() || isWreck() || !isPilotSeatFree() ? RemoteDroneLink.Outcome.LOST : null;
    }

    /** Ends the remote flight, lets go of its controls and tells the pilot why. Server side. */
    public void endRemoteFlight(@Nullable ServerPlayer pilot, @NotNull RemoteDroneLink.Outcome reason)
    {
        endRemoteFlight(pilot, reason, true);
    }

    /** @param updatePairing whether the pilot's tracking of the drone is settled at once; not for a drone being removed */
    private void endRemoteFlight(@Nullable ServerPlayer pilot, @NotNull RemoteDroneLink.Outcome reason, boolean updatePairing)
    {
        UUID pilotId = getRemotePilotId();
        if (pilotId == null)
            return;
        entityData.set(DATA_REMOTE_PILOT, Optional.empty());
        RemoteDroneViews.end(pilotId, this);
        previousInputMask = getInputMask();
        setInputMask(0);
        setFlightControls(0F, 0F, isMouseControlEnabled());
        if (pilot == null)
            return;
        if (EntityTrackingPins.isPinned(this, pilot))
        {
            if (!updatePairing)
                EntityTrackingPins.unpin(pilot.getUUID());
            else
                EntityTrackingPins.pin(pilot, null);
        }
        pilot.displayClientMessage(Component.translatable(reason.translationKey()), true);
        // The view goes back to the pilot's body; later, as the drone may be on its way out of a chunk being unloaded.
        MinecraftServer server = pilot.server;
        server.tell(new TickTask(server.getTickCount(), () ->
        {
            if (!pilot.isRemoved())
                pilot.serverLevel().getChunkSource().move(pilot);
        }));
        if (reason.cutsFeed())
        {
            PlaneType type = getPlaneType();
            PacketHandler.sendTo(new PacketRemoteDroneFeedLost(type == null ? "" : type.getRemoteDroneStaticSound()), pilot);
        }
    }

    /** A remote pilot may work the aircraft's switches, and leaves it with the exit key; anything that needs someone at it is ignored. */
    @Override
    protected void handleRisingInputs(@NotNull Seat seat, @NotNull Player player, int rising)
    {
        if (seat.getRiddenByEntity() == player || !isRemotelyPilotedBy(player))
        {
            super.handleRisingInputs(seat, player, rising);
            if (seat.isDriverSeat() && DriveableInput.isDown(rising, DriveableInput.HOVER))
                tellHover(player, pressHoverKey());
            if (DriveableInput.isDown(rising, DriveableInput.FORWARD) && isHovering() && !canFlyOn())
                tellHover(player, "no_climb");
            return;
        }
        if (DriveableInput.isDown(rising, DriveableInput.EXIT))
        {
            endRemoteFlight(player instanceof ServerPlayer serverPlayer ? serverPlayer : null, RemoteDroneLink.Outcome.ENDED);
            return;
        }
        super.handleRisingInputs(seat, player, rising & RemoteDroneLink.PERMITTED_ACTIONS);
    }

    /** Remote drones leave the blocks they fly into standing unless their type says otherwise. */
    @Override
    protected void breakCollisionBlock(@NotNull BlockPos pos, double collisionSpeed)
    {
        PlaneType type = getPlaneType();
        if (type != null && type.isRemoteDrone() && !type.isRemoteDroneBreakBlocks())
            return;
        super.breakCollisionBlock(pos, collisionSpeed);
    }

    // Labjac kamikaze warheads

    /** The strike that sets a kamikaze warhead off: how far along this tick's motion, and the driveable part or living thing struck. */
    private record KamikazeStrike(double fraction, @Nullable DriveableHit part, @Nullable LivingEntity living)
    {}

    @Override
    protected void moveWithCollisions(Vec3 velocity)
    {
        kamikazeSweepStart = getBoundingBox().getCenter();
        kamikazeSweepFromGround = onGround();
        super.moveWithCollisions(velocity);
    }

    /** A kamikaze warhead's impact fuse goes first: once it has gone off, the airframe is gone and strikes nothing. */
    @Override
    protected void sweepCollisionPointImpacts(@NotNull Vec3 impactVelocity)
    {
        if (tickKamikazeFuse(impactVelocity))
            return;
        super.sweepCollisionPointImpacts(impactVelocity);
    }

    /**
     * The fork's swept impact fuse, on the motion asked for this tick, since a block or hull that stopped the airframe short still lies
     * across it.
     *
     * @return whether the warhead went off
     */
    private boolean tickKamikazeFuse(Vec3 requested)
    {
        PlaneType type = getPlaneType();
        KamikazeWarhead warhead = type == null ? null : type.getKamikaze();
        Vec3 start = kamikazeSweepStart;
        if (level().isClientSide || warhead == null || kamikazeDetonated || start == null || !warhead.isArmed(tickCount))
            return false;
        Vec3 moved = getBoundingBox().getCenter().subtract(start);
        Vec3 travel = requested.lengthSqr() >= moved.lengthSqr() ? requested : moved;
        // Resting on the ground, only driving along it counts: the pull of gravity into the ground is no strike.
        double speed = kamikazeSweepFromGround ? travel.horizontalDistance() : travel.length();
        if (speed < warhead.impactSpeed() || travel.lengthSqr() < 1.0E-8D)
            return false;
        KamikazeStrike strike = findKamikazeStrike(warhead.fuse(), start, travel);
        if (strike == null)
            return false;
        if (strike.part() != null)
            strikePart(warhead.direct(), strike.part());
        Vec3 impact = start.add(travel.scale(strike.fraction()));
        detonateKamikaze(warhead, impact, strike.living());
        return true;
    }

    /** @return the first thing the fuse goes off on along {@code travel} from {@code start}, or null */
    @Nullable
    private KamikazeStrike findKamikazeStrike(KamikazeWarhead.Fuse fuse, Vec3 start, Vec3 travel)
    {
        Vec3 end = start.add(travel);
        double length = travel.length();
        KamikazeStrike first = null;
        if (fuse.onBlock())
        {
            HitResult block = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (block.getType() == HitResult.Type.BLOCK)
                first = new KamikazeStrike(start.distanceTo(block.getLocation()) / length, null, null);
        }
        AABB swept = new AABB(start, end);
        if (fuse.onDriveable())
        {
            for (Driveable target : DriveableSearch.reaching(level(), this, swept))
                first = earlier(first, driveableStrike(target, start, travel, end, length));
        }
        if (fuse.onEntity())
        {
            for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, swept.inflate(0.75D), candidate -> candidate.isAlive() && candidate.getRootVehicle() != this))
            {
                double fraction = sweptFraction(target.getBoundingBox().inflate(0.35D), start, end, length);
                if (fraction <= 1D)
                    first = earlier(first, new KamikazeStrike(fraction, null, target));
            }
        }
        return first;
    }

    /** A driveable is struck on its part boxes, or, when the step slips past them, anywhere in its hull's box, as the fork's fallback does. */
    @Nullable
    private static KamikazeStrike driveableStrike(Driveable target, Vec3 start, Vec3 travel, Vec3 end, double length)
    {
        for (BulletHit hit : target.attackFromBullet(start, travel))
        {
            if (hit instanceof DriveableHit part && part.getIntersectTime() >= 0F && part.getIntersectTime() <= 1F)
                return new KamikazeStrike(part.getIntersectTime(), part, null);
        }
        double fraction = sweptFraction(target.getBoundingBox().inflate(0.35D), start, end, length);
        return fraction <= 1D ? new KamikazeStrike(fraction, null, null) : null;
    }

    /** @return how far along the step from {@code start} to {@code end} it enters the box, 0 when it starts inside, or infinity */
    private static double sweptFraction(AABB box, Vec3 start, Vec3 end, double length)
    {
        if (box.contains(start))
            return 0D;
        return box.clip(start, end).map(hit -> start.distanceTo(hit) / length).orElse(Double.POSITIVE_INFINITY);
    }

    @Nullable
    private static KamikazeStrike earlier(@Nullable KamikazeStrike first, @Nullable KamikazeStrike other)
    {
        return other != null && (first == null || other.fraction() < first.fraction()) ? other : first;
    }

    /** The strike's own damage to the part hit, which the part's armour may stop, as the fork's kamikaze armour rule has it. */
    private void strikePart(KamikazeWarhead.DirectHit direct, DriveableHit hit)
    {
        Driveable target = hit.getDriveable();
        float damage = target instanceof Plane ? direct.damageVsPlanes() : direct.damageVsVehicles();
        if (damage <= 0F || target.getConfigType() == null)
            return;
        float armor = target.getResolvedArmor()
            .resolveHit(hit.getPart(), hit.getFacing(), hit.getLocalProjectileDirection(), ModCommonConfig.maxArmorImpactAngleDeg(), direct.heat()).effectiveArmorMm();
        damage = direct.throughArmor(damage, armor);
        if (damage > 0F)
            target.damagePartAfterMelee(hit.getPart(), damage, ramSource());
    }

    /** Sets the warhead off where it is, for the pilot's trigger: the blast and nothing struck directly. */
    private boolean triggerKamikaze()
    {
        PlaneType type = getPlaneType();
        KamikazeWarhead warhead = type == null ? null : type.getKamikaze();
        boolean pulled = DriveableInput.isDown(getInputMask(), DriveableInput.PRIMARY_FIRE) && !DriveableInput.isDown(previousInputMask, DriveableInput.PRIMARY_FIRE);
        if (warhead == null || !warhead.manualDetonation() || kamikazeDetonated || !warhead.isArmed(tickCount) || !pulled || getOperator() == null)
            return false;
        detonateKamikaze(warhead, getBoundingBox().getCenter(), null);
        return true;
    }

    /** The blast first, then the strike on a living thing hit, which the blast must not shield; the airframe is gone afterwards. */
    private void detonateKamikaze(KamikazeWarhead warhead, Vec3 at, @Nullable LivingEntity struck)
    {
        if (kamikazeDetonated)
            return;
        kamikazeDetonated = true;
        setPos(at.x, at.y - getBbHeight() * 0.5D, at.z);
        boolean breaksBlocks = warhead.blast().breaksBlocks() && FlansMod.teamsManager.isExplosionsBreakBlocks() && ModCommonConfig.get().explosionsBreakBlocks();
        createExplosion(warhead.blast(), at, getOperator(), breaksBlocks);
        if (struck != null && struck.isAlive() && warhead.direct().damageVsLiving() > 0F)
        {
            struck.invulnerableTime = 0;
            struck.hurt(ramSource(), warhead.direct().damageVsLiving());
        }
        discard();
    }

    /** The trigger of a kamikaze warhead set to go off by hand sets it off instead of firing, once it is armed. */
    @Override
    protected void tickWeapons()
    {
        if (!level().isClientSide && triggerKamikaze())
            return;
        super.tickWeapons();
    }

    @Override
    public void tick()
    {
        Vec3 before = position();
        // Something else moves it then, and it does nothing of its own.
        if (companion != null && (isCarried() || isHeld()))
            companion.suspend();
        super.tick();
        // Here rather than in tickDriveable, which a destroyed aircraft no longer runs.
        if (level().isClientSide)
        {
            advanceWalk(position().subtract(before));
            tickFlybySound();
            return;
        }
        tickRemoteFlight();
        PlaneType type = getPlaneType();
        if (type != null && canHover())
            manoeuvreSounds.tick(this, type);
        if (autopilot != null && (!isAlive() || isWreck()))
            endAutopilot(AutopilotEnd.CANNOT_FLY);
        PlaneCompanion loyal = getCompanion();
        if (loyal != null && !isRemoved())
            loyal.note();
    }

    /** Lets whoever it passes closely at speed hear it, which each client decides for itself. */
    private void tickFlybySound()
    {
        PlaneType type = getPlaneType();
        if (type == null || StringUtils.isBlank(type.getFlybySound()))
            return;
        if (isAlive() && !isWreck() && !isHeld() && isEngineHeard())
            ClientHooks.SOUND.tickFlyby(this, flybyWatch, PacketManoeuvreSound.CHANNEL, type.getFlybySound(), type.getFlybySoundRange(), VehiclePhysicsUnits.kmhToBlocksPerTick(type.getFlybySoundMinSpeed()));
        else
            flybyWatch.reset();
    }

    @Override
    public void remove(@NotNull RemovalReason reason)
    {
        if (level() instanceof ServerLevel serverLevel && getRemotePilotId() != null)
            endRemoteFlight(serverLevel.getServer().getPlayerList().getPlayer(getRemotePilotId()), RemoteDroneLink.Outcome.LOST, false);
        // An aircraft on its way to another dimension keeps its landing place, under the id it keeps as well.
        if (autopilot != null && reason != RemovalReason.CHANGED_DIMENSION)
            LandingPlaces.release(getUUID());
        autopilot = null;
        if (companion != null && reason.shouldDestroy() && level() instanceof ServerLevel serverLevel)
            CompanionSavedData.get(serverLevel.getServer()).forget(getUUID());
        super.remove(reason);
    }

    /** @return whether the helicopter's hover hold is engaged */
    public boolean isHoverHoldEngaged()
    {
        return Float.isFinite(entityData.get(DATA_HOVER_ALTITUDE));
    }

    /** @return whether the mode key switches this aircraft's hover hold: a helicopter with no wings to fold */
    public boolean hasHoverHold()
    {
        PlaneType type = getPlaneType();
        return type != null && type.getMode() == EnumPlaneMode.HELI && !type.isHasWing() && !type.isValkyrie();
    }

    /** @return whether this aircraft stops in the air and hovers there on its pilot's key */
    public boolean canHover()
    {
        PlaneType type = getPlaneType();
        return type != null && type.canHover() && !targetAircraft && !hasHoverHold();
    }

    /** @return what this aircraft does about hovering; on the pilot's own client ahead of the server */
    public HoverFlight.State getHoverState()
    {
        return predictedHover != null ? predictedHover : HoverFlight.State.byId(entityData.get(DATA_HOVER));
    }

    /** @return whether the aircraft stands in the air by itself, or is braking until it does, whatever its engine and its pilot do */
    public boolean isHovering()
    {
        return getHoverState().isHovering();
    }

    /** What holds an aircraft in the air is heard, also while nobody is aboard. */
    @Override
    public boolean isEngineHeard()
    {
        return super.isEngineHeard() || isHovering() && !isWreck();
    }

    /** Left in the air, it goes on hovering. */
    @Override
    protected boolean runsOnWithoutDriver()
    {
        return isHovering() || canHover() && !isSupportedByGround();
    }

    /** @return whether the aircraft stands on the ground, ready to rise from it */
    public boolean hasLanded()
    {
        return getHoverState() == HoverFlight.State.LANDED;
    }

    /** @return whether the aircraft walks on its legs, or stands on them ready to */
    public boolean isWalking()
    {
        return getHoverState() == HoverFlight.State.WALKING;
    }

    private void setHoverState(HoverFlight.State state)
    {
        if (!level().isClientSide)
        {
            entityData.set(DATA_HOVER, state.ordinal());
            return;
        }
        predictedHover = state;
        predictedHoverTicks = 0;
    }

    /** Lets this aircraft brake and stay in the air where it stops, with or without anybody aboard. Without an effect where it cannot. */
    public void startHover()
    {
        PlaneType type = getPlaneType();
        if (type == null || !canHover() || hoverRefusal() != null)
            return;
        if (isSupportedByGround())
            settle(type);
        else
            beginHover();
    }

    void beginHover()
    {
        setHoverState(HoverFlight.State.LEVELLING);
        hoverLeverManned = isPlayerAtLever();
        hoverLeverStopped = true;
        setThrottle(hoverLeverManned ? HoverFlight.HOLD_THROTTLE : 0F);
        setFlightControls(0F, 0F, isMouseControlEnabled());
        if (!level().isClientSide && isAfterburnerArmed())
            setAfterburnerArmed(false);
    }

    /** @return whether a player at the controls moves the throttle, and not the autopilot or somebody who knows nothing of hovering */
    private boolean isPlayerAtLever()
    {
        return !isAutopilotActive() && getControllingEntity() instanceof Player;
    }

    /** @return the share of the full climb the pilot's throttle asks for, negative to sink */
    public double hoverLever()
    {
        return hoverLeverManned && isPlayerAtLever() ? HoverFlight.lever(getThrottle()) : 0D;
    }

    /** @return whether the pilot's throttle lifts the aircraft */
    private boolean isClimbingInHover()
    {
        return isHovering() && isEngineActive() && hoverLever() > 0D;
    }

    /** @return whether an engine and fuel could carry the aircraft away from its hover */
    private boolean canFlyOn()
    {
        return isEngineActive() || !isEngineShotOut() && !isEngineDisabled() && hasFuelForEngine();
    }

    /** @return whether nothing but its engine and its controls decides on where the aircraft goes */
    boolean isFlyable(PlaneType type)
    {
        return isUnbound(type) && !isWet();
    }

    private boolean isUnbound(PlaneType type)
    {
        return !isPassenger() && !getFlag(FLAG_TIED_DOWN) && getCatapultTicks() == 0 && !uncontrollableCrash(type).falling();
    }

    private boolean isWet()
    {
        return isInWater() || isFloatingOnWater() || isUnderWater();
    }

    /** @return the message that says why the aircraft cannot hover now, or null when it can */
    @Nullable
    private String hoverRefusal()
    {
        PlaneType type = getPlaneType();
        if (type == null || !isUnbound(type) || lacksAir(type))
            return "refused";
        return isWet() ? "take_off" : null;
    }

    /** Begins to rise from the ground to the height of {@link HoverFlight#LIFT_OFF_HEIGHT}. */
    void beginLiftOff()
    {
        beginHover();
        liftOffFrom = getY();
        liftOffTicks = 0;
        engineRequested = true;
        setHoverState(HoverFlight.State.LIFTING_OFF);
    }

    /** Does what the hover key asks for, alike on the server and on the pilot's own screen. Returns the message for it, or null. */
    @Nullable
    private String pressHoverKey()
    {
        if (!canHover())
            return null;
        HoverFlight.State state = getHoverState();
        if (state == HoverFlight.State.LANDED && getPlaneType().getWalkSpeedKmh() > 0F)
        {
            setHoverState(HoverFlight.State.WALKING);
            setThrottle(0F);
            engineRequested = true;
            return "walk";
        }
        if (state == HoverFlight.State.WALKING)
        {
            setHoverState(HoverFlight.State.LANDED);
            return "landed";
        }
        if (state == HoverFlight.State.LANDED)
        {
            // Opening the throttle rolls it to its take-off from now on.
            setHoverState(HoverFlight.State.FLYING);
            setThrottle(0F);
            taxiing = true;
            engineRequested = true;
            return "roll";
        }
        String refusal = state == HoverFlight.State.FLYING ? hoverRefusal() : null;
        if (refusal != null)
            return refusal;
        HoverFlight.State next = HoverFlight.afterKey(state, canFlyOn());
        if (next == HoverFlight.State.STARTING)
        {
            setHoverState(next);
            engineRequested = true;
            return "fly";
        }
        if (state.isHovering())
            return "no_engine";
        if (isSupportedByGround())
        {
            setHoverState(HoverFlight.State.LANDED);
            setThrottle(0F);
            return "landed";
        }
        beginHover();
        return "on";
    }

    private static void tellHover(@NotNull Player player, @Nullable String message)
    {
        if (message != null)
            player.displayClientMessage(Component.translatable("message.flansmodultimate.driveable.hover." + message), true);
    }

    @Override
    protected void predictRisingInputs(int rising)
    {
        super.predictRisingInputs(rising);
        if (DriveableInput.isDown(rising, DriveableInput.HOVER))
            pressHoverKey();
    }

    /** Follows the server's hover state again once it had time to hear of the keys behind the predicted one. */
    private void agePredictedHover()
    {
        if (predictedHover != null && ++predictedHoverTicks > HOVER_PREDICTION_TICKS)
            predictedHover = null;
    }

    /** Ends the hover where something else holds the aircraft: the ground, the water, a deck or a crash. */
    private void endHover()
    {
        if (getHoverState() != HoverFlight.State.FLYING)
            setHoverState(HoverFlight.State.FLYING);
    }

    /** Follows what the ground does to an aircraft: one that has come to a rest is ready to hover. */
    private void touchGround(PlaneType type)
    {
        HoverFlight.State state = getHoverState();
        if (state == HoverFlight.State.LIFTING_OFF || state == HoverFlight.State.LANDED || state == HoverFlight.State.WALKING || isClimbingInHover())
            return;
        if (state.isHovering())
        {
            settle(type);
            return;
        }
        endHover();
        // Only the server knows whether the pilot is about to roll.
        if (level().isClientSide || !canHover())
            return;
        if (getThrottle() > PARKED_THROTTLE || getControllingEntity() == null)
            taxiing = false;
        if (!taxiing && HoverFlight.hasSettled(getThrottle(), getDeltaMovement().horizontalDistance()))
            settle(type);
    }

    /** Has the aircraft stand on the ground ready to hover, unless something else than a player or nobody has it. */
    private void settle(PlaneType type)
    {
        if (mayStandReady(type))
            setHoverState(HoverFlight.State.LANDED);
        else
            endHover();
    }

    private boolean mayStandReady(PlaneType type)
    {
        return isUnbound(type) && !isAutopilotActive() && (getControllingEntity() == null || getControllingEntity() instanceof Player);
    }

    /** One tick on the ground, or falling to it, in which the throttle does nothing until it lifts the aircraft. */
    private Vec3 landedVelocity(PlaneType type)
    {
        groundlessTicks = isSupportedByGround() ? 0 : groundlessTicks + 1;
        if (isPlayerAtLever() && (isEngineActive() && HoverFlight.lever(getThrottle()) > 0D || groundlessTicks > GROUNDLESS_TICKS))
            return catchInHover(type);
        standStill();
        Vec3 velocity = getDeltaMovement();
        Vec3 braked = HoverFlight.brake(velocity);
        return new Vec3(braked.x, velocity.y - groundWeight(type), braked.z);
    }

    /** Takes an aircraft off the ground, or that the ground was taken from, into its hover. */
    private Vec3 catchInHover(PlaneType type)
    {
        groundlessTicks = 0;
        hoverLeverManned = true;
        hoverLeverStopped = false;
        setHoverState(HoverFlight.State.LEVELLING);
        return hoverVelocity(type);
    }

    private void standStill()
    {
        gLoad = 1F;
        overspeed = false;
        angularYaw = 0F;
        angularPitch = 0F;
        angularRoll = 0F;
    }

    private double groundWeight(PlaneType type)
    {
        double gravity = usesDerivedAircraftPhysics(type) ? VehiclePhysicsConstants.DERIVED_FLIGHT_GRAVITY_BLOCKS_PER_TICK2 : LegacyPlanePhysics.GRAVITY;
        return weight(ModPhysics.gravity(gravity, level()));
    }

    /** One tick on its legs: the throttle keys walk the aircraft, the turn keys turn it, on the spot as well. */
    private Vec3 walkingVelocity(PlaneType type)
    {
        boolean supported = isSupportedByGround();
        groundlessTicks = supported ? 0 : groundlessTicks + 1;
        if (groundlessTicks > WALK_GROUNDLESS_TICKS && isPlayerAtLever())
        {
            setThrottle(HoverFlight.HOLD_THROTTLE);
            return catchInHover(type);
        }
        standStill();
        Vec3 velocity = getDeltaMovement();
        // Between two ledges it only falls.
        if (!supported)
            return velocity.subtract(0D, groundWeight(type), 0D);
        boolean controlled = hasFlightController() && isEngineActive();
        setOrientation(getYaw() + DriveableControlPhysics.realSteeringYawDelta(walkingTurnRate(type), flapYaw, true, controlled, 0D, 1D), getPitch(), getRoll());
        int direction = controlled ? ThrottleLeverRamp.direction(getInputMask(), DriveableInput.FORWARD, DriveableInput.BACKWARD) : 0;
        double top = VehiclePhysicsUnits.kmhToBlocksPerTick(type.getWalkSpeedKmh());
        return AircraftWalk.velocity(velocity, walkHeading(), direction, top).subtract(0D, groundWeight(type), 0D);
    }

    private static float walkingTurnRate(PlaneType type)
    {
        return type.getRealTurnRateDegPerSec() > 0F ? type.getRealTurnRateDegPerSec() : AircraftWalk.DEFAULT_TURN_RATE;
    }

    /** @return where the aircraft looks along the ground */
    private Vec3 walkHeading()
    {
        return flightForwardVector().multiply(1D, 0D, 1D).normalize();
    }

    /** Takes the legs as far as the hull went over them, for whoever sees it. */
    private void advanceWalk(Vec3 moved)
    {
        PlaneType type = getPlaneType();
        if (type == null || type.getWalkSpeedKmh() <= 0F)
            return;
        prevLeftWalk = leftWalk;
        prevRightWalk = rightWalk;
        prevWalkPose = walkPose;
        prevWalkLift = walkLift;
        Vec3 side = modelLocalDirectionToWorld(configuredModelLocal(new Vec3(0D, 0D, 1D)));
        Vec3 sideBefore = walkSide == null ? side : walkSide;
        walkSide = side;
        boolean walking = isWalking();
        double left = walking ? AircraftWalk.step(moved, walkHeading(), sideBefore, side, type.getWalkTrack()) : 0D;
        double right = walking ? AircraftWalk.step(moved, walkHeading(), sideBefore, side, -type.getWalkTrack()) : 0D;
        leftWalk += left;
        rightWalk += right;
        walkPose = approach(walkPose, walking ? 1F : 0F, WALK_POSE_STEP);
        walkLift = approach(walkLift, AircraftWalk.lift(left, right), WALK_LIFT_STEP);
    }

    @Override
    public double getLeftWalk(float partialTick)
    {
        return Mth.lerp(partialTick, prevLeftWalk, leftWalk);
    }

    @Override
    public double getRightWalk(float partialTick)
    {
        return Mth.lerp(partialTick, prevRightWalk, rightWalk);
    }

    @Override
    public float getWalkPose(float partialTick)
    {
        return Mth.lerp(partialTick, prevWalkPose, walkPose);
    }

    @Override
    public float getWalkLift(float partialTick)
    {
        return Mth.lerp(partialTick, prevWalkLift, walkLift);
    }

    // Forge's getStepHeight() reads this, and vanilla and other mods still call it directly.
    @Override
    @SuppressWarnings("deprecation")
    public float maxUpStep()
    {
        PlaneType type = getPlaneType();
        return type == null || !isWalking() ? super.maxUpStep() : Mth.clamp(type.getWheelStepHeight(), 0F, 2.5F);
    }

    @Override
    protected boolean stepsOnWheelContact()
    {
        return isWalking();
    }

    /** Ends the readiness of an aircraft on the ground that may not have it any more. One that is left stands still, and walks no further. */
    private void standReady()
    {
        PlaneType type = getPlaneType();
        if (type == null || !mayStandReady(type))
        {
            endHover();
            return;
        }
        if (getControllingEntity() != null)
            return;
        setThrottle(0F);
        if (isWalking() && (companion == null || !companion.isAfoot()))
            setHoverState(HoverFlight.State.LANDED);
    }

    /**
     * Hands the throttle over between those who fly a hovering aircraft: a player's begins in its middle, everybody else's stays closed.
     * An aircraft whose throttle is closed or whose pilot leaves before it flies hovers again.
     */
    private void updateHoverThrottle(float before)
    {
        HoverFlight.State state = getHoverState();
        if (state == HoverFlight.State.FLYING)
        {
            if (!level().isClientSide && canHover())
                hoverWithoutPilot();
            return;
        }
        flownByPilot = false;
        if (state == HoverFlight.State.LANDED || state == HoverFlight.State.WALKING)
        {
            standReady();
            return;
        }
        if (state == HoverFlight.State.STARTING && (HoverFlight.afterThrottle(state, before, getThrottle()) != state || isPilotSeatFree() && !isAutopilotActive()))
        {
            beginHover();
            return;
        }
        if (!state.isHovering())
            return;
        // Drivers that are not players know nothing of the key.
        if (!isAutopilotActive() && getControllingEntity() != null && !(getControllingEntity() instanceof Player) && canFlyOn())
            setHoverState(HoverFlight.State.STARTING);
        else
            handOverHoverLever();
    }

    /** An aircraft whose pilot leaves in flight brakes and hovers instead of falling, unless the autopilot flies it on. */
    private void hoverWithoutPilot()
    {
        Seat driver = getDriverSeat();
        if (driver == null)
            return;
        if (driver.getRiddenByEntity() != null)
            flownByPilot = true;
        else if (flownByPilot && !isAutopilotActive() && !isSupportedByGround())
        {
            flownByPilot = false;
            startHover();
        }
    }

    private void handOverHoverLever()
    {
        if (!isPlayerAtLever())
        {
            hoverLeverManned = false;
            setThrottle(0F);
        }
        else if (!hoverLeverManned)
        {
            hoverLeverManned = true;
            hoverLeverStopped = true;
            // It is closed while nobody has it. Any other setting is one the pilot already made.
            if (getThrottle() <= 0F)
                setThrottle(HoverFlight.HOLD_THROTTLE);
        }
    }

    /** Moves the throttle of a hovering aircraft, which stops in its middle until the keys are let go. */
    private float moveHoverLever(float before, float wanted, int direction)
    {
        if (direction == 0)
            hoverLeverStopped = false;
        if (hoverLeverStopped)
            return before;
        hoverLeverStopped = HoverFlight.passesHold(before, wanted);
        return hoverLeverStopped ? HoverFlight.HOLD_THROTTLE : Mth.clamp(wanted, 0F, 1F);
    }

    // Autopilot

    /** @return whether the autopilot flies this aircraft. Either side */
    public boolean isAutopilotActive()
    {
        return level().isClientSide ? entityData.get(DATA_AUTOPILOT).isPresent() : autopilot != null;
    }

    /** @return whether this aircraft has an autopilot, switched on or not */
    public boolean hasAutopilot()
    {
        PlaneType type = getPlaneType();
        return type != null && type.isHasAutopilot() && canHover();
    }

    /** @return what the autopilot shows its pilot, or null while it is off */
    @Nullable
    public Component getAutopilotText()
    {
        return entityData.get(DATA_AUTOPILOT).orElse(null);
    }

    void setAutopilotText(Component text)
    {
        entityData.set(DATA_AUTOPILOT, Optional.of(text));
    }

    /** @return where the autopilot flies to, or null while it is off. Server side */
    @Nullable
    public AutopilotGoal getAutopilotGoal()
    {
        return autopilot == null ? null : autopilot.getGoal();
    }

    /** @return whether the autopilot turned the nose to where its goal wants it, within an angle in degrees. Server side */
    public boolean isAutopilotAligned(double degrees)
    {
        return autopilot != null && autopilot.getPilot().isAligned(degrees);
    }

    /**
     * Has the autopilot fly to a goal, in place of any it had. Server side.
     *
     * @param note what those aboard are told instead of the usual message, or null
     * @param freeFuel whether the flight takes no fuel
     * @return why it cannot, or null once it flies
     */
    @Nullable
    public Component startAutopilot(AutopilotGoal goal, @Nullable Component note, boolean freeFuel)
    {
        PlaneType type = getPlaneType();
        Component refusal = PlaneAutopilot.refusal(this, freeFuel);
        if (type == null || refusal != null)
            return refusal;
        boolean flew = autopilot != null;
        if (flew)
            LandingPlaces.release(getUUID());
        autopilot = new PlaneAutopilot(this, type, goal);
        freeFlight = freeFuel;
        setFlightControls(0F, 0F, isMouseControlEnabled());
        Component message = note == null ? autopilot.startMessage() : note;
        setAutopilotText(message);
        PlaneAutopilot.tell(this, message);
        if (!flew)
            PlaneAutopilot.playTone(this, true);
        return null;
    }

    /** Does what the autopilot key asks for. Server side. */
    public void pressAutopilotKey(ServerPlayer player, boolean held)
    {
        if (!hasAutopilot())
            return;
        if (autopilot != null)
        {
            endAutopilot(AutopilotEnd.STOPPED);
            return;
        }
        AutopilotGoals.Choice choice = PlaneAutopilot.choose(this, player, held);
        Component refusal = choice.goal() == null ? choice.refusal() : startAutopilot(choice.goal(), choice.note(), player.isCreative());
        if (refusal != null)
            player.displayClientMessage(refusal, true);
    }

    /** Switches the autopilot off, if it is on. An aircraft that has not arrived hovers from now on. Server side. */
    public void endAutopilot(AutopilotEnd end)
    {
        PlaneAutopilot ended = autopilot;
        if (ended == null)
            return;
        autopilot = null;
        entityData.set(DATA_AUTOPILOT, Optional.empty());
        LandingPlaces.release(getUUID());
        setInputMask(getInputMask() & ~ControlTakeover.CONTROLS);
        setFlightControls(0F, 0F, isMouseControlEnabled());
        if (end != AutopilotEnd.ARRIVED && !(ended.getGoal() instanceof AutopilotGoal.Turn) && !isHovering())
            startHover();
        Component message = ended.endMessage(end);
        if (message != null)
            PlaneAutopilot.tell(this, message);
        PlaneAutopilot.playTone(this, false);
        PlaneAutopilot.ended(this, ended.getGoal(), end);
        if (companion != null)
            companion.flightEnded(end, message);
    }

    /** Leaves the hover for free flight, with the engine on its way. */
    void beginStart(PlaneType type)
    {
        engineRequested = true;
        if (type.getMode() == EnumPlaneMode.VTOL)
            setDriveableMode(VTOL_FORWARD_FLIGHT);
        setHoverState(HoverFlight.State.STARTING);
    }

    void stopEngine()
    {
        engineRequested = false;
        setFlag(FLAG_ENGINE, false);
        setThrottle(0F);
    }

    /** @return the exponent that makes a share of its thrust of the throttle */
    public double throttleResponse(PlaneType type)
    {
        return usesDerivedAircraftPhysics(type) ? ModCommonConfig.realisticAircraftThrottleResponse() : 1D;
    }

    @Override
    protected boolean isFuelFree()
    {
        // On autopilot it counts who gave the order, and not who sits at the controls.
        if (autopilot != null)
            return freeFlight;
        return super.isFuelFree() || getControllingEntity() == null && (freeFlight && isHovering() || companion != null && companion.isFuelFree());
    }

    /** @return the speed the aircraft reaches at full throttle where it is, in blocks per tick */
    double currentTopSpeed(PlaneType type)
    {
        double air = airTopSpeed(type);
        if (!environment().air())
            return SpaceFlight.topSpeed(type.getSpaceSpeedMglt(), environment().kmhPerMglt(), air);
        return ModCommonConfig.forceLegacyPlanePhysics() ? air : Math.min(air, VehiclePhysicsUnits.metresPerSecondToBlocksPerTick(ModCommonConfig.maxPlaneSpeedKmh() / 3.6D, 1D));
    }

    /** Plays a sound to those in the seats alone. */
    void playSoundAboard(String sound)
    {
        for (Seat seat : getSeats())
        {
            if (seat != null && seat.getRiddenByEntity() instanceof ServerPlayer player)
                PacketHandler.sendTo(new PacketPlaySound(player.position(), ABOARD_SOUND_RANGE, sound, false, false, null), player);
        }
    }

    /** Whoever moves the controls takes the aircraft over from its autopilot. */
    @Override
    protected void acceptControls(@NotNull Seat seat, @NotNull ServerPlayer player, int mask, float flightPitch, float flightRoll, boolean mouseControl)
    {
        if (autopilot == null)
        {
            super.acceptControls(seat, player, mask, flightPitch, flightRoll, mouseControl);
            return;
        }
        if (autopilot.isTakenOver(mask, flightPitch, flightRoll, mouseControl))
        {
            endAutopilot(AutopilotEnd.TAKEN_OVER);
            super.acceptControls(seat, player, PlaneAutopilot.withoutSwitches(mask), flightPitch, flightRoll, mouseControl);
            return;
        }
        super.acceptControls(seat, player, autopilot.merge(mask), 0F, 0F, mouseControl);
    }

    /** One tick of hovering: brakes, turns on the spot, climbs and sinks. */
    private Vec3 hoverVelocity(PlaneType type)
    {
        gLoad = 1F;
        overspeed = false;
        boolean controlled = hasFlightController();
        int input = controlled ? getInputMask() : 0;
        boolean turning = (input & TURNING_MASK) != 0
            || controlled && isMouseControlEnabled() && (Math.abs(getFlightPitchControl()) > HOVER_TURN_THRESHOLD || Math.abs(getFlightRollControl()) > HOVER_TURN_THRESHOLD);
        HoverFlight.State before = getHoverState();
        double climb = wantedClimb(input);
        boolean up = climb > 0D;
        boolean down = climb < 0D;
        HoverFlight.State state = controlled ? before : HoverFlight.afterLeaving(before);
        if (state == HoverFlight.State.LIFTING_OFF)
            state = HoverFlight.afterRising(state, getY() - liftOffFrom, down || ++liftOffTicks > LIFT_OFF_TICKS);
        if (turning)
            state = HoverFlight.afterTurning(state);
        if (state != before)
            setHoverState(state);
        up |= state == HoverFlight.State.LIFTING_OFF;
        if (!level().isClientSide)
            entityData.set(DATA_HOVER_CLEARANCE, measureHoverClearance().ordinal());
        HoverFlight.Clearance clearance = HoverFlight.Clearance.byId(entityData.get(DATA_HOVER_CLEARANCE));
        turnWhileHovering(type, state == HoverFlight.State.LEVELLING, HoverFlight.levels(state, down && !up, clearance));
        int lift = HoverFlight.lift(up, down, isEngineActive(), clearance, HoverFlight.isLevel(getPitch(), getRoll()));
        if (lift > 0)
            consumeFuel(DriveableControlPhysics.aircraftFuelLoad(HOVER_CLIMB_LEVER, configuredThrottlePower(type), getEngineSpeed()));
        double share = state == HoverFlight.State.LIFTING_OFF ? 1D : Math.abs(climb);
        return HoverFlight.climb(getDeltaMovement(), lift * share);
    }

    /** @return the share of the full climb that is asked for, negative to sink: by the keys of the autopilot, or by the throttle of a player */
    private double wantedClimb(int input)
    {
        if (!isAutopilotActive())
            return hoverLever();
        double up = DriveableInput.isDown(input, DriveableInput.FORWARD) ? 1D : 0D;
        return DriveableInput.isDown(input, DriveableInput.BACKWARD) ? up - 1D : up;
    }

    private HoverFlight.Clearance measureHoverClearance()
    {
        if (!isNearGround(HoverFlight.LANDING_CLEARANCE))
            return HoverFlight.Clearance.FAR;
        return isNearGround(HoverFlight.WAITING_CLEARANCE) ? HoverFlight.Clearance.WAITING : HoverFlight.Clearance.LANDING;
    }

    /**
     * Turns the aircraft at the rates its controls give a helicopter with full authority, which do not depend on its speed.
     *
     * @param still whether nobody has turned it since it began to hover
     * @param levelling whether it levels out, which leaves the pilot the heading only
     */
    private void turnWhileHovering(PlaneType type, boolean still, boolean levelling)
    {
        if (!levelling)
        {
            turnFreely(type, hoverRates(type), still);
            return;
        }
        float response = usesDerivedAircraftPhysics(type) ? 1F / type.getResolvedPhysics().rollInertiaFactor() : 1F;
        angularYaw = still ? 0F : LegacyPlanePhysics.approachMomentum(angularYaw, hoverRates(type).yaw(), response);
        angularPitch = 0F;
        angularRoll = 0F;
        RotatedAxes heading = new RotatedAxes(getYaw(), 0F, 0F);
        heading.rotateLocalYaw(angularYaw);
        setOrientation(heading.getYaw(), HoverFlight.level(getPitch(), type.getHullReach()), HoverFlight.level(getRoll(), type.getHullReach()));
        angularYaw *= (float) ModPhysics.dragRetention(0.95D, level());
    }

    /** @return the turn rates the controls give a helicopter with full authority */
    private LegacyPlanePhysics.ControlRates hoverRates(PlaneType type)
    {
        return LegacyPlanePhysics.controlRates(EnumPlaneMode.HELI, 0F, 0F, HOVER_CLIMB_LEVER, flapYaw, (flapPitchLeft + flapPitchRight) * 0.5F, (flapPitchRight - flapPitchLeft) * 0.5F,
            type.getTurnLeftModifier(), type.getTurnRightModifier(), type.getLookUpModifier(), type.getLookDownModifier(), type.getRollLeftModifier(), type.getRollRightModifier());
    }

    /** Turns the aircraft about its own axes as its inertia lets it. */
    private void turnFreely(PlaneType type, LegacyPlanePhysics.ControlRates rates, boolean still)
    {
        float response = usesDerivedAircraftPhysics(type) ? 1F / type.getResolvedPhysics().rollInertiaFactor() : 1F;
        angularYaw = still ? 0F : LegacyPlanePhysics.approachMomentum(angularYaw, rates.yaw(), response);
        angularPitch = LegacyPlanePhysics.approachMomentum(angularPitch, rates.pitch(), response);
        angularRoll = LegacyPlanePhysics.approachMomentum(angularRoll, rates.roll(), response);
        axes.rotateLocalYaw(angularYaw);
        axes.rotateLocalPitch(angularPitch);
        axes.rotateLocalRoll(-angularRoll);
        setOrientation(axes.getYaw(), axes.getPitch(), axes.getRoll());
        float kept = (float) ModPhysics.dragRetention(0.95D, level());
        angularYaw *= kept;
        angularPitch *= kept;
        angularRoll *= kept;
    }

    /** Moves an aircraft that flies on from its hover without its weight, until it carries itself. */
    private Vec3 startingVelocity(PlaneType type, Vec3 velocity)
    {
        boolean winged = getPlaneMode() == EnumPlaneMode.PLANE;
        Vec3 nose = flightForwardVector();
        if (HoverFlight.carriesItself(winged, getThrottle(), nose, getDeltaMovement(), velocity, requiredTakeoffSpeed(type)))
        {
            endHover();
            return velocity;
        }
        Vec3 held = HoverFlight.starting(winged, getThrottle(), nose, getDeltaMovement(), velocity, flightWeight);
        flightWeight = 0D;
        return held;
    }

    /** Engages the hover hold at the current height, or releases it. */
    private void toggleHoverHold(@NotNull Player player)
    {
        boolean engage = !isHoverHoldEngaged();
        entityData.set(DATA_HOVER_ALTITUDE, engage ? (float) getY() : Float.NaN);
        player.displayClientMessage(Component.translatable(engage ? "message.flansmodultimate.driveable.hover_hold.on" : "message.flansmodultimate.driveable.hover_hold.off"), true);
    }

    @Nullable
    public PlaneType getPlaneType()
    {
        return getConfigType() instanceof PlaneType type ? type : null;
    }

    /** Where one walks into it, in the world. Its hull and seats are not enlarged by {@code ModelScale}, and neither is the ramp. */
    @Nullable
    public AccessRamp getAccessRamp()
    {
        PlaneType type = getPlaneType();
        AccessPoint point = type == null ? null : type.getAccessPoint();
        return point == null ? null : new AccessRamp(definitionToWorld(point.foot()), definitionToWorld(point.top()));
    }

    private Vec3 definitionToWorld(Vec3 point)
    {
        return modelLocalToWorld(LegacyDriveableCoordinates.applyPlaneModelFacing(LegacyDriveableCoordinates.toLocal(point)));
    }

    @Override
    public float getInitialPlacementPitch()
    {
        PlaneType type = getPlaneType();
        if (type == null)
            return 0F;
        // Spawn in the pose the suspension settles into on flat ground, so the
        // tail gear is not buried on placement. RestingPitch is authored per
        // pack and often disagrees with the wheel geometry, so it only serves
        // as a fallback for types without both front and rear gear. Plane model
        // facing reverses the simulation pitch sign, as in 1.7.10's one-time
        // rotatePitch(restingPitch).
        Float geometryPitch = getLevelGroundPitch(type);
        return geometryPitch != null ? geometryPitch : -type.getRestingPitch();
    }

    /**
     * The pitch at which every configured wheel touches flat ground, derived
     * from the authored wheel anchors exactly as the per-tick terrain
     * alignment in {@link Driveable#applyWheelContactPhysics} derives it.
     */
    @Nullable
    private static Float getLevelGroundPitch(@NotNull PlaneType type)
    {
        double frontX = 0D;
        double backX = 0D;
        double frontY = 0D;
        double backY = 0D;
        int frontCount = 0;
        int backCount = 0;

        for (DriveablePosition definition : type.getWheelPositions())
        {
            if (definition == null)
                continue;
            Vector3f position = definition.getPosition();
            double forward = LegacyDriveableCoordinates.legacyForwardCoordinate(LegacyDriveableCoordinates.toLocal(position));
            if (forward > 1.0E-4D)
            {
                frontX += forward;
                frontY += position.y;
                ++frontCount;
            }
            else if (forward < -1.0E-4D)
            {
                backX += forward;
                backY += position.y;
                ++backCount;
            }
        }
        if (frontCount == 0 || backCount == 0)
            return null;
        // Anchor spacing scales with the model, anchor heights do not.
        double scale = Math.max(1.0E-4D, type.getModelScale());
        double length = Math.max(0.5D, (frontX / frontCount - backX / backCount) * scale);
        double mountDifference = frontY / frontCount - backY / backCount;
        return SuspensionPhysics.supportAngle(0D, length, mountDifference, true);
    }

    public EnumPlaneMode getPlaneMode()
    {
        PlaneType type = getPlaneType();
        if (type == null)
            return EnumPlaneMode.PLANE;
        if (type.getMode() == EnumPlaneMode.VTOL)
            return Math.floorMod(getDriveableMode(), 2) == 0 ? EnumPlaneMode.HELI : EnumPlaneMode.PLANE;
        return type.getMode();
    }

    /**
     * The legacy controller refused to cycle the gear unless the block three
     * below the plane was air, so it can be neither retracted while parked nor
     * raised during the flare.
     */
    @Override
    protected void toggleGear(@NotNull Player player)
    {
        PlaneType type = getPlaneType();
        if (type == null || !type.isHasGear())
            return;
        if (isNearGround(GEAR_TOGGLE_CLEARANCE))
        {
            player.displayClientMessage(Component.translatable("message.flansmodultimate.driveable.gear.blocked"), true);
            return;
        }
        setGearDeployed(!isGearDeployed());
        player.displayClientMessage(Component.translatable(isGearDeployed() ? "message.flansmodultimate.driveable.gear.down" : "message.flansmodultimate.driveable.gear.up"), true);
    }

    /** Automatic deployment on a low, slow approach, announced as in 1.7.10. */
    private void deployGearForLanding()
    {
        if (isGearDeployed())
            return;
        setGearDeployed(true);
        if (getControllingEntity() instanceof Player pilot)
            pilot.displayClientMessage(Component.translatable("message.flansmodultimate.driveable.gear.auto_deploy"), true);
    }

    /**
     * Air brake toggle. A plane that declares {@code HasAirBrake False} has no
     * such surfaces and silently ignores the bind, exactly as a fixed-gear type
     * ignores the gear bind.
     */
    @Override
    protected void toggleAirBrake(@NotNull Player player)
    {
        PlaneType type = getPlaneType();
        if (type == null || !type.isHasAirBrake())
            return;
        setAirBrakeDeployed(!isAirBrakeDeployed());
        player.displayClientMessage(Component.translatable(isAirBrakeDeployed() ? "message.flansmodultimate.driveable.air_brake.on" : "message.flansmodultimate.driveable.air_brake.off"), true);
    }

    /**
     * Reference area of this plane's deployed air brake in square metres, or zero
     * while it is stowed or absent. {@code RealAirBrakeAreaM2} is authoritative;
     * without it the brake is sized from the aircraft's own wing area.
     */
    private double deployedAirBrakeAreaM2(PlaneType type)
    {
        if (!isAirBrakeDeployed() || !type.isHasAirBrake())
            return 0D;
        RealWorldVehicleSpec.Aircraft aircraft = type.getResolvedPhysics().source().aircraft();
        Float authored = aircraft.airBrakeAreaM2();
        Float wingArea = aircraft.effectiveWingAreaM2();
        return AircraftPerformancePhysics.airBrakeAreaM2(authored == null ? 0D : authored, wingArea == null ? 0D : wingArea);
    }

    private double airBrakeDecelerationMs2(PlaneType type, double speedMs)
    {
        if (!isAirBrakeDeployed() || !type.isHasAirBrake())
            return 0D;
        return AircraftPerformancePhysics.airBrakeDecelerationMs2(speedMs, deployedAirBrakeAreaM2(type), flightMassKg(type.getResolvedPhysics()),
            ModCommonConfig.dragFactor(level()), ModCommonConfig.airBrakeEffectiveness(), ModCommonConfig.airBrakeAssistDeceleration(),
            ModCommonConfig.airBrakeAssistReferenceSpeedKmh(), type.getAirBrakeStrengthMultiplier());
    }

    private boolean simulatesAfterburner(@Nullable PlaneType type)
    {
        return type != null && type.isHasAfterBurner() && ModCommonConfig.enableAfterburners();
    }

    @Override
    public boolean hasAfterburner()
    {
        return simulatesAfterburner(getPlaneType());
    }

    /** Lit once armed and at the top of the throttle range. Pilots that are not players have no switch to arm. */
    @Override
    public boolean isAfterburnerBurning()
    {
        if (!simulatesAfterburner(getPlaneType()) || !isEngineActive() || getThrottle() < ModCommonConfig.afterburnerThrottleDetent())
            return false;
        return isAfterburnerArmed() || (getControllingEntity() != null && !(getControllingEntity() instanceof Player));
    }

    private void advanceAfterburnerSpool()
    {
        float step = 1F / (Math.max(0.05F, (float) ModCommonConfig.afterburnerSpoolSeconds()) * 20F);
        afterburnerSpool = Mth.clamp(afterburnerSpool + (isAfterburnerBurning() ? step : -step), 0F, 1F);
    }

    /** Share of the engine rating in use. Drag stays calibrated to the boosted rating, so the lower top speed follows from it. */
    private double derivedAfterburnerShare(PlaneType type, double thrustKn, double powerKw)
    {
        advanceAfterburnerSpool();
        if (!simulatesAfterburner(type))
            return 1D;
        boolean jet = thrustKn > 0D;
        double dryShare = AircraftPerformancePhysics.afterburnerDryShare(jet ? type.getRealDryThrustKn() : type.getRealDryPowerKw(), jet ? thrustKn : powerKw, type.getAfterburnCruiseRatio(), jet,
            jet ? ModCommonConfig.afterburnerJetDryThrustRatio() : ModCommonConfig.afterburnerPistonDryPowerRatio());
        return dryShare + (1D - dryShare) * afterburnerSpool;
    }

    private float legacyAfterburnerShare(PlaneType type)
    {
        advanceAfterburnerSpool();
        if (!simulatesAfterburner(type) || type.getAfterburnCruiseRatio() <= 0F)
            return 1F;
        return type.getAfterburnCruiseRatio() + (1F - type.getAfterburnCruiseRatio()) * afterburnerSpool;
    }

    @Override
    protected void consumeFuel(float load)
    {
        PlaneType type = getPlaneType();
        float penalty = simulatesAfterburner(type) ? type.getAfterBurnFuelPenalty() * (float) ModCommonConfig.afterburnerFuelMultiplier() : 1F;
        super.consumeFuel(load * Math.max(0F, 1F + (penalty - 1F) * afterburnerSpool));
    }

    @Override
    protected void toggleAfterburner(@NotNull Player player)
    {
        PlaneType type = getPlaneType();
        if (!simulatesAfterburner(type))
            return;
        boolean armed = !isAfterburnerArmed();
        setAfterburnerArmed(armed);
        player.displayClientMessage(Component.translatable(armed ? "message.flansmodultimate.driveable.afterburner.on" : "message.flansmodultimate.driveable.afterburner.off", type.getAfterBurnName()), true);
        if (type.isAfterburnWing())
            setWingFolded(armed);
        else if (type.isAfterburnWingFlipped())
            setWingFolded(!armed);
    }

    private double landingFlapDecelerationMs2(PlaneType type, double speedMs)
    {
        if (!isLandingFlapsDeployed() || !type.hasLandingFlaps())
            return 0D;
        Float wingArea = type.getResolvedPhysics().source().aircraft().effectiveWingAreaM2();
        return AircraftPerformancePhysics.landingFlapDecelerationMs2(speedMs, wingArea == null ? 0D : wingArea, flightMassKg(type.getResolvedPhysics()), ModCommonConfig.dragFactor(level()),
            ModCommonConfig.landingFlapDragEffectiveness(), ModCommonConfig.landingFlapAssistDeceleration(), isGearDeployed(), ModCommonConfig.landingFlapGearDragMultiplier());
    }

    /** Retracted gear is stowed inside the airframe, so it cannot be shot. */
    @Override
    public boolean canHitPart(@Nullable EnumDriveablePart part)
    {
        return isGearDeployed() || !EnumDriveablePart.isWheel(part);
    }

    @Override
    protected void toggleDoor(@NotNull Player player)
    {
        super.toggleDoor(player);
        PlaneType type = getPlaneType();
        if (type != null && type.isHasDoor())
            player.displayClientMessage(Component.translatable(isDoorOpen() ? "message.flansmodultimate.driveable.door.open" : "message.flansmodultimate.driveable.door.closed"), true);
    }

    @Override
    protected void toggleDriveableMode(@NotNull Player player)
    {
        PlaneType type = getPlaneType();
        if (type == null)
            return;
        if (hasHoverHold())
        {
            toggleHoverHold(player);
            return;
        }
        if (type.isHasWing() || type.isValkyrie())
        {
            setWingFolded(!isWingFolded());
            player.displayClientMessage(Component.translatable("message.flansmodultimate.driveable.wings.switched"), true);
        }
        if (type.getMode() == EnumPlaneMode.PLANE && type.hasLandingFlaps())
        {
            setLandingFlapsDeployed(!isLandingFlapsDeployed());
            player.displayClientMessage(Component.translatable(isLandingFlapsDeployed() ? "message.flansmodultimate.driveable.landing_flaps.down" : "message.flansmodultimate.driveable.landing_flaps.up"), true);
        }
        else if (type.getMode() == EnumPlaneMode.PLANE && !type.isHasWing() && !type.isValkyrie())
        {
            // The key does nothing else on such a plane, so say why instead of staying silent.
            player.displayClientMessage(Component.translatable("message.flansmodultimate.driveable.landing_flaps.none"), true);
        }
        if (type.getMode() == EnumPlaneMode.VTOL)
        {
            setDriveableMode(Math.floorMod(getDriveableMode() + 1, 2));
            player.displayClientMessage(
                Component.translatable(getPlaneMode() == EnumPlaneMode.HELI ? "message.flansmodultimate.driveable.mode.hover" : "message.flansmodultimate.driveable.mode.plane"), true);
        }
    }

    /** Wings are unfolded automatically for a low, slow approach, as in 1.7.10. */
    private void extendWingsForLanding()
    {
        if (!isWingFolded())
            return;
        setWingFolded(false);
        if (getControllingEntity() instanceof Player pilot)
            pilot.displayClientMessage(Component.translatable("message.flansmodultimate.driveable.wings.extending"), true);
    }

    /**
     * Doors open themselves once the plane is parked, and are pulled shut again
     * as soon as it is under power. The latch is what makes the manual toggle
     * usable while parked, which is the only time the legacy toggle had any
     * lasting effect on a plane that cannot fly with its doors open.
     */
    private void updateAutomaticDoors(PlaneType type)
    {
        if (!type.isHasDoor())
            return;
        boolean parkedNearGround = Math.abs(getThrottle()) <= PARKED_THROTTLE && isNearGround(DOOR_CLEARANCE);
        if (type.isAutoOpenDoorsNearGround() && parkedNearGround)
        {
            if (!doorsAutoOpened)
                setDoorOpen(true);
            doorsAutoOpened = true;
        }
        else
            doorsAutoOpened = false;

        if (!parkedNearGround && !type.isFlyWithOpenDoor())
        {
            // Close only once when leaving the parked condition. Reapplying
            // this every tick used to undo a pilot's manual reopen immediately.
            if (!doorsAutoCloseApplied)
                setDoorOpen(false);
            doorsAutoCloseApplied = true;
        }
        else
            doorsAutoCloseApplied = false;
    }

    private void tickStukaSound(PlaneType type)
    {
        if (!level().isClientSide)
        {
            if (stukaSoundDelay > 0)
                stukaSoundDelay--;
            // The authored threshold is mph; entity velocity is blocks per tick.
            if (stukaSoundDelay == 0 && !type.getStukaSound().isBlank() && getDeltaMovement().length() * 20D * 2.23694D > type.getStukaSpeed())
            {
                com.flansmodultimate.network.client.effects.PacketPlaySound.sendSoundPacket(this, type.getStukaSoundRange(), type.getStukaSound(), false);
                stukaSoundDelay = type.getStukaSoundLength();
            }
        }
    }

    @Override
    protected void tickDriveable()
    {
        PlaneType type = getPlaneType();
        if (type == null)
            return;
        tickWingStore(type);
        if (!flyTargetFigure(type))
            tickFlight(type);
    }

    private void tickFlight(PlaneType type)
    {
        PlaneCompanion loyal = getCompanion();
        if (loyal != null)
            loyal.tick();
        if (autopilot != null)
        {
            inputTimeout = 0;
            autopilot.tick();
        }
        if (!level().isClientSide)
            tickCrashPrevention(type);
        agePredictedHover();
        tickFlightLimits(type);
        tickRamming(type);
        Seat parkingSpot = getParkingSpot();
        if (parkingSpot != null)
        {
            tickParked(type, parkingSpot);
            return;
        }
        // A Sable deck carries a secured aircraft; only its catapult is armed here.
        if (followTieDown())
        {
            if (!level().isClientSide)
                armCatapult(type);
            advanceAnimations();
            return;
        }
        tickStukaSound(type);
        int catapult = getCatapultTicks();
        Vec3 startVelocity = getDeltaMovement();
        if (crashImpactCooldown > 0)
            --crashImpactCooldown;
        advanceAnimations();
        updateThrottle(type);
        applyEpicShipThrottleLimits();

        // Gear, wings and doors are synced state the server decides; a predicting client reads them.
        if (!level().isClientSide)
            updateLandingAutomation(type);

        openThrottleOnCatapult(catapult);
        takeOutClimbBoost();
        double verticalSpeedBefore = getDeltaMovement().y;
        Vec3 velocity = flightVelocity(type);
        // Flotation belongs to every flight path, including model-plane ships
        // whose marine propulsion returns before the aerodynamic drag path.
        velocity = applyGravityAndBuoyancy(velocity, 0D, flightWeight);
        velocity = holdOnCatapult(velocity, catapult);
        Vec3 impactVelocity = velocity;
        boolean derivedAircraft = usesDerivedAircraftPhysics(type);
        double requiredTakeoffSpeed = requiredTakeoffSpeed(type);
        double measuredTakeoffSpeed = derivedAircraft ? velocity.length() : velocity.horizontalDistance();
        boolean liftingOff = LegacyPlanePhysics.isLiftingOff(getPlaneMode(), measuredTakeoffSpeed, requiredTakeoffSpeed, flightForwardVector().y, velocity.y);
        if (getPlaneMode() == EnumPlaneMode.HELI || getPlaneMode() == EnumPlaneMode.VTOL || isHovering())
        {
            // The first ticks of a lift-off are slower than that, and the wheels would hold it down for good.
            liftingOff = velocity.y > (getHoverState() == HoverFlight.State.LIFTING_OFF || isClimbingInHover() ? 0D : 0.01D);
        }
        // Up a slope its nose points up and it rises, as in a take-off.
        liftingOff &= !isWalking();
        if (!ModCommonConfig.forceLegacyPlanePhysics())
            velocity = enforceSpeedCap(velocity, ModCommonConfig.maxPlaneSpeedKmh());
        BlockPos previousSupport = wheelSupport;
        if (isGearDeployed() && !liftingOff)
        {
            boolean afloat = type.isEpicShip() && isFloatingOnWater();
            // What the lift left of the weight this tick rests on the wheels. That is nothing for an aircraft that
            // carries itself, so it leaves the ground without a jolt.
            double restingWeight = afloat ? 0D : Math.max(0D, verticalSpeedBefore - velocity.y);
            velocity = applyWheelContactPhysics(velocity, !afloat, restingWeight);
            if (isSupportedByGround() && (getThrottle() <= 0.4F || hasLanded()) && !isWalking() && !type.isEpicShip())
                recoverLandingAttitude();
        }
        else
            // Wheel contact is only sampled while the gear is down and the
            // aircraft is not lifting off. Clearing it on the other branch keeps
            // the next tick from reading a stale contact from the takeoff roll
            // and treating an airborne aircraft as still rolling.
            clearWheelContact();
        velocity = applyCarrierDeck(type, velocity, requiredTakeoffSpeed);
        // An aircraft on the ground with nobody flying it, or its engine off, is
        // chocked and braked rather than free to roll away from a push.
        if (!hasFlightController() || !isEngineActive())
            velocity = applyMinimumGroundDeceleration(startVelocity, velocity, VehiclePhysicsConstants.PARKED_GROUND_FRICTION_DECELERATION_MS2);
        if (previousSupport != null && wheelSupport == null)
            velocity = velocity.add(VehicleDeckContact.release(this, previousSupport));
        velocity = velocity.add(0D, nextClimbBoost(type, velocity.y), 0D);
        moveWithCollisions(cargoHoist.clip(velocity));
        handleGroundImpact(type, impactVelocity);
        slideOnBelly(type);
        checkRotorStrike(type);
        if (isEngineActive() && hasWorkingPropeller(type))
            consumeFuel(DriveableControlPhysics.aircraftFuelLoad(fuelThrottle(), configuredThrottlePower(type), getEngineSpeed()));
        leakFuel(type);
        tickCarrierOperations(type, catapult);
    }

    /** @return the throttle whose fuel the aircraft uses. What climbing in hover takes is counted there. */
    private float fuelThrottle()
    {
        if (isWalking())
            return getDeltaMovement().horizontalDistance() > WALK_FUEL_SPEED ? WALK_FUEL_LOAD : 0F;
        return isHovering() || hasLanded() ? 0F : getThrottle();
    }

    // Space and the way there

    private FlightEnvironment environment()
    {
        return DimensionPhysics.of(level());
    }

    /** What the aircraft weighs with what hangs on it. */
    private float flightMassKg(ResolvedVehiclePhysics physics)
    {
        return physics.massKg() + getMountedAttachments().massKg();
    }

    /** The top speed of the flight model, less what the drag of its attachments takes. */
    private double topSpeedBlocksPerTick(ResolvedVehiclePhysics physics, double speedScale)
    {
        return physics.maxSpeedBlocksPerTick(speedScale) * getMountedAttachments().speedShare(physics.maxSpeedKmh());
    }

    /** @return the top speed the flight model gives this aircraft in the air, in blocks per tick */
    private double airTopSpeed(PlaneType type)
    {
        if (usesDerivedAircraftPhysics(type))
            return topSpeedBlocksPerTick(type.getResolvedPhysics(), ModCommonConfig.realisticSpeedScale(type.getResolvedPhysics().category()));
        return DriveableMobilityProfiles.flight(type).map(FlightPerformance::topSpeed).orElse((double) type.getMaxSpeed());
    }

    /** Leaves the flight model the climb it made itself, without what was added to it in the last tick. */
    private void takeOutClimbBoost()
    {
        if (level().isClientSide && Math.abs(entityData.get(DATA_CLIMB_BOOST) - climbBoost) > CLIMB_BOOST_TOLERANCE)
            climbBoost = entityData.get(DATA_CLIMB_BOOST);
        double added = Math.min(climbBoost, Math.max(0D, getDeltaMovement().y));
        if (added > 0D)
            setDeltaMovement(getDeltaMovement().subtract(0D, added, 0D));
    }

    private double nextClimbBoost(PlaneType type, double climb)
    {
        FlightEnvironment environment = environment();
        // The autopilot goes straight up and never turns back, so it gets all of the help from the start.
        boolean autopilotClimbs = autopilot != null && autopilot.isClimbing() && environment.climbTop() > 0D;
        Vec3 nose = flightForwardVector();
        climbTurn = ClimbBoost.turnRate(climbTurn, climbNose == null ? nose : climbNose, nose);
        climbNose = nose;
        double share = autopilotClimbs ? 1D : ClimbBoost.heightShare(environment, getY()) * ClimbBoost.steadyShare(climbTurn);
        if (climbBoost <= 0D && share <= 0D)
            return 0D;
        boolean helped = type.isCanReachOrbit() && type.isCanClimbToOrbit() && type.getSpaceSpeedMglt() > 0F && hasFlightController() && isEngineActive() && !isHovering() && !uncontrollableCrash(type).falling();
        double wanted = helped ? SpaceFlight.topSpeed(type.getSpaceSpeedMglt(), environment.kmhPerMglt(), 0D) * Math.max(0F, getThrottle()) * environment.climbStrength() : 0D;
        climbBoost = ClimbBoost.next(climbBoost, wanted, climb, share * ClimbBoost.noseShare(nose.y));
        if (!level().isClientSide)
            entityData.set(DATA_CLIMB_BOOST, (float) climbBoost);
        return climbBoost;
    }

    /** @return whether the aircraft is not made for space and has no air where it is */
    private boolean lacksAir(PlaneType type)
    {
        return !type.isCanReachOrbit() && !environment().air();
    }

    /** An aircraft that is not made for space: its engine and its rudders do nothing without air, and it sinks back to where there is some. */
    private Vec3 airlessVelocity()
    {
        gLoad = 1F;
        overspeed = false;
        angularYaw = 0F;
        angularPitch = 0F;
        angularRoll = 0F;
        if (!level().isClientSide && !toldAirless && getControllingEntity() instanceof Player)
        {
            toldAirless = true;
            tellPilot(Component.translatable("message.flansmodultimate.plane.needs_air"));
        }
        return SpaceFlight.withoutAir(getDeltaMovement());
    }

    /** Flies where the nose points, without weight or lift, at the aircraft's speed in space. */
    private Vec3 spaceVelocity(PlaneType type)
    {
        gLoad = 1F;
        overspeed = false;
        Vec3 current = getDeltaMovement();
        double airTop = airTopSpeed(type);
        double top = SpaceFlight.topSpeed(type.getSpaceSpeedMglt(), environment().kmhPerMglt(), airTop);
        turnInSpace(type, current.length(), top);
        double throttle = hasFlightController() && isEngineActive() && hasWorkingPropeller(type) ? Math.max(0F, getThrottle()) : 0D;
        double speed = current.length();
        double scale = airTop > 0D ? top / airTop : 1D;
        double airSpeedMs = VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(speed / scale);
        double acceleration = usesDerivedAircraftPhysics(type) ? derivedSpaceAcceleration(type, airSpeedMs, VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(airTop), throttle) * scale
            : SpaceFlight.legacyAcceleration(speed, throttle, top);
        acceleration -= VehiclePhysicsUnits.metresPerSecondSquaredToBlocksPerTickSquared(airBrakeDecelerationMs2(type, airSpeedMs)) * scale;
        return SpaceFlight.velocity(current, flightForwardVector(), SpaceFlight.speed(speed, acceleration, throttle > 0D, top));
    }

    /** @return the change of speed in a tick thrust and drag make in the air at this speed */
    private double derivedSpaceAcceleration(PlaneType type, double airSpeedMs, double airTopMs, double throttle)
    {
        ResolvedVehiclePhysics physics = type.getResolvedPhysics();
        double powerKw = physics.effectivePowerWatts() / VehiclePhysicsUnits.WATTS_PER_KILOWATT;
        double thrustKn = physics.effectiveThrustKn();
        double demand = AircraftPerformancePhysics.throttleThrustFactor((float) throttle, ModCommonConfig.realisticAircraftThrottleResponse()) * intactPropellerFraction(type.getPropellers());
        double afterburner = derivedAfterburnerShare(type, thrustKn, powerKw);
        double thrust = AircraftPerformancePhysics.thrustNewtons(thrustKn * afterburner, powerKw * afterburner, airSpeedMs, airTopMs) * demand * engineThrustShare();
        double reference = AircraftPerformancePhysics.thrustNewtons(thrustKn, powerKw, airTopMs, airTopMs);
        double acceleration = AircraftPerformancePhysics.accelerationMs2(thrust, flightMassKg(physics), airSpeedMs, airTopMs, reference, 0D, demand, 0D, 1D);
        return VehiclePhysicsUnits.metresPerSecondSquaredToBlocksPerTickSquared(acceleration > 0D ? acceleration * SpaceFlight.THRUST_SHARE : acceleration);
    }

    /** Turns as in the air at the same share of the top speed, and at least as fast as while hovering. */
    private void turnInSpace(PlaneType type, double speed, double top)
    {
        float pitch = (flapPitchLeft + flapPitchRight) * 0.5F;
        float roll = (flapPitchRight - flapPitchLeft) * 0.5F;
        LegacyPlanePhysics.ControlRates hover = hoverRates(type);
        LegacyPlanePhysics.ControlRates air = LegacyPlanePhysics.derivedControlRates(AircraftPerformancePhysics.normalizedControlAuthority(speed, top), flapYaw, pitch, roll,
            type.getTurnLeftModifier(), type.getTurnRightModifier(), type.getLookUpModifier(), type.getLookDownModifier(), type.getRollLeftModifier(), type.getRollRightModifier());
        LegacyPlanePhysics.ControlRates rates = new LegacyPlanePhysics.ControlRates(SpaceFlight.stronger(air.yaw(), hover.yaw()), SpaceFlight.stronger(air.pitch(), hover.pitch()),
            SpaceFlight.stronger(air.roll(), hover.roll()));
        turnFreely(type, rates, false);
    }

    /** The catapult opens the throttle through its stroke, as in the fork. */
    private void openThrottleOnCatapult(int catapult)
    {
        if (catapult > 0)
            setThrottle(getThrottle() + CarrierDocking.CATAPULT_THROTTLE_STEP);
    }

    /** Nothing holds a launched aircraft up but its catapult until it flies, as no deck carries a driveable. */
    private static Vec3 holdOnCatapult(Vec3 velocity, int catapult)
    {
        return catapult > 0 && velocity.y < 0D ? new Vec3(velocity.x, 0D, velocity.z) : velocity;
    }

    private static boolean usesDerivedAircraftPhysics(PlaneType type)
    {
        return !ModCommonConfig.forceLegacyPlanePhysics() && type.getResolvedPhysics().hasAircraftProfile();
    }

    /** The speed the aircraft lifts off at, in blocks per tick. */
    static double requiredTakeoffSpeed(PlaneType type)
    {
        ResolvedVehiclePhysics resolvedPhysics = type.getResolvedPhysics();
        return usesDerivedAircraftPhysics(type)
            ? VehiclePhysicsUnits.metresPerSecondToBlocksPerTick(
                resolvedPhysics.referenceSpeedMs(ModCommonConfig.realisticSpeedScale(resolvedPhysics.category()), ModCommonConfig.realisticAircraftReferenceSpeedScale()), 1D)
            : type.getTakeoffSpeed();
    }

    /** A cannon round's recoil takes a little of the aircraft's speed, as Labjac {@code projectileMass} sets it. */
    @Override
    protected void onShellFired()
    {
        PlaneType type = getPlaneType();
        if (type == null || type.getProjectileMass() <= 0F)
            return;
        double loss = VehiclePhysicsUnits.metresPerSecondToBlocksPerTick(
            VehicleRecoil.gunRecoilSpeedLoss(type.getProjectileMass(), type.getGunMuzzleVelocity(), type.getResolvedPhysics().massKg() > 0F ? flightMassKg(type.getResolvedPhysics()) : type.getMass()), 1D);
        Vec3 velocity = getDeltaMovement();
        double speed = velocity.length();
        if (speed > 1.0E-6D)
            setDeltaMovement(velocity.scale(Math.max(0D, speed - loss) / speed));
    }

    /** @return the carrier spot this aircraft is parked on, or null while it is not parked */
    @Nullable
    public Seat getParkingSpot()
    {
        return getVehicle() instanceof Seat seat && seat.isAircraftSpot() ? seat : null;
    }

    /** @return ticks left of the catapult launch in progress, 0 when none is */
    public int getCatapultTicks()
    {
        return entityData.get(DATA_CATAPULT_TICKS);
    }

    @Override
    public boolean startRiding(@NotNull Entity vehicle, boolean force)
    {
        if (!super.startRiding(vehicle, force))
            return false;
        Seat spot = getParkingSpot();
        if (spot != null && spot.getDriveable() != null)
        {
            endHover();
            // A carrier deck faces its aircraft down the deck for the catapult; other spots keep the heading they were landed at.
            SeatInfo info = spot.getSeatInfo();
            parkedYawOffset = info != null && info.isCarrierSpot() ? 0F : Mth.wrapDegrees(getEntityFacingYaw() - spot.getDriveable().getEntityFacingYaw());
            catapultCharge = 0;
            entityData.set(DATA_CATAPULT_TICKS, 0);
            dockHintShown = false;
        }
        return true;
    }

    /**
     * A parked aircraft rides its spot: no flight, the gear down, the wings folded while it idles, its throttle spooling
     * down unless a helicopter keeps its rotor ready, and the catapult winding up for a fixed-wing launch.
     */
    private void tickParked(PlaneType type, Seat spot)
    {
        advanceAnimations();
        updateThrottle(type);
        boolean fixedWing = getPlaneMode() == EnumPlaneMode.PLANE;
        setThrottle(CarrierDocking.parkedThrottle(getThrottle(), !fixedWing));
        if (level().isClientSide)
            return;
        setGearDeployed(true);
        catapultCharge = CarrierDocking.chargeCatapult(catapultCharge, fixedWing);
        if (foldsWingsOnDeck(type))
            setWingFolded(getThrottle() <= CarrierDocking.WING_FOLD_THROTTLE);
        Driveable carrier = spot.getDriveable();
        if (carrier != null)
        {
            float yaw = LegacyDriveableCoordinates.driveableYawFromRenderedForward(carrier.getEntityFacingYaw() + parkedYawOffset, true);
            setOrientation(yaw, getInitialPlacementPitch(), 0F);
        }
    }

    private static boolean foldsWingsOnDeck(PlaneType type)
    {
        return type.isHasWing() && !type.isValkyrie() && !type.isAfterburnWing() && !type.isAfterburnWingFlipped();
    }

    /** The catapult stroke, a landing on a deck, loading a freshly placed aircraft, and the dock key hint. Server side. */
    private void tickCarrierOperations(PlaneType type, int catapult)
    {
        if (level().isClientSide)
            return;
        cargoHoist.tick();
        if (catapult > 0)
        {
            entityData.set(DATA_CATAPULT_TICKS, catapult - 1);
            if (level() instanceof ServerLevel server)
                OutsideViews.showParticles(server, ParticleTypes.CLOUD, getX(), getY(), getZ(), CATAPULT_STEAM_PUFFS, 0.4D, 0.2D, 0.4D, 0.02D);
            return;
        }
        CarrierDocking.Aircraft traits = type.getDockingTraits();
        if (placedFresh && tickCount >= CarrierDocking.PLACED_LOAD_TICK)
        {
            placedFresh = false;
            loadOntoNearbySpot(traits);
            if (isPassenger())
                return;
        }
        if (getPlaneMode() == EnumPlaneMode.PLANE && traits.carrierLandable() && getThrottle() < CarrierDocking.LANDING_THROTTLE && isGearDeployed())
            landOnDeck(traits);
        updateDockHint(traits);
    }

    /** A carrier aircraft that touches down slowly, gear out, beside a free deck spot parks on it. */
    private void landOnDeck(CarrierDocking.Aircraft traits)
    {
        SpotSearch search = findSpot(traits, CarrierDocking.LANDING_REACH, CarrierDocking.LANDING_HEIGHT, false);
        if (search.spot() != null)
            park(search.spot());
        else if (search.tooHeavy() != null && level().getGameTime() >= nextDockRefusal)
        {
            nextDockRefusal = level().getGameTime() + DOCK_REFUSAL_INTERVAL;
            tellPilot(tooHeavyMessage(traits, search.tooHeavy()));
        }
    }

    /**
     * An aircraft placed beside a carrier spot is loaded onto it, as in the fork: a carrier aircraft from right beside it, and
     * a land aircraft up to half again too heavy from further away, for a launch it cannot land back from.
     */
    private void loadOntoNearbySpot(CarrierDocking.Aircraft traits)
    {
        double reach = traits.dockable() ? CarrierDocking.PLACED_REACH : CarrierDocking.PLACED_LAUNCH_ONLY_REACH;
        SpotSearch search = findSpot(traits, reach, reach, true);
        if (search.spot() == null)
            return;
        boolean launchOnly = search.fit() == CarrierDocking.Fit.LAUNCH_ONLY;
        Player owner = ownerId == null ? null : level().getPlayerByUUID(ownerId);
        if (startRiding(search.spot(), true) && launchOnly && owner != null)
            owner.displayClientMessage(Component.translatable("message.flansmodultimate.carrier.loaded_launch_only"), false);
    }

    /** Tells the pilot once per approach that the dock key reaches a free spot. */
    private void updateDockHint(CarrierDocking.Aircraft traits)
    {
        if (!traits.dockable() || !(getControllingEntity() instanceof Player) || tickCount % 20 != 0)
            return;
        boolean inReach = findSpot(traits, CarrierDocking.KEY_RANGE, CarrierDocking.KEY_RANGE, false).spot() != null;
        if (inReach && !dockHintShown)
            tellPilot(Component.translatable("message.flansmodultimate.carrier.dock_hint", Component.keybind("key.flansmodultimate.plane.dock")));
        dockHintShown = inReach;
    }

    /** The pilot parks on the nearest free spot within reach, or leaves the spot by catapult. */
    @Override
    protected void toggleDocking(@NotNull Player player)
    {
        PlaneType type = getPlaneType();
        if (type == null)
            return;
        Seat spot = getParkingSpot();
        if (spot != null)
        {
            undock(type, spot);
            return;
        }
        CarrierDocking.Aircraft traits = type.getDockingTraits();
        if (cargoHoist.toggle(player))
            return;
        if (!traits.dockable())
        {
            player.displayClientMessage(Component.translatable("message.flansmodultimate.carrier.not_carrier_aircraft"), true);
            return;
        }
        SpotSearch search = findSpot(traits, CarrierDocking.KEY_RANGE, CarrierDocking.KEY_RANGE, false);
        if (search.spot() != null)
            park(search.spot());
        else if (search.tooHeavy() != null)
            player.displayClientMessage(tooHeavyMessage(traits, search.tooHeavy()), true);
        else
            player.displayClientMessage(Component.translatable("message.flansmodultimate.carrier.no_spot"), true);
    }

    @Override
    protected void dropCarriedVehicles()
    {
        if (!level().isClientSide)
            cargoHoist.dropAll();
    }

    private void park(Seat spot)
    {
        if (startRiding(spot, true))
            tellPilot(Component.translatable("message.flansmodultimate.carrier.docked"));
    }

    /** Leaves the spot. A fixed-wing aircraft is thrown off the deck by its wound catapult, up to past its takeoff speed. */
    private void undock(PlaneType type, Seat spot)
    {
        Driveable carrier = spot.getDriveable();
        Vec3 carrierVelocity = carrier == null ? Vec3.ZERO : carrier.getDeltaMovement();
        int charge = catapultCharge;
        stopRiding();
        catapultCharge = 0;
        if (foldsWingsOnDeck(type))
            setWingFolded(false);
        double speed = getPlaneMode() == EnumPlaneMode.PLANE ? CarrierDocking.launchSpeed(charge, requiredTakeoffSpeed(type)) : 0D;
        if (speed > 0D)
        {
            setDeltaMovement(carrierVelocity.add(Vec3.directionFromRotation(0F, getEntityFacingYaw()).scale(speed)));
            entityData.set(DATA_CATAPULT_TICKS, charge);
            level().playSound(null, getX(), getY(), getZ(), SoundEvents.PISTON_EXTEND, SoundSource.NEUTRAL, 1.5F, 0.6F);
        }
        else
            setDeltaMovement(carrierVelocity);
        tellPilot(Component.translatable(speed > 0D ? "message.flansmodultimate.carrier.launched" : "message.flansmodultimate.carrier.undocked"));
    }

    /** The nearest free spot around the aircraft that it may use, and the nearest one that would take it but for its weight. */
    private record SpotSearch(@Nullable Seat spot, @Nullable CarrierDocking.Fit fit, @Nullable Seat tooHeavy) {}

    private SpotSearch findSpot(CarrierDocking.Aircraft traits, double horizontalReach, double verticalReach, boolean allowLaunchOnly)
    {
        Seat best = null;
        CarrierDocking.Fit bestFit = null;
        Seat tooHeavy = null;
        double bestDistance = Double.MAX_VALUE;
        double tooHeavyDistance = Double.MAX_VALUE;
        AABB reach = new AABB(position(), position()).inflate(horizontalReach, verticalReach, horizontalReach);
        for (Seat seat : level().getEntitiesOfClass(Seat.class, reach, candidate -> candidate.isAlive() && candidate.isAircraftSpot() && candidate.getPassengers().isEmpty()))
        {
            Driveable carrier = seat.getDriveable();
            if (carrier == null || carrier == this || carrier.isWreck() || carrier.isPassenger() || carrier.getConfigType() == null)
                continue;
            CarrierDocking.Fit fit = CarrierDocking.fit(seat.getSeatInfo(), carrier.getConfigType().getWeightLimit(), traits);
            double distance = seat.distanceToSqr(this);
            boolean usable = fit == CarrierDocking.Fit.FITS || allowLaunchOnly && fit == CarrierDocking.Fit.LAUNCH_ONLY;
            if (usable && distance < bestDistance)
            {
                best = seat;
                bestFit = fit;
                bestDistance = distance;
            }
            else if (!usable && fit != CarrierDocking.Fit.WRONG_SPOT && distance < tooHeavyDistance)
            {
                tooHeavy = seat;
                tooHeavyDistance = distance;
            }
        }
        return new SpotSearch(best, bestFit, tooHeavy);
    }

    private static Component tooHeavyMessage(CarrierDocking.Aircraft traits, Seat spot)
    {
        Driveable carrier = spot.getDriveable();
        int limit = carrier == null || carrier.getConfigType() == null ? 0 : carrier.getConfigType().getWeightLimit();
        return Component.translatable("message.flansmodultimate.carrier.too_heavy", Math.round(traits.mass()), limit);
    }

    private void tellPilot(Component message)
    {
        if (getControllingEntity() instanceof Player pilot)
            pilot.displayClientMessage(message, true);
    }

    /**
     * A player sets an aircraft down on a carrier spot. It is parked there when it fits; otherwise the player is told why, and
     * whether it can still be loaded from land for a one-way launch. Server side.
     */
    public static void parkFromItem(@NotNull Seat spot, @NotNull Player player, @NotNull InteractionHand hand, @NotNull PlaneItem item)
    {
        Driveable carrier = spot.getDriveable();
        PlaneType type = item.getConfigType();
        if (carrier == null || carrier.getConfigType() == null || type == null || !spot.getPassengers().isEmpty())
            return;
        CarrierDocking.Aircraft traits = type.getDockingTraits();
        int limit = carrier.getConfigType().getWeightLimit();
        CarrierDocking.Fit fit = CarrierDocking.fit(spot.getSeatInfo(), limit, traits);
        if (fit == CarrierDocking.Fit.FITS)
        {
            ItemStack stack = player.getItemInHand(hand);
            float yaw = LegacyDriveableCoordinates.driveableYawFromRenderedForward(carrier.getEntityFacingYaw(), true);
            Plane plane = item.spawnDriveable(player.level(), spot.getX(), spot.getY(), spot.getZ(), yaw, player, stack);
            if (plane == null)
                return;
            plane.placedFresh = false;
            plane.startRiding(spot, true);
            if (!player.getAbilities().instabuild)
                stack.shrink(1);
            return;
        }
        player.displayClientMessage(Component.translatable(placementRefusal(fit, traits, spot.getSeatInfo()), Math.round(traits.mass()), limit), false);
    }

    /** Why an aircraft cannot be set down on a spot, as a translation key. */
    private static String placementRefusal(CarrierDocking.Fit fit, CarrierDocking.Aircraft traits, @Nullable SeatInfo info)
    {
        if (fit == CarrierDocking.Fit.LAUNCH_ONLY)
            return traits.dockable() ? "message.flansmodultimate.carrier.place_launch_only" : "message.flansmodultimate.carrier.place_land_aircraft";
        boolean carrierSpot = info != null && info.isCarrierSpot();
        if (fit == CarrierDocking.Fit.TOO_HEAVY || traits.dockable() && carrierSpot)
            return "message.flansmodultimate.carrier.place_too_heavy";
        return info != null && info.isHardpoint() ? "message.flansmodultimate.carrier.parasite_only" : "message.flansmodultimate.carrier.vertical_only";
    }

    /** The velocity this tick's flight path gives: the crash of an aircraft that can no longer be flown, or its mode's own physics. */
    private Vec3 flightVelocity(PlaneType type)
    {
        // A crashing airframe is a wreck, not a hull: its weight is never carried.
        flightWeight = 0D;
        CrashMode crash = uncontrollableCrash(type);
        if (crash.falling())
        {
            endHover();
            return crashFlight(type, crash);
        }
        crashRotation = Vec3.ZERO;
        steadyShip();
        if (isFloatingOnWater() || isInWater() && !isWading() || isHovering() && lacksAir(type))
            endHover();
        else if (isSupportedByGround())
            touchGround(type);
        if (isHovering())
            return hoverVelocity(type);
        if (hasLanded())
            return landedVelocity(type);
        if (isWalking())
            return walkingVelocity(type);
        if (!environment().air())
        {
            endHover();
            return lacksAir(type) ? airlessVelocity() : spaceVelocity(type);
        }
        toldAirless = false;
        Vec3 velocity = switch (getPlaneMode())
        {
            case HELI, VTOL -> type.isQuadcopter() ? quadcopterPhysics(type) : helicopterPhysics(type);
            case SIXDOF -> sixDofPhysics(type);
            case PLANE -> fixedWingPhysics(type);
        };
        holdUnderCeiling(type);
        return getHoverState() == HoverFlight.State.STARTING ? startingVelocity(type, velocity) : velocity;
    }

    /** @return whether it walks through water that is not deep enough to stop it */
    private boolean isWading()
    {
        return isWalking() && isSupportedByGround() && !isUnderWater();
    }

    /** Near its authored ceiling an aircraft with its nose up is pitched down, as in the Labjac fork. */
    private void holdUnderCeiling(PlaneType type)
    {
        float pitch = FlightCeiling.limitPitch(getPitch(), getAltitude(), type.getFlightCeiling());
        if (pitch != getPitch())
            setOrientation(getYaw(), pitch, getRoll());
    }

    @Override
    protected double movementClamp(ResolvedVehiclePhysics physics)
    {
        // The speeds of space count for every aircraft that has one, whatever flight model it has in the air.
        return climbBoost > 0D || !environment().air() ? VehiclePhysicsConstants.REAL_WORLD_MOVEMENT_CLAMP_BLOCKS_PER_TICK : super.movementClamp(physics);
    }

    @Override
    public DriveableMotion getMotion()
    {
        return new DriveableMotion(getDeltaMovement(), getYaw(), getPitch(), getRoll(), getThrottle(), isHovering());
    }

    @Override
    public void setMotion(DriveableMotion motion)
    {
        climbBoost = 0D;
        entityData.set(DATA_CLIMB_BOOST, 0F);
        DriveableMotion given = motion;
        if (motion.hovering() && canHover())
        {
            if (!isHovering())
            {
                // Its brakes take care of the speed. The lever stays where the hover puts it: the throttle of the flight would make it climb.
                beginHover();
                given = new DriveableMotion(motion.velocity(), motion.yaw(), motion.pitch(), motion.roll(), getThrottle(), true);
            }
        }
        else
            endHover();
        super.setMotion(given);
    }

    // Progressive damage and crashes

    /** @return whether aircraft damage is progressive and crippled aircraft come down as airframes, as the server config says */
    private static boolean realisticDamage()
    {
        return ModCommonConfig.realisticAircraftDamageEnabled();
    }

    /** @return how this aircraft flies at the moment, as the shared damage and crash model counts it */
    public AircraftMode getAircraftMode()
    {
        return switch (getPlaneMode())
        {
            case HELI, VTOL -> AircraftMode.ROTORCRAFT;
            case SIXDOF -> AircraftMode.SIX_DOF;
            case PLANE -> AircraftMode.FIXED_WING;
        };
    }

    /**
     * @return what is left of the parts that keep this aircraft in the air, read from their health on either side: the
     *         clients that predict the flight see the same synchronised health the server flies by
     */
    public AircraftDamage getAircraftDamage()
    {
        PlaneType type = getPlaneType();
        if (type == null || driveableData == null)
            return AircraftDamage.INTACT;
        return new AircraftDamage(partShare(EnumDriveablePart.LEFT_WING), partShare(EnumDriveablePart.RIGHT_WING), partShare(EnumDriveablePart.TAIL), partShare(EnumDriveablePart.AIRFRAME),
            engineShare(type), partShare(EnumDriveablePart.BLADES), hostShare(type.getHeliTailPropellers()));
    }

    /** @return the share of its hit points the part has left; 1 for a part this aircraft does not have */
    private float partShare(EnumDriveablePart partType)
    {
        DriveablePart part = driveableData == null ? null : driveableData.getPart(partType);
        if (part == null || part.getMaxHealth() <= 0F)
            return 1F;
        return part.isDestroyed() ? 0F : Mth.clamp(part.getHealth() / part.getMaxHealth(), 0F, 1F);
    }

    /**
     * @return how much of its power the engine has left: its engine rooms where the type has them, otherwise the parts
     *         carrying its propellers or rotors. Propellers already shot off are counted by the thrust they no longer give,
     *         so only those still turning are worn down here.
     */
    private float engineShare(PlaneType type)
    {
        float total = 0F;
        int rooms = 0;
        for (EnumDriveablePart room : EnumDriveablePart.getEngineRooms())
        {
            if (hasHealth(room))
            {
                total += partShare(room);
                ++rooms;
            }
        }
        if (rooms > 0)
            return total / rooms;
        List<Propeller> engines = new ArrayList<>(type.getPropellers());
        engines.addAll(type.getHeliPropellers());
        return hostShare(engines);
    }

    /** @return the average health of the parts carrying the propellers that still turn, leaving out the core and the rotor blades */
    private float hostShare(List<Propeller> propellers)
    {
        EnumSet<EnumDriveablePart> hosts = EnumSet.noneOf(EnumDriveablePart.class);
        for (Propeller propeller : propellers)
        {
            EnumDriveablePart host = propeller.getPlanePart();
            if (host != null && host != EnumDriveablePart.CORE && host != EnumDriveablePart.BLADES && hasHealth(host) && isPartIntact(host))
                hosts.add(host);
        }
        if (hosts.isEmpty())
            return 1F;
        float total = 0F;
        for (EnumDriveablePart host : hosts)
            total += partShare(host);
        return total / hosts.size();
    }

    private boolean hasHealth(EnumDriveablePart partType)
    {
        DriveablePart part = driveableData == null ? null : driveableData.getPart(partType);
        return part != null && part.getMaxHealth() > 0F;
    }

    /**
     * @param airframeCarries
     *            whether a lost airframe takes all the lift away when damage is not progressive, as the derived flight
     *            model has it and the legacy one does not
     * @return the share of the lift the wings still make: worn wings lift less, and only a lost one used to count
     */
    private float wingLiftShare(boolean airframeCarries)
    {
        if (realisticDamage())
            return AircraftDamageModel.liftFraction(getAircraftDamage());
        if (airframeCarries && isPartDestroyed(EnumDriveablePart.AIRFRAME))
            return 0F;
        return ((isPartIntact(EnumDriveablePart.LEFT_WING) ? 1 : 0) + (isPartIntact(EnumDriveablePart.RIGHT_WING) ? 1 : 0)) * 0.5F;
    }

    /** @return the share of its power the worn engine still makes */
    private float engineThrustShare()
    {
        return realisticDamage() ? AircraftDamageModel.thrustFraction(getAircraftDamage()) : 1F;
    }

    /**
     * @return how much more the left wing lifts than the right, from -1 to 1, which rolls the aircraft over to its right;
     *         only a lost wing counts unless damage is progressive
     */
    private float wingRollImbalance()
    {
        if (realisticDamage())
            return AircraftDamageModel.rollImbalance(getAircraftDamage());
        return (isPartIntact(EnumDriveablePart.LEFT_WING) ? 0F : -1F) + (isPartIntact(EnumDriveablePart.RIGHT_WING) ? 0F : 1F);
    }

    /** @return the roll a weaker wing gives the aircraft at its speed, in degrees a tick; a ship on repulsors only hangs to that side */
    private float damageRoll(Vec3 velocity)
    {
        float imbalance = wingRollImbalance();
        if (imbalance == 0F)
            return 0F;
        ShipWreck ship = getShipWreck();
        return ship == null ? (float) (imbalance * 2D * velocity.horizontalDistance()) : ship.pull(imbalance);
    }

    /** @return the share of their authority the elevators and rudder still have, while the tail is on */
    private float tailControlShare()
    {
        return realisticDamage() ? AircraftDamageModel.tailAuthority(getAircraftDamage()) : 1F;
    }

    /**
     * @return how the aircraft comes down when it can no longer be flown at all: a fixed-wing aircraft without its tail
     *         goes into a flat spin, one without both wings drops nose first, and a helicopter without its rotor drops
     *         with its nose tucking under; {@link CrashMode#NONE} while the pilot still has something to fly it with
     */
    private CrashMode uncontrollableCrash(PlaneType type)
    {
        if (!realisticDamage() || isSupportedByGround() || isFloatingOnWater() || getPlaneMode() == EnumPlaneMode.SIXDOF)
            return CrashMode.NONE;
        CrashMode crash = AircraftDamageModel.crashMode(getAircraftDamage(), getAircraftMode());
        return switch (crash)
        {
            // A type authored to spin without its tail keeps its own spin, flown by the legacy controls.
            case FLAT_SPIN -> type.isSpinWithoutTail() ? CrashMode.NONE : crash;
            case TUMBLE -> CrashMode.DIVE;
            case ROTOR_LOSS -> getPlaneMode() == EnumPlaneMode.HELI ? crash : CrashMode.NONE;
            default -> CrashMode.NONE;
        };
    }

    /**
     * Flies a crippled aircraft that answers its controls no more, as {@link AircraftCrashPhysics} brings it down. The
     * shoot-down sequence still wears the core away and sets the airframe alight. Deterministic, so a predicting client
     * keeps in step with the server.
     */
    private Vec3 crashFlight(PlaneType type, CrashMode crash)
    {
        double gravity = 0.08D * ModCommonConfig.gravityFactor(level());
        ShipWreck ship = getShipWreck();
        if (ship != null)
            return crippledFlight(type, ship.fall(getDeltaMovement(), gravity));
        CrashMotion next = AircraftCrashPhysics.step(new CrashMotion(getDeltaMovement(), crashRotation), attitudeAt(getYaw(), getPitch(), getRoll()), crash, fallingWreckLift(), gravity,
            isWreckMirrored());
        crashRotation = next.rotation();
        AircraftCrashPhysics.Angles turned = AircraftCrashPhysics.turn(this::attitudeAt, new AircraftCrashPhysics.Angles(getYaw(), getPitch(), getRoll()), crashRotation);
        setOrientation(turned.yaw(), turned.pitch(), turned.roll());
        return crippledFlight(type, next.velocity());
    }

    /** What falling does to the aircraft besides turning it. */
    private Vec3 crippledFlight(PlaneType type, Vec3 velocity)
    {
        angularYaw = 0F;
        angularPitch = 0F;
        angularRoll = 0F;
        setThrottle(approach(getThrottle(), 0F, 0.02F));
        if (!environment().air())
            wearCore(driveableData == null ? 0F : driveableData.getPart(EnumDriveablePart.CORE).getMaxHealth() / SPACE_CRASH_TICKS);
        return getPlaneMode() == EnumPlaneMode.PLANE ? applyShootDownSequence(type, velocity, true) : velocity;
    }

    @Override
    protected CrashMode fallingWreckMode()
    {
        AircraftMode mode = getAircraftMode();
        return mode == AircraftMode.SIX_DOF ? CrashMode.TUMBLE : AircraftDamageModel.wreckMode(getAircraftDamage(), mode);
    }

    @Override
    protected float fallingWreckLift()
    {
        AircraftDamage damage = getAircraftDamage();
        if (getAircraftMode() == AircraftMode.ROTORCRAFT)
            return AircraftDamageModel.rotorLift(damage) * WRECK_ROTOR_LIFT;
        return AircraftDamageModel.liftFraction(damage);
    }

    @Override
    protected DriveableAttitude attitudeAt(float yaw, float pitch, float roll)
    {
        return new DriveableAttitude(LegacyDriveableCoordinates.modelLocalToWorldDirection(MODEL_FLIGHT_FORWARD, yaw, pitch, roll).normalize(),
            LegacyDriveableCoordinates.modelLocalToWorldDirection(MODEL_FLIGHT_UP, yaw, pitch, roll).normalize());
    }

    /**
     * An aircraft blown apart in the air may lose its tail or a wing in the same moment, which comes away as a piece of
     * its own and decides how the rest of it comes down.
     */
    @Override
    protected boolean becomeWreck()
    {
        if (blownApart && !level().isClientSide && !ShipWreck.isShip(getConfigType()) && realisticDamage() && !onGround() && !isInWater() && random.nextFloat() < BREAK_UP_CHANCE)
            tearOff(breakUpPiece());
        return super.becomeWreck();
    }

    @Nullable
    private EnumDriveablePart breakUpPiece()
    {
        List<EnumDriveablePart> candidates = new ArrayList<>();
        for (EnumDriveablePart part : getPlaneMode() == EnumPlaneMode.PLANE ? List.of(EnumDriveablePart.TAIL, EnumDriveablePart.LEFT_WING, EnumDriveablePart.RIGHT_WING)
            : List.of(EnumDriveablePart.TAIL, EnumDriveablePart.BLADES))
        {
            if (hasHealth(part) && isPartIntact(part))
                candidates.add(part);
        }
        return candidates.isEmpty() ? null : candidates.get(random.nextInt(candidates.size()));
    }

    /** Destroys the part and what it carries outright; the clients see it go and throw it clear as a piece. */
    private void tearOff(@Nullable EnumDriveablePart partType)
    {
        DriveablePart part = partType == null || driveableData == null ? null : driveableData.getPart(partType);
        if (part == null || part.isDestroyed())
            return;
        part.damage(part.getHealth() + part.getMaxHealth(), false);
        destroyedParts.add(partType);
        for (EnumDriveablePart child : partType.getChildren())
            tearOff(child);
    }

    /** @return whether the aircraft is down on the ground without its main gear, sliding on its belly */
    public boolean isOnBelly()
    {
        if (getPlaneMode() != EnumPlaneMode.PLANE || !onGround() || isInWater())
            return false;
        if (!isGearDeployed())
            return true;
        boolean anyGear = false;
        for (EnumDriveablePart wheel : MAIN_GEAR)
        {
            if (!hasHealth(wheel))
                continue;
            anyGear = true;
            if (isPartIntact(wheel))
                return false;
        }
        return anyGear;
    }

    /**
     * A belly landing: without its gear the aircraft slides to a stop on its fuselage, far sooner than it would roll,
     * and every tick of the slide scrapes a little off the airframe.
     */
    private void slideOnBelly(PlaneType type)
    {
        if (!realisticDamage() || !isOnBelly())
            return;
        Vec3 velocity = getDeltaMovement();
        double speed = velocity.horizontalDistance();
        if (speed < 1.0E-3D)
            return;
        double keep = ModPhysics.dragRetention(PlaneCrashDamage.BELLY_FRICTION_RETENTION, level());
        setDeltaMovement(velocity.x * keep, velocity.y, velocity.z * keep);
        if (!level().isClientSide)
            damageCrashPart(EnumDriveablePart.CORE, PlaneCrashDamage.bellyScrape(speed, type.getFallDamageFactor()));
    }

    /** Holed wing tanks leak: the fuel runs out of a damaged aircraft whether its engine runs or not. Server side. */
    private void leakFuel(PlaneType type)
    {
        if (level().isClientSide || !realisticDamage() || type.getFuelTankSize() <= 0F || getFuel() <= 0F || !FlansMod.teamsManager.isVehiclesNeedFuel())
            return;
        float leak = AircraftDamageModel.fuelLeakPerSecond(getAircraftDamage());
        if (leak > 0F)
            setFuel(Math.max(0F, getFuel() - leak * getFuelCapacity() / 20F));
    }

    /** @return whether the helicopter's rotor is windmilling without its engine, which lets it be flown down in autorotation */
    private boolean autorotating(@Nullable PlaneType type)
    {
        return type != null && realisticDamage() && getPlaneMode() == EnumPlaneMode.HELI && (!isEngineActive() || isEngineShotOut()) && rotorEfficiency(type) > 0F && !isSupportedByGround()
            && !isInWater();
    }

    /** @return whether the helicopter is coming down in autorotation, its rotor windmilling without the engine; either side */
    public boolean isAutorotating()
    {
        return autorotating(getPlaneType());
    }

    /** @return whether the engine has been shot to pieces, though its propellers or rotor may still be on */
    public boolean isEngineShotOut()
    {
        return realisticDamage() && AircraftDamageModel.thrustFraction(getAircraftDamage()) <= 0F;
    }

    /**
     * Only an aircraft on the ground, taxiing or parked, keeps its gear and crew out of walls by stopping.
     * In flight, terrain is struck through the collision points and the crash damage they deal.
     */
    @Override
    protected boolean usesTerrainProbes()
    {
        return super.usesTerrainProbes() && isSupportedByGround();
    }

    private void updateLandingAutomation(PlaneType type)
    {
        if (!type.isHasGear())
            setGearDeployed(true);
        if (type.isHasGear() && type.isAutoDeployLandingGearNearGround() && getThrottle() <= 0.4F && isNearGround(LANDING_APPROACH_CLEARANCE))
            deployGearForLanding();
        if (type.isHasWing() && type.isFoldWingForLand() && getThrottle() <= 0.4F && isNearGround(LANDING_APPROACH_CLEARANCE))
            extendWingsForLanding();
        updateAutomaticDoors(type);
    }

    @Override
    protected void tickClientDriveable()
    {
        predictedHover = null;
        advanceAnimations();
        tickValkyrieAnimation();
    }

    /** A parked or Sable-secured aircraft moves with its deck, and a carrier-spot catapult launch is the server's to run, so none is predicted. */
    @Override
    public boolean supportsClientPrediction()
    {
        PlaneType type = getPlaneType();
        // The quadcopter's built-up thrust lives on the server alone.
        return !isAutopilotActive() && !getFlag(FLAG_TIED_DOWN) && !isPassenger() && getCatapultTicks() == 0 && (type == null || !type.isQuadcopter());
    }

    /**
     * The first occupied passenger seat takes the flight controls while the pilot
     * seat is empty. Seat order makes the hand-off deterministic on both sides.
     * The server also asks whether they may drive, which other mods decide apart from whether they may ride.
     */
    @Override
    public boolean isMovementController(@Nullable Seat candidate)
    {
        if (super.isMovementController(candidate))
            return true;
        Seat driver = getDriverSeat();
        if (candidate == null || candidate == driver || driver != null && driver.getRiddenByEntity() != null)
            return false;
        for (Seat seat : seats)
        {
            if (seat != null && seat != driver && seat.getRiddenByEntity() instanceof Player player && canPlayerUseWithoutBinding(player, DriveableUse.DRIVE))
                return seat == candidate;
        }
        return false;
    }

    @Override
    protected int movementControlMask(@NotNull Seat seat, int mask)
    {
        return seat.isDriverSeat() ? super.movementControlMask(seat, mask) : DriveableInput.aircraftFallbackControls(mask);
    }

    @Override
    protected void tickPredictedClientDriveable()
    {
        // The predicted step has already advanced the flaps, propellers and rotors.
        tickValkyrieAnimation();
    }

    /** 1.7.10 EntityPlane: step the Valkyrie skeleton and, under throttle, fire the foot exhausts. */
    private void tickValkyrieAnimation()
    {
        PlaneType type = getPlaneType();
        if (type == null || !type.isValkyrie())
        {
            valkyrieAnimation = null;
            return;
        }
        if (valkyrieAnimation == null)
            valkyrieAnimation = new ValkyrieAnimation();
        valkyrieAnimation.tick(isWingFolded());
        if (getThrottle() > 0.2F)
        {
            emitFootExhaust(valkyrieAnimation.leftFootExhaust());
            emitFootExhaust(valkyrieAnimation.rightFootExhaust());
        }
    }

    private void emitFootExhaust(@Nullable org.joml.Vector3f local)
    {
        if (local == null)
            return;
        Vec3 position = legacyPointToWorld(new Vec3(local.x, local.y, local.z));
        for (int i = 0; i < 4; i++)
            level().addParticle(FlansModParticles.afterburnParticle.get(), position.x, position.y, position.z, 0D, 0D, 0D);
    }

    /** 1.7.10 raised a Valkyrie's wheels by 90/16 blocks in fighter mode, where its legs are stowed. */
    @Override
    protected double wheelAnchorLift()
    {
        PlaneType type = getPlaneType();
        return type != null && type.isValkyrie() && isWingFolded() ? 90D / 16D : 0D;
    }

    private void advanceAnimations()
    {
        prevPropellerAngle = propellerAngle;
        prevRotorAngle = rotorAngle;
        float animationThrottle = LegacyPlanePhysics.engineAnimationThrottle(isEngineActive(), getThrottle(), IDLE_ENGINE_ANIMATION_THROTTLE);
        propellerAngle = Mth.wrapDegrees(propellerAngle + LegacyPlanePhysics.propellerStep(animationThrottle));
        PlaneType type = getPlaneType();
        // A running rotor is governed to constant RPM: the lever sets blade
        // pitch, not shaft speed, so hover lift and control authority must not
        // fall away with the throttle. Only the engine and rotor damage change
        // the RPM the physics sees.
        boolean rotorTurning = isEngineActive() && !isEngineShotOut() && type != null && rotorEfficiency(type) > 0F;
        boolean windmilling = !rotorTurning && autorotating(type);
        if (windmilling)
        {
            // Without its engine the rotor is kept turning by the air rising through it, and slowed by the lift it gives.
            Vec3 velocity = getDeltaMovement();
            Vec3 mast = flightUpVector();
            double alongMast = velocity.dot(mast);
            rotorSpeed = HelicopterPhysics.autorotate(rotorSpeed, -alongMast, velocity.subtract(mast.scale(alongMast)).length(), getThrottle());
        }
        else
            rotorSpeed = HelicopterPhysics.spool(rotorSpeed, rotorTurning ? 1F : 0F);
        // The visible disc still quickens with the lever, between a governed
        // idle and full speed, so the animation keeps its throttle feedback.
        float animationTarget = rotorTurning ? Mth.lerp(Mth.clamp(getThrottle(), 0F, 1F), GOVERNED_ROTOR_ANIMATION_IDLE, 1F) : 0F;
        rotorAnimationSpeed = HelicopterPhysics.spool(rotorAnimationSpeed, windmilling ? rotorSpeed : animationTarget);
        previousRotorPhase = rotorPhase;
        rotorPhase += LegacyPlanePhysics.rotorStep(rotorAnimationSpeed);
        rotorAngle = HelicopterPhysics.rotorAngle(rotorPhase, rotorPhase, 1F, 1F);
        prevFlapYaw = flapYaw;
        prevFlapPitchLeft = flapPitchLeft;
        prevFlapPitchRight = flapPitchRight;
        int input = getInputMask();
        float yaw = axis(input, DriveableInput.RIGHT, DriveableInput.LEFT);
        // Banking an aircraft that is resting on its gear or its skids would
        // drive a wingtip or a rotor disc through the ground, so the roll axis
        // is locked out until it is airborne. The ailerons ease back to neutral
        // through the same flap response, so nothing snaps on touchdown.
        boolean rollLocked = isSupportedByGround();
        float pitch = isPullingUp() ? CrashPrevention.pitchControl(flightForwardVector(), flightUpVector()) : stickPitch();
        float roll = 0F;
        if (!rollLocked)
            roll = isPullingUp() ? CrashPrevention.rollControl(flightForwardVector(), flightUpVector()) : stickRoll();
        flapYaw = LegacyPlanePhysics.flap(flapYaw, yaw);
        flapPitchLeft = LegacyPlanePhysics.flap(flapPitchLeft, pitch - roll);
        flapPitchRight = LegacyPlanePhysics.flap(flapPitchRight, pitch + roll);

        // A plane that loses its tail pins the rudder hard over and spins.
        if (spinsWithoutTail())
            flapYaw = SPIN_WITHOUT_TAIL_FLAP_YAW;
    }

    /** @return what the pilot wants of the elevators, where up is positive */
    private float stickPitch()
    {
        return stick(getFlightPitchControl(), axis(getInputMask(), DriveableInput.ASCEND, DriveableInput.DESCEND));
    }

    private float stickRoll()
    {
        return stick(getFlightRollControl(), axis(getInputMask(), DriveableInput.ROLL_RIGHT, DriveableInput.ROLL_LEFT));
    }

    /**
     * Mouse packets use flap-angle units while keys use a normalised axis. Combines them as equal stick inputs, which then run through the
     * same legacy flap response, so mouse roll cannot be more than twice as fast and WASD remains fully effective in mouse mode.
     */
    private float stick(float mouse, float keys)
    {
        return isMouseControlEnabled() ? LegacyPlanePhysics.combinedControlInput(mouse, keys) : keys;
    }

    /** @return whether this aircraft can pull up by itself before it flies into the ground, switched on or not */
    public boolean hasCrashPrevention()
    {
        PlaneType type = getPlaneType();
        return type != null && type.isHasCrashPrevention() && canHover() && getPlaneMode() == EnumPlaneMode.PLANE && usesDerivedAircraftPhysics(type);
    }

    public boolean isCrashPreventionOn()
    {
        return !getFlag(FLAG_CRASH_PREVENTION_OFF);
    }

    /** @return whether it takes the stick from its pilot right now to stay clear of the ground */
    public boolean isPullingUp()
    {
        return getFlag(FLAG_PULLING_UP);
    }

    /** Does what its key asks for. Server side. */
    public void toggleCrashPrevention()
    {
        if (hasCrashPrevention())
            setFlag(FLAG_CRASH_PREVENTION_OFF, isCrashPreventionOn());
    }

    private void tickCrashPrevention(PlaneType type)
    {
        double speed = getDeltaMovement().length();
        double gain = Math.max(0D, speed - speedBefore);
        speedBefore = speed;
        if (!isCrashPreventionNeeded(type))
        {
            if (crashPrevention != null)
                crashPrevention.reset();
            setFlag(FLAG_PULLING_UP, false);
            return;
        }
        if (tickCount % CrashPrevention.CHECK_TICKS != 0)
            return;
        if (crashPrevention == null || crashPrevention.getType() != type)
            crashPrevention = new PlaneCrashPrevention(this, type);
        float tail = tailControlShare();
        CrashPrevention.Handling handling = new CrashPrevention.Handling(type.getLookUpModifier() * tail, type.getLookDownModifier() * tail, type.getRollLeftModifier(), type.getRollRightModifier(),
            type.getResolvedPhysics().rollInertiaFactor(), currentTopSpeed(type), requiredTakeoffSpeed(type));
        boolean held = getHoverState() == HoverFlight.State.STARTING || !environment().air();
        CrashPrevention.Order order = crashPrevention.look(new CrashPrevention.Flight(position(), getDeltaMovement(), new RotatedAxes(getYaw(), getPitch(), getRoll()), stickPitch(), stickRoll(),
            (flapPitchLeft + flapPitchRight) * 0.5F, (flapPitchRight - flapPitchLeft) * 0.5F, angularPitch, angularRoll, gain, held, isGearDeployed() || !type.isHasGear()), handling);
        boolean pulls = order == CrashPrevention.Order.PULL_UP;
        if (order != CrashPrevention.Order.NONE && !isPullingUp())
            PlaneAutopilot.playTone(this, true);
        setFlag(FLAG_PULLING_UP, pulls);
        if (order == CrashPrevention.Order.STOP)
            startHover();
    }

    private boolean isCrashPreventionNeeded(PlaneType type)
    {
        return isCrashPreventionOn() && hasCrashPrevention() && autopilot == null && !isHovering() && !isWalking() && !hasLanded() && !isSupportedByGround() && !onGround() && !isInWater()
            && isEngineActive() && getControllingEntity() instanceof Player && getParkingSpot() == null && isPartIntact(EnumDriveablePart.TAIL) && !uncontrollableCrash(type).falling()
            && getDeltaMovement().lengthSqr() > 1.0E-4D;
    }

    /** True while a {@code SpinWithoutTail} plane is flying with a destroyed tail. */
    private boolean spinsWithoutTail()
    {
        PlaneType type = getPlaneType();
        return type != null && type.isSpinWithoutTail() && !isPartIntact(EnumDriveablePart.TAIL);
    }

    /** A secured carrier aircraft is launched once its pilot has held the throttle forward for a moment. */
    private void armCatapult(PlaneType type)
    {
        boolean called = type.isCarrierLandable() && CarrierOperations.enabled() && isEngineActive() && hasFlightController()
            && ThrottleLeverRamp.direction(getInputMask(), DriveableInput.FORWARD, DriveableInput.BACKWARD) > 0;
        catapultHoldTicks = called ? catapultHoldTicks + 1 : 0;
        if (catapultHoldTicks < CarrierOperations.CATAPULT_HOLD_TICKS)
            return;
        catapultHoldTicks = 0;
        catapultTicks = CarrierOperations.CATAPULT_TICKS;
        releaseTieDown();
        setFlag(FLAG_CATAPULT, true);
        setThrottle(1F);
    }

    /**
     * The catapult stroke and the arrested landing of a carrier aircraft. Both act on the speed over the deck, which is
     * what {@code velocity} is while a moving deck carries the aircraft, and both run on a predicting client as well.
     */
    private Vec3 applyCarrierDeck(PlaneType type, Vec3 velocity, double takeoffSpeed)
    {
        boolean server = !level().isClientSide;
        Vec3 changed = velocity;
        if (getFlag(FLAG_CATAPULT))
        {
            Vec3 nose = flightForwardVector();
            Vec3 along = new Vec3(nose.x, 0D, nose.z);
            if (along.lengthSqr() > 1.0E-8D)
            {
                along = along.normalize();
                changed = velocity.add(along.scale(CarrierOperations.catapultStep(velocity.dot(along), takeoffSpeed)));
            }
            if (server)
            {
                setThrottle(1F);
                if (--catapultTicks <= 0)
                    setFlag(FLAG_CATAPULT, false);
            }
        }
        else if (type.isCarrierLandable() && CarrierOperations.enabled() && getThrottle() < CarrierOperations.ARREST_THROTTLE && onMovingDeck())
        {
            double speed = velocity.horizontalDistance();
            if (speed > CarrierOperations.STOPPED_SPEED)
            {
                double scale = CarrierOperations.arrestedSpeed(speed) / speed;
                changed = new Vec3(velocity.x * scale, velocity.y, velocity.z * scale);
                if (speed > CarrierOperations.LANDING_SPEED)
                    arrested = true;
            }
            else if (server && arrested && secureToDeck())
                arrested = false;
        }
        else if (wheelSupport == null || getThrottle() >= CarrierOperations.ARREST_THROTTLE)
            arrested = false;
        if (server && wheelSupport != null && changed != velocity)
            VehicleDeckContact.brace(this, wheelSupport, changed.subtract(velocity));
        return changed;
    }

    private void updateThrottle(PlaneType type)
    {
        if (isWalking())
        {
            // Its keys walk the aircraft.
            throttleRamp.advance(0, ThrottleLeverRamp.PLANE_MAX_STEP_MULTIPLIER);
            setThrottle(0F);
            updateHoverThrottle(0F);
            return;
        }
        if (isPlayerAtLever() && HoverFlight.startsEngine(getHoverState(), ThrottleLeverRamp.direction(getInputMask(), DriveableInput.FORWARD, DriveableInput.BACKWARD)))
            engineRequested = true;
        // In autorotation the collective still works: it is blade pitch, and the windmilling rotor gives it something to bite on.
        // In hover the lever sets the climb, and keeps doing so without an engine to sink with.
        boolean hoverLever = isHovering() && hoverLeverManned && isPlayerAtLever();
        boolean powered = hoverLever || hasFlightController() && (isEngineActive() && hasWorkingPropeller(type) || autorotating(type));
        float throttle = getThrottle();
        // Holding the lever moves it progressively faster; a tap is still the
        // authored fine step. Released or reversed, the ramp starts over.
        int direction = powered ? ThrottleLeverRamp.direction(getInputMask(), DriveableInput.FORWARD, DriveableInput.BACKWARD) : 0;
        float step = throttleRamp.advance(direction, ThrottleLeverRamp.PLANE_MAX_STEP_MULTIPLIER);
        if (direction > 0)
            throttle += 0.002F * step;
        else if (direction < 0)
            throttle -= 0.005F * step;

        if (!powered)
            throttle = approach(throttle, 0F, 0.008F);
        if (isUnderWater() && !type.isWorksUnderWater())
            throttle = 0F;
        float before = getThrottle();
        if (hoverLever)
            throttle = moveHoverLever(before, throttle, direction);
        setThrottle(throttle);
        updateHoverThrottle(before);
    }

    /** A live pilot or an autonomous controller can fly an aircraft. */
    protected boolean hasFlightController()
    {
        return isUnderCommand() || hasRider();
    }

    private float effectivePropellerThrottle(PlaneType type, float throttle)
    {
        return type.isNewFlightControl() ? throttle : LegacyPlanePhysics.propellerThrottle(throttle, intactPropellerFraction(type.getPropellers()));
    }

    /** Records gravity a fixed-wing or marine step applies this tick, so flotation can carry it, and returns it. */
    private double weight(double gravity)
    {
        flightWeight += gravity;
        return gravity;
    }

    private Vec3 fixedWingPhysics(PlaneType type)
    {
        Vec3 current = getDeltaMovement();
        // Precedence: a hull afloat is a ship before it is anything else, then a
        // complete real-world profile, then the legacy NewFlightControl experiment,
        // then the legacy flight model. Helicopter, VTOL and six-DOF craft are
        // untouched by the new paths.
        if (!ModCommonConfig.forceLegacyPlanePhysics() && type.getResolvedPhysics().hasMarineProfile() && isFloatingOnWater())
            return marinePhysics(type, type.getResolvedPhysics(), current);
        if (!ModCommonConfig.forceLegacyPlanePhysics() && type.getResolvedPhysics().hasAircraftProfile())
            return derivedFixedWingPhysics(type, type.getResolvedPhysics(), current);
        applyLegacyControls(type, current);
        if (type.getPropellers().isEmpty())
            return current.add(0D, -weight(ModPhysics.gravity(LegacyPlanePhysics.GRAVITY, level())), 0D);

        float throttle = isEngineActive() && hasWorkingPropeller(type) ? getThrottle() : 0F;
        float effectiveThrottle = effectivePropellerThrottle(type, throttle);
        float engine = engineThrustShare() * legacyAfterburnerShare(type);
        float thrust = LegacyPlanePhysics.thrust(effectiveThrottle, type.getMaxThrottle(), type.getMaxNegativeThrottle(), type.getMaxThrottleInWater(), getEngineSpeed(), isUnderWater()) * engine;
        float drag = Math.max(0F, LegacyPlanePhysics.drag(type.getDrag()) - (float) Math.sqrt(angularYaw * angularYaw + angularPitch * angularPitch + angularRoll * angularRoll) / 100F);
        double speed = Math.min(current.length(), type.isNewFlightControl() ? type.getMaxSpeed() : 2D);
        Vec3 forward = flightForwardVector();
        double wingAirspeed = LegacyPlanePhysics.forwardAirspeed(current.x, current.y, current.z, forward.x, forward.y, forward.z);
        double newSpeed = type.isNewFlightControl()
            ? speed + throttle * engine * type.getMaxThrust() / Math.max(1F, type.getMass()) * type.getPropellers().stream().filter(propeller -> isPartIntact(propeller.getPlanePart())).count()
            : speed + thrust * 2F;
        double correction = Mth.clamp(2D * Math.abs(effectiveThrottle), 0D, 1.5D);
        Vec3 velocity = current.scale(1D - correction).add(forward.scale(correction * newSpeed));

        double wings = wingLiftShare(false);
        double lift = type.isNewFlightControl() ? type.getLift() * wingAirspeed * wingAirspeed * 0.5D * type.getWingArea() * wings : wingAirspeed * wingAirspeed * wings;
        lift *= Math.abs(flightUpVector().y);
        double gravity = weight(ModPhysics.gravity(LegacyPlanePhysics.GRAVITY, level()));
        lift = Math.min(lift, LegacyPlanePhysics.GRAVITY);
        velocity = velocity.add(0D, lift - gravity, 0D);
        if (onGround() && velocity.y <= 0D)
            velocity = new Vec3(velocity.x, -0.01D, velocity.z);
        velocity = new Vec3(velocity.x * ModPhysics.dragRetention(drag, level()), velocity.y * ModPhysics.dragRetention(velocity.y < 0D && drag < 1F ? 0.999D : drag, level()),
            velocity.z * ModPhysics.dragRetention(drag, level()));
        double brakeSpeed = velocity.length();
        if (brakeSpeed > 0D)
        {
            double loss = VehiclePhysicsUnits.metresPerSecondSquaredToBlocksPerTickSquared(
                airBrakeDecelerationMs2(type, VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(brakeSpeed))
                    + landingFlapDecelerationMs2(type, VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(brakeSpeed)));
            velocity = velocity.scale(Math.max(0D, brakeSpeed - loss) / brakeSpeed);
        }
        if (LegacyPlanePhysics.foldedWingsBrake(type.getMode(), isWingFolded()))
            velocity = velocity.multiply(ModPhysics.dragRetention(0.98D, level()), 1D, ModPhysics.dragRetention(0.98D, level()));
        if (!hasFlightController())
            velocity = velocity.multiply(ModPhysics.dragRetention(emptyDrag(type), level()), ModPhysics.dragRetention(0.98D, level()), ModPhysics.dragRetention(emptyDrag(type), level()));
        if (type.isNewFlightControl())
            velocity = applyShootDownSequence(type, velocity);
        applyLegacyTurbulence(type.isNewFlightControl() ? speed : velocity.length(), type.isNewFlightControl());
        return velocity;
    }

    /**
     * 1.7.10 FlightController shook the airframe with a small random attitude kick
     * every tick: legacy-model planes above 2 blocks per tick, NewFlightControl planes
     * only in a band just below it, their "sound barrier". On the wheels the ground
     * contact owns the attitude, so the runway run is left alone.
     */
    private void applyLegacyTurbulence(double speed, boolean newFlightControl)
    {
        boolean buffeting = newFlightControl
            ? speed > LegacyPlanePhysics.SOUND_BARRIER_BUFFET_MIN && speed < LegacyPlanePhysics.SOUND_BARRIER_BUFFET_MAX
            : speed > LegacyPlanePhysics.HIGH_SPEED_TURBULENCE;
        // Random kicks cannot be predicted; a predicting driver receives the server's.
        if (!buffeting || isSupportedByGround() || level().isClientSide)
            return;
        axes.rotateLocalPitch(LegacyPlanePhysics.turbulenceKick(random.nextFloat()));
        axes.rotateLocalYaw(LegacyPlanePhysics.turbulenceKick(random.nextFloat()));
        axes.rotateLocalRoll(LegacyPlanePhysics.turbulenceKick(random.nextFloat()));
        setOrientation(axes.getYaw(), axes.getPitch(), axes.getRoll());
    }

    /**
     * 1.7.10 NewFlightControl's shoot-down sequence ("doomsday", by LabJac). A lost
     * airframe noses the plane into a dive with the throttle cut; a lost tail or wing
     * sends it pitching or rolling away. Each lost surface drags the plane down and
     * wears the core away every tick, and the wreck burns and explodes as the count
     * rises, so a crippled plane is lost even if it never touches the ground.
     * <p>
     * Deliberate differences from 1.7.10: a lost right wing sinks the plane like the
     * other surfaces, where 1.7.10 added lift instead, and the sequence ends once
     * every surface is repaired rather than burning on forever.
     */
    private Vec3 applyShootDownSequence(PlaneType type, Vec3 velocity)
    {
        return applyShootDownSequence(type, velocity, false);
    }

    /**
     * {@code derivedModel} adapts the sequence to the real-world flight model, which
     * already takes the lift and control of a lost wing or tail away physically:
     * there the lost surfaces only add the core wear, fire and explosions, without
     * the legacy extra sink and attitude kicks. A lost airframe still cuts the
     * throttle and noses the plane into a dive. The sequence pauses while the plane
     * rests on the ground, so a damaged aircraft that lands is not burnt away.
     */
    private Vec3 applyShootDownSequence(PlaneType type, Vec3 velocity, boolean derivedModel)
    {
        // Nothing throws a ship about that repulsors hold up; it only burns.
        boolean steady = derivedModel || ShipWreck.isShip(type);
        boolean airframeLost = isPartDestroyed(EnumDriveablePart.AIRFRAME);
        boolean tailLost = isPartDestroyed(EnumDriveablePart.TAIL);
        boolean leftWingLost = isPartDestroyed(EnumDriveablePart.LEFT_WING);
        boolean rightWingLost = isPartDestroyed(EnumDriveablePart.RIGHT_WING);
        if (!airframeLost && !tailLost && !leftWingLost && !rightWingLost)
        {
            shootDownTicks = 0;
            lostFlightSurface = false;
            return velocity;
        }
        if (derivedModel && isSupportedByGround())
            return velocity;

        axes.setAngles(getYaw(), getPitch(), getRoll());
        int lostSurfaces = 0;
        if (airframeLost)
        {
            ++lostSurfaces;
            setThrottle(0F);
            if (axes.getRoll() > 0.1F)
                axes.rotateLocalRoll(-5F);
            if (axes.getRoll() < -0.1F)
                axes.rotateLocalRoll(5F);
            ++shootDownTicks;
            if (axes.getPitch() < 35F)
                axes.rotateLocalPitch(-0.05F * shootDownTicks);
            wearCore(1F);
        }
        if (tailLost)
        {
            ++lostSurfaces;
            advanceShootDown();
            if (!steady)
                axes.rotateLocalPitch(type.getLookUpModifier() / 2F);
        }
        if (leftWingLost)
        {
            ++lostSurfaces;
            advanceShootDown();
            if (!steady)
                axes.rotateLocalRoll(type.getRollRightModifier());
        }
        if (rightWingLost)
        {
            ++lostSurfaces;
            advanceShootDown();
            if (!steady)
                axes.rotateLocalRoll(-type.getRollLeftModifier() / 15F);
        }
        setOrientation(axes.getYaw(), axes.getPitch(), axes.getRoll());
        spawnShootDownEffects();
        if (derivedModel)
            return velocity;
        return velocity.add(0D, -ModPhysics.gravity(LegacyPlanePhysics.GRAVITY * lostSurfaces, level()), 0D);
    }

    /** A lost tail or wing: count towards the end, capped as in 1.7.10, and wear the core. */
    private void advanceShootDown()
    {
        lostFlightSurface = true;
        if (shootDownTicks < SHOOT_DOWN_TICK_CAP)
            ++shootDownTicks;
        if (shootDownTicks >= SHOOT_DOWN_TICK_CAP)
            wearCore(1F);
        wearCore(1F);
    }

    private void wearCore(float amount)
    {
        damagePart(EnumDriveablePart.CORE, amount, level().damageSources().generic());
    }

    private boolean isPartDestroyed(EnumDriveablePart part)
    {
        DriveablePart state = driveableData == null ? null : driveableData.getPart(part);
        return state != null && state.isDestroyed();
    }

    /** The fire, smoke and explosion schedule of the 1.7.10 sequence, around the plane origin. */
    private void spawnShootDownEffects()
    {
        if (level().isClientSide)
            return;
        int ticks = shootDownTicks;
        if (ticks >= 100)
        {
            shootDownParticle(FlanParticles.LARGE_EXPLODE, 0D, 1D, 0D);
            shootDownParticle(FlanParticles.LARGE_SMOKE, 0D, 0D, 0D);
        }
        if (ticks >= 20)
        {
            shootDownParticle(FlanParticles.FM_FLAME, 0D, 0D, 1D);
            shootDownParticle(FlanParticles.FM_FLAME, 0D, 3D, -0.7D);
            shootDownParticle(FlanParticles.FM_FLAME, 0D, 1D, 1.3D);
        }
        if (ticks >= 100)
        {
            shootDownParticle(FlanParticles.LARGE_SMOKE, 0D, 1.5D, 0.5D);
            shootDownParticle(FlanParticles.LAVA, 0D, 1D, -0.5D);
            shootDownParticle(FlanParticles.LAVA, 0D, 0D, 0.5D);
            shootDownParticle(FlanParticles.LAVA, 0D, -0.5D, -2D);
            shootDownParticle(FlanParticles.FM_FLAME, 0D, 1D, 0D);
        }
        if (ticks == 5 || ticks == 100)
            shootDownParticle(FlanParticles.HUGE_EXPLOSION, 0D, 1D, 0D);
        if (ticks == 18 || ticks == 30)
            shootDownParticle(FlanParticles.LARGE_EXPLODE, 0D, 1D, 0D);
        if (lostFlightSurface && (ticks == 700 || ticks == 720 || ticks == 725 || ticks == 740 || ticks == 748))
            shootDownParticle(FlanParticles.HUGE_EXPLOSION, 0D, 1D, 0D);
    }

    private void shootDownParticle(String particle, double x, double y, double z)
    {
        PacketHandler.sendToAllAround(new PacketParticle(particle, getX() + x, getY() + y, getZ() + z, 0D, 0D, 0D), getX(), getY(), getZ(), SHOOT_DOWN_EFFECT_RANGE, level().dimension());
    }

    /**
     * Fixed-wing flight derived from real-world data.
     *
     * <p>
     * Thrust comes from the authored kilonewtons, or from shaft power through
     * a propeller efficiency. Drag is calibrated so that full thrust exactly
     * balances at the authored top speed, which makes {@code RealMaxSpeedKmh}
     * authoritative without needing a separate clamp. Lift is derived from wing
     * loading: the wing carries the aircraft at and above its reference airspeed
     * and falls off with the square of speed below it, so a heavy wing sinks
     * without a hard stall threshold. {@code RealClimbRateMs} enters only as a
     * cap on how much excess lift may be converted into a sustained climb.
     */
    private Vec3 derivedFixedWingPhysics(PlaneType type, ResolvedVehiclePhysics physics, Vec3 current)
    {
        double speedScale = ModCommonConfig.realisticSpeedScale(physics.category());
        double terminalBlocksPerTick = topSpeedBlocksPerTick(physics, speedScale);
        applyDerivedControls(type, physics, current, terminalBlocksPerTick);

        if (type.getPropellers().isEmpty())
            return current.add(0D, -weight(ModPhysics.gravity(VehiclePhysicsConstants.DERIVED_FLIGHT_GRAVITY_BLOCKS_PER_TICK2, level())), 0D);

        float throttle = isEngineActive() && hasWorkingPropeller(type) ? Math.max(0F, getThrottle()) : 0F;
        // On the wheels the aircraft rolls along its nose and neither gravity
        // nor the wing may steer it. Measuring airspeed in three dimensions is
        // right in flight, but on the ground the constant downward term would be
        // fed back into forward motion by the alignment below, which is what
        // made a parked aircraft creep away on its own.
        boolean rolling = isSupportedByGround();
        double airspeedBlocksPerTick = rolling ? current.horizontalDistance() : current.length();
        double airspeedMs = VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(airspeedBlocksPerTick);
        double terminalMs = VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(terminalBlocksPerTick);
        Vec3 forward = flightForwardVector();
        double wingAirspeedBlocksPerTick = LegacyPlanePhysics.forwardAirspeed(current.x, current.y, current.z, forward.x, forward.y, forward.z);
        double wingAirspeedMs = VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(wingAirspeedBlocksPerTick);

        double powerKw = physics.effectivePowerWatts() / VehiclePhysicsUnits.WATTS_PER_KILOWATT;
        double thrustKn = physics.effectiveThrustKn();
        double propellerFraction = intactPropellerFraction(type.getPropellers());
        double referenceThrust = AircraftPerformancePhysics.thrustNewtons(thrustKn, powerKw, terminalMs, terminalMs);
        // The lever meters power at the default exponent of one; the config can
        // bend it toward a speed-linear response instead.
        double throttleDemand = AircraftPerformancePhysics.throttleThrustFactor(throttle, ModCommonConfig.realisticAircraftThrottleResponse());
        double afterburnerShare = derivedAfterburnerShare(type, thrustKn, powerKw);
        double thrustNewtons = AircraftPerformancePhysics.thrustNewtons(thrustKn * afterburnerShare, powerKw * afterburnerShare, airspeedMs, terminalMs) * throttleDemand * propellerFraction * engineThrustShare();

        // The angle between the nose and the flight path is the angle of attack
        // the model otherwise lacks, so it is what decides how hard the wing is
        // being worked: hands off it asks for one g, a pull asks for more.
        Float climbRate = physics.source().aircraft().climbRateMs();
        double excessAllowance = AircraftPerformancePhysics.maxExcessLiftFraction(climbRate == null ? 0D : climbRate, terminalMs);
        // On the wheels the path is the runway, whatever the suspension is
        // doing vertically, so rotating the nose is what unsticks the aircraft.
        double flightPathY;
        if (rolling)
        {
            flightPathY = 0D;
        }
        else
        {
            if (airspeedBlocksPerTick > 1.0E-6D)
                flightPathY = current.y / airspeedBlocksPerTick;
            else
                flightPathY = forward.y;
        }
        double loadFactor = AircraftPerformancePhysics.commandedLoadFactor(forward.y, flightPathY, excessAllowance);

        // A broken airframe carries no load, whatever is left of the wings.
        double wings = wingLiftShare(true);
        double referenceSpeedMs = physics.referenceSpeedMs(speedScale, ModCommonConfig.realisticAircraftReferenceSpeedScale());
        // What the wing can make at this speed, which is what decides whether it
        // is flying at all. It is deliberately not clamped to the commanded load
        // factor: the alignment blend below reads it as how hard the wing bites.
        double liftFraction = AircraftPerformancePhysics.liftFraction(wingAirspeedMs, referenceSpeedMs) * wings;

        Float wingSpan = physics.source().aircraft().effectiveWingSpanM();
        Float wingArea = physics.source().aircraft().effectiveWingAreaM2();
        // Induced drag is the price of lift actually made, measured against the same
        // scaled reference speed as the lift, so a nose-up tail-dragger rolling
        // slowly is not charged for lift its wing has not built yet.
        double inducedSpan = AircraftPerformancePhysics.inducedDragSpanM(wingSpan == null ? 0D : wingSpan, flightMassKg(physics), wingArea == null ? 0D : wingArea, referenceSpeedMs);
        double accelerationMs2 = AircraftPerformancePhysics.accelerationMs2(thrustNewtons, flightMassKg(physics), airspeedMs, terminalMs, referenceThrust, inducedSpan,
            throttleDemand * propellerFraction, AircraftPerformancePhysics.inducedLoadFactor(loadFactor, liftFraction), ModCommonConfig.dragFactor(level()));
        accelerationMs2 = Math.max(-VehiclePhysicsConstants.MAX_DERIVED_ACCELERATION_MS2,
            accelerationMs2 - ModPhysics.dragForce(AircraftPerformancePhysics.maneuverDecelerationMs2(airspeedMs, angularYaw, angularPitch, angularRoll), level()));
        if (rolling)
            accelerationMs2 -= AircraftPerformancePhysics.groundDecelerationMs2(throttleDemand);
        // Air brakes apply the stronger of physical drag and configured assist;
        // both increase with speed and vanish at a standstill.
        accelerationMs2 -= airBrakeDecelerationMs2(type, airspeedMs);
        accelerationMs2 -= landingFlapDecelerationMs2(type, airspeedMs);
        double newSpeed = Math.max(0D, airspeedBlocksPerTick + VehiclePhysicsUnits.metresPerSecondSquaredToBlocksPerTickSquared(accelerationMs2));
        newSpeed = Math.min(newSpeed, terminalBlocksPerTick * (type.isSupersonic() ? SUPERSONIC_NEVER_EXCEED : 1D));
        // A closed throttle below walking pace on the ground is parked. Without
        // this floor the deceleration tail leaves a permanent crawl.
        if (rolling && throttleDemand <= 0D && VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(newSpeed) < VehiclePhysicsConstants.GROUND_PARKING_SPEED_MS)
            newSpeed = 0D;

        Vec3 velocity;
        if (rolling)
        {
            // Rolling on the wheels: the aircraft tracks its nose in the
            // horizontal plane only, and the vertical axis is left entirely to
            // gravity, lift and the suspension.
            Vec3 heading = new Vec3(forward.x, 0D, forward.z);
            heading = heading.lengthSqr() > 1.0E-8D ? heading.normalize() : new Vec3(current.x, 0D, current.z);
            heading = heading.lengthSqr() > 1.0E-8D ? heading.normalize() : Vec3.ZERO;
            velocity = heading.scale(newSpeed).add(0D, current.y, 0D);
        }
        else
        {
            // Velocity swings toward the nose in proportion to how much the wing
            // is actually biting, so a stalled aircraft keeps its old momentum
            // and mushes rather than pointing wherever the pilot aims.
            // One that starts from its hover has no momentum of its own yet, and all of its thrust counts.
            double alignment = getHoverState() == HoverFlight.State.STARTING ? 1D : Mth.clamp(0.12D + 0.6D * liftFraction, 0.05D, 0.85D);
            velocity = current.scale(1D - alignment).add(forward.scale(alignment * newSpeed));
        }

        // The wing supplies what it is asked for, up to what it can actually
        // make, and only the vertical share survives a bank or a steep attitude.
        double gravity = weight(ModPhysics.gravity(VehiclePhysicsConstants.DERIVED_FLIGHT_GRAVITY_BLOCKS_PER_TICK2, level()));
        double lift = Math.min(loadFactor, liftFraction) * VehiclePhysicsConstants.DERIVED_FLIGHT_GRAVITY_BLOCKS_PER_TICK2 * Math.abs(flightUpVector().y);
        velocity = velocity.add(0D, lift - gravity, 0D);
        // Applying lift on the world vertical leaks a component along the flight
        // path. A real wing has none: lift is perpendicular to the relative wind
        // and does no work. Removing the leak leaves gravity as the only force
        // here that may change speed, so a climb costs exactly the height it
        // buys and a dive pays it back.
        double pathSpeed = velocity.length();
        if (pathSpeed > 1.0E-6D)
        {
            double leak = AircraftPerformancePhysics.liftWorkAlongPath(lift, velocity.y, pathSpeed);
            velocity = velocity.subtract(velocity.scale(leak / pathSpeed));
        }
        if (onGround() && velocity.y <= 0D)
            velocity = new Vec3(velocity.x, -0.01D, velocity.z);
        // Retained legacy trims: folded wings and an unoccupied airframe still
        // add drag, because neither is expressible in the real-world data.
        if (LegacyPlanePhysics.foldedWingsBrake(type.getMode(), isWingFolded()))
            velocity = velocity.multiply(ModPhysics.dragRetention(0.98D, level()), 1D, ModPhysics.dragRetention(0.98D, level()));
        if (!hasFlightController())
            velocity = velocity.multiply(ModPhysics.dragRetention(emptyDrag(type), level()), ModPhysics.dragRetention(0.98D, level()), ModPhysics.dragRetention(emptyDrag(type), level()));
        velocity = applyShootDownSequence(type, velocity, true);
        return velocity;
    }

    /**
     * Eases a landed aircraft back into its initial resting pose.
     * Terrain alignment has already run for this tick, so this is deliberately
     * slower than the suspension response and cannot produce a visible snap.
     */
    private void recoverLandingAttitude()
    {
        float pitch = LegacyPlanePhysics.landingAttitudeAngle(getPitch(), getInitialPlacementPitch());
        float roll = LegacyPlanePhysics.landingAttitudeAngle(getRoll(), 0F);
        setOrientation(getYaw(), pitch, roll);
        angularPitch *= 0.8F;
        angularRoll *= 0.8F;
    }

    /**
     * Attitude integration for the derived model. Control authority is
     * normalised against the aircraft's own terminal speed rather than the
     * legacy fixed breakpoints, and the slew rate is scaled by a roll inertia
     * factor derived from wing span and mass. The authored pitch, yaw and roll
     * modifiers are retained unchanged as handling trims.
     */
    private void applyDerivedControls(PlaneType type, ResolvedVehiclePhysics physics, Vec3 velocity, double terminalBlocksPerTick)
    {
        float pitchControl = (flapPitchLeft + flapPitchRight) * 0.5F;
        float rollControl = (flapPitchRight - flapPitchLeft) * 0.5F;
        float authority = AircraftPerformancePhysics.normalizedControlAuthority(velocity.length(), terminalBlocksPerTick) * overloadAuthority(type);
        Vec3 forward = flightForwardVector();
        float levelingAuthority = AircraftPerformancePhysics.normalizedControlAuthority(LegacyPlanePhysics.forwardAirspeed(velocity.x, velocity.y, velocity.z, forward.x, forward.y, forward.z),
            terminalBlocksPerTick);
        LegacyPlanePhysics.ControlRates rates = LegacyPlanePhysics.derivedControlRates(authority, flapYaw, pitchControl, rollControl, type.getTurnLeftModifier(), type.getTurnRightModifier(),
            type.getLookUpModifier(), type.getLookDownModifier(), type.getRollLeftModifier(), type.getRollRightModifier());
        float yawRate = rates.yaw();
        if (applyNavalYaw(type, yawRate))
            return;
        float pitchRate = rates.pitch();
        float rollRate = rates.roll() + passiveRollLevelingRate(type, levelingAuthority);
        if (!isPartIntact(EnumDriveablePart.TAIL) && !spinsWithoutTail())
        {
            yawRate = 0F;
            pitchRate = 0F;
        }
        else if (isPartIntact(EnumDriveablePart.TAIL))
        {
            // A shot-up tail answers the stick more slowly.
            yawRate *= tailControlShare();
            pitchRate *= tailControlShare();
        }
        // The stronger wing rolls the aircraft over toward the weaker one, fully once a wing is gone.
        rollRate += damageRoll(velocity);

        float response = physics.rollInertiaFactor();
        angularYaw = LegacyPlanePhysics.approachMomentum(angularYaw, yawRate, response);
        angularPitch = LegacyPlanePhysics.approachMomentum(angularPitch, pitchRate, response);
        angularRoll = LegacyPlanePhysics.approachMomentum(angularRoll, rollRate, response);
        angularYaw = groundSteeringYaw(type, velocity, angularYaw);
        axes.rotateLocalYaw(angularYaw);
        axes.rotateLocalPitch(angularPitch);
        axes.rotateLocalRoll(-angularRoll);
        measureOverload(type, velocity);
        applyOverspeedShudder(velocity.length(), terminalBlocksPerTick * (type.isSupersonic() ? SUPERSONIC_NEVER_EXCEED : 1D));
        // A wing that has run out of speed stops holding the nose up. Simulation
        // pitch is negative nose-up, so the correction is added, and it is only
        // ever a bias back toward level: the pilot keeps full authority.
        // While its hover still carries it, the nose stays where it was pointed.
        if (getHoverState() != HoverFlight.State.STARTING)
            recoverFromStall(physics, velocity);
        angularYaw *= (float) ModPhysics.dragRetention(0.99D, level());
        angularPitch *= (float) ModPhysics.dragRetention(0.99D, level());
        angularRoll *= (float) ModPhysics.dragRetention(0.99D, level());
    }

    private void recoverFromStall(ResolvedVehiclePhysics physics, Vec3 velocity)
    {
        Vec3 adjustedForward = flightForwardVector();
        float pitch = axes.getPitch() + AircraftPerformancePhysics.stallRecoveryPitchDegrees(
            VehiclePhysicsUnits.blocksPerTickToMetresPerSecond(LegacyPlanePhysics.forwardAirspeed(velocity.x, velocity.y, velocity.z, adjustedForward.x, adjustedForward.y, adjustedForward.z)),
            physics.referenceSpeedMs(ModCommonConfig.realisticSpeedScale(physics.category()), ModCommonConfig.realisticAircraftReferenceSpeedScale()), axes.getPitch());
        setOrientation(axes.getYaw(), pitch, axes.getRoll());
    }

    public float getRotorRenderAngle(float partialTick, float speedRatio)
    {
        return HelicopterPhysics.rotorAngle(previousRotorPhase, rotorPhase, partialTick, speedRatio);
    }

    private Vec3 helicopterPhysics(PlaneType type)
    {
        Vec3 current = getDeltaMovement();
        boolean autorotating = autorotating(type);
        float rotorFraction = rotorEfficiency(type) * rotorLiftShare(autorotating);
        // In autorotation the lever still sets the blade pitch; the windmilling rotor supplies the speed.
        float throttle = isEngineActive() || autorotating ? getThrottle() : 0F;
        float thrust = LegacyPlanePhysics.thrust(1F, type.getMaxThrottle(), type.getMaxNegativeThrottle(), type.getMaxThrottleInWater(), getEngineSpeed(), isUnderWater()) * 2F;
        ResolvedVehiclePhysics resolved = type.getResolvedPhysics();
        RealWorldVehicleSpec spec = ModCommonConfig.forceLegacyPlanePhysics() ? RealWorldVehicleSpec.EMPTY : resolved.source();
        HelicopterPhysics.Performance performance = HelicopterPhysics.resolve(spec, thrust, type.getDrag(), ModCommonConfig.realisticSpeedScale(resolved.category()));
        applyHelicopterControls(type, rotorFraction, performance);
        Vec3 velocity = HelicopterPhysics.step(current, flightUpVector(), performance, throttle, rotorSpeed, rotorFraction, ModCommonConfig.gravityFactor(level()), ModCommonConfig.dragFactor(level()));
        if (autorotating)
            return HelicopterPhysics.autorotationDrag(velocity, rotorSpeed);
        // The hold flies the collective for the pilot, so it needs one aboard and a working rotor.
        if (isHoverHoldEngaged() && hasHoverHold() && getPlaneMode() == EnumPlaneMode.HELI && getControllingEntity() != null && isEngineActive() && isPartIntact(EnumDriveablePart.BLADES))
            return HoverHold.hold(velocity, entityData.get(DATA_HOVER_ALTITUDE) - getY());
        return velocity;
    }

    /**
     * The Labjac quadcopter, by the stick's meaning rather than its keys: the pitch stick flies it forward and back, the roll stick
     * strafes, the throttle climbs and sinks, and the rudder or the mouse turns it; in mouse flight the mouse also tilts its nose.
     */
    private Vec3 quadcopterPhysics(PlaneType type)
    {
        boolean powered = hasFlightController() && isEngineActive() && isPartIntact(EnumDriveablePart.CORE);
        int input = getInputMask();
        boolean mouse = isMouseControlEnabled();
        float yaw = axis(input, DriveableInput.RIGHT, DriveableInput.LEFT) + (mouse ? getFlightRollControl() / QUADCOPTER_MOUSE_RANGE : 0F);
        float pitch = mouse ? getFlightPitchControl() / QUADCOPTER_MOUSE_RANGE : 0F;
        QuadcopterPhysics.Controls controls = new QuadcopterPhysics.Controls(axis(input, DriveableInput.DESCEND, DriveableInput.ASCEND),
            axis(input, DriveableInput.ROLL_RIGHT, DriveableInput.ROLL_LEFT), axis(input, DriveableInput.FORWARD, DriveableInput.BACKWARD), Mth.clamp(yaw, -1F, 1F), pitch);
        Vec3 front = flightForwardVector();
        float pitchNow = QuadcopterPhysics.pitchUp(front);
        float rollNow = QuadcopterPhysics.rollRight(front, flightUpVector());
        QuadcopterPhysics.Step step = QuadcopterPhysics.step(quadcopterState, type.getQuadcopterProfile(), controls,
            new QuadcopterPhysics.Flight(powered, !onGround(), getDeltaMovement(), front, pitchNow, rollNow, ModCommonConfig.gravityFactor(level())));
        // Level the airframe, turn it and set its new attitude, through the local rotations the helicopter controls use.
        axes.rotateLocalRoll(rollNow);
        axes.rotateLocalPitch(-pitchNow);
        axes.rotateLocalYaw(step.yawRight());
        axes.rotateLocalPitch(step.pitchUp());
        axes.rotateLocalRoll(-step.rollRight());
        setOrientation(axes.getYaw(), axes.getPitch(), axes.getRoll());
        angularYaw = 0F;
        angularPitch = 0F;
        angularRoll = 0F;
        setThrottle(powered ? 1F : 0F);
        return step.velocity();
    }

    /** @return the share of its lift the holed rotor still makes, and the hit engine still drives it to while it runs */
    private float rotorLiftShare(boolean autorotating)
    {
        if (!realisticDamage())
            return 1F;
        AircraftDamage damage = getAircraftDamage();
        return AircraftDamageModel.rotorLift(damage) * (autorotating ? 1F : AircraftDamageModel.thrustFraction(damage));
    }

    private void applyHelicopterControls(PlaneType type, float rotorFraction, HelicopterPhysics.Performance performance)
    {
        // Rotor control authority exists at hover, independent of airspeed. The
        // legacy directional modifiers still describe the pilot's control rates.
        float authority = rotorSpeed * rotorSpeed * rotorFraction * (float) Math.min(1D, performance.maximumLift() / HelicopterPhysics.GRAVITY);
        LegacyPlanePhysics.ControlRates rates = LegacyPlanePhysics.controlRates(EnumPlaneMode.HELI, 0F, 0F, 0.5F, flapYaw, (flapPitchLeft + flapPitchRight) * 0.5F,
            (flapPitchRight - flapPitchLeft) * 0.5F, type.getTurnLeftModifier(), type.getTurnRightModifier(), type.getLookUpModifier(), type.getLookDownModifier(), type.getRollLeftModifier(),
            type.getRollRightModifier());
        float tailEfficiency = isPartIntact(EnumDriveablePart.TAIL) ? intactPropellerFraction(type.getHeliTailPropellers()) : 0F;
        if (realisticDamage())
            tailEfficiency *= AircraftDamageModel.tailRotorAuthority(getAircraftDamage());
        // Explicit multi-rotor craft without a tail rotor cancel their own torque.
        boolean needsTail = !type.getHeliTailPropellers().isEmpty() || type.getHeliPropellers().size() == 1 && type.getResolvedPhysics().source().aircraft().effectiveRotorCount() == 1;
        float yaw = rates.yaw();
        if (needsTail)
            yaw = yaw * tailEfficiency + 10F * Math.max(0F, getThrottle()) * (1F - tailEfficiency);
        float response = type.getResolvedPhysics().hasAircraftProfile() && !ModCommonConfig.forceLegacyPlanePhysics() ? 1F / type.getResolvedPhysics().rollInertiaFactor() : 1F;
        float roll = rates.roll() * authority + passiveRollLevelingRate(type, authority);
        angularYaw = LegacyPlanePhysics.approachMomentum(angularYaw, yaw * authority, response);
        // At zero collective the skids or gear support the airframe. Clear any
        // stored pitch momentum too, so touchdown cannot keep tipping it over.
        angularPitch = getThrottle() <= 0F && isSupportedByGround() ? 0F : LegacyPlanePhysics.approachMomentum(angularPitch, rates.pitch() * authority, response);
        angularRoll = LegacyPlanePhysics.approachMomentum(angularRoll, roll, response);
        angularYaw = groundSteeringYaw(type, getDeltaMovement(), angularYaw);
        axes.rotateLocalYaw(angularYaw);
        axes.rotateLocalPitch(angularPitch);
        axes.rotateLocalRoll(-angularRoll);
        setOrientation(axes.getYaw(), axes.getPitch(), axes.getRoll());
        angularYaw *= (float) ModPhysics.dragRetention(0.95D, level());
        angularPitch *= (float) ModPhysics.dragRetention(0.95D, level());
        angularRoll *= (float) ModPhysics.dragRetention(0.95D, level());
    }

    /**
     * Strikes a turning main rotor against every block its disc reaches into.
     *
     * <p>
     * The {@code blades} part box is the rotor's hitbox, taken as a disc
     * spanning the box and as thick as the box is tall. Only the hull's compact
     * entity box collides with terrain, so without this a rotor passes through
     * hillsides and trees. Unlike the collision point sweep a strike does not
     * need the airframe to be moving, because the blades are. The consequences
     * land in the same tick: rotor speed, and with it lift and control
     * authority, is lost, the airframe is thrown toward the struck side of the
     * disc and the rotor's momentum spins the fuselage. A hard enough strike
     * destroys the blades, which removes all lift.
     */
    private void checkRotorStrike(@NotNull PlaneType type)
    {
        if (!(level() instanceof ServerLevel serverLevel) || destroyed || driveableData == null || getPlaneMode() != EnumPlaneMode.HELI && getPlaneMode() != EnumPlaneMode.VTOL
            || rotorSpeed < RotorStrikePhysics.MIN_STRIKING_ROTOR_SPEED || rotorEfficiency(type) <= 0F)
            return;
        DriveablePart blades = driveableData.getPart(EnumDriveablePart.BLADES);
        CollisionBox box = blades == null ? null : blades.getBox();
        if (box == null || blades.isDestroyed() || blades.getMaxHealth() <= 0F)
            return;
        double radius = 0.5D * Math.max(box.getWidth(), box.getDepth());
        if (radius <= 0D)
            return;
        double halfThickness = Math.max(RotorStrikePhysics.MIN_HALF_THICKNESS, box.getHeight() * 0.5D);
        Vec3 hub = partFrameToWorld(boxCentre(box));
        Vec3 axis = modelLocalDirectionToWorld(new Vec3(0D, 1D, 0D));

        float loss = 0F;
        Vec3 weightedContact = Vec3.ZERO;
        Set<BlockPos> struck = new HashSet<>();
        for (VoxelShape shape : serverLevel.getBlockCollisions(null, RotorStrikePhysics.discBounds(hub, axis, radius, halfThickness)))
        {
            if (struck.size() >= MAX_ROTOR_STRIKE_BLOCKS)
                break;
            for (AABB solid : shape.toAabbs())
            {
                if (struck.size() >= MAX_ROTOR_STRIKE_BLOCKS)
                    break;
                if (!RotorStrikePhysics.intersectsDisc(hub, axis, radius, halfThickness, solid))
                    continue;
                BlockPos pos = BlockPos.containing(solid.getCenter());
                if (!struck.add(pos))
                    continue;
                BlockState state = serverLevel.getBlockState(pos);
                float hardness = state.getDestroySpeed(serverLevel, pos);
                float fraction = RotorStrikePhysics.bladeDamageFraction(hardness, rotorSpeed);
                if (fraction <= 0F)
                    continue;
                loss += fraction;
                Vec3 contact = solid.getCenter().subtract(hub);
                weightedContact = weightedContact.add(contact.subtract(axis.scale(contact.dot(axis))).scale(fraction));
                OutsideViews.showParticles(serverLevel, new BlockParticleOption(ParticleTypes.BLOCK, state), solid.getCenter().x, solid.getCenter().y, solid.getCenter().z, 12, 0.3D, 0.3D, 0.3D, 0.25D);
                if (RotorStrikePhysics.chops(hardness))
                    breakCollisionBlock(pos, rotorSpeed);
            }
        }
        if (loss <= 0F)
            return;

        loss = Math.min(1F, loss);
        rotorSpeed = RotorStrikePhysics.rotorSpeedAfterStrike(rotorSpeed, loss);
        kickFromRotorStrike(weightedContact, loss);
        // The contact drags the airframe as well as the blades.
        setDeltaMovement(getDeltaMovement().scale(1D - 0.5D * loss));
        if (loss >= LOUD_ROTOR_STRIKE)
        {
            serverLevel.playSound(null, hub.x, hub.y, hub.z, SoundEvents.ITEM_BREAK, SoundSource.NEUTRAL, 1F + loss * 2F, 0.5F);
            throwBladeFragments(hub, axis, radius, loss);
        }
        damagePart(EnumDriveablePart.BLADES, blades.getMaxHealth() * loss, level().damageSources().flyIntoWall());
    }

    /** A rotor striking something hard sheds pieces of its blades, flung outward in the plane of the disc. */
    private void throwBladeFragments(Vec3 hub, Vec3 axis, double radius, float loss)
    {
        if (!realisticDamage())
            return;
        Vec3 reference = Math.abs(axis.y) < 0.9D ? new Vec3(0D, 1D, 0D) : new Vec3(1D, 0D, 0D);
        Vec3 across = axis.cross(reference).normalize();
        Vec3 along = axis.cross(across).normalize();
        int fragments = Math.min(MAX_BLADE_FRAGMENTS, 2 + Math.round(loss * 10F));
        for (int i = 0; i < fragments; i++)
        {
            double angle = random.nextDouble() * Math.PI * 2D;
            Vec3 outward = across.scale(Math.cos(angle)).add(along.scale(Math.sin(angle)));
            Vec3 at = hub.add(outward.scale(radius * (0.6D + 0.4D * random.nextDouble())));
            Vec3 velocity = outward.scale(0.4D + 0.5D * random.nextDouble()).add(axis.scale(0.1D));
            PacketHandler.sendToAllAround(new PacketParticle(FlanParticles.FM_DEBRIS_1, at.x, at.y, at.z, velocity.x, velocity.y, velocity.z), at.x, at.y, at.z, SHOOT_DOWN_EFFECT_RANGE,
                level().dimension());
        }
    }

    /**
     * Throws the airframe toward the struck side of the rotor disc, the contact
     * being the pivot a dynamic rollover turns about, and hands the momentum the
     * rotor lost to the fuselage as yaw.
     */
    private void kickFromRotorStrike(@NotNull Vec3 weightedContact, float loss)
    {
        angularYaw = Mth.clamp(angularYaw + RotorStrikePhysics.yawKick(loss), -20F, 20F);
        if (weightedContact.lengthSqr() < 1.0E-8D)
            return;
        Vec3 direction = weightedContact.normalize();
        float kick = RotorStrikePhysics.attitudeKick(loss);
        Vec3 forward = new Vec3(1D, 0D, 0D);
        Vec3 right = new Vec3(0D, 0D, 1D);
        float pitchShare = (float) direction.dot(localDirectionToWorld(forward));
        float rollShare = (float) direction.dot(localDirectionToWorld(right));
        angularPitch = Mth.clamp(angularPitch + loweringRate(forward, true) * pitchShare * kick, -20F, 20F);
        angularRoll = Mth.clamp(angularRoll + loweringRate(right, false) * rollShare * kick, -20F, 20F);
    }

    /**
     * The sign of a pitch or roll rate that lowers the given hull-local
     * direction, found by trying a small rotation rather than assuming the
     * handedness of the legacy axes.
     */
    private float loweringRate(@NotNull Vec3 local, boolean pitchAxis)
    {
        RotatedAxes trial = new RotatedAxes(getYaw(), getPitch(), getRoll());
        // Mirrors how the flight step applies angularPitch and angularRoll.
        if (pitchAxis)
            trial.rotateLocalPitch(1F);
        else
            trial.rotateLocalRoll(-1F);
        double lowered = localDirectionToWorld(local, trial.getYaw(), trial.getPitch(), trial.getRoll()).y;
        return lowered < localDirectionToWorld(local).y ? 1F : -1F;
    }

    private Vec3 sixDofPhysics(PlaneType type)
    {
        int input = getInputMask();
        float yawInput = axis(input, DriveableInput.RIGHT, DriveableInput.LEFT);
        float rollInput = rollInput(input);
        float pitchInput = pitchInput(input);
        setOrientation(getYaw() + yawInput * type.getTurnRightModifier(), getPitch() + pitchInput * type.getLookDownModifier(), getRoll() + rollInput * type.getRollRightModifier());
        float poweredThrottle = isEngineActive() && hasWorkingPropeller(type) ? getThrottle() : 0F;
        double propulsion = DriveableControlPhysics.directionalPropulsion(poweredThrottle, type.getMaxThrottle(), type.getMaxNegativeThrottle(), type.getMaxThrottleInWater(), isInWater())
            + poweredThrottle * getEngineSpeed();
        double thrust = type.getMaxSpeed() * propulsion * intactPropellerFraction(type.getPropellers()) * 0.35D;
        Vec3 desired = flightForwardVector().scale(thrust);
        Vec3 velocity = getDeltaMovement().add(desired.subtract(getDeltaMovement()).scale(0.1D));
        return applyAerodynamicDrag(velocity, type);
    }

    private void applyLegacyControls(PlaneType type, Vec3 velocity)
    {
        float pitchControl = (flapPitchLeft + flapPitchRight) * 0.5F;
        float rollControl = (flapPitchRight - flapPitchLeft) * 0.5F;
        LegacyPlanePhysics.ControlRates rates = LegacyPlanePhysics.controlRates(getPlaneMode(), (float) velocity.length(), (float) velocity.horizontalDistance(), getThrottle(), flapYaw, pitchControl,
            rollControl, type.getTurnLeftModifier(), type.getTurnRightModifier(), type.getLookUpModifier(), type.getLookDownModifier(), type.getRollLeftModifier(), type.getRollRightModifier());
        float yawRate = rates.yaw();
        if (applyNavalYaw(type, yawRate))
            return;
        float pitchRate = rates.pitch();
        Vec3 forward = flightForwardVector();
        float levelingAuthority = Mth
            .clamp((float) (LegacyPlanePhysics.forwardAirspeed(velocity.x, velocity.y, velocity.z, forward.x, forward.y, forward.z) / LegacyPlanePhysics.FULL_CONTROL_AUTHORITY_SPEED), 0F, 1F);
        float rollRate = rates.roll() + passiveRollLevelingRate(type, levelingAuthority);
        if (getPlaneMode() == EnumPlaneMode.PLANE)
        {
            if (!isPartIntact(EnumDriveablePart.TAIL) && !spinsWithoutTail())
            {
                yawRate = 0F;
                pitchRate = 0F;
            }
            else if (isPartIntact(EnumDriveablePart.TAIL))
            {
                yawRate *= tailControlShare();
                pitchRate *= tailControlShare();
            }
            rollRate += damageRoll(velocity);
        }
        else if (getPlaneMode() == EnumPlaneMode.HELI && !isPartIntact(EnumDriveablePart.TAIL))
        {
            yawRate = 10F * getThrottle();
        }

        float overload = overloadAuthority(type);
        angularYaw = LegacyPlanePhysics.approachMomentum(angularYaw, yawRate * overload);
        angularPitch = LegacyPlanePhysics.approachMomentum(angularPitch, pitchRate * overload);
        angularRoll = LegacyPlanePhysics.approachMomentum(angularRoll, rollRate * overload);
        angularYaw = groundSteeringYaw(type, velocity, angularYaw);
        axes.rotateLocalYaw(angularYaw);
        axes.rotateLocalPitch(angularPitch);
        axes.rotateLocalRoll(-angularRoll);
        measureOverload(type, velocity);
        overspeed = false;
        setOrientation(axes.getYaw(), axes.getPitch(), axes.getRoll());
        angularYaw *= (float) ModPhysics.dragRetention(0.99D, level());
        angularPitch *= (float) ModPhysics.dragRetention(0.99D, level());
        angularRoll *= (float) ModPhysics.dragRetention(0.99D, level());
    }

    /** Ground controls use rolling direction, including an engine-off coast, independently of flight yaw. */
    private boolean applyNavalYaw(PlaneType type, float yawRate)
    {
        if (!type.isEpicShip() || !isFloatingOnWater())
            return false;
        angularYaw = LegacyPlanePhysics.approachMomentum(angularYaw, yawRate);
        angularPitch = 0F;
        angularRoll = 0F;
        setOrientation(getYaw() + angularYaw, getPitch(), getRoll());
        return true;
    }

    private float groundSteeringYaw(PlaneType type, Vec3 velocity, float flightYaw)
    {
        Vec3 forward = flightForwardVector();
        double length = Math.hypot(forward.x, forward.z);
        double signedSpeed = length > 1.0E-8D ? (velocity.x * forward.x + velocity.z * forward.z) / length : 0D;
        boolean supported = isSupportedByGround() && isGearDeployed() && !type.getWheelPositions().isEmpty();
        float control = isPartIntact(EnumDriveablePart.STEERING) ? flapYaw : 0F;
        return DriveableControlPhysics.planeGroundSteeringYawDelta(flightYaw, type.getRealTurnRateDegPerSec(), control, signedSpeed, supported, ModCommonConfig.forceLegacyPlanePhysics());
    }

    /**
     * Surface propulsion for a hull that a content pack filed as a plane because its
     * model extends {@code ModelPlane}.
     *
     * <p>
     * It is deliberately the same constant-power, speed-squared-resistance model a
     * {@code VehicleType} ship gets, driven by the same authored displacement, shaft
     * power and top speed, so the two ways of authoring a warship behave identically.
     * Only the horizontal plane is handled here; the vertical axis stays with the
     * draft-based flotation in {@code applyGravityAndBuoyancy}, which already works
     * for any floating driveable.
     */
    private Vec3 marinePhysics(PlaneType type, ResolvedVehiclePhysics physics, Vec3 current)
    {
        if (type.isEpicShip())
            applyLegacyControls(type, current);
        double speedScale = ModCommonConfig.realisticSpeedScale(physics.category());
        double terminal = physics.maxSpeedBlocksPerTick(speedScale);
        float throttle = isEngineActive() ? getThrottle() : 0F;

        // A ship answers her helm, not her elevator: yaw only, and only under way.
        Vec3 heading = new Vec3(flightForwardVector().x, 0D, flightForwardVector().z);
        heading = heading.lengthSqr() > 1.0E-8D ? heading.normalize() : new Vec3(current.x, 0D, current.z);
        if (!type.isEpicShip())
            setOrientation(getYaw(), approach(getPitch(), 0F, 1F), approach(getRoll(), 0F, 1F));

        double speed = current.horizontalDistance();
        boolean astern = throttle < 0F;
        double target = terminal * Math.abs(throttle);
        if (astern)
        {
            Float reverse = physics.maxReverseSpeedKmh();
            double asternCap = reverse == null ? terminal * 0.4D : VehiclePhysicsUnits.kmhToBlocksPerTick(reverse) * speedScale;
            target = Math.min(target, asternCap);
        }

        double powerWatts = physics.effectivePowerWatts();
        double acceleration = GroundPropulsionPhysics.accelerationBlocksPerTickSquared(speed, powerWatts, physics.massKg(), terminal, EnumDriveType.MARINE.tractionFactor(),
            ModCommonConfig.dragFactor(level()));
        double deceleration = GroundPropulsionPhysics.decelerationBlocksPerTickSquared(speed, powerWatts, physics.massKg(), terminal, DriveableInput.isDown(getInputMask(), DriveableInput.BRAKE),
            ModCommonConfig.dragFactor(level()));
        double newSpeed = GroundPropulsionPhysics.approach(speed, target, acceleration, deceleration);

        Vec3 travel = heading.scale(astern ? -newSpeed : newSpeed);
        // Draft provides its own restoring response. Legacy wheel flotation
        // still needs the flight controller's gravity to balance constant lift;
        // the waterline response carries it again.
        double vertical = physics.hasDraft() && Double.isFinite(flotationHullBottomY()) ? current.y : current.y - weight(ModPhysics.gravity(LegacyPlanePhysics.GRAVITY, level()));
        return new Vec3(travel.x, vertical, travel.z);
    }

    private Vec3 applyAerodynamicDrag(Vec3 velocity, PlaneType type)
    {
        if (isFloatingOnWater())
            return velocity;
        double factor = Mth.clamp(0.995D - Math.max(0F, type.getDrag() - 1F) * 0.01D, 0.82D, 0.998D);
        double maximum = Math.max(0.2D, type.getMaxSpeed() * (type.isSupersonic() ? 1.5D : 1D));
        if (velocity.length() > maximum)
            velocity = velocity.normalize().scale(maximum);
        return velocity.scale(ModPhysics.dragRetention(factor, level()));
    }

    private float rotorEfficiency(PlaneType type)
    {
        if (type.getHeliPropellers().isEmpty() || !isPartIntact(EnumDriveablePart.BLADES))
            return 0F;
        return intactPropellerFraction(type.getHeliPropellers());
    }

    private boolean hasWorkingPropeller(PlaneType type)
    {
        if (getPlaneMode() == EnumPlaneMode.HELI || getPlaneMode() == EnumPlaneMode.VTOL)
            return rotorEfficiency(type) > 0F;
        List<Propeller> relevant = type.getPropellers();
        return relevant.isEmpty() || relevant.stream().anyMatch(propeller -> isPartIntact(propeller.getPlanePart()));
    }

    private float configuredThrottlePower(PlaneType type)
    {
        if (getThrottle() < 0F)
            return Math.max(0F, type.getMaxNegativeThrottle());
        if (isInWater())
            return Math.max(0F, type.getMaxThrottleInWater());
        return Math.max(0F, type.getMaxThrottle());
    }

    private float intactPropellerFraction(List<Propeller> propellers)
    {
        if (propellers.isEmpty())
            return 1F;
        long intact = propellers.stream().filter(propeller -> isPartIntact(propeller.getPlanePart())).count();
        return (float) intact / propellers.size();
    }

    private static float emptyDrag(PlaneType type)
    {
        return Mth.clamp(1F - 0.05F * Math.max(0F, type.getEmptyDrag() - 1F), 0.7F, 1F);
    }

    /** Uses the rendered legacy-plane basis so pitch and roll tilt propulsion with the visible aircraft. */
    public Vec3 flightForwardVector()
    {
        return modelLocalDirectionToWorld(MODEL_FLIGHT_FORWARD).normalize();
    }

    Vec3 flightUpVector()
    {
        return modelLocalDirectionToWorld(MODEL_FLIGHT_UP).normalize();
    }

    private static float axis(int mask, int positive, int negative)
    {
        return (DriveableInput.isDown(mask, positive) ? 1F : 0F) - (DriveableInput.isDown(mask, negative) ? 1F : 0F);
    }

    private float pitchInput(int mask)
    {
        float keyboard = axis(mask, DriveableInput.DESCEND, DriveableInput.ASCEND);
        return isMouseControlEnabled() ? LegacyPlanePhysics.combinedControlInput(getFlightPitchControl(), keyboard) : keyboard;
    }

    /**
     * Applies the legacy crash response to a touchdown or a ground strike.
     *
     * <p>
     * Legacy Flan's ran this out of {@code fall()}, attacking the core with
     * {@code -fallDistance * 50} every tick the aircraft was driven into the
     * ground until it broke apart. The energy reaching the airframe is
     * reproduced here as a share of each part's own health, so the outcome no
     * longer depends on whether a pack authors parts at a few hundred hitpoints
     * or a few thousand, and a bad enough impact writes the aircraft off outright
     * instead of merely tearing the nose off a still flyable hull.
     */
    private void handleGroundImpact(@NotNull PlaneType type, @NotNull Vec3 impactVelocity)
    {
        // An impact on the hull of a ship counts by itself, and a touchdown on one by the speed over its deck.
        if (hullContacts().isTouching() && !verticalCollision && !horizontalCollision)
            return;
        impactVelocity = impactVelocity.subtract(hullContacts().getLandingVelocity());
        if (level().isClientSide || crashImpactCooldown > 0 || (!horizontalCollision && impactVelocity.y >= -0.01D) || (!verticalCollision && !horizontalCollision && !isSupportedByGround()))
            return;

        // A wall takes the forward energy even in level flight; an ordinary touchdown only takes the descent.
        double normalImpactSpeed = horizontalCollision ? Math.max(-impactVelocity.y, impactVelocity.horizontalDistance()) : -impactVelocity.y;
        PlaneCrashDamage.Impact impact = PlaneCrashDamage.evaluate(impactVelocity.length(), normalImpactSpeed, Mth.clamp(getUpVector().y, -1D, 1D), type.getFallDamageFactor());
        if (!impact.damaging())
            return;

        crashImpactCooldown = 12;
        // Landing gear is the only structure meant to meet the ground; putting
        // the same energy through a belly or a wingtip costs more.
        float loss = impact.healthFraction() * (isGearDeployed() ? 1F : 1.35F);
        if (isGearDeployed())
        {
            damageCrashPart(EnumDriveablePart.CORE_WHEEL, loss * 0.7F);
            damageCrashPart(EnumDriveablePart.LEFT_WING_WHEEL, loss * 0.5F);
            damageCrashPart(EnumDriveablePart.RIGHT_WING_WHEEL, loss * 0.5F);
            damageCrashPart(EnumDriveablePart.TAIL_WHEEL, loss * 0.4F);
        }

        damageCrashPart(struckPart(), loss);
        damageCrashPart(EnumDriveablePart.CORE, loss * 0.5F);
        if (impact.catastrophic() || destroyed)
        {
            explodeOnCrash(type, impact.severity());
            writeOffAirframe();
        }
    }

    @Override
    protected void strikeHull(@NotNull HullContacts.Impact strike)
    {
        PlaneType type = getPlaneType();
        if (type == null)
            return;
        damageStruckHull(strike, type.getRamBonusDamage());
        PlaneCrashDamage.Impact impact = PlaneCrashDamage.evaluate(strike.velocity().length(), strike.closing(), Mth.clamp(getUpVector().y, -1D, 1D), type.getFallDamageFactor());
        if (!impact.damaging())
            return;
        crashImpactCooldown = 12;
        if (hasLargeHull())
        {
            // Two ships of this size dent each other.
            damageCrashPart(strike.ownPart(), Math.min(MAX_LARGE_HULL_LOSS, impact.healthFraction()));
            return;
        }
        damageCrashPart(strike.ownPart(), impact.healthFraction());
        damageCrashPart(EnumDriveablePart.CORE, impact.healthFraction() * 0.5F);
        if (impact.catastrophic() || destroyed)
        {
            explodeOnCrash(type, impact.severity());
            writeOffAirframe();
        }
    }

    /**
     * Spawns the fireball a written off airframe leaves behind, sized by what
     * was left in the tank.
     *
     * <p>
     * No official pack sets {@code IsExplosionWhenDestroyed}, so without this
     * a plane driven into the ground at speed simply vanishes. A type that does
     * configure its own death explosion is left alone: {@link #destroyDriveable}
     * fires that one a moment later and its author's numbers should win.
     */
    private void explodeOnCrash(@NotNull PlaneType type, float severity)
    {
        if (type.isExplosionWhenDestroyed() && type.getDeathExplosionRadius() > 0F)
            return;
        DriveableCrashExplosion.Blast blast = DriveableCrashExplosion.evaluate(type.getDeathExplosionRadius(), severity, fuelFraction(type));
        if (!blast.happens())
            return;
        createExplosion(new DriveableExplosion(Math.max(type.getDeathFireRadius(), blast.fireRadius()), blast.radius(), type.isDeathExplosionBreaksBlocks()), position());
        // Sent on top of the blast's own visuals, which are sized by the radius
        // that does harm and so always look far too small for an aircraft.
        if (level() instanceof ServerLevel server)
            AircraftCrashEffects.crash(server, position(), blast.visualRadius(), isInWater(), getId());
    }

    /** How full the tank was, where a type that carries no tank always has something to burn. */
    private float fuelFraction(@NotNull PlaneType type)
    {
        float capacity = getFuelCapacity();
        return capacity <= 0F ? 1F : Mth.clamp(getFuel() / capacity, 0F, 1F);
    }

    /** The part that met the ground first, from the attitude at impact. */
    private EnumDriveablePart struckPart()
    {
        if (Math.abs(getRoll()) >= Math.abs(getPitch()))
            return getRoll() >= 0D ? EnumDriveablePart.RIGHT_WING : EnumDriveablePart.LEFT_WING;
        return flightForwardVector().y < 0D ? EnumDriveablePart.NOSE : EnumDriveablePart.TAIL;
    }

    private void damageCrashPart(@NotNull EnumDriveablePart partType, float healthFraction)
    {
        DriveablePart part = driveableData == null ? null : driveableData.getPart(partType);
        if (part == null || part.isDestroyed() || healthFraction <= 0F || part.getMaxHealth() <= 0F)
            return;
        damagePart(partType, part.getMaxHealth() * healthFraction, level().damageSources().flyIntoWall());
    }

    /** Destroys the core, which takes the whole aircraft with it. */
    private void writeOffAirframe()
    {
        DriveablePart core = driveableData == null ? null : driveableData.getPart(EnumDriveablePart.CORE);
        if (core == null || core.isDestroyed())
            return;
        damagePart(EnumDriveablePart.CORE, core.getHealth() + 1F, level().damageSources().flyIntoWall());
    }

    private float rollInput(int mask)
    {
        // A landed aircraft has no roll authority; see advanceAnimations.
        if (isSupportedByGround())
            return 0F;
        float keyboard = axis(mask, DriveableInput.ROLL_RIGHT, DriveableInput.ROLL_LEFT);
        return isMouseControlEnabled() ? LegacyPlanePhysics.combinedControlInput(getFlightRollControl(), keyboard) : keyboard;
    }

    /** Passive stability is airborne-only and yields immediately to deliberate roll input. */
    private float passiveRollLevelingRate(PlaneType type, float authority)
    {
        if (!ModCommonConfig.aircraftRollSelfLevelingEnabled() || isSupportedByGround() || Math.abs(rollInput(getInputMask())) > 1.0E-4F)
            return 0F;
        if (getPlaneMode() == EnumPlaneMode.PLANE && (!isPartIntact(EnumDriveablePart.LEFT_WING) || !isPartIntact(EnumDriveablePart.RIGHT_WING)))
            return 0F;
        ResolvedVehiclePhysics physics = type.getResolvedPhysics();
        float response = physics.hasAircraftProfile() ? physics.rollInertiaFactor() : 1F;
        return LegacyPlanePhysics.passiveRollLevelingRate(getRoll(), false, authority, response);
    }

    private static float approach(float value, float target, float amount)
    {
        return value < target ? Math.min(target, value + amount) : Math.max(target, value - amount);
    }
}
