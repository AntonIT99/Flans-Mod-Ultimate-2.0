package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.*;
import com.flansmodultimate.api.equipment.MechaMeleeProperties;
import com.flansmodultimate.api.equipment.WeaponBallistics;
import com.flansmodultimate.api.projectiles.AmmunitionArmor;
import com.flansmodultimate.api.projectiles.DetonationRadii;
import com.flansmodultimate.common.FlanEntityPermissions;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.optics.*;
import com.flansmodultimate.common.driveables.visual.SeatVisual;
import com.flansmodultimate.common.item.PlaneItem;
import com.flansmodultimate.common.item.ToolItem;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.event.PlayerEnterSeatEvent;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.entity.FlanEntity;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import com.flansmodultimate.common.eras.EraEntities;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Lightweight mount proxy for a driveable seat.
 *
 * <p>
 * Seats are intentionally not persisted. The owning driveable recreates
 * them after loading and the parent entity ID provides an O(1) client bind,
 * avoiding the legacy loaded-entity scans.
 * </p>
 */
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Seat extends FlanEntity implements IControllable, ISeat, SeatVisual
{
    private static final EntityDataAccessor<Boolean> DATA_SCOPED = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_SIGHT = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_THERMAL = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.BOOLEAN);
    private final OpticsState opticsState = new OpticsState();
    private Entity opticsOccupant;
    /** What the occupant last looked through: a submarine changes from its binoculars to its periscope. */
    private VehicleOptics lastOptics;

    @Nullable
    public VehicleOptics getOptics()
    {
        if (seatInfo == null || driveable == null || driveable.getConfigType() == null)
            return null;
        Periscope periscope = isDriverSeat() && driveable instanceof Vehicle vehicle ? vehicle.getPeriscope() : null;
        if (periscope != null)
            return periscope.getOptics();
        return isDriverSeat() && !seatInfo.getOptics().isOpticsMode() ? driveable.getConfigType().getOptics() : seatInfo.getOptics();
    }

    public boolean isScoped()
    {
        return entityData.get(DATA_SCOPED);
    }

    public int getCurrentSight()
    {
        return entityData.get(DATA_SIGHT);
    }

    public boolean isThermalScoped()
    {
        return isScoped() && entityData.get(DATA_THERMAL);
    }

    public boolean isNightSightActive()
    {
        return isScoped() && getOptics() != null && (getOptics().isNightSight() || Optional.ofNullable(driveable).map(Driveable::getConfigType).map(d -> d.getOptics().isNightSight()).orElse(false));
    }

    public float getScopeZoom()
    {
        VehicleOptics optics = getOptics();
        if (!isScoped() || optics == null)
            return 1F;
        return optics.available() ? optics.zoom(getCurrentSight()) : 7F;
    }

    @Nullable
    public OpticsHud getOpticsHud()
    {
        if (seatInfo == null || driveable == null || driveable.getConfigType() == null)
            return null;
        OpticsHud own = seatInfo.getOptics().getHud();
        int source = own.getInheritSeat();
        if (source == -2 && isDriverSeat() && !own.isOverridePilotDefaults())
            source = 1;
        SeatInfo inherited = source >= 0 ? driveable.getConfigType().getSeat(source) : null;
        return inherited == null ? own : inherited.getOptics().getHud();
    }

    /** Whether the driver has only the periscope to look through, and it does not reach over the water. */
    private boolean isPeriscopeBlocked()
    {
        return isDriverSeat() && driveable instanceof Vehicle vehicle && vehicle.getPeriscope() != null && !vehicle.isPeriscopeClear();
    }

    private void updateOptics(boolean toggle, boolean cycle)
    {
        Entity occupant = getFirstPassenger();
        VehicleOptics definition = getOptics();
        if (opticsOccupant != occupant || lastOptics != definition)
        {
            opticsState.reset();
            opticsOccupant = occupant;
            lastOptics = definition;
        }
        // As in the reference, authored optics work independently of the teams
        // permission for the optional, unconfigured driver zoom.
        boolean allowed = occupant instanceof Player && occupant.isAlive() && definition != null && driveable != null && driveable.isAlive()
            && (definition.available() || isDriverSeat() && driveable instanceof Vehicle && TeamsManager.getInstance().isVehiclesCanZoom())
            && !isPeriscopeBlocked();
        boolean wasActive = opticsState.isActive();
        if (definition == null)
            opticsState.reset();
        else
            opticsState.update(definition, allowed, level().getGameTime(), toggle, cycle);
        entityData.set(DATA_SCOPED, opticsState.isActive());
        entityData.set(DATA_SIGHT, opticsState.getSight());
        entityData.set(DATA_THERMAL, opticsState.isThermal());
        if (wasActive != opticsState.isActive() && occupant != null)
            level().playSound(null, occupant.blockPosition(), SoundEvents.SPYGLASS_USE, SoundSource.PLAYERS, 0.35F, opticsState.isActive() ? 1F : 0.8F);
    }
    private static final EntityDataAccessor<Integer> DATA_PARENT_ID = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SEAT_INDEX = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_AIM_YAW = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_AIM_PITCH = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_INPUT_MASK = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.INT);
    /** Rounds this seat's gun still has to fire, or -1 when the seat mounts no gun. */
    private static final EntityDataAccessor<Integer> DATA_GUN_ROUNDS = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.INT);
    /** What a full magazine of this seat's gun holds. */
    private static final EntityDataAccessor<Integer> DATA_GUN_MAGAZINE_SIZE = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.INT);
    /** Ticks of reload this seat's gun still owes, excluding the ordinary delay between shots. */
    private static final EntityDataAccessor<Integer> DATA_GUN_RELOAD_TICKS = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.INT);
    /** Display name of what this seat's gun has loaded, empty when nothing is. */
    private static final EntityDataAccessor<Component> DATA_GUN_AMMO_NAME = SynchedEntityData.defineId(Seat.class, EntityDataSerializers.COMPONENT);

    private static final int MAX_ORPHAN_TICKS = 100;
    /** The Labjac fork's punch-out: a rider holds the seat against this much, each punch takes a share, and it recovers one a tick. */
    private static final int PUNCH_OUT_HOLD = 20;
    private static final int PUNCH_OUT_BLOW = 5;
    /**
     * Where a rider's feet sit relative to their seat anchor, in blocks.
     *
     * <p>
     * Derived from the 1.7.10 sources rather than estimated. {@code
     * EntitySeat.onUpdate} placed the rider at {@code seat.posY +
     * riddenByEntity.getYOffset()}, {@code EntityPlayer.getYOffset()} returned
     * {@code yOffset - 0.5F} against a standing player's {@code yOffset} of
     * {@code 1.62F}, and 1.7.10 hung a bounding box from {@code posY - yOffset},
     * so the feet landed at {@code seat.posY + 1.12 - 1.62}. Modern {@code
     * setPos} places the feet directly, which makes the same placement a flat
     * -0.5.
     * </p>
     */
    static final double LEGACY_PLAYER_RIDING_OFFSET = -0.5D;
    /**
     * Extra drop for a mecha cockpit, on top of the shared rider offset.
     *
     * <p>
     * Kept at the total it was tuned to by eye while the shared offset was
     * 0.15 short, so correcting that offset does not silently sink every mecha
     * pilot by the same amount.
     * </p>
     */
    private static final double MECHA_COCKPIT_RIDING_OFFSET = -0.05D;
    /**
     * Degrees a rider that is not a player may turn its head away from where its seat faces, and an aircraft gunner its gun
     * before its torso follows, as a player's does.
     */
    private static final float RIDER_HEAD_TURN = 75F;
    /** An empty aircraft spot is this big, so it can be found on a wide deck to set an aircraft down on, as in the fork. */
    private static final EntityDimensions OPEN_AIRCRAFT_SPOT = EntityDimensions.scalable(4F, 2F);

    @Getter @Nullable
    protected Driveable driveable;
    /** How firmly the rider still holds the seat against being punched out of it. Server side. */
    private int punchOutHold = PUNCH_OUT_HOLD;
    @Getter @Nullable
    protected SeatInfo seatInfo;
    @Getter
    protected float prevAimYaw;
    @Getter
    protected float prevAimPitch;

    private boolean clientViewAimInitialized;
    private float clientViewAimYaw;
    private float clientViewAimPitch;
    private float clientViewWorldYaw;
    /** Whether the local driver keeps the turret stabiliser engaged, for vehicles that have one. Client side and transient. */
    private boolean turretStabilizerEngaged = true;
    /** An aircraft gunner's sight stabiliser, released by default as in the fork. Client side. */
    private boolean heliStabilizerEngaged;

    private int orphanTicks;
    private int yawSoundDelay;
    private int pitchSoundDelay;
    private float lastTraverseYaw;
    private float lastTraversePitch;
    private int localInputMask;
    private int previousInputMask;
    private int lastInputSequence;
    private long lastInputGameTime;
    private boolean receivedInputSequence;
    private Entity inputOccupant;
    /** The rider's client predicts the driveable's movement and wants the server's reports. */
    @Getter @Setter
    private boolean inputPredicted;
    /** Game time of the last automated aim, which budgets how far a non-player occupant may turn the seat. */
    private long lastAutomatedAimTime;
    /** The occupant that last aimed the seat by automation, so a new one starts with a fresh budget. */
    @Nullable
    private Entity automatedOccupant;
    /** Whether the seat last sized itself as an empty aircraft spot. */
    private boolean sizedAsOpenSpot;
    /** Where the last player to control this seat looks, relative to the hull, which the seat's own aim follows at its speed. Server side. */
    private float lookYaw;
    private float lookPitch;

    public Seat(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
        noPhysics = true;
    }

    public Seat(Level level, Driveable parent, int seatIndex, SeatInfo info)
    {
        super(FlansModEntities.seatEntity.get(), level);
        noPhysics = true;
        bind(parent, seatIndex, info);
        // Legacy EntitySeat starts looking down the middle of its traverse and
        // keeps whatever aim its last gunner left. Starting at 0 instead drew a
        // gun whose traverse excludes 0, such as a rear gunner's, outside it.
        // The driver's aim drives the saved turret, so it is left alone.
        if (info != null && seatIndex > 0)
        {
            entityData.set(DATA_AIM_YAW, info.getYawCentre());
            prevAimYaw = info.getYawCentre();
        }
    }

    public void bind(@NotNull Driveable parent, int seatIndex, @Nullable SeatInfo info)
    {
        driveable = parent;
        seatInfo = info;
        entityData.set(DATA_PARENT_ID, parent.getId());
        entityData.set(DATA_SEAT_INDEX, seatIndex);
        parent.registerSeatProxy(this);
        snapToParent();
    }

    public int getParentId()
    {
        return entityData.get(DATA_PARENT_ID);
    }

    public int getSeatIndex()
    {
        return entityData.get(DATA_SEAT_INDEX);
    }

    public float getAimYaw()
    {
        return entityData.get(DATA_AIM_YAW);
    }

    public float getAimPitch()
    {
        return entityData.get(DATA_AIM_PITCH);
    }

    /**
     * Aim yaw relative to the driveable's hull. {@link #getAimYaw} is relative to
     * the frame the seat sits in, which is the turret for a vehicle's turret seats.
     */
    public float getHullAimYaw()
    {
        return driveable == null ? getAimYaw() : Mth.wrapDegrees(getAimYaw() + driveable.getSeatAimFrameYaw(this, 1F));
    }

    public float getViewAimYaw()
    {
        return getViewAimYaw(1F);
    }

    /**
     * @param partialTick
     *            the same partial tick the caller is about to compose the chassis yaw
     *            with, so the two interpolate from the same instant. Callers that read
     *            the chassis yaw raw (input sending, once-per-tick bookkeeping) should
     *            keep using the no-arg overload, which behaves as if the tick just landed.
     */
    public float getViewAimYaw(float partialTick)
    {
        if (!clientViewAimInitialized)
            return getAimYaw();
        // A mecha turns its whole torso to follow the driver's look, so the aim
        // reproducing a requested view depends on where the torso currently is.
        // Deriving it from an absolute world yaw on every read keeps the camera
        // steady while the torso interpolates towards the server angle. Storing
        // a relative aim and subtracting the torso motion once per tick instead
        // made the view stutter by one tick worth of torso rotation.
        //
        // The torso motion has to be read with the exact same partial tick the render
        // camera is about to interpolate the chassis yaw with. Subtracting the raw,
        // un-interpolated chassis yaw here left a residual term equal to the gap between
        // the interpolated and raw chassis yaw - zero only at the end of each tick - which
        // reintroduced the same one-tick sawtooth on top of an otherwise perfectly smooth,
        // continuously mouse-driven view whenever the torso was actually turning.
        if (usesAbsoluteViewYaw())
        {
            float relative = Mth.wrapDegrees(clientViewWorldYaw - Mth.rotLerp(partialTick, Objects.requireNonNull(driveable).getPrevYaw(), driveable.getYaw()));
            // A stabilised turret still stops at its traverse limits; a mecha torso is free to spin.
            return driveable instanceof Mecha || seatInfo == null ? relative : seatInfo.clampYaw(relative);
        }
        return clientViewAimYaw;
    }

    /**
     * Whether this seat stores its look as a world yaw instead of a driveable relative aim: a mecha driver, whose torso
     * follows the look, and the driver of a vehicle whose engaged turret stabiliser holds the aim while the hull turns.
     */
    private boolean usesAbsoluteViewYaw()
    {
        return level().isClientSide && (isDriverSeat() && (driveable instanceof Mecha || isTurretStabilizerEngaged()) || isHeliStabilizerEngaged());
    }

    /**
     * Whether this is an aircraft gunner seat authored with {@code AddHeliStabilizerToSeat}, whose sight can hold its world
     * heading while the airframe turns. The fork also stabilises the pilot's optics, which this does not.
     */
    public boolean supportsHeliStabilization()
    {
        return !isDriverSeat() && driveable instanceof Plane && seatInfo != null && seatInfo.isHeliStabilizer();
    }

    public boolean isHeliStabilizerEngaged()
    {
        return heliStabilizerEngaged && supportsHeliStabilization();
    }

    /** Whether this is the driver seat of a vehicle authored with {@code TurretStabilization}. */
    public boolean supportsTurretStabilization()
    {
        return isDriverSeat() && driveable instanceof Vehicle vehicle && vehicle.getVehicleType() != null && vehicle.getVehicleType().isTurretStabilization();
    }

    public boolean isTurretStabilizerEngaged()
    {
        return turretStabilizerEngaged && supportsTurretStabilization();
    }

    /**
     * Engages or releases the turret stabiliser, keeping the current view direction. Client side: the server only follows
     * the aim the client requests, at the turret's own traverse speed.
     *
     * @return whether the stabiliser is now engaged
     */
    public boolean toggleTurretStabilizer()
    {
        boolean turret = supportsTurretStabilization();
        if (!turret && !supportsHeliStabilization())
            return false;
        initializeClientViewAim();
        float viewYaw = getViewAimYaw();
        boolean engaged;
        if (turret)
            engaged = turretStabilizerEngaged = !turretStabilizerEngaged;
        else
            engaged = heliStabilizerEngaged = !heliStabilizerEngaged;
        clientViewAimYaw = viewYaw;
        clientViewWorldYaw = Mth.wrapDegrees(Objects.requireNonNull(driveable).getYaw() + viewYaw);
        return engaged;
    }

    public float getViewAimPitch()
    {
        return clientViewAimInitialized ? clientViewAimPitch : getAimPitch();
    }

    public float getRequestedAimYaw()
    {
        return getViewAimYaw();
    }

    public float getRequestedAimPitch()
    {
        return getViewAimPitch();
    }

    public boolean isAimRequestPending(float epsilon)
    {
        return Math.abs(Mth.wrapDegrees(getRequestedAimYaw() - getAimYaw())) >= epsilon || Math.abs(getRequestedAimPitch() - getAimPitch()) >= epsilon;
    }

    /**
     * World camera angles of the rider in this seat.
     *
     * <p>
     * Aim is local to the driveable, so it is composed with the driveable
     * orientation. Summing the two sets of Euler angles instead makes the aim
     * turn around the world axes, which stops matching the rolled cockpit the
     * rider actually sees as soon as the driveable leaves level flight.
     * </p>
     */
    public LegacyDriveableCoordinates.ViewAngles getMountedView()
    {
        return driveable == null
            ? new LegacyDriveableCoordinates.ViewAngles(getYRot(), getXRot(), 0F)
            : driveable.getMountedViewAngles(getViewAimYaw() + driveable.getSeatAimFrameYaw(this, 1F), getViewAimPitch());
    }

    public float getMountedViewYaw()
    {
        return getMountedView().yaw();
    }

    /** World yaw of a rider looking straight along the rendered driveable. */
    public float getMountedForwardYaw()
    {
        if (driveable == null)
            return getYRot();
        return driveable.getEntityFacingYaw();
    }

    public float getMountedViewPitch()
    {
        return getMountedView().pitch();
    }

    public int getInputMask()
    {
        return entityData.get(DATA_INPUT_MASK);
    }

    public Entity getRiddenByEntity()
    {
        return getFirstPassenger();
    }

    @Override
    public boolean isOccupied()
    {
        return getRiddenByEntity() != null;
    }

    @Override
    public boolean isDriverSeat()
    {
        return seatInfo != null ? seatInfo.isDriver() : getSeatIndex() == 0;
    }

    @Override
    public Optional<IDriveableType> getDriveableType()
    {
        return driveable == null ? Optional.empty() : Optional.ofNullable(driveable.getConfigType());
    }

    @Override
    public Optional<IContentType> getGunType()
    {
        return seatInfo == null ? Optional.empty() : Optional.ofNullable(seatInfo.getGunType());
    }

    public boolean isInputDown(int input)
    {
        return DriveableInput.isDown(getInputMask(), input);
    }

    public boolean isInputRising(int input)
    {
        return DriveableInput.isDown(getInputMask(), input) && !DriveableInput.isDown(previousInputMask, input);
    }

    public void finishInputTick()
    {
        previousInputMask = getInputMask();
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_SCOPED, false);
        data.define(DATA_SIGHT, 0);
        data.define(DATA_THERMAL, false);
        data.define(DATA_PARENT_ID, -1);
        data.define(DATA_SEAT_INDEX, -1);
        data.define(DATA_AIM_YAW, 0F);
        data.define(DATA_AIM_PITCH, 0F);
        data.define(DATA_INPUT_MASK, 0);
        data.define(DATA_GUN_ROUNDS, -1);
        data.define(DATA_GUN_MAGAZINE_SIZE, 0);
        data.define(DATA_GUN_RELOAD_TICKS, 0);
        data.define(DATA_GUN_AMMO_NAME, Component.empty());
    }

    public int getGunRounds()
    {
        return entityData.get(DATA_GUN_ROUNDS);
    }

    public int getGunMagazineSize()
    {
        return entityData.get(DATA_GUN_MAGAZINE_SIZE);
    }

    public int getGunReloadTicks()
    {
        return entityData.get(DATA_GUN_RELOAD_TICKS);
    }

    public Component getGunAmmoName()
    {
        return entityData.get(DATA_GUN_AMMO_NAME);
    }

    /** Publishes what this seat's gunner needs on their HUD. Server side; only changes go out. */
    public void setGunState(int rounds, int magazineSize, int reloadTicks, Component ammoName)
    {
        if (!entityData.get(DATA_GUN_AMMO_NAME).equals(ammoName))
            entityData.set(DATA_GUN_AMMO_NAME, ammoName);
        if (entityData.get(DATA_GUN_ROUNDS) != rounds)
            entityData.set(DATA_GUN_ROUNDS, rounds);
        if (entityData.get(DATA_GUN_MAGAZINE_SIZE) != magazineSize)
            entityData.set(DATA_GUN_MAGAZINE_SIZE, magazineSize);
        if (entityData.get(DATA_GUN_RELOAD_TICKS) != reloadTicks)
            entityData.set(DATA_GUN_RELOAD_TICKS, reloadTicks);
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        // Proxy entities are noSave. Their parent owns all persistent state.
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        // Proxy entities are noSave. Their parent owns all persistent state.
    }

    /**
     * Like its driveable, a seat keeps ticking on a client outside the loaded chunks, so its rider keeps following
     * the driveable there instead of freezing. Server ticking stays bound to loaded chunks.
     */
    @Override
    public boolean isAlwaysTicking()
    {
        return level().isClientSide;
    }

    @Override
    public void tick()
    {
        super.tick();
        prevAimYaw = getAimYaw();
        prevAimPitch = getAimPitch();

        if (!resolveParent())
        {
            if (++orphanTicks > MAX_ORPHAN_TICKS)
                discard();
            return;
        }

        orphanTicks = 0;
        recoverPunchOutHold();
        if (driveable == null || driveable.isRemoved())
        {
            discard();
            return;
        }

        if (seatInfo == null && driveable.getConfigType() != null)
            seatInfo = driveable.getConfigType().getSeat(getSeatIndex());

        driveable.registerSeatProxy(this);
        snapToParent();
        resizeAircraftSpot();

        EnumDriveablePart part = seatInfo == null ? EnumDriveablePart.CORE : seatInfo.getPart();
        boolean keepDestroyedPassengerGun = ModCommonConfig.gunsInDestroyedPartsWork() && !isDriverSeat() && seatInfo != null && seatInfo.getGunType() != null;
        if (!driveable.isPartIntact(part) && isVehicle() && !keepDestroyedPassengerGun)
            ejectPassengers();

        Entity passenger = getFirstPassenger();
        if (passenger != null)
        {
            passenger.fallDistance = 0F;
            if (!level().isClientSide)
                driveable.markUsed();
        }
        else if (!level().isClientSide && getInputMask() != 0)
        {
            entityData.set(DATA_INPUT_MASK, 0);
        }
        if (passenger == null && level().isClientSide)
            clientViewAimInitialized = false;
        if (passenger == null && !level().isClientSide)
        {
            inputOccupant = null;
            receivedInputSequence = false;
        }
        if (!level().isClientSide)
        {
            updateOptics(false, false);
            updateTraverseSounds(passenger);
        }
    }

    /** Plays the seat's yaw and pitch traverse sounds while its occupant is turning it. */
    private void updateTraverseSounds(@Nullable Entity passenger)
    {
        if (yawSoundDelay > 0)
            yawSoundDelay--;
        if (pitchSoundDelay > 0)
            pitchSoundDelay--;

        float yaw = getAimYaw();
        float pitch = getAimPitch();
        boolean yawMoving = Math.abs(Mth.wrapDegrees(yaw - lastTraverseYaw)) > 1.0E-3F;
        boolean pitchMoving = Math.abs(pitch - lastTraversePitch) > 1.0E-3F;
        lastTraverseYaw = yaw;
        lastTraversePitch = pitch;

        if (!(passenger instanceof Player) || seatInfo == null || !seatInfo.isTraverseSounds() || driveable == null
            || (driveable.isUnderWater() && driveable.getConfigType() != null && !driveable.getConfigType().isWorksUnderWater()))
        {
            yawSoundDelay = 0;
            pitchSoundDelay = 0;
            return;
        }

        // Legacy YawBeforePitch holds the pitch sound until the yaw traverse has finished.
        boolean playPitch = pitchMoving && !(seatInfo.isYawBeforePitch() && yawMoving);
        if (yawMoving && yawSoundDelay == 0 && StringUtils.isNotBlank(seatInfo.getYawSound()))
        {
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().vehicleUtilitySoundRange(), seatInfo.getYawSound(), false);
            yawSoundDelay = seatInfo.getYawSoundLength();
        }
        if (playPitch && pitchSoundDelay == 0 && StringUtils.isNotBlank(seatInfo.getPitchSound()))
        {
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().vehicleUtilitySoundRange(), seatInfo.getPitchSound(), false);
            pitchSoundDelay = seatInfo.getPitchSoundLength();
        }
    }

    private boolean resolveParent()
    {
        if (driveable != null && !driveable.isRemoved() && driveable.getId() == getParentId())
            return true;

        Entity candidate = level().getEntity(getParentId());
        if (candidate instanceof Driveable parent)
        {
            driveable = parent;
            seatInfo = parent.getConfigType() == null ? null : parent.getConfigType().getSeat(getSeatIndex());
            return true;
        }
        return false;
    }

    private void snapToParent()
    {
        if (driveable == null)
            return;
        Vec3 position = driveable.getSeatWorldPosition(getSeatIndex());
        setPos(position.x, position.y, position.z);
        setDeltaMovement(Vec3.ZERO);
        LegacyDriveableCoordinates.ViewAngles view = driveable.getMountedViewAngles(getHullAimYaw(), getAimPitch());
        setYRot(view.yaw());
        setXRot(view.pitch());
    }

    /**
     * Once bound, the seat follows the already-interpolated parent locally.
     * Applying its own movement packets as well would introduce a second,
     * slightly different camera position every network tick.
     */
    @Override
    protected void lerpEntity(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport)
    {
        if (level().isClientSide && driveable != null)
            return;
        super.lerpEntity(x, y, z, yaw, pitch, steps, teleport);
    }

    @Override
    public void lerpMotion(double x, double y, double z)
    {
        if (level().isClientSide && driveable != null)
            return;
        super.lerpMotion(x, y, z);
    }

    @Override
    public boolean isPickable()
    {
        // The hold is out of reach: clicks there belong to the vehicle around it.
        return isAlive() && !isTroopHold();
    }

    /** @return whether this seat is one of the hidden seats of a troop hold */
    @Override
    public boolean isTroopHold()
    {
        return seatInfo != null && seatInfo.isTroopHold();
    }

    /** @return whether this seat is a spot where aircraft park */
    public boolean isAircraftSpot()
    {
        return CarrierDocking.isSpot(seatInfo);
    }

    /** @return whether this seat is a spot where the aircraft carries a ground vehicle */
    public boolean isVehicleSpot()
    {
        return VehicleClamps.isSpot(seatInfo);
    }

    private boolean isOpenAircraftSpot()
    {
        return isAircraftSpot() && getPassengers().isEmpty();
    }

    /** Grows an empty aircraft spot and shrinks it again once an aircraft or a player takes it. */
    private void resizeAircraftSpot()
    {
        if (sizedAsOpenSpot != isOpenAircraftSpot())
        {
            sizedAsOpenSpot = !sizedAsOpenSpot;
            refreshDimensions();
        }
    }

    @Override
    @NotNull
    public EntityDimensions getDimensions(@NotNull Pose pose)
    {
        return sizedAsOpenSpot ? OPEN_AIRCRAFT_SPOT : super.getDimensions(pose);
    }

    @Override
    public ItemStack getPickedResult(HitResult target)
    {
        return driveable == null ? ItemStack.EMPTY : driveable.getPickedResult(target);
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount)
    {
        if (driveable == null)
            return false;
        if (punchOut(source))
            return true;
        // A click on the seat is a click on the aircraft: the hull offers the same
        // pickup before treating it as damage.
        EnumDriveablePart part = seatInfo == null ? EnumDriveablePart.CORE : seatInfo.getPart();
        return driveable.hurtFromOutside(part, source, amount) || level().isClientSide;
    }

    private void recoverPunchOutHold()
    {
        if (!level().isClientSide && punchOutHold < PUNCH_OUT_HOLD)
            punchOutHold++;
    }

    /**
     * Labjac punch-out: a player's fists on an occupied seat knock its rider loose, and a few quick blows throw them out. The
     * driver holds on unless the driveable is {@code hijackablePilot}; aircraft spots and the troop hold cannot be emptied so.
     *
     * @return whether the blow was taken as a punch at the rider rather than at the driveable
     */
    private boolean punchOut(DamageSource source)
    {
        if (level().isClientSide || seatInfo == null || getPassengers().isEmpty() || isTroopHold() || isVehicleSpot() || seatInfo.isCarrierSpot() || seatInfo.isHelipad() || seatInfo.isHardpoint())
            return false;
        if (!(source.getEntity() instanceof Player player) || source.getDirectEntity() != player || hasPassenger(player))
            return false;
        if (isDriverSeat() && (driveable.getConfigType() == null || !driveable.getConfigType().isHijackablePilot()))
            return false;
        boolean breaking = punchOutHold <= PUNCH_OUT_BLOW;
        punchOutHold -= PUNCH_OUT_BLOW;
        level().playSound(null, getX(), getY(), getZ(), breaking ? SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR : SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.NEUTRAL, 1F, 1F);
        if (level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.CRIT, getX(), getY() + 0.5D, getZ(), 6, 0.2D, 0.2D, 0.2D, 0.1D);
        if (punchOutHold < 0)
        {
            ejectPassengers();
            punchOutHold = PUNCH_OUT_HOLD;
        }
        return true;
    }

    @Override
    @NotNull
    public InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand)
    {
        if (driveable instanceof Plane plane && plane.isRemoteDrone() && RemoteDroneLink.isController(player.getItemInHand(hand)))
            return plane.interactWithController(player, player.getItemInHand(hand));
        if (driveable == null || !driveable.canPlayerUse(player, getUse()) || ToolItem.isHoldingRepairTool(player))
            return InteractionResult.PASS;
        // An aircraft set down on a deck spot is parked there instead of being placed on the ground.
        if (isAircraftSpot() && player.getItemInHand(hand).getItem() instanceof PlaneItem planeItem)
        {
            if (!level().isClientSide)
                Plane.parkFromItem(this, player, hand, planeItem);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (driveable.mountAttachment(player, player.getItemInHand(hand)))
            return InteractionResult.sidedSuccess(level().isClientSide);
        if (driveable.toggleTieDown(player, hand))
            return InteractionResult.CONSUME;
        if (!SeatOccupants.canEnter(this, player, false))
        {
            if (!level().isClientSide && driveable.locksOut(player, this))
                player.displayClientMessage(Component.translatable("message.flansmodultimate.driveable.passengers.locked"), true);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (level().isClientSide)
            return InteractionResult.SUCCESS;

        if (player == getFirstPassenger())
        {
            player.stopRiding();
            return InteractionResult.CONSUME;
        }
        return tryEnter(player) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    /** @return whether a rider who asks to get out by sneaking stays, because the driveable is held. Server side. */
    public boolean keepsIn(Entity rider)
    {
        if (driveable == null || !driveable.isHeld() || !(rider instanceof Player player) || !player.isAlive() || !player.isShiftKeyDown())
            return false;
        player.setShiftKeyDown(false);
        return true;
    }

    /** What sitting here is to those who say who may use the driveable. */
    public DriveableUse getUse()
    {
        return isDriverSeat() ? DriveableUse.DRIVE : DriveableUse.RIDE;
    }

    /**
     * Seats {@code player} here unless a {@link PlayerEnterSeatEvent} listener cancels
     * it, as the 1.7.10 seat did. Server side.
     */
    public boolean tryEnter(@NotNull Player player)
    {
        return tryEnter(player, false);
    }

    /** Enters after optional cooperative NPC handoff; deployment has its own occupant policy. Server thread. */
    public boolean tryEnter(@NotNull Player player, boolean deployment)
    {
        if (level().isClientSide || player.isSpectator() || driveable == null || !driveable.canPlayerUse(player, getUse()) || !FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ENTER)
            || !SeatOccupants.canEnter(this, player, deployment))
            return false;
        if (PlatformEvents.postCancellable(new PlayerEnterSeatEvent(this, player)))
            return false;
        if (!SeatOccupants.makeRoom(this, player, deployment))
            return false;
        if (player.getVehicle() != null)
            player.stopRiding();
        return player.startRiding(this, true);
    }

    @Override
    protected boolean canAddPassenger(@NotNull Entity passenger)
    {
        // An aircraft parks only on a spot, of a machine that is not itself parked on another.
        if (passenger instanceof Plane plane)
            return getPassengers().isEmpty() && isAircraftSpot() && driveable != null && driveable != plane && !driveable.isWreck() && !driveable.isPassenger();
        // A clamp and a bay take a ground vehicle and nobody else.
        if (isVehicleSpot())
            return passenger instanceof Vehicle && getPassengers().isEmpty() && driveable != null && !driveable.isWreck() && !driveable.isPassenger();
        // The troop hold takes soldiers, never players, while the hold has room beside the soldiers it counts.
        if (isTroopHold() && (passenger instanceof Player || driveable == null || !TroopHold.hasRoom(driveable)))
            return false;
        if (driveable != null && (driveable.isHeld() || driveable.locksOut(passenger, this)))
            return false;
        // Nobody boards a wreck, NPC gunners included.
        return getPassengers().isEmpty() && (driveable == null || !driveable.isWreck()) && passenger instanceof LivingEntity
            && (!(passenger instanceof Player player) || FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ENTER)) && EraEntities.mayBoard(passenger, this);
    }

    @Override
    protected void positionRider(@NotNull Entity passenger, @NotNull MoveFunction move)
    {
        if (!hasPassenger(passenger))
            return;
        if (passenger instanceof Vehicle cargo && driveable != null && isVehicleSpot())
        {
            CargoHoist.hold(cargo, this, move);
            cargo.setDeltaMovement(driveable.getDeltaMovement());
            cargo.fallDistance = 0F;
            cargo.updateProxyPositions();
            return;
        }
        // Legacy driveable seat coordinates already describe the rider anchor.
        // EntityPlayer 1.7.10 contributed a -0.35 Y offset here, whereas the
        // modern default mount offset raises the player by about 0.45 blocks.
        double ridingOffset = getPassengerRidingOffset(passenger, 1F);
        Vec3 riderPosition = driveable == null ? new Vec3(getX(), getY() + ridingOffset, getZ()) : driveable.getRiderWorldPosition(getSeatIndex(), ridingOffset);
        move.accept(passenger, riderPosition.x, riderPosition.y, riderPosition.z);
        passenger.setDeltaMovement(driveable == null ? Vec3.ZERO : driveable.getDeltaMovement());
        passenger.fallDistance = 0F;
        // A parked aircraft ticked before it was moved here, so its own seats and wheels follow it now.
        if (passenger instanceof Driveable parked)
            parked.updateProxyPositions();
        if (driveable != null && passenger instanceof LivingEntity living && !(passenger instanceof Player))
            alignRider(living, driveable);
    }

    /**
     * Turns a rider that is not a player, such as an NPC crew member, as a player's client turns a player in this seat. A
     * gunner looks along its gun and turns its body with it, in an aircraft only once the gun turns further than a torso
     * planted in the cockpit lets it look. Anyone else keeps its body ahead of the driveable, or of the turret for a seat
     * on it, and looks where its AI looks, as far as a seated body can turn its head.
     */
    private void alignRider(LivingEntity rider, Driveable parent)
    {
        float frame = parent.getSeatAimFrameYaw(this, 1F);
        if (!isDriverSeat() && seatInfo != null && seatInfo.getGunType() != null)
        {
            LegacyDriveableCoordinates.ViewAngles view = parent.getMountedViewAngles(getHullAimYaw(), getAimPitch());
            float aim = Mth.wrapDegrees(getAimYaw());
            float body = parent instanceof Plane ? parent.getMountedViewAngles(frame + aim - Mth.clamp(aim, -RIDER_HEAD_TURN, RIDER_HEAD_TURN), 0F).yaw() : view.yaw();
            rider.yBodyRot += Mth.wrapDegrees(body - rider.yBodyRot);
            rider.setYHeadRot(rider.yBodyRot + Mth.wrapDegrees(view.yaw() - rider.yBodyRot));
            rider.setYRot(rider.getYHeadRot());
            rider.setXRot(view.pitch());
            return;
        }
        float facing = parent.getMountedViewAngles(frame, 0F).yaw();
        rider.yBodyRot += Mth.wrapDegrees(facing - rider.yBodyRot);
        float head = rider.yBodyRot + Mth.clamp(Mth.wrapDegrees(rider.getYHeadRot() - rider.yBodyRot), -RIDER_HEAD_TURN, RIDER_HEAD_TURN);
        rider.setYHeadRot(head);
        rider.setYRot(head);
    }

    /** The aim the seat's gun is drawn with at one moment. */
    public float getInterpolatedAimYaw(float partialTick)
    {
        return Mth.rotLerp(partialTick, prevAimYaw, getAimYaw());
    }

    /** The rider's offset at one moment: a gunner behind a handheld weapon keeps the head behind its sights. */
    public double getPassengerRidingOffset(@NotNull Entity passenger, float partialTick)
    {
        double lift = HandheldGunMount.isMounted(seatInfo) ? seatInfo.getHandheldGun().getHeadLift(seatInfo.getPosition(), Mth.lerp(partialTick, prevAimPitch, getAimPitch())) : 0D;
        return getPassengerRidingOffset(passenger) + lift;
    }

    public double getPassengerRidingOffset(@NotNull Entity passenger)
    {
        // A player-shaped occupant, such as an NPC gunner, sits as a player does.
        boolean seatsLikePlayer = passenger instanceof Player || passenger instanceof IFlanSeatOccupant occupant && occupant.flansmodultimateSeatsLikePlayer();
        if (!seatsLikePlayer)
            return 0D;
        return LEGACY_PLAYER_RIDING_OFFSET + (driveable instanceof Mecha ? MECHA_COCKPIT_RIDING_OFFSET : 0D);
    }

    @Override
    @NotNull
    public Vec3 getDismountLocationForPassenger(@NotNull LivingEntity passenger)
    {
        if (driveable != null)
            return driveable.getSafeDismountPosition(passenger, getSeatIndex());
        return super.getDismountLocationForPassenger(passenger);
    }

    public boolean acceptInput(@NotNull ServerPlayer player, int mask, float requestedYaw, float requestedPitch, int sequence)
    {
        if (driveable == null || getFirstPassenger() != player && !(getFirstPassenger() == null && isDriverSeat() && driveable.isRemotelyPilotedBy(player)))
            return false;
        // Sequences belong to a client's session, not to the seat another client
        // previously occupied. A new gunner must not inherit the old replay floor.
        if (inputOccupant != player)
        {
            inputOccupant = player;
            receivedInputSequence = false;
            entityData.set(DATA_INPUT_MASK, 0);
        }
        if (!isNewSequence(sequence))
            return false;

        long now = level().getGameTime();
        // Aim authority is budgeted by elapsed server ticks, not packet count.
        // Same-tick packets may still update held controls, but cannot multiply
        // the configured turret/head aiming speed.
        long elapsed = receivedInputSequence ? Math.max(0L, Math.min(10L, now - lastInputGameTime)) : 1L;
        lastInputGameTime = now;
        lastInputSequence = sequence;
        receivedInputSequence = true;

        lookYaw = requestedYaw;
        lookPitch = requestedPitch;
        turnAim(requestedYaw, requestedPitch, elapsed);
        previousInputMask = getInputMask();
        entityData.set(DATA_INPUT_MASK, DriveableInput.sanitize(mask));
        updateOptics(isInputRising(DriveableInput.TOGGLE_SCOPE), isInputRising(DriveableInput.CYCLE_SIGHT));
        return true;
    }

    /** Turns the aim towards a request, as far as the seat's aiming speed allows in the elapsed ticks and within its limits. */
    private void turnAim(float requestedYaw, float requestedPitch, long elapsed)
    {
        SeatInfo info = seatInfo;
        float yawSpeed = info == null ? 8F : Mth.clamp(Math.abs(info.getAimingSpeed().x), 0.25F, 45F);
        float pitchSpeed = info == null ? 8F : Mth.clamp(Math.abs(info.getAimingSpeed().y), 0.25F, 45F);
        float yawDelta = Mth.clamp(Mth.wrapDegrees(requestedYaw - getAimYaw()), -yawSpeed * elapsed, yawSpeed * elapsed);
        float pitchDelta = Mth.clamp(requestedPitch - getAimPitch(), -pitchSpeed * elapsed, pitchSpeed * elapsed);

        float yaw = getAimYaw() + yawDelta;
        float pitch = getAimPitch() + pitchDelta;
        if (info != null)
        {
            yaw = info.clampYaw(yaw);
            pitch = info.clampPitch(pitch);
        }
        else
        {
            yaw = Mth.wrapDegrees(yaw);
            pitch = Mth.clamp(pitch, -89.9F, 89.9F);
        }

        entityData.set(DATA_AIM_YAW, yaw);
        entityData.set(DATA_AIM_PITCH, pitch);
    }

    /**
     * Turns the gun of this empty seat for one tick towards where the player in the driver seat looks. Server side.
     *
     * @param target
     *            the point that player looks at, which the gun aims at from where it stands; null to turn it parallel to the look
     * @return whether the gun now bears on it
     */
    public boolean followAim(Seat driverSeat, @Nullable Vec3 target)
    {
        Driveable parent = driveable;
        if (level().isClientSide || parent == null || seatInfo == null || !getPassengers().isEmpty())
            return false;
        float yaw = driverSeat.lookYaw;
        float pitch = driverSeat.lookPitch;
        Vec3 gun = target == null ? null : parent.getPassengerGunCentre(getSeatIndex());
        if (gun != null)
        {
            SeatAimSolver.Aim aim = SeatAimSolver.solve(parent::aimedDirection, target.subtract(gun), getHullAimYaw(), getAimPitch());
            yaw = aim.yaw();
            pitch = aim.pitch();
        }
        yaw = Mth.wrapDegrees(yaw - parent.getSeatAimFrameYaw(this, 1F));
        turnAim(CentralGunControl.nextYaw(seatInfo, getAimYaw(), yaw), pitch, 1L);
        return CentralGunControl.bears(getAimYaw(), getAimPitch(), yaw, pitch);
    }

    /** The world direction the occupant looks in, which the seat's own gun may still be turning to. Server side. */
    public Vec3 getLookDirection()
    {
        return driveable == null ? getLookAngle() : driveable.aimedDirection(lookYaw, lookPitch);
    }

    // --- Automation, for occupants that are not players ---

    /** Whether the seat refuses automation: it is not on the server, part of a driveable and occupied by a living entity that is not a player. */
    private boolean refusesAutomation()
    {
        return level().isClientSide || driveable == null || !(getFirstPassenger() instanceof LivingEntity occupant) || occupant instanceof Player || !occupant.isAlive();
    }

    @Override
    public boolean setAutomatedAim(float yaw, float pitch)
    {
        if (refusesAutomation() || !Float.isFinite(yaw) || !Float.isFinite(pitch))
            return false;
        // Aim authority is budgeted by elapsed ticks, as for players: calling more often does not turn faster.
        long now = level().getGameTime();
        Entity occupant = getFirstPassenger();
        long elapsed = automatedOccupant == occupant ? Math.max(0L, Math.min(10L, now - lastAutomatedAimTime)) : 1L;
        automatedOccupant = occupant;
        lastAutomatedAimTime = now;
        turnAim(yaw, pitch, elapsed);
        // The driver's aim turns the turret, as a player driver's does.
        Driveable parent = driveable;
        if (parent != null && parent.isMovementController(this))
            parent.applyAutomatedDriverAim(this);
        return true;
    }

    @Override
    public boolean aimAt(Vec3 target)
    {
        Driveable parent = driveable;
        if (refusesAutomation() || parent == null)
            return false;
        Vec3 origin = parent.getPassengerShootOrigin(getSeatIndex(), 0);
        // A driver without a gun of its own points the driveable's weapons, the primary one first.
        if (origin == null && parent.isMovementController(this))
        {
            Vec3 primary = parent.getDriverWeaponOrigin(false);
            origin = primary != null ? primary : parent.getDriverWeaponOrigin(true);
        }
        if (origin == null)
            return false;
        return aimFrom(parent, origin, target);
    }

    @Override
    public boolean aimDriverWeapon(boolean secondary, Vec3 target)
    {
        Driveable parent = driveable;
        if (refusesAutomation() || parent == null || !parent.isMovementController(this))
            return false;
        Vec3 origin = parent.getDriverWeaponOrigin(secondary);
        return origin != null && aimFrom(parent, origin, target);
    }

    private boolean aimFrom(Driveable parent, Vec3 origin, Vec3 target)
    {
        // The driveable aims the gun by hull-relative yaw; the seat stores it relative to its own frame, such as a turret.
        SeatAimSolver.Aim aim = SeatAimSolver.solve(parent::aimedDirection, target.subtract(origin), getHullAimYaw(), getAimPitch());
        return setAutomatedAim(Mth.wrapDegrees(aim.yaw() - parent.getSeatAimFrameYaw(this, 1F)), aim.pitch());
    }

    @Override
    public boolean setAutomatedTriggers(boolean primary, boolean secondary)
    {
        if (refusesAutomation())
            return false;
        int mask = (primary ? DriveableInput.PRIMARY_FIRE : 0) | (secondary ? DriveableInput.SECONDARY_FIRE : 0);
        previousInputMask = getInputMask();
        entityData.set(DATA_INPUT_MASK, mask);
        // The driver's triggers fire the driveable's own weapons, as a player driver's do.
        Driveable parent = driveable;
        if (parent != null && parent.isMovementController(this))
            parent.acceptAutomatedInput(this, mask, DriveableInput.TRIGGER_MASK);
        return true;
    }

    @Override
    public boolean setAutomatedDriving(Set<DriveControl> controls)
    {
        Driveable parent = driveable;
        if (refusesAutomation() || parent == null)
            return false;
        return parent.acceptAutomatedInput(this, DriveableInput.forControls(controls), DriveableInput.DRIVE_CONTROL_MASK);
    }

    @Override
    public Optional<Vec3> getDriveDirection()
    {
        Driveable parent = driveable;
        return parent == null || !parent.isMovementController(this) ? Optional.empty() : Optional.of(parent.getDriveDirection());
    }

    @Override
    public Optional<Vec3> getDriverWeaponOrigin(boolean secondary)
    {
        Driveable parent = driveable;
        return parent == null || !parent.isMovementController(this) ? Optional.empty() : Optional.ofNullable(parent.getDriverWeaponOrigin(secondary));
    }

    @Override
    public Optional<MechaMeleeProperties> getDriverMeleeProperties(boolean secondary)
    {
        return driveable instanceof Mecha mecha && mecha.isMovementController(this) ? mecha.getDriverMeleeProperties(secondary) : Optional.empty();
    }

    @Override
    public OptionalDouble getDriverMiningReach(boolean secondary)
    {
        return driveable instanceof Mecha mecha && mecha.isMovementController(this) ? mecha.getDriverMiningReach(secondary) : OptionalDouble.empty();
    }

    @Override
    public boolean canDriverMineBlock(boolean secondary, BlockPos position)
    {
        return driveable instanceof Mecha mecha && mecha.isMovementController(this) && mecha.canDriverMineBlock(secondary, position);
    }

    @Override
    public double getDriverMiningProgress(BlockPos position)
    {
        return driveable instanceof Mecha mecha && mecha.isMovementController(this) ? mecha.getMiningProgress(position) : 0D;
    }

    @Override
    public boolean hasDriverRocketPack()
    {
        return driveable instanceof Mecha mecha && mecha.isMovementController(this) && mecha.shouldFly();
    }

    @Override
    public WeaponTriggerState getDriverTriggerState(boolean secondary)
    {
        return driveable != null && driveable.isMovementController(this) ? driveable.getDriverTriggerState(secondary) : ISeat.super.getDriverTriggerState(secondary);
    }

    @Override
    public Optional<Vec3> getDriverWeaponDirection(boolean secondary)
    {
        Driveable parent = driveable;
        return parent == null || !parent.isMovementController(this) ? Optional.empty() : Optional.ofNullable(parent.getDriverWeaponDirection(secondary));
    }

    @Override
    public Optional<WeaponBallistics> getDriverWeaponBallistics(boolean secondary)
    {
        Driveable parent = driveable;
        return parent == null || !parent.isMovementController(this) ? Optional.empty() : Optional.ofNullable(parent.getDriverWeaponBallistics(secondary));
    }

    @Override
    public Optional<AmmunitionArmor> getDriverWeaponArmor(boolean secondary)
    {
        Driveable parent = driveable;
        return parent == null || !parent.isMovementController(this) ? Optional.empty() : parent.getDriverWeaponArmor(secondary);
    }

    @Override
    public boolean isOutOfAmmunition()
    {
        Driveable parent = driveable;
        return parent != null && parent.isOutOfAmmunition(this);
    }

    @Override
    public Optional<AmmunitionArmor> getGunArmor()
    {
        Driveable parent = driveable;
        return parent == null ? Optional.empty() : parent.getSeatGunArmor(this);
    }

    @Override
    public Optional<DetonationRadii> getDriverWeaponDetonation(boolean secondary)
    {
        Driveable parent = driveable;
        return parent == null || !parent.isMovementController(this) ? Optional.empty() : Optional.ofNullable(parent.getDriverWeaponDetonation(secondary));
    }

    @Override
    public boolean isDriverWeaponHullFixed(boolean secondary)
    {
        Driveable parent = driveable;
        return parent != null && parent.isMovementController(this) && parent.isDriverWeaponHullFixed(secondary);
    }

    @Override
    public Optional<Vec3> getGunOrigin()
    {
        return driveable == null ? Optional.empty() : Optional.ofNullable(driveable.getPassengerShootOrigin(getSeatIndex(), 0));
    }

    @Override
    public Optional<Vec3> getGunDirection()
    {
        return driveable == null ? Optional.empty() : Optional.ofNullable(driveable.getPassengerShootDirection(getSeatIndex()));
    }

    private boolean isNewSequence(int sequence)
    {
        return !receivedInputSequence || sequence - lastInputSequence > 0;
    }

    @Override
    public void onMouseMoved(double deltaX, double deltaY)
    {
        SeatInfo info = seatInfo;
        float yawSpeed = info == null ? 0.15F : Math.max(0.01F, Math.abs(info.getAimingSpeed().x) * 0.075F);
        float pitchSpeed = info == null ? 0.15F : Math.max(0.01F, Math.abs(info.getAimingSpeed().y) * 0.075F);
        applyClientAimDelta((float) deltaX * yawSpeed, -(float) deltaY * pitchSpeed);
    }

    /** The latest input step accepted from the rider, which prediction reports acknowledge. */
    public OptionalInt getAcknowledgedInputSequence()
    {
        return receivedInputSequence ? OptionalInt.of(lastInputSequence) : OptionalInt.empty();
    }

    /** Applies a local view impulse while retaining the limits declared by this seat. */
    public void applyClientAimDelta(float yawDelta, float pitchDelta)
    {
        if (!Float.isFinite(yawDelta) || !Float.isFinite(pitchDelta))
            return;

        initializeClientViewAim();
        if (usesAbsoluteViewYaw())
        {
            // The torso is free to spin, so only the pitch keeps its seat limits. A stabilised turret
            // keeps its traverse limits too, measured from where the hull points now.
            clientViewWorldYaw = Mth.wrapDegrees(clientViewWorldYaw + yawDelta);
            if (!(driveable instanceof Mecha) && seatInfo != null && driveable != null)
                clientViewWorldYaw = Mth.wrapDegrees(driveable.getYaw() + seatInfo.clampYaw(Mth.wrapDegrees(clientViewWorldYaw - driveable.getYaw())));
            float pitched = clientViewAimPitch + pitchDelta;
            clientViewAimPitch = Mth.clamp(seatInfo == null ? pitched : seatInfo.clampPitch(pitched), -89.9F, 89.9F);
            return;
        }
        SeatInfo info = seatInfo;
        float yaw = clientViewAimYaw + yawDelta;
        float pitch = clientViewAimPitch + pitchDelta;
        if (info != null)
        {
            yaw = info.clampYaw(yaw);
            pitch = info.clampPitch(pitch);
        }
        clientViewAimYaw = yaw;
        clientViewAimPitch = Mth.clamp(pitch, -89.9F, 89.9F);
    }

    /**
     * Puts back the aim its driveable saved, since seats themselves are not
     * saved, kept within this seat's limits.
     */
    public void restoreAim(float yaw, float pitch)
    {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch))
            return;
        SeatInfo info = seatInfo;
        yaw = info == null ? Mth.wrapDegrees(yaw) : info.clampYaw(yaw);
        pitch = info == null ? Mth.clamp(pitch, -89.9F, 89.9F) : info.clampPitch(pitch);
        entityData.set(DATA_AIM_YAW, yaw);
        entityData.set(DATA_AIM_PITCH, pitch);
        prevAimYaw = yaw;
        prevAimPitch = pitch;
    }

    public void synchronizeClientViewWithAim()
    {
        clientViewAimYaw = getAimYaw();
        clientViewAimPitch = getAimPitch();
        clientViewWorldYaw = Mth.wrapDegrees((driveable == null ? 0F : driveable.getYaw()) + getAimYaw());
        clientViewAimInitialized = true;
    }

    /** Removes torso rotation from relative aim so a mecha look input is consumed only once. */
    public void consumeAimYaw(float yawDelta)
    {
        if (Float.isFinite(yawDelta))
            entityData.set(DATA_AIM_YAW, Mth.wrapDegrees(getAimYaw() - yawDelta));
    }

    private void initializeClientViewAim()
    {
        if (!clientViewAimInitialized)
            synchronizeClientViewWithAim();
    }

    /** Recentres the local view when entering mouse-flight mode. */
    public void resetClientAim()
    {
        clientViewAimYaw = 0F;
        clientViewAimPitch = 0F;
        clientViewWorldYaw = driveable == null ? 0F : driveable.getYaw();
        clientViewAimInitialized = true;
    }

    @Override
    public boolean pressKey(int key, Player player, boolean isOnEvent)
    {
        int input = DriveableInput.forLegacyKey(key);
        if (input == 0)
            return key == 10 && driveable != null && driveable.pressKey(key, player, isOnEvent);
        localInputMask |= input;
        entityData.set(DATA_INPUT_MASK, DriveableInput.sanitize(localInputMask));
        if (!level().isClientSide && isOnEvent)
            return serverHandleKeyPress(key, player);
        return true;
    }

    @Override
    public boolean serverHandleKeyPress(int key, Player player)
    {
        return driveable != null && getFirstPassenger() == player && driveable.handleLegacyKey(this, key, player);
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
        entityData.set(DATA_INPUT_MASK, DriveableInput.sanitize(localInputMask));
    }

    @Override
    public Entity getControllingEntity()
    {
        return getFirstPassenger();
    }

    @Override
    public boolean isDead()
    {
        return isRemoved();
    }

    @Override
    public float getPlayerRoll()
    {
        return driveable == null ? 0F : driveable.getPlayerRoll();
    }

    @Override
    public float getPrevPlayerRoll()
    {
        return driveable == null ? 0F : driveable.getPrevPlayerRoll();
    }

    @Override
    public float getCameraDistance()
    {
        return driveable == null ? 4F : driveable.getCameraDistance();
    }

    @Override
    public LivingEntity getCamera()
    {
        return getFirstPassenger() instanceof LivingEntity living ? living : null;
    }

    @Override
    public Seat getSeat(LivingEntity living)
    {
        return hasPassenger(living) ? this : null;
    }
}
