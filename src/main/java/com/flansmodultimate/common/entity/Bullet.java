package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.ForeignVehicles;
import com.flansmodultimate.common.immersivevehicles.ImmersiveVehicles;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.projectiles.BallisticDrag;
import com.flansmodultimate.api.projectiles.IBullet;
import com.flansmodultimate.common.abilities.AbilityBarrier;
import com.flansmodultimate.common.abilities.BarrierShells;
import com.flansmodultimate.common.abilities.StoppedProjectiles;
import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.penetration.PenetrationLoss;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.physics.ModPhysics;
import com.flansmodultimate.common.raytracing.LagCompensation;
import com.flansmodultimate.common.raytracing.Raytracer;
import com.flansmodultimate.common.raytracing.hits.BlockHit;
import com.flansmodultimate.common.raytracing.hits.BulletHit;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.event.BulletHitEvent;
import com.flansmodultimate.event.BulletLockOnEvent;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.ParticleNameCodec;
import com.flansmodultimate.network.client.effects.PacketBulletDeflect;
import com.flansmodultimate.network.client.effects.PacketPassiveAps;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

import java.util.*;

// The depth comes from the Minecraft entity hierarchy.
@SuppressWarnings("java:S110")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Bullet extends Shootable implements IFlanEntity<BulletType>, IBullet
{
    public static final int RENDER_DISTANCE = 128;
    /** The most a braking TPV drone munition turns toward its pilot's aim in a tick, as in the fork. */
    static final float TPV_BRAKING_TURN = 0.02F;
    /** A TPV drone munition's top speed, as a share of its {@code droneSpeed}, or of its speed three ticks after launch without one. */
    static final double TPV_DRONE_SPEED_SHARE = 0.3D;
    static final double TPV_LAUNCH_SPEED_SHARE = 0.6D;
    static final int TPV_TOP_SPEED_TICK = 3;
    /** How far the sound of a round on its way is heard, as in the fork. */
    private static final double FLIGHT_SOUND_RANGE = 32D;
    /** Entity event telling clients that a drone munition has let its submunition go. */
    private static final byte EVENT_DRONE_DROPPED = 101;

    /** Ticks for which a fresh round's picture follows the muzzle of the weapon it left. */
    private static final int MUZZLE_FOLLOW_TICKS = 1;

    public static final String NBT_SHOT = "shot";
    public static final String NBT_ROUND_TRACER = "round_tracer";
    public static final String NBT_SUBMUNITIONS_SPENT = "submunitions_spent";
    public static final String NBT_ATTACKER = "attacker_uuid";
    public static final String NBT_SHOOTER = "shooter_uuid";
    public static final String NBT_FIREABLE_GUN = "fireable_gun";
    public static final String NBT_FIREABLE_GUN_TYPE_NAME = "info_type";
    public static final String NBT_FIREABLE_GUN_SPREAD = "spread";
    public static final String NBT_FIREABLE_GUN_SPEED = "speed";
    public static final String NBT_FIREABLE_GUN_SPEED_MULTIPLIER = "speed_multiplier";
    public static final String NBT_FIREABLE_GUN_DAMAGE = "damage";
    public static final String NBT_FIREABLE_GUN_SPREAD_PATTERN = "spread_pattern";

    protected BulletType configType;
    @Getter
    protected FiredShot firedShot;
    /** Server-resolved visual; clients do not have the firing weapon's replacement belt. */
    protected String roundTracerParticle = "";
    /** Kill bullets after 30 seconds */
    protected int bulletLife = 600;
    protected int ticksInAir;
    /** The tick in which a raised block last sent the round back, or -1; server side. */
    private int deflectedAtTick = -1;
    protected boolean initialTick = true;
    protected double initialSpeed;
    protected int soundTime;
    protected Vec3 lookVector;
    protected Vec3 initialPos;
    protected boolean hasSetLook;
    protected int impactX;
    protected int impactY;
    protected int impactZ;
    protected boolean isFirstPositionSetting;
    protected boolean isPositionUpper = true;
    /** A Labjac rotorcraft drone munition's flight. Server side. */
    @Nullable
    private RotorcraftDroneFlight rotorcraftFlight;
    /** Where a drone munition's pilot last aimed it. Server side. */
    @Nullable
    private Vec3 droneAim;
    /** Whether a TPV drone munition brakes this tick, which slows its turns. Server side. */
    private boolean tpvBraking;
    /** A TPV drone munition's top speed, set three ticks after launch; below zero until then. Server side. */
    private double tpvMaxSpeed = -1D;
    /** Whether a TPV drone munition has let its submunition go, which it does once. */
    @Getter
    private boolean droneDropped;

    /** Penetration */
    protected float penetratingPower;
    /** Parts already resolved by this projectile, including immediate damage carried through a breached part. */
    private final Set<DriveablePart> resolvedDriveableParts = new HashSet<>();
    /** Penetrating power this bullet was fired with, kept so penetration losses can be expressed as a fraction of it */
    @Getter
    protected float initialPenetratingPower;
    /** When the bullet loses penetration, the cause and amount is saved to this list */
    @Getter
    protected final List<PenetrationLoss> penetrationLosses = new ArrayList<>();

    /** Hitmarker information on the server side */
    protected boolean lastHitHeadshot = false;
    protected float lastHitPenAmount = 1F;

    /** Ticks the raytrace looks back in time, to where the shooting player saw its targets; 0 for a shot aimed on the server */
    protected int rewindTicks;

    /** Speed-dependent air drag in inverse blocks, decided by the server at launch and sent with the spawn data */
    @Getter
    protected double quadraticDrag;

    /** For homing missiles */
    protected Entity lockedOnTo; // For homing missiles
    protected double prevDistanceToEntity;
    protected boolean toggleLock;
    protected int closeCount;
    protected double prevDistanceToTarget;
    /** A modern torpedo listens for a target only once, on its first tick in water. */
    protected boolean listenedForTarget;
    /** Thrown off course by a vehicle's soft-kill protection: no longer guided, the missile corkscrews away. */
    protected boolean passiveApsJammed;
    protected int passiveApsSeed;
    protected int passiveApsTicks;
    /** Fly-over top attack of a missile that has one, from its first tick on. */
    @Nullable
    private FlyOverGuidance flyOver;
    /** How the picture of a round fired from a hand-held weapon leaves the muzzle, or {@code null} for any other. Client side. */
    @Nullable
    private MuzzlePath muzzlePath;
    /** What the round has left along its flight so far, or {@code null} until it was received. Client side. */
    @Nullable
    private FlightTrail flightTrail;
    /** Client side: whether the effects of the first stretch of flight still wait for the weapon to be seen raised. */
    private boolean trailHeldBack;
    @Nullable
    protected InteractionHand muzzleHand;
    /** Whether a TV-guided round has offered its camera to the player who fired it. Client side. */
    protected boolean tvCameraOffered;
    /** Whether a scout round has told its shooter where it came down. Server side. */
    protected boolean scoutReported;

    /** Submunitions */
    protected int submunitionDelay = 20;
    protected boolean hasSetSubDelay;
    /** Whether this is a submunition of a kind that would release itself again, and so releases nothing. Server side. */
    private boolean submunitionsSpent;

    /** VLS */
    protected boolean hasSetVlsDelay;
    protected int vlsDelay;

    /** These values are used to store the UUIDs until the next entity update is performed. This prevents issues caused by the loading order */
    protected boolean checkForUUIDs;
    /** UUID of the living entity which fired that bullet (either directly or indirectly) */
    protected UUID attackerUUID;
    /** UUID of the entity which shot that bullet (directly) */
    protected UUID shooterUUID;

    protected NearMissHandler.Recipients nearMissRecipients;
    protected final Set<UUID> directHitPlayers = new HashSet<>();

    public Bullet(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    public Bullet(Level level, FiredShot firedShot, Vec3 origin, Vec3 direction)
    {
        super(FlansModEntities.bulletEntity.get(), level, firedShot.getBulletType());
        this.firedShot = firedShot;
        roundTracerParticle = firedShot.getTracerParticle();
        configType = firedShot.getBulletType();
        initialPenetratingPower = ShootingHelper.getInitialPenetratingPower(firedShot);
        penetratingPower = initialPenetratingPower;
        setPos(origin);
        if (firedShot.getLaunchOrigin() == null)
            firedShot.setLaunchOrigin(origin);
        quadraticDrag = level.isClientSide ? 0D : firedShot.getQuadraticDrag(level);
        // The ammunition's own muzzle velocity decides how fast the round flies, exactly as it decides
        // the kinetic damage it lands with. The weapon is only the fallback.
        setArrowHeading(direction, firedShot.getSpread(), firedShot.getLaunchSpeed(), firedShot.getSpreadPattern());
        useDesignatedDriveableTarget();
    }

    @Override
    public BulletType getConfigType()
    {
        if (configType == null && InfoType.getInfoType(getShortName()) instanceof BulletType bType)
        {
            configType = bType;
        }
        return configType;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distSq)
    {
        double r = getRenderDistance();
        return distSq < r * r;
    }

    private static int getRenderDistance()
    {
        ModClientConfig config = ModClientConfig.get();
        return config == null ? RENDER_DISTANCE : config.bulletRenderDistance;
    }

    public void setArrowHeading(Vec3 direction, float spread, float speed, EnumSpreadPattern spreadPattern)
    {
        velocity = ShootingHelper.calculateShootingMotionVector(random, direction, spread, speed, spreadPattern);
        setDeltaMovement(velocity);
        setOrientation(velocity);
        // A modern torpedo finds its target by listening once it is in the water, not along its launch heading.
        if (!configType.isModernTorpedo())
            getLockOnTarget(level());
    }

    protected void setOrientation(Vec3 velocity)
    {
        // horizontal length: sqrt(x^2 + z^2)
        double lengthXZ = Math.hypot(velocity.x, velocity.z);
        // compute yaw/pitch in degrees
        float yaw = (float) Math.toDegrees(Mth.atan2(velocity.x, velocity.z));
        float pitch = (float) Math.toDegrees(Mth.atan2(velocity.y, lengthXZ));

        // set current + previous rotations
        setYRot(yaw);
        setXRot(pitch);
        yRotO = yaw;
        xRotO = pitch;
    }

    /** Where the round flies in the next tick, which its delta movement does not always tell. */
    public Vec3 getVelocity()
    {
        return velocity;
    }

    public void setVelocity(Vec3 velocity)
    {
        setDeltaMovement(velocity);

        // only initialize rotation once (same behavior as the old check)
        if (xRotO == 0.0F && yRotO == 0.0F)
        {
            setOrientation(velocity);
            moveTo(getX(), getY(), getZ(), getYRot(), getXRot());
        }
    }

    /**
     * Find the entity nearest to the missile's trajectory, anglewise
     */
    protected void getLockOnTarget(Level level)
    {
        boolean lockPlanes = configType.isLockOnToPlanes();
        boolean lockVehicles = configType.isLockOnToVehicles();
        boolean lockMechas = configType.isLockOnToMechas();
        boolean lockLivings = configType.isLockOnToLivings();
        boolean lockPlayers = configType.isLockOnToPlayers();

        if (!(lockPlanes || lockVehicles || lockMechas || lockLivings || lockPlayers))
            return;

        Vec3 motionDir = velocity.normalize();
        float maxAngleRad = configType.getMaxLockOnAngle() * Mth.DEG_TO_RAD;
        float minCosAllowed = Mth.cos(maxAngleRad);
        double bestCos = -1.0; // cos in [-1, 1]; bigger = smaller angle
        Entity closestEntity = null;

        for (Entity entity : ModUtils.queryEntitiesInRange(level, this, ModCommonConfig.lockOnRange(), null))
        {
            if (canLockOnEntity(entity) && isUsableLockOnTarget(entity) && (!configType.isEarlyInfrared() || InfraredSeeker.seesExhaust(motionDir, ImmersiveVehicles.targetVelocity(entity))))
            {
                Vec3 relDir = ImmersiveVehicles.targetPoint(entity, entity.position()).subtract(position()).normalize();
                double cos = motionDir.dot(relDir);

                if (cos >= minCosAllowed && cos > bestCos)
                {
                    bestCos = cos;
                    closestEntity = entity;
                }
            }
        }

        // An anti-radiation seeker prefers whatever radar it can see emitting, wherever it is, as in the fork.
        Entity emitter = configType.isAntiRadiation() ? nearestEmittingRadar(level) : null;
        if (emitter != null)
            closestEntity = emitter;

        if (closestEntity != null)
        {
            BulletLockOnEvent bulletLockOnEvent = new BulletLockOnEvent(this, closestEntity);
            PlatformEvents.post(bulletLockOnEvent);
            if (!bulletLockOnEvent.isCanceled())
                lockedOnTo = bulletLockOnEvent.getLockedOnTo();
        }
    }

    @Nullable
    private Driveable nearestEmittingRadar(Level level)
    {
        Driveable nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Driveable driveable : ModUtils.queryEntitiesInRange(level, this, ModCommonConfig.lockOnRange(), Driveable.class, Driveable::isRadarEmitting))
        {
            double distance = distanceToSqr(driveable);
            if (distance < nearestDistance && canLockOnEntity(driveable) && isUsableLockOnTarget(driveable))
            {
                nearest = driveable;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    /**
     * A modern torpedo listens once, on its first tick in water, for the nearest driveable loud enough to hear. The usual
     * lock along its heading still applies first, as in the fork, and a driveable it hears replaces it.
     */
    protected void listenForTarget(Level level)
    {
        if (!configType.isModernTorpedo() || listenedForTarget || lockedOnTo != null || !isInWater())
            return;
        listenedForTarget = true;
        getLockOnTarget(level);
        float minRange = configType.getAswMinRange();
        float seekerRange = configType.getSeekerRange();
        Entity heard = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Driveable driveable : ModUtils.queryEntitiesInRange(level, this, (double) minRange + seekerRange, Driveable.class, null))
        {
            double distance = distanceToSqr(driveable);
            if (distance < nearestDistance && PassiveSeekers.hears(distance, minRange, seekerRange, driveable.getThrottle()) && canLockOnEntity(driveable)
                && isUsableLockOnTarget(driveable) && !isLaunchersMount(driveable))
            {
                heard = driveable;
                nearestDistance = distance;
            }
        }
        if (heard == null)
            return;
        BulletLockOnEvent event = new BulletLockOnEvent(this, heard);
        PlatformEvents.post(event);
        if (!event.isCanceled())
            lockedOnTo = event.getLockedOnTo();
    }

    /**
     * A vehicle with soft-kill protection in reach throws an operator-guided missile flying at it off course, as the
     * fork's passive APS does; once jammed, the missile corkscrews away for the rest of its flight. Detection is server side
     * and sent to the clients tracking the missile, which then corkscrew it the same way.
     */
    protected void updatePassiveAps(Level level)
    {
        if (passiveApsJammed)
        {
            velocity = PassiveAps.spiral(velocity, passiveApsSeed, passiveApsTicks++);
            setDeltaMovement(velocity);
            return;
        }
        if (level.isClientSide || tickCount <= 2 || (tickCount & 1) != 0 || !canBeJammedByPassiveAps())
            return;
        for (Vehicle vehicle : ModUtils.queryEntitiesInRange(level, this, PassiveAps.SCAN_RANGE, Vehicle.class, null))
        {
            VehicleType type = vehicle.getVehicleType();
            if (type == null || !type.isHasPassiveAPS() || vehicle.isWreck() || !vehicle.isPartIntact(EnumDriveablePart.CORE) || isLaunchersMount(vehicle))
                continue;
            Vec3 middle = vehicle.position().add(0D, vehicle.getBbHeight() * 0.5D, 0D);
            Vec3 toVehicle = middle.subtract(position());
            if (!PassiveAps.threatens(toVehicle, velocity, type.getBulletDetectionRadius()) || !PassiveAps.covers(vehicle.getForwardVector(), toVehicle.reverse(), type.isPassiveAPSCanForceAim())
                || level.clip(new ClipContext(position(), middle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS)
                continue;
            jamByPassiveAps(position(), velocity, PassiveAps.seed(getId(), vehicle.getId()));
            PacketHandler.sendToTracking(new PacketPassiveAps(getId(), position(), velocity, passiveApsSeed), this);
            if (type.isPassiveAPSCanForceAim())
                vehicle.answerPassiveAps();
            return;
        }
    }

    /** @return whether soft-kill protection can throw this round off: an operator-guided missile, SACLOS or manual, that does not bypass it */
    private boolean canBeJammedByPassiveAps()
    {
        if (configType.isBypassPassiveAPS() || configType.getWeaponType() != EnumWeaponType.MISSILE)
            return false;
        if (configType.isEnableSACLOS())
            return true;
        boolean homes = lockedOnTo != null || configType.isLockOnToPlanes() || configType.isLockOnToVehicles() || configType.isLockOnToMechas() || configType.isLockOnToPlayers()
            || configType.isLockOnToLivings();
        return !homes && configType.isManualGuidance();
    }

    /** Jams the missile from this position and velocity on: it drops its guidance and corkscrews by the seed. Either side. */
    public void jamByPassiveAps(Vec3 position, Vec3 newVelocity, int seed)
    {
        passiveApsJammed = true;
        passiveApsSeed = seed;
        passiveApsTicks = 0;
        lockedOnTo = null;
        if (flyOver != null)
            flyOver.setTarget(null);
        applyDeflection(position, newVelocity);
    }

    // Fly-over top attack

    /** @return whether the missile struck its target from above and is gone */
    private boolean updateFlyOver(Level level)
    {
        if (flyOver == null && configType.getFlyOverTopAttack() != null)
            flyOver = new FlyOverGuidance(this, configType.getFlyOverTopAttack());
        if (flyOver == null || level.isClientSide || passiveApsJammed || isRemoved())
            return false;
        Vehicle struck = flyOver.tick(level);
        if (struck == null)
            return false;
        strikeFromAbove(level, struck, flyOver.strikeRay(struck));
        setDead(level);
        return true;
    }

    /** Hits the vehicle's parts straight down through the roof, one after the other as far as the round penetrates. */
    private void strikeFromAbove(Level level, Vehicle vehicle, Vec3[] ray)
    {
        List<BulletHit> hits = new ArrayList<>(vehicle.attackFromBullet(ray[0], ray[1]));
        Collections.sort(hits);
        Vec3 downward = new Vec3(0D, -velocity.length(), 0D);
        for (BulletHit hit : hits)
        {
            ShootingHelper.HitData hitData = ShootingHelper.onHit(level, firedShot, hit, ray[0].add(ray[1].scale(hit.getIntersectTime())), downward,
                new ShootingHelper.HitData(penetratingPower, lastHitPenAmount, lastHitHeadshot, resolvedDriveableParts), this);
            penetratingPower = hitData.penetratingPower();
            lastHitPenAmount = hitData.lastHitPenAmount();
            lastHitHeadshot = hitData.lastHitHeadshot();
            if (penetratingPower <= 0F || isRemoved())
                return;
        }
    }

    /** Leaves any other guidance for the attack on this vehicle. Server side. */
    void engageFlyOver(Vehicle vehicle)
    {
        lockedOnTo = null;
        if (flyOver != null)
            flyOver.setTarget(vehicle);
    }

    /** Takes the attack and the missile's motion from the server; without a target, the attack is over. Client side. */
    public void syncFlyOver(@Nullable Driveable target, Vec3 position, Vec3 newVelocity)
    {
        if (flyOver == null || passiveApsJammed)
            return;
        flyOver.setTarget(target);
        lockedOnTo = null;
        redirect(position, newVelocity);
    }

    private boolean isFlyingOver()
    {
        return flyOver != null && flyOver.isEngaged();
    }

    /** @return where the operator of a manually guided missile looks, or null for any other */
    @Nullable
    Vec3 operatorLook()
    {
        return configType.isManualGuidance() ? firedShot.getAttacker().map(this::guidanceLook).orElse(null) : null;
    }

    /** @return whether the one who fired this round rides the given driveable, which a torpedo must not hunt */
    public boolean isLaunchersMount(Driveable driveable)
    {
        LivingEntity attacker = firedShot.getAttacker().orElse(null);
        return attacker != null && (attacker.getRootVehicle() == driveable || remoteLauncher(attacker) == driveable);
    }

    /**
     * The remote drone this round was fired from by a pilot flying it from afar. Such a round is guided and ranged from the drone's
     * camera, not from where its pilot stands.
     */
    @Nullable
    private Plane remoteLauncher(@Nullable LivingEntity owner)
    {
        return owner != null && firedShot.getCausingEntity().orElse(null) instanceof Plane plane && plane.isRemoteDrone() && owner.getRootVehicle() != plane ? plane : null;
    }

    /** @return where the round's guidance and range are measured from: its attacker, or the remote drone they fired it from */
    private Vec3 guidanceOrigin(LivingEntity owner)
    {
        Plane drone = remoteLauncher(owner);
        return drone == null ? owner.position() : drone.getRemoteViewOrigin();
    }

    /** @return where the round's guidance looks: its attacker's look, or the camera of the remote drone they fired it from */
    private Vec3 guidanceLook(LivingEntity owner)
    {
        Plane drone = remoteLauncher(owner);
        return drone == null ? owner.getLookAngle() : drone.getRemoteViewDirection();
    }

    /** @return the block a laser-guided round is aimed at: where its attacker, or the remote drone they fired it from, looks */
    private BlockHitResult laserSpot(LivingEntity owner, double range)
    {
        Plane drone = remoteLauncher(owner);
        if (drone == null)
            return Raytracer.getSpottedPoint(owner, 1.0F, range, false);
        Vec3 eye = drone.getRemoteViewOrigin();
        return level().clip(new ClipContext(eye, eye.add(drone.getRemoteViewDirection().scale(range)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, drone));
    }

    private void useDesignatedDriveableTarget()
    {
        if (configType.isModernTorpedo())
            return;
        Entity shooter = firedShot == null ? null : firedShot.getCausingEntity().orElse(null);
        if (!(shooter instanceof Driveable driveable))
            return;
        Entity designated = driveable.getLockOnTarget();
        if (designated == null || !canLockOnEntity(designated) || !isUsableLockOnTarget(designated))
            return;
        BulletLockOnEvent event = new BulletLockOnEvent(this, designated);
        PlatformEvents.post(event);
        if (!event.isCanceled())
            lockedOnTo = event.getLockedOnTo();
    }

    private boolean canLockOnEntity(Entity entity)
    {
        return configType != null && (configType.isLockOnToMechas() && entity instanceof Mecha || configType.isLockOnToVehicles() && (entity instanceof Vehicle || ModUtils.isVehicleLike(entity))
            || configType.isLockOnToPlanes() && (entity instanceof Plane || ModUtils.isPlaneLike(entity)) || configType.isLockOnToPlayers() && entity instanceof Player
            || configType.isLockOnToLivings() && entity instanceof LivingEntity);
    }

    private boolean isUsableLockOnTarget(Entity entity)
    {
        if (!entity.isAlive() || entity == this || firedShot != null && (entity == firedShot.getCausingEntity().orElse(null) || entity == firedShot.getAttacker().orElse(null)))
            return false;
        if (ImmersiveVehicles.isVehicle(entity) && (ImmersiveVehicles.kind(entity) == ForeignVehicles.Kind.UNKNOWN
            || firedShot != null && (ImmersiveVehicles.isAboard(firedShot.getCausingEntity().orElse(null), entity) || ImmersiveVehicles.isAboard(firedShot.getAttacker().orElse(null), entity))))
            return false;
        if (entity instanceof Player player && player.isSpectator())
            return false;
        return !(entity instanceof Driveable driveable) || !driveable.isWreck() && !driveable.isVarFlare() && driveable.getTicksFlareUsing() <= 0;
    }

    @Override
    public boolean displayFireAnimation()
    {
        return false;
    }

    @Override
    public boolean fireImmune()
    {
        return true;
    }

    @Override
    public boolean isOnFire()
    {
        return false;
    }

    @Override
    public void writeSpawnData(PacketBuffer buf)
    {
        super.writeSpawnData(buf);
        buf.writeInt(firedShot.getShot());
        buf.writeInt(firedShot.getCausingEntity().map(Entity::getId).orElse(0));
        buf.writeInt(firedShot.getAttacker().map(Entity::getId).orElse(0));
        buf.writeInt(Optional.ofNullable(lockedOnTo).map(Entity::getId).orElse(0));
        buf.writeInt(impactX);
        buf.writeInt(impactY);
        buf.writeInt(impactZ);
        ParticleNameCodec.write(buf, roundTracerParticle);
        buf.writeDouble(quadraticDrag);
        buf.writeBoolean(droneDropped);
        // Whoever comes to see the round later on finds it far from the muzzle already.
        InteractionHand hand = tickCount == 0 ? firedShot.getFiringHand() : null;
        buf.writeBoolean(hand != null);
        if (hand != null)
            buf.writeEnum(hand);
    }

    @Override
    public void readSpawnData(PacketBuffer buf)
    {
        try
        {
            super.readSpawnData(buf);
            int shot = buf.readInt();
            int shooterId = buf.readInt();
            int attackerId = buf.readInt();
            int lockedOnToId = buf.readInt();
            impactX = buf.readInt();
            impactY = buf.readInt();
            impactZ = buf.readInt();
            roundTracerParticle = ParticleNameCodec.read(buf);
            quadraticDrag = buf.readDouble();
            droneDropped = buf.readBoolean();
            muzzleHand = buf.readBoolean() ? buf.readEnum(InteractionHand.class) : null;
            flightTrail = new FlightTrail(position());

            Level level = level();
            Entity shooter = null;
            LivingEntity attacker = null;

            setOrientation(velocity);

            if (InfoType.getInfoType(shortname) instanceof BulletType bType)
                configType = bType;
            if (configType == null)
            {
                FlansLog.log.warn("Unknown bullet type {}, discarding.", shortname);
                discard();
                return;
            }

            if (shooterId != 0)
                shooter = level.getEntity(shooterId);
            if (attackerId != 0 && level.getEntity(attackerId) instanceof LivingEntity living)
                attacker = living;
            if (lockedOnToId != 0)
                lockedOnTo = level.getEntity(lockedOnToId);

            firedShot = new FiredShot(null, configType, shooter, attacker, shot);
            initialPenetratingPower = firedShot.getPenetratingPower();
            penetratingPower = initialPenetratingPower;
            if (muzzleHand != null && attacker != null && velocity.lengthSqr() > 0D)
                muzzlePath = new MuzzlePath(position(), velocity, MuzzlePath.reach(level, this, attacker, position(), velocity));
        }
        catch (Exception e)
        {
            discard();
            FlansLog.log.warn("Failed to read bullet spawn data", e);
        }
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);
        tag.putString(NBT_ROUND_TRACER, roundTracerParticle);
        tag.putInt(NBT_SHOT, firedShot.getShot());
        if (submunitionsSpent)
            tag.putBoolean(NBT_SUBMUNITIONS_SPENT, true);

        FireableGun gun = firedShot.getFireableGun();

        if (gun != null)
        {
            CompoundTag gunTag = createGunTag(gun);
            tag.put(NBT_FIREABLE_GUN, gunTag);
            firedShot.getAttacker().ifPresent(livingEntity -> tag.putUUID(NBT_ATTACKER, livingEntity.getUUID()));
            firedShot.getCausingEntity().ifPresent(entity -> tag.putUUID(NBT_SHOOTER, entity.getUUID()));
        }
    }

    @NotNull
    private static CompoundTag createGunTag(FireableGun gun)
    {
        CompoundTag gunTag = new CompoundTag();
        gunTag.putString(NBT_FIREABLE_GUN_TYPE_NAME, gun.getType().getShortName());
        gunTag.putFloat(NBT_FIREABLE_GUN_SPREAD, gun.getSpread());
        gunTag.putFloat(NBT_FIREABLE_GUN_SPEED, gun.getBulletSpeed());
        gunTag.putFloat(NBT_FIREABLE_GUN_SPEED_MULTIPLIER, gun.getBulletSpeedMultiplier());
        gunTag.putFloat(NBT_FIREABLE_GUN_DAMAGE, gun.getDamage());
        gunTag.putString(NBT_FIREABLE_GUN_SPREAD_PATTERN, gun.getSpreadPattern().name());
        return gunTag;
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        submunitionsSpent = tag.getBoolean(NBT_SUBMUNITIONS_SPENT);
        FireableGun fireableGun = null;

        if (InfoType.getInfoType(shortname) instanceof BulletType bType)
        {
            configType = bType;

            if (tag.contains(NBT_FIREABLE_GUN, Tag.TAG_COMPOUND))
                fireableGun = readGunTag(tag.getCompound(NBT_FIREABLE_GUN));

            if (tag.hasUUID(NBT_ATTACKER))
            {
                attackerUUID = tag.getUUID(NBT_ATTACKER);
                checkForUUIDs = true;
            }
            if (tag.hasUUID(NBT_SHOOTER))
            {
                shooterUUID = tag.getUUID(NBT_SHOOTER);
                checkForUUIDs = true;
            }

            firedShot = new FiredShot(fireableGun, configType, null, null, tag.contains(NBT_SHOT) ? tag.getInt(NBT_SHOT) : 0);
            roundTracerParticle = tag.contains(NBT_ROUND_TRACER, Tag.TAG_STRING) ? tag.getString(NBT_ROUND_TRACER) : firedShot.getTracerParticle();
        }
        else
        {
            discard();
        }
    }

    @Nullable
    private static FireableGun readGunTag(CompoundTag gun)
    {
        float damage = gun.getFloat(NBT_FIREABLE_GUN_DAMAGE);
        float spread = gun.getFloat(NBT_FIREABLE_GUN_SPREAD);
        float speed = gun.getFloat(NBT_FIREABLE_GUN_SPEED);
        float speedMultiplier = gun.contains(NBT_FIREABLE_GUN_SPEED_MULTIPLIER) ? gun.getFloat(NBT_FIREABLE_GUN_SPEED_MULTIPLIER) : 1F;
        EnumSpreadPattern spreadPattern = EnumSpreadPattern.valueOf(gun.getString(NBT_FIREABLE_GUN_SPREAD_PATTERN));
        InfoType type = InfoType.getInfoType(gun.getString(NBT_FIREABLE_GUN_TYPE_NAME));
        return type == null ? null : new FireableGun(type, damage, spread, speed, speedMultiplier, spreadPattern);
    }

    @Override
    public void tick()
    {
        super.tick();
        if (StoppedProjectiles.isStopped(this))
        {
            setOldPosAndRot();
            return;
        }
        Level level = level();
        try
        {
            // A rotorcraft drone munition keeps its ground loaded as a chunk-loading round does, as in the fork.
            if (configType != null && (configType.isProjectileChunkLoading() || configType.getRotorcraftDrone() != null) && level instanceof ServerLevel serverLevel)
                ProjectileChunkLoader.tick(serverLevel, this, velocity, chunkLoadingOwner());
            if (isLeavingEntityTickingArea(level))
            {
                discard();
                return;
            }

            resolveUUIDs(level);
            setInitialSpeed();
            updatePreviousPosition();

            if (handleSmoke(level))
                return;

            if (shouldDespawn())
            {
                detonated = true;
                discard();
                return;
            }

            updateRewindTicks(level);
            handleSubmunitionsTimers();
            handleVLSTimer();
            initLookAndOrigin();
            decrementSoundTime();
            playFlightSound(level);

            if (handleMaxRange(level))
                return;
            if (handleFuseAndLifetime(level))
                return;
            if (handleDepthCharge(level))
                return;

            handleDetonationConditions(level);
            handleSubmunitions(level);

            ClientHooks.RENDER.spawnDebugVector(position(), velocity, 1000);

            performRaytraceAndApplyHits(level);
            // A round just sent back flies on from the block next tick, so that nothing on its way back is skipped
            if (isSmoking() || deflectedAtTick == tickCount)
                return;
            applyDragAndGravity();
            updatePenetrationPower();
            updatePassiveAps(level);
            if (updateFlyOver(level))
                return;
            listenForTarget(level);
            applyHomingIfLocked(level);
            updateShootForSettingPos();
            updateManualGuidance();
            updateDroneMunition(level);
            updateTorpedoVelocity();
            updatePositionAndOrientation();

            if (level.isClientSide)
                clientTick(level);
        }
        catch (Exception ex)
        {
            FlansLog.log.error("Error ticking bullet {}", shortname, ex);
            discard();
        }
    }

    /** The player a chunk-loading round counts against: the one who fired it, or the one controlling what fired it. */
    @Nullable
    private UUID chunkLoadingOwner()
    {
        if (firedShot.getAttacker().orElse(null) instanceof Player player)
            return player.getUUID();
        return firedShot.getCausingEntity().map(Entity::getControllingPassenger).filter(Player.class::isInstance).map(Entity::getUUID).orElse(null);
    }

    /**
     * Entities outside the simulation distance stop ticking, which would leave the bullet frozen in mid-air
     * with no drag, gravity, hit detection or lifetime. Remove it before it gets stuck there.
     */
    protected boolean isLeavingEntityTickingArea(Level level)
    {
        return level instanceof ServerLevel serverLevel && !serverLevel.isPositionEntityTicking(BlockPos.containing(position().add(velocity)));
    }

    /** Whether the round is homing on a target; on the client, as far as spawn data told it. */
    public boolean hasLockOnTarget()
    {
        return lockedOnTo != null;
    }

    /** Bullets are transient: never write them to chunk data, where they would come back frozen after a reload */
    @Override
    public boolean shouldBeSaved()
    {
        return false;
    }

    protected void setInitialSpeed()
    {
        if (initialTick)
        {
            initialSpeed = velocity.length();
            initialTick = false;
        }
    }

    protected void updatePreviousPosition()
    {
        xo = getX();
        yo = getY();
        zo = getZ();
    }

    protected void resolveUUIDs(Level level)
    {
        if (level.isClientSide || !checkForUUIDs)
            return;

        ServerLevel serverLevel = (ServerLevel) level;
        Entity shooter = null;
        LivingEntity attacker = null;

        if (shooterUUID != null)
            shooter = serverLevel.getEntity(shooterUUID); // null if not loaded
        if (attackerUUID != null && serverLevel.getEntity(attackerUUID) instanceof LivingEntity living)
            attacker = living;

        firedShot.setShooter(shooter);
        firedShot.setAttacker(attacker);
        checkForUUIDs = false;
    }

    protected void updateRewindTicks(Level level)
    {
        if (!level.isClientSide)
            rewindTicks = LagCompensation.rewindTicks(firedShot);
    }

    protected void handleSubmunitionsTimers()
    {
        if (!hasSetSubDelay && configType.isHasSubmunitions())
        {
            submunitionDelay = configType.getSubMunitionTimer();
            hasSetSubDelay = true;
        }
        else if (configType.isHasSubmunitions())
        {
            submunitionDelay--;
        }
    }

    protected void handleVLSTimer()
    {
        if (!hasSetVlsDelay && configType.isVls())
        {
            vlsDelay = configType.getVlsTime();
            hasSetVlsDelay = true;
        }

        if (vlsDelay > 0)
            vlsDelay--;
    }

    protected void initLookAndOrigin()
    {
        LivingEntity owner = firedShot.getAttacker().orElse(null);
        if (!hasSetLook && owner != null)
        {
            lookVector = guidanceLook(owner);
            initialPos = guidanceOrigin(owner);
            hasSetLook = true;
        }
    }

    protected void decrementSoundTime()
    {
        if (soundTime > 0)
            soundTime--;
    }

    /** returns true if bullet was discarded */
    protected boolean handleMaxRange(Level level)
    {
        LivingEntity owner = firedShot.getAttacker().orElse(null);
        if (owner == null)
            return false;

        Vec3 origin = guidanceOrigin(owner);
        double rangeX = origin.x - getX();
        double rangeY = origin.y - getY();
        double rangeZ = origin.z - getZ();
        double range = Math.sqrt(rangeX * rangeX + rangeY * rangeY + rangeZ * rangeZ);

        if (configType.getMaxRange() != -1 && configType.getMaxRange() < range)
        {
            // Optional fuse detonation on max range
            if (tickCount > configType.getFuse() && configType.getFuse() > 0)
                detonate(level);
            else
                setDead(level);
        }

        return isRemoved() || isSmoking();
    }

    /** returns true if bullet was discarded */
    protected boolean handleFuseAndLifetime(Level level)
    {
        ticksInAir++;

        if (ticksInAir > configType.getFuse() && configType.getFuse() > 0 && !isRemoved())
        {
            setDead(level);
        }
        if (tickCount > (configType.isDepthCharge() ? configType.getDepthChargeLifetime() : bulletLife))
        {
            setDead(level);
        }

        return isRemoved() || isSmoking();
    }

    @Override
    protected boolean handleEntityInProximityTriggerRange(Level level, Entity entity)
    {
        if (getConfigType().getDamageToTriggerer() > 0F)
            entity.hurt(firedShot.getDamageSource(level, this), getConfigType().getDamageToTriggerer());

        return true;
    }

    @Override
    public boolean isShooterEntity(Entity entity)
    {
        return entity == firedShot.getAttacker().orElse(null) || entity == firedShot.getCausingEntity().orElse(null);
    }

    public Optional<LivingEntity> getOwner()
    {
        return firedShot.getAttacker();
    }

    @Override
    public Optional<LivingEntity> getShooter()
    {
        return getOwner();
    }

    @Override
    public IContentType getBulletType()
    {
        return configType;
    }

    @Override
    public Optional<IContentType> getWeaponType()
    {
        return Optional.ofNullable(firedShot.getFireableGun()).map(FireableGun::getType);
    }

    protected void handleSubmunitions(Level level)
    {
        if (configType.isHasSubmunitions() && submunitionDelay < 0)
        {
            deploySubmunitions(level);
            submunitionDelay = 9001;
        }
    }

    public void deploySubmunitions(Level level)
    {
        if (submunitionsSpent || StringUtils.isBlank(configType.getSubmunition()))
            return;

        Vec3 direction = velocity.normalize();
        for (int sm = 0; sm < configType.getNumSubmunitions(); sm++)
        {
            Shootable submunition = ShootableFactory.createSubmunition(level, firedShot, position(), direction).orElse(null);
            if (submunition == null)
                break;
            if (submunition instanceof Bullet bullet)
                bullet.submunitionsSpent = ShootableFactory.releasesItself(bullet.configType);
            level.addFreshEntity(submunition);
        }

        if (configType.isDestroyOnDeploySubmunition())
            detonate(level);
    }

    protected void performRaytraceAndApplyHits(Level level)
    {
        Vec3 origin = position();
        // A barrier ends the way of the round there, as long as nothing stops it before.
        BarrierShells.Meeting barrier = BarrierShells.meet(level, origin, velocity);
        Vec3 traceMotion = barrier == null ? velocity : barrier.at().subtract(origin);
        DeflectorShields.Meeting shield = DeflectorShields.meet(level, firedShot, this, origin, traceMotion);
        if (shield != null)
        {
            barrier = null;
            traceMotion = shield.at().subtract(origin);
        }
        List<BulletHit> hits = Raytracer.raytraceShot(level, this, firedShot.getAttacker().orElse(null), !firedShot.isGlanced() && (ticksInAir < 20 || deflectedAtTick >= 0) ? firedShot.getOwnerEntities() : Collections.emptyList(), origin, traceMotion,
            rewindTicks, 0F, getHitboxSize(), configType);

        float feedbackProgress = 1F;

        if (!hits.isEmpty())
        {
            lastHitPenAmount = 0F;
            lastHitHeadshot = false;
        }

        Set<Entity> deflectionRolled = new HashSet<>();
        for (BulletHit bulletHit : hits)
        {
            if (shield != null && bulletHit.getEntity() == shield.wearer() || isHitIgnored(level, bulletHit))
                continue;

            Vec3 hitPos = origin.add(traceMotion.scale(bulletHit.getIntersectTime()));
            if (tryDeflect(bulletHit, hitPos, deflectionRolled))
                break;
            // A block contact may bounce the round and change velocity. Feedback only covers the incoming traced segment.
            if (bulletHit instanceof BlockHit)
                feedbackProgress = Math.min(feedbackProgress, bulletHit.getIntersectTime());
            if (bulletHit.getEntity() instanceof Player player)
                directHitPlayers.add(player.getUUID());

            ShootingHelper.HitData hitData = ShootingHelper.onHit(level, firedShot, bulletHit, hitPos, velocity,
                new ShootingHelper.HitData(penetratingPower, lastHitPenAmount, lastHitHeadshot, resolvedDriveableParts), this);
            penetratingPower = hitData.penetratingPower();
            lastHitPenAmount = hitData.lastHitPenAmount();
            lastHitHeadshot = hitData.lastHitHeadshot();

            if (isRemoved() || isSmoking() || penetratingPower <= 0F || (configType.isExplodeOnImpact() && ticksInAir > 1))
            {
                feedbackProgress = Math.min(feedbackProgress, bulletHit.getIntersectTime());
                setPos(hitPos);
                setDead(level);
                break;
            }
        }
        // Not one that was turned aside or bounced off something on the way there
        boolean arrives = !isRemoved() && !isSmoking() && deflectedAtTick != tickCount && position().equals(origin) && velocity.cross(traceMotion).lengthSqr() < 1.0E-6D;
        if (shield != null && arrives)
            glanceOff(shield);
        else if (barrier != null && arrives)
        {
            setPos(barrier.at());
            barrier.shell().take(barrier.at(), AbilityBarrier.weigh(firedShot), firedShot.getAttacker().orElse(null));
            setDead(level);
        }
        nearMissRecipients = NearMissHandler.dispatch(level, firedShot, origin, origin.add(traceMotion.scale(feedbackProgress)), directHitPlayers, nearMissRecipients);
    }

    /**
     * A guided round flown level just above natural ground skims over it instead of striking it: the descent is cancelled and
     * the block hit dropped. Both sides trace the same hit, so they agree without a packet.
     */
    private boolean trySkimGround(BulletHit bulletHit)
    {
        float tolerance = configType.getMissileGroundSkimTolerance();
        if (!(bulletHit instanceof BlockHit hit) || tolerance <= 0F || !MissileFlightProfile.isGuided(configType, lockedOnTo != null))
            return false;
        BlockHitResult result = hit.getHitResult();
        double heightAboveSurface = getY() - (result.getBlockPos().getY() + 1D);
        if (!MissileFlightProfile.shouldSkim(tolerance, result.getDirection(), MissileFlightProfile.isSkimmableGround(hit.getBlockstate()), heightAboveSurface, velocity))
            return false;
        velocity = MissileFlightProfile.skimVelocity(velocity, tolerance);
        setDeltaMovement(velocity);
        return true;
    }

    /**
     * Skips a block the round skims over, posts the hit event, and leaves the deflection of a raised block to the server, which
     * decides and tells the clients
     */
    private boolean isHitIgnored(Level level, BulletHit bulletHit)
    {
        // An attack from above is not spent on the side it flies over.
        if (trySkimGround(bulletHit) || flyOver != null && bulletHit instanceof DriveableHit hit && flyOver.isAttacking(hit.getDriveable()))
            return true;
        BulletHitEvent bulletHitEvent = new BulletHitEvent(this, bulletHit);
        PlatformEvents.post(bulletHitEvent);
        return bulletHitEvent.isCanceled() || level.isClientSide && (isDeflectingBlockHit(bulletHit) || DeflectorShields.mayDeflect(bulletHit.getEntity()));
    }

    private boolean isDeflectingBlockHit(BulletHit bulletHit)
    {
        return bulletHit.getEntity() instanceof LivingEntity defender && configType.isDeflectable() && MeleeBlocking.meetsDeflectingBlock(defender, velocity);
    }

    /**
     * A raised block with BlockDeflectChance may send the round back. Each defender rolls once per trace.
     *
     * @return whether the round was deflected and traces no further
     */
    private boolean tryDeflect(BulletHit bulletHit, Vec3 hitPos, Set<Entity> deflectionRolled)
    {
        if (!isDeflectingBlockHit(bulletHit) || !deflectionRolled.add(bulletHit.getEntity()))
            return false;
        Optional<Vec3> deflection = MeleeBlocking.rollDeflection((LivingEntity) bulletHit.getEntity(), velocity);
        if (deflection.isEmpty())
            return false;
        deflect((LivingEntity) bulletHit.getEntity(), hitPos, deflection.get());
        return true;
    }

    /**
     * Sends the round back in the given direction at its current speed, as if fired by the defender, who then owns its hits and
     * kills. Server side.
     */
    protected void deflect(LivingEntity defender, Vec3 hitPos, Vec3 direction)
    {
        MeleeSparks.onDeflect(defender, hitPos, velocity);
        turnBack(defender, hitPos, direction);
    }

    /** Sends the round off in the given direction at its current speed as a shot of whoever turned it. Server side. */
    public void turnBack(LivingEntity defender, Vec3 hitPos, Vec3 direction)
    {
        applyDeflection(hitPos, direction.normalize().scale(velocity.length()));
        firedShot.setAttacker(defender);
        firedShot.setShooter(defender);
        deflectedAtTick = tickCount;
        PacketHandler.sendToTracking(new PacketBulletDeflect(getId(), hitPos, velocity), this);
    }

    /** Lets the round glance off a deflector shield, weaker but still a shot of who fired it. Server side. */
    private void glanceOff(DeflectorShields.Meeting shield)
    {
        firedShot = firedShot.glancedOff(shield.damageShare());
        shield.strike(velocity);
        applyDeflection(shield.at(), shield.direction().scale(velocity.length()));
        deflectedAtTick = tickCount;
        PacketHandler.sendToTracking(new PacketBulletDeflect(getId(), shield.at(), velocity), this);
    }

    /** Moves the round to where it was deflected and gives it its new velocity; either side */
    public void applyDeflection(Vec3 position, Vec3 newVelocity)
    {
        redirect(position, newVelocity);
        if (flightTrail != null)
            flightTrail.restart(position);
    }

    private void redirect(Vec3 position, Vec3 newVelocity)
    {
        velocity = newVelocity;
        setPos(position);
        setDeltaMovement(velocity);
        setOrientation(velocity);
    }

    public void handleBounceOrStop(Level level, BlockHitResult hitResult, Vec3 hitVec)
    {
        handleBounceOrStop(level, getSurfaceNormal(hitResult.getDirection()), hitVec);
    }

    public void handleBounceOrStop(Level level, Vec3 surfaceNormal, Vec3 hitVec)
    {
        if (configType.getBounciness() <= 0F)
        {
            // No bounce: stop at impact point
            if (level instanceof ServerLevel serverLevel && configType.isStickInBlocks())
                ThrownGun.stick(serverLevel, firedShot.getAttacker().orElse(null), configType, hitVec, velocity);
            setPos(hitVec);
            setDead(level);
            return;
        }

        Vec3 preHitVel = hitVec.subtract(position());
        Vec3 postHitVel = velocity.subtract(preHitVel);

        if (velocity.lengthSqr() < 0.1F * initialSpeed)
        {
            setPos(hitVec);
            setDead(level);
            return;
        }

        double lambda = postHitVel.length() / velocity.length();

        double normalProjection = surfaceNormal.dot(postHitVel);
        // normal component (scaled down)
        Vec3 normal = surfaceNormal.scale(-normalProjection);

        // tangential component
        Vec3 orthog = postHitVel.add(normal);

        normal = normal.scale(configType.getBounciness() / 3.0F);
        orthog = orthog.scale(configType.getBounciness());

        postHitVel = orthog.add(normal);
        Vec3 totalVel = preHitVel.add(postHitVel);

        setPos(position().add(totalVel));
        setDeltaMovement(postHitVel.scale(1.0D / lambda));
    }

    protected static Vec3 getSurfaceNormal(Direction side)
    {
        return switch (side)
        {
            case DOWN -> new Vec3(0, -1, 0);
            case UP -> new Vec3(0, 1, 0);
            case NORTH -> new Vec3(0, 0, -1);
            case SOUTH -> new Vec3(0, 0, 1);
            case EAST -> new Vec3(1, 0, 0);
            case WEST -> new Vec3(-1, 0, 0);
        };
    }

    @Override
    protected void applyDragAndGravity()
    {
        if (configType.isDepthCharge())
        {
            double gravity = ModPhysics.gravity(ShootableType.FALL_SPEED_COEFFICIENT * configType.getFallSpeed(), level());
            float drag = ProjectileDrag.factor(this, configType.getDragInAir(), configType.getDragInWater());
            velocity = DepthChargePhysics.velocity(velocity, isInWater(), gravity, drag);
            setDeltaMovement(velocity);
            return;
        }
        if (configType.isTorpedo() || configType.getRotorcraftDrone() != null)
            return;

        double gravity = ModPhysics.gravity(ShootableType.FALL_SPEED_COEFFICIENT * configType.getFallSpeed(), level());
        // In air a round with speed-dependent drag loses it instead of a constant share; water and lava keep theirs.
        double drag = quadraticDrag > 0D && !isInWater() && !isInLava() ? BallisticDrag.retention(quadraticDrag, velocity.length())
            : ProjectileDrag.factor(this, configType.getDragInAir(), configType.getDragInWater());
        velocity = velocity.scale(drag).add(0, -gravity, 0);
        setDeltaMovement(velocity);
    }

    protected void updateTorpedoVelocity()
    {
        if (!configType.isTorpedo() || configType.isDepthCharge())
            return;
        // A modern torpedo that has a target is steered by its seeker alone, in depth as well.
        if (configType.isModernTorpedo() && lockedOnTo != null)
            return;

        if (isInWater())
        {
            Vec3 direction = velocity.normalize();
            // An old torpedo settles towards a running depth; a modern one keeps the depth it is at.
            velocity = new Vec3(direction.x, configType.isModernTorpedo() ? velocity.y : velocity.y * 0.3, direction.z);
        }
        else
        {
            double gravity = ModPhysics.gravity(ShootableType.FALL_SPEED_COEFFICIENT * configType.getFallSpeed(), level());
            velocity = velocity.add(0, -gravity, 0);
        }
        setDeltaMovement(velocity);
    }

    /** Only the server detonates; the usual prime delay, fuse and smoke lifecycle still apply. */
    protected boolean handleDepthCharge(Level level)
    {
        if (!level.isClientSide && configType.isDepthCharge())
        {
            int seaLevel = configType.getDepthChargeSeaLevel() == Integer.MIN_VALUE ? FlansMod.teamsManager.getSeaLevel(level) : configType.getDepthChargeSeaLevel();
            if (DepthChargePhysics.shouldDetonate(isInWater(), getY(), seaLevel, configType.getActivationDepth()))
                detonate(level);
        }
        return isRemoved() || isSmoking();
    }

    protected void updatePositionAndOrientation()
    {
        // move by current velocity
        setPos(position().add(velocity));
        // A rotorcraft drone munition's attitude is its flight's, which the server sends its clients.
        if (configType.getRotorcraftDrone() != null)
            return;

        // recompute target angles from motion
        float horiz = (float) Math.hypot(velocity.x, velocity.z);
        float targetYaw = (float) (Math.toDegrees(Math.atan2(velocity.x, velocity.z)));
        float targetPitch = (float) (Math.toDegrees(Math.atan2(velocity.y, horiz)));

        // smooth like old: prev + (curr - prev) * 0.2, but with proper wrap
        setYRot(Mth.rotLerp(0.2F, yRotO, targetYaw));
        setXRot(Mth.rotLerp(0.2F, xRotO, targetPitch));

        // update "previous" fields for next tick interpolation
        yRotO = getYRot();
        xRotO = getXRot();
    }

    protected void updatePenetrationPower()
    {
        // Damp penetration too
        float prevPenetratingPower = penetratingPower;
        penetratingPower *= (1 - configType.getPenetrationDecay());

        if (configType.getPenetrationDecay() > 0F)
            penetrationLosses.add(new PenetrationLoss((prevPenetratingPower - penetratingPower), PenetrationLoss.EnumType.DECAY));
    }

    /**
     * PN is server-steered; accept its vanilla tracked velocity updates instead of predicting pursuit. A modern torpedo
     * picks its target on its own mid-run, so it takes the server's motion too, as does a drone munition, which its pilot's
     * keys steer on the server.
     */
    @Override
    public void lerpMotion(double x, double y, double z)
    {
        if (configType != null && (configType.isProportionalNavigation() || configType.isModernTorpedo() || configType.isDroneMunition()) && Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z))
            setDeltaMovement(x, y, z);
    }

    protected void applyHomingIfLocked(Level level)
    {
        if (isRemoved() || passiveApsJammed || isFlyingOver())
            return;

        LivingEntity owner = firedShot.getAttacker().orElse(null);

        // No lock → try laser guidance
        if (lockedOnTo == null)
        {
            if (configType.isLaserGuidance() && owner != null)
            {
                BlockHitResult hit = laserSpot(owner, configType.getMaxRangeOfMissile());
                if (hit.getType() != HitResult.Type.MISS)
                    applyLaserGuidance(Vec3.atCenterOf(hit.getBlockPos()));
            }
            return;
        }

        if (!isUsableLockOnTarget(lockedOnTo))
        {
            lockedOnTo = null;
            return;
        }

        // Target present: sound & tracking
        if (lockedOnTo instanceof Driveable driveable && driveable.getConfigType() != null)
        {
            String lockedOnSound = driveable.getConfigType().getLockedOnSound();
            if (StringUtils.isNotBlank(lockedOnSound) && soundTime <= 0 && !level.isClientSide)
            {
                PacketPlaySound.sendSoundPacket(lockedOnTo, driveable.getConfigType().getLockedOnSoundRange(), lockedOnSound, false);
                soundTime = driveable.getConfigType().getSoundTime();
            }
        }

        if (tickCount > configType.getTickStartHoming())
        {
            // Geometry: missile → target vector
            Vec3 aim = ImmersiveVehicles.targetPoint(lockedOnTo, lockedOnTo.position());
            double dX = aim.x - getX();
            double dZ = aim.z - getZ();
            double targetY = MissileFlightProfile.aimHeight(lockedOnTo);
            double dY;

            if (configType.isDoTopAttack() && Math.abs(aim.x - getX()) > 2.0 && Math.abs(aim.z - getZ()) > 2.0)
                dY = targetY + 30.0 - getY();
            else
                dY = targetY - getY();

            double dXYZ = Math.sqrt(dX * dX + dY * dY + dZ * dZ);

            // SACLOS: target must stay in crosshair
            if (owner != null && configType.isEnableSACLOS())
            {
                Vec3 origin = guidanceOrigin(owner);
                double dXp = aim.x - origin.x;
                double dYp = aim.y - origin.y;
                double dZp = aim.z - origin.z;

                Vec3 playerLook = guidanceLook(owner);
                Vec3 playerToTarget = new Vec3(dXp, dYp, dZp);

                double angleSaclos = Math.abs(angleBetween(playerLook, playerToTarget));
                if (angleSaclos > Math.toRadians(configType.getMaxDegreeOfSACLOS()))
                    lockedOnTo = null;
            }

            // Range / toggle lock logic
            if (toggleLock)
            {
                toggleLock = false;
                if (dXYZ > configType.getMaxRangeOfMissile())
                    lockedOnTo = null;
            }

            if (lockedOnTo == null)
                return;
            updateVelocityForHoming(velocity, dX, dY, dZ, dXYZ);

            // "Close count" logic – if distance grows too long, drop lock
            if (tickCount > 4 && dXYZ > prevDistanceToEntity)
            {
                closeCount++;
                if (closeCount > 15)
                    lockedOnTo = null;
            }
            else if (closeCount > 0)
                closeCount--;

            prevDistanceToEntity = dXYZ;
        }

    }

    protected void applyLaserGuidance(Vec3 targetPos)
    {
        // Wait until homing is allowed
        if (tickCount <= configType.getTickStartHoming())
            return;

        // Vector from missile to target
        double dX = targetPos.x - getX();
        double dY = targetPos.y - getY();
        double dZ = targetPos.z - getZ();
        double dXYZ = Math.sqrt(dX * dX + dY * dY + dZ * dZ);

        if (toggleLock)
            toggleLock = false;

        updateVelocityForHoming(velocity, dX, dY, dZ, dXYZ);

        // If we’re getting farther away for too long, “drop” the guidance
        if (tickCount > 4 && dXYZ > prevDistanceToTarget)
            closeCount++;
        else if (closeCount > 0)
            closeCount--;

        prevDistanceToTarget = dXYZ;
    }

    private void updateVelocityForHoming(Vec3 velocity, double dX, double dY, double dZ, double dXYZ)
    {
        double speed = velocity.length();
        if (speed < 1.0e-6 || dXYZ < 1.0e-6)
            return; // no meaningful motion

        Vec3 desiredMotion = new Vec3(dX * speed / dXYZ, dY * speed / dXYZ, dZ * speed / dXYZ);
        Vec3 desiredDirection = desiredMotion.normalize();
        Vec3 currentDirection = velocity.normalize();

        // Angle between current and desired directions (radians)
        float angle = (float) Math.abs(angleBetween(currentDirection, desiredDirection));

        // FOV / seeker cone: if target too far off boresight, lose lock. Acoustic and anti-radiation seekers have none.
        if (angle > Math.toRadians(configType.getMaxDegreeOfMissile()) && !configType.isModernTorpedo() && !configType.isAntiRadiation())
        {
            lockedOnTo = null;
            return;
        }

        if (configType.isProportionalNavigation())
        {
            if (!level().isClientSide)
            {
                Vec3 targetVelocity = lockedOnTo == null ? Vec3.ZERO : ImmersiveVehicles.targetVelocity(lockedOnTo);
                Vec3 relativePosition = new Vec3(dX, dY, dZ);
                double gain = ProportionalNavigation.gainAtRange(relativePosition.length(), configType.getProNavGain(), configType.getProNavTerminalRange(),
                    configType.getProNavTerminalGain());
                // An authored ProNavMaxTurnRate (degrees per tick) replaces the LockOnForce turn budget
                double maxTurn = configType.getProNavMaxTurnRate() >= 0F ? Math.toRadians(configType.getProNavMaxTurnRate()) : Math.toRadians(configType.getLockOnForce() * 28.10 / 60);
                setDeltaMovement(ProportionalNavigation.steer(velocity, relativePosition, targetVelocity, gain, maxTurn));
            }
            return;
        }

        // Turn rate per tick scaled by lockOnForce (1 is like 10G)
        double maxTurnThisTick = Math.toRadians(configType.getLockOnForce() * 28.10 / 60);

        // If angle is tiny or within our turn budget, snap to desired direction
        if (angle < 1.0e-3F || angle <= maxTurnThisTick)
        {
            setDeltaMovement(desiredMotion);
            return;
        }

        // Rotate partially towards desiredDir by fraction t = maxTurn / angle
        double t = Math.max(0.0, Math.min(1.0, maxTurnThisTick / angle));
        Vec3 newDir = currentDirection.scale(1.0 - t).add(desiredDirection.scale(t)).normalize();
        Vec3 newVelocity = newDir.scale(speed);
        setDeltaMovement(newVelocity);
    }

    private static double angleBetween(Vec3 first, Vec3 second)
    {
        double lengthProduct = Math.sqrt(first.lengthSqr() * second.lengthSqr());
        if (lengthProduct < 1.0e-12)
            return 0.0;

        double cosine = (first.x * second.x + first.y * second.y + first.z * second.z) / lengthProduct;
        return Math.acos(Math.max(-1.0, Math.min(1.0, cosine)));
    }

    protected void updateShootForSettingPos()
    {
        LivingEntity owner = firedShot.getAttacker().orElse(null);

        if (owner != null && configType.isShootForSettingPos() && !isFirstPositionSetting)
        {
            if (owner instanceof Player player)
            {
                ItemStack stack = player.getMainHandItem();

                if (!stack.isEmpty() && stack.getItem() instanceof GunItem itemGun)
                {
                    impactX = itemGun.getImpactX();
                    impactY = itemGun.getImpactY();
                    impactZ = itemGun.getImpactZ();
                }
            }
            isFirstPositionSetting = true;
        }

        // Phase 1: go straight up until we’re high enough
        if (configType.isShootForSettingPos() && isFirstPositionSetting && isPositionUpper)
        {
            // straight up with same speed
            setDeltaMovement(0.0, velocity.length(), 0.0);

            if (owner != null && getY() - configType.getShootForSettingPosHeight() > owner.getY())
                isPositionUpper = false;
        }

        // Phase 2: travel horizontally toward impactX/Z, then start diving down
        if (configType.isShootForSettingPos() && isFirstPositionSetting && !isPositionUpper)
        {
            double rootx = impactX - getX();
            double rootz = impactZ - getZ();
            double roota = Math.sqrt(rootx * rootx + rootz * rootz);

            double ySpeed = velocity.y;
            double speed = velocity.length();

            if (roota != 0.0)
            {
                double newMotionX = rootx * speed / roota;
                double newMotionZ = rootz * speed / roota;

                // keep current vertical speed, rotate horizontal component
                setDeltaMovement(newMotionX, ySpeed, newMotionZ);
            }

            // close enough to the target X/Z → turn straight down
            if (Math.abs(impactX - getX()) < 1.0 && Math.abs(impactZ - getZ()) < 1.0)
            {
                setDeltaMovement(0.0, -speed, 0.0);
            }
        }
    }

    protected void updateManualGuidance()
    {
        LivingEntity owner = firedShot.getAttacker().orElse(null);

        if (owner != null && configType.isManualGuidance() && configType.getRotorcraftDrone() == null && vlsDelay <= 0 && lockedOnTo == null && !passiveApsJammed && !isFlyingOver())
        {
            // On the server these are the authoritative owner coordinates and rotation.
            Vec3 lookVec = guidanceLook(owner);
            Vec3 origin = guidanceOrigin(owner);

            if (configType.isFixedDirection())
            {
                lookVec = lookVector;
                origin = initialPos;
            }

            float x = (float) (getX() - origin.x);
            float y = (float) (getY() - origin.y);
            float z = (float) (getZ() - origin.z);

            float d = (float) Math.sqrt(x * x + y * y + z * z);
            d += configType.getTurnRadius();

            lookVec = lookVec.normalize();

            Vec3 targetPoint = origin.add(lookVec.scale(d));
            Vec3 diff = targetPoint.subtract(position());

            float speed2 = configType.getTrackPhaseSpeed();
            float turnSpeed = configType.getTrackPhaseTurn();
            // A braking TPV drone hovers, so it barely turns.
            if (tpvBraking)
                turnSpeed = Math.min(turnSpeed, TPV_BRAKING_TURN);

            diff = diff.normalize();

            Vec3 targetSpeed = diff.scale(speed2);

            velocity = velocity.add(targetSpeed.subtract(velocity).scale(turnSpeed));

            setDeltaMovement(velocity);
        }
    }

    // Labjac drone munitions

    /**
     * A TPV drone answers its seated pilot's missile control signals; a rotorcraft drone flies by its pilot's drone keys and aim. Server
     * side: the clients take the motion the server gives the drone.
     */
    protected void updateDroneMunition(Level level)
    {
        if (level.isClientSide || isRemoved() || !configType.isDroneMunition())
            return;
        RotorcraftDroneTuning rotorcraft = configType.getRotorcraftDrone();
        if (rotorcraft != null)
            flyRotorcraftDrone(rotorcraft);
        else
            updateTpvDrone(level);
    }

    /**
     * Whether the drone's pilot still controls it, as the fork judges it: they live in its dimension, the round is manually guided, a TPV
     * drone's pilot sits in a driveable, and their client reported their drone keys within the grace, or the drone is that young.
     */
    private boolean hasDroneController(@Nullable LivingEntity owner, @Nullable DroneMunitionControls.Controls controls, int graceTicks)
    {
        if (!(owner instanceof Player player) || !player.isAlive() || player.level() != level() || !configType.isManualGuidance())
            return false;
        if (configType.isTpvDrone() && Driveable.ofRiddenEntity(player.getVehicle()) == null)
            return false;
        return tickCount <= graceTicks || controls != null && level().getGameTime() - controls.reportedAt() <= graceTicks;
    }

    private void flyRotorcraftDrone(RotorcraftDroneTuning tuning)
    {
        LivingEntity owner = firedShot.getAttacker().orElse(null);
        DroneMunitionControls.Controls controls = owner == null ? null : DroneMunitionControls.get(owner.getUUID(), level().getGameTime());
        boolean controlled = hasDroneController(owner, controls, tuning.getControllerGraceTicks());
        if (owner != null && (controlled || droneAim == null))
            droneAim = guidanceLook(owner);
        Vec3 aim = droneAim == null ? velocity : droneAim;
        RotorcraftDroneFlight.Commands commands = new RotorcraftDroneFlight.Commands(controlled, aim,
            controls == null ? 0F : controls.axis(DroneMunitionControls.CLIMB, DroneMunitionControls.SINK),
            controls == null ? 0F : controls.axis(DroneMunitionControls.YAW_RIGHT, DroneMunitionControls.YAW_LEFT), controls != null && controls.isHeld(DroneMunitionControls.HOVER));
        if (rotorcraftFlight == null)
            rotorcraftFlight = new RotorcraftDroneFlight();
        RotorcraftDroneFlight.Step step = rotorcraftFlight.step(tuning, commands, new RotorcraftDroneFlight.Body(position(), velocity, getYRot(), getXRot(), configType.getDragInAir()));
        if (step.selfDestruct())
        {
            // The fork's self-destruct removes the drone without a blast.
            discard();
            return;
        }
        velocity = step.velocity();
        setDeltaMovement(velocity);
        setYRot(step.yaw());
        setXRot(step.pitch());
    }

    /**
     * The fork's TPV drone: tapping missile up speeds it up, missile down brakes it to a hover, and a tap of missile left or right lets
     * its submunition go once; it never flies much over its top speed, which also takes the edge off the pilot's signal.
     */
    private void updateTpvDrone(Level level)
    {
        if (tickCount == TPV_TOP_SPEED_TICK)
            tpvMaxSpeed = configType.getDroneSpeed() > 0.01F ? configType.getDroneSpeed() * TPV_DRONE_SPEED_SHARE : velocity.length() * TPV_LAUNCH_SPEED_SHARE;
        tpvBraking = false;
        if (!(firedShot.getAttacker().orElse(null) instanceof Player pilot) || Driveable.ofRiddenEntity(pilot.getVehicle()) == null)
            return;
        long now = level.getGameTime();
        DroneMunitionControls.Controls controls = DroneMunitionControls.get(pilot.getUUID(), now);
        float pitch = controls == null ? 0F : controls.pitchSignal();
        float yaw = controls == null ? 0F : controls.yawSignal();
        if (configType.isCanDroneDrop() && !droneDropped && Math.abs(yaw) > 0.2F)
        {
            droneDropped = true;
            level.broadcastEntityEvent(this, EVENT_DRONE_DROPPED);
            deploySubmunitions(level);
            if (isRemoved())
                return;
        }
        TpvDroneThrottle.Result throttle = TpvDroneThrottle.apply(velocity, pitch, tpvMaxSpeed);
        tpvBraking = throttle.braking();
        if (throttle.penalty() < 1F)
            DroneMunitionControls.scalePitchSignal(pilot.getUUID(), now, throttle.penalty());
        velocity = throttle.velocity();
        setDeltaMovement(velocity);
    }

    @Override
    public void handleEntityEvent(byte id)
    {
        if (id == EVENT_DRONE_DROPPED)
            droneDropped = true;
        else
            super.handleEntityEvent(id);
    }

    /** The buzz of a drone or the whistle of a round on its way, started at launch and over again each time it has run out. */
    private void playFlightSound(Level level)
    {
        if (!level.isClientSide && StringUtils.isNotBlank(configType.getFlightSound()) && (tickCount - 1) % configType.getFlightSoundLength() == 0)
            PacketPlaySound.sendSoundPacket(this, FLIGHT_SOUND_RANGE, configType.getFlightSound(), false);
    }

    /** Detonate and retain the bullet as a stationary smoke source when configured. */
    @Override
    public void detonate(Level level)
    {
        if (level.isClientSide || detonated || isRemoved() || tickCount < configType.getPrimeDelay())
            return;

        reportScoutImpact();
        detonate(level, firedShot.getAttacker().orElse(null));
        if (startSmoke())
            setDeltaMovement(Vec3.ZERO);
        else
            discard();
    }

    public void setDead(Level level)
    {
        if (isRemoved())
            return;

        if (!level.isClientSide)
            reportScoutImpact();
        ShootingHelper.onBulletDeath(level, configType, position(), this, Optional.ofNullable(firedShot).flatMap(FiredShot::getAttacker).orElse(null));
        detonated = true;
        if (startSmoke())
            setDeltaMovement(Vec3.ZERO);
        else
            discard();
    }

    /** A scout round tells the player who fired it where it came down and how far that is from them, once. Server side. */
    protected void reportScoutImpact()
    {
        if (scoutReported || configType == null || !configType.isScoutBullet() || firedShot == null || !(firedShot.getAttacker().orElse(null) instanceof Player player))
            return;
        scoutReported = true;
        player.displayClientMessage(Component.translatable("message.flansmodultimate.scout.impact", Math.round(getX()), Math.round(getY()), Math.round(getZ()), Math.round(player.distanceTo(this))), false);
    }

    /**
     * Takes the muzzle from where the weapon is drawn. The shooter may raise it only on being seen to fire, a frame after the round
     * arrived, so a fresh round keeps following it until its trail has begun.
     */
    private void updateMuzzlePath()
    {
        if (muzzlePath != null && (tickCount <= MUZZLE_FOLLOW_TICKS || trailHeldBack))
            muzzlePath.aimFrom(firedShot.getAttacker().map(shooter -> ClientHooks.RENDER.heldMuzzle(shooter, muzzleHand)).orElse(null));
    }

    /** How far from its true position the round is drawn, so that it is seen to leave the muzzle it was fired from. Client side. */
    public Vec3 muzzleOffset(float partialTick)
    {
        if (muzzlePath == null)
            return Vec3.ZERO;
        updateMuzzlePath();
        return muzzlePath.offsetAt(muzzlePath.flown() - position().distanceTo(getPosition(partialTick)));
    }

    /** @return the point on the round's path the given distance behind it, as it is drawn */
    private Vec3 drawnPoint(Vec3 point, double behind)
    {
        return muzzlePath == null ? point : point.add(muzzlePath.offsetAt(muzzlePath.flown() - behind));
    }

    /**
     * Whether effects along the round's flight are drawn. Its first stretch starts at the eye, where they would only be in the way, unless
     * the round is seen to leave a muzzle.
     */
    private boolean showsFlightEffects(boolean obstructive)
    {
        if (ticksInAir > 1)
            return true;
        return muzzlePath != null && muzzlePath.isOffset() && !(obstructive && firedShot.getAttacker().filter(ClientHooks.RENDER::isFirstPersonView).isPresent());
    }

    protected void clientTick(Level level)
    {
        Vec3 from = new Vec3(xo, yo, zo);
        if (flightTrail == null)
            flightTrail = new FlightTrail(from);
        double flown = flightTrail.fly(from, position());
        if (muzzlePath != null)
        {
            updateMuzzlePath();
            muzzlePath.advance(flown);
        }
        if (configType.isDroneMunition())
            ClientHooks.GUN.flyingDroneMunition(firedShot.getAttacker().orElse(null));
        if (configType.isTvGuided() && !tvCameraOffered)
        {
            tvCameraOffered = true;
            ClientHooks.RENDER.followGuidedProjectile(this, firedShot.getAttacker().orElse(null));
        }
        if (level.getFluidState(blockPosition()).is(FluidTags.WATER) && !level.getFluidState(BlockPos.containing(xo, yo, zo)).is(FluidTags.WATER))
            ClientHooks.RENDER.waterImpact(position(), configType.getWeaponType() == EnumWeaponType.SHELL ? 1.5F : 0.35F);
        spawnWaterBubbles(level);
        spawnFlightEffects(flightTrail, from);
        clearFire();
    }

    /**
     * Shows what this tick adds to the flight. Effects stay where they appear, so those of a shot from a weapon that still hangs down wait a
     * tick, until it has been drawn raised and its muzzle is known.
     */
    private void spawnFlightEffects(FlightTrail trail, Vec3 from)
    {
        trailHeldBack = muzzlePath != null && tickCount <= MUZZLE_FOLLOW_TICKS && !isRemoved()
            && firedShot.getAttacker().filter(shooter -> ClientHooks.RENDER.isHeldGunLowered(shooter, muzzleHand)).isPresent();
        if (!trailHeldBack)
            extendTrail(trail, from);
    }

    private void extendTrail(FlightTrail trail, Vec3 from)
    {
        for (FlightTrail.Stretch stretch : trail.advance(from, position()))
        {
            spawnTracerBeam(stretch.to());
            spawnParticles(stretch.from(), stretch.to());
            if (muzzlePath != null)
                muzzlePath.settle();
        }
    }

    @Override
    public void onClientRemoval()
    {
        updateMuzzlePath();
        if (trailHeldBack && flightTrail != null)
        {
            trailHeldBack = false;
            extendTrail(flightTrail, new Vec3(xo, yo, zo));
        }
        super.onClientRemoval();
    }

    protected void spawnWaterBubbles(Level level)
    {
        if (!isInWater())
            return;

        for (int i = 0; i < 4; i++)
        {
            double bubbleMotion = 0.25;
            level.addParticle(ParticleTypes.BUBBLE, getX() - velocity.x * bubbleMotion, getY() - velocity.y * bubbleMotion, getZ() - velocity.z * bubbleMotion, velocity.x, velocity.y + 0.1F,
                velocity.z);
        }
    }

    /**
     * Whether this is an alternate round of a mixed ammunition belt. Both sides derive it from the shot count
     * the round was spawned with, so no extra state needs to be synchronised.
     */
    public boolean isAlternateRound()
    {
        return configType != null && firedShot != null && configType.isAlternateRound(firedShot.getShot());
    }

    /** Leaves the round's 3D tracer beam behind the given point of its latest flight, from the Labjac Edition. */
    private void spawnTracerBeam(Vec3 end)
    {
        TracerBeam beam = configType.tracerBeamFor(isAlternateRound());
        if (beam == null)
            return;

        Vec3 motion = velocity;
        double speed = motion.length();
        if (speed < 1.0E-4D)
        {
            motion = new Vec3(getX() - xo, getY() - yo, getZ() - zo);
            speed = motion.length();
        }
        if (speed < 1.0E-4D)
            return;

        float speedScale = TracerBeam.speedScale(speed);
        double length = beam.length() * speedScale;
        float width = beam.width() * (1F + (speedScale - 1F) * 0.2F);
        double behind = position().distanceTo(end);
        // A beam from a muzzle does not reach back behind it.
        if (muzzlePath != null && muzzlePath.isOffset())
            length = Math.min(length, muzzlePath.flown() - behind);
        Vec3 start = drawnPoint(end.subtract(motion.scale(length / speed)), behind + length);
        ClientHooks.RENDER.spawnTracerBeam(start, drawnPoint(end, behind), beam.red(), beam.green(), beam.blue(), beam.alpha(), width);
    }

    private void spawnParticles(Vec3 from, Vec3 to)
    {
        if (!roundTracerParticle.isBlank() && showsFlightEffects(false))
        {
            spawnRoundTracer(from, to);
            return;
        }
        boolean alternateTrail = configType.isAlternateTrailParticles() && isAlternateRound();
        if (!(configType.isTrailParticles() || alternateTrail) || !showsFlightEffects(true))
            return;

        if (vlsDelay > 0 && StringUtils.isNotBlank(configType.getBoostPhaseParticle()))
            spawnTrail(configType.getBoostPhaseParticle(), 10, from, to);
        else if (!configType.isVls() || vlsDelay <= 0)
        {
            if (alternateTrail)
                spawnTrail(configType.getAlternateTrailParticleType(), configType.getAlternateTrailParticleCount(), from, to);
            else
                spawnTrail(configType.getTrailParticleType(), 10, from, to);
        }
    }

    /** Short, straight particle streak with a bounded cost, independent of legacy smoke-trail jitter. */
    private void spawnRoundTracer(Vec3 start, Vec3 end)
    {
        Vec3 segment = end.subtract(start);
        double distance = segment.length();
        if (!Double.isFinite(distance) || distance < 1.0E-4D)
            return;
        double behind = position().distanceTo(end);
        int count = Math.min(24, Math.max(1, (int) Math.ceil(distance / 2D)));
        for (int i = 1; i <= count; i++)
        {
            Vec3 point = drawnPoint(start.add(segment.scale((double) i / count)), behind + distance * (count - i) / count);
            ClientHooks.RENDER.spawnParticle(roundTracerParticle, point.x, point.y, point.z, 0, 0, 0, 0.4F, 1F / 3F);
        }
    }

    /** Scatters particles along a stretch of the flight path, one tenth of it apart. */
    private void spawnTrail(String particleType, int count, Vec3 start, Vec3 end)
    {
        Vec3 step = end.subtract(start).scale(0.1D);
        double behind = position().distanceTo(end);
        double stepLength = step.length();
        float spread = 0.1F;
        for (int i = 0; i < count; i++)
        {
            Vec3 point = drawnPoint(start.add(step.scale(i)), behind + stepLength * (10 - i));
            double x = point.x + random.nextGaussian() * spread;
            double y = point.y + random.nextGaussian() * spread;
            double z = point.z + random.nextGaussian() * spread;
            ClientHooks.RENDER.spawnParticle(particleType, x, y, z, 0, 0, 0, 1F);
        }
    }
}
