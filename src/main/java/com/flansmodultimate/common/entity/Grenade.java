package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.FlanParticles;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.StoppedProjectiles;
import com.flansmodultimate.common.entity.geometry.DeckAttachment;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.guns.ShootingHelper;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.raytracing.RotatedAxes;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.event.GrenadeProximityEvent;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.*;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.entity.EffectPlatform;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.util.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.*;

// The depth comes from the Minecraft entity hierarchy.
@SuppressWarnings("java:S110")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Grenade extends Shootable implements IFlanEntity<GrenadeType>
{
    public static final int RENDER_DISTANCE = 64;
    private static final int SMOKE_BURST_PUFFS = 5;
    private static final EntityDataAccessor<Boolean> DATA_STATIONARY_PLACEMENT = SynchedEntityData.defineId(Grenade.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Integer> DATA_PAINTJOB_ID = SynchedEntityData.defineId(Grenade.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> DATA_DECK_ATTACHMENT = SynchedEntityData.defineId(Grenade.class, EntityDataSerializers.COMPOUND_TAG);
    private static final String NBT_DECK_ATTACHMENT = "deck_attachment";

    public static final String NBT_THROWER = "thrower_uuid";
    public static final String NBT_PITCH = "rotation_pitch";
    public static final String NBT_YAW = "rotation_yaw";
    public static final String NBT_ROLL = "rotation_roll";
    public static final String NBT_USES = "supply_uses_remaining";
    public static final String NBT_SUPPORT = "placed_support";

    protected GrenadeType configType;
    /** The entity that threw them */
    @Nullable
    protected LivingEntity thrower;
    /** Yeah, I want my grenades to have fancy physics */
    @Getter
    protected RotatedAxes axes = new RotatedAxes();

    /** Model-forward axis retained when a placed grenade has no travel velocity. */
    public Vec3 getFragmentDirection()
    {
        var axis = axes.getXAxis();
        Vec3 forward = new Vec3(axis.x, axis.y, axis.z);
        return attachmentFrame().worldDirection(forward);
    }
    protected Vec3 angularVelocity = new Vec3(0, 0, 0);
    @Getter
    protected float prevRotationRoll;
    /** Set to true when a sticky grenade sticks. Impedes further movement */
    @Getter
    protected boolean stuck;
    /** Stores the position of the block this grenade is stuck to. Used to determine when to unstick */
    protected BlockPos stuckPos;
    @Nullable
    private DeckAttachment deckAttachment;
    /** For deployable bags */
    protected int numUsesRemaining;
    @Nullable
    protected Entity stickedEntity;
    protected int motionTime;

    /** These values are used to store the UUIDs until the next entity update is performed. This prevents issues caused by the loading order */
    protected boolean checkForUUIDs;
    @Nullable
    protected UUID throwerUUID;

    public Grenade(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        super.defineEntityData(data);
        data.define(DATA_STATIONARY_PLACEMENT, false);
        data.define(DATA_DECK_ATTACHMENT, new CompoundTag());
        data.define(DATA_PAINTJOB_ID, 0);
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key)
    {
        super.onSyncedDataUpdated(key);
        if (DATA_DECK_ATTACHMENT.equals(key))
        {
            CompoundTag tag = entityData.get(DATA_DECK_ATTACHMENT);
            deckAttachment = tag.isEmpty() ? null : DeckAttachment.CODEC.parse(NbtOps.INSTANCE, tag).result().orElse(null);
            stuck = deckAttachment != null;
            stuckPos = stuck ? deckAttachment.support() : null;
            if (deckAttachment != null)
            {
                Vec3 angles = deckAttachment.angles();
                axes.setAngles((float) angles.x, (float) angles.y, (float) angles.z);
                angularVelocity = Vec3.ZERO;
                setDeltaMovement(Vec3.ZERO);
            }
        }
        if (DATA_STATIONARY_PLACEMENT.equals(key))
        {
            stuck = entityData.get(DATA_STATIONARY_PLACEMENT);
            if (stuck)
            {
                angularVelocity = Vec3.ZERO;
                setDeltaMovement(Vec3.ZERO);
            }
        }
    }

    /** @return the paintjob of the item this grenade was, 0 for the default one */
    public int getPaintjobId()
    {
        return entityData.get(DATA_PAINTJOB_ID);
    }

    public void setPaintjobId(int paintjobId)
    {
        entityData.set(DATA_PAINTJOB_ID, paintjobId);
    }

    void setStationaryPlacement(boolean placed)
    {
        entityData.set(DATA_STATIONARY_PLACEMENT, placed);
    }

    public Grenade(Level level, GrenadeType grenadeType, Vec3 position, Vec3 direction, @Nullable LivingEntity entity)
    {
        this(level, grenadeType, position, ModUtils.getPitchFromDirection(direction), ModUtils.getYawFromDirection(direction), entity);
    }

    /** Addon firing path with optional launch audio; projectile effects remain defined by its type. */
    public Grenade(Level level, GrenadeType grenadeType, Vec3 position, Vec3 direction, @Nullable LivingEntity entity, boolean playThrowSound)
    {
        this(level, grenadeType, position, ModUtils.getPitchFromDirection(direction), ModUtils.getYawFromDirection(direction), entity, playThrowSound);
    }

    /** For living entities throwing grenades. */
    public Grenade(Level level, GrenadeType grenadeType, @NotNull LivingEntity livingEntity)
    {
        this(level, grenadeType, livingEntity.getEyePosition(), livingEntity.getXRot(), livingEntity.getYRot(), livingEntity);
        inheritDeckMotion(livingEntity);
    }

    public Grenade(Level level, GrenadeType grenadeType, Vec3 position, float rotationPitch, float rotationYaw, @Nullable LivingEntity entity)
    {
        this(level, grenadeType, position, rotationPitch, rotationYaw, entity, true);
    }

    private Grenade(Level level, GrenadeType grenadeType, Vec3 position, float rotationPitch, float rotationYaw, @Nullable LivingEntity entity, boolean playThrowSound)
    {
        super(FlansModEntities.grenadeEntity.get(), level, grenadeType);
        setPos(position);
        this.configType = grenadeType;
        numUsesRemaining = grenadeType.getNumUses();

        float launchScale = 1F;
        if (grenadeType.isRandomDirection() && !level.isClientSide)
        {
            var launch = com.flansmodultimate.common.guns.RandomGrenadeLaunch.sample(random);
            axes.setAngles(launch.yaw(), launch.pitch(), launch.roll());
            rotationYaw = axes.getYaw();
            rotationPitch = axes.getPitch();
            launchScale = launch.speedScale();
        }
        else
        {
            axes.setAngles(rotationYaw + 90F, grenadeType.isSpinWhenThrown() ? rotationPitch : 0F, 0F);
            rotationYaw = grenadeType.isSpinWhenThrown() ? rotationYaw + 90F : 0F;
        }
        setXRot(rotationPitch);
        setYRot(rotationYaw);
        xRotO = rotationPitch;
        yRotO = rotationYaw;

        // Give the grenade velocity in the direction the player is looking
        float speed = 0.5F * grenadeType.getThrowSpeed() * launchScale;
        setDeltaMovement(axes.getXAxis().x * speed, axes.getXAxis().y * speed, axes.getXAxis().z * speed);
        if (grenadeType.isSpinWhenThrown())
            angularVelocity = new Vec3(0, 0, 10);

        if (playThrowSound && grenadeType.getThrowSound() != null)
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().grenadeThrowSoundRange(), grenadeType.getThrowSound(), true);

        thrower = entity;
        // If this can be remotely detonated, add it to the players detonate list
        if (grenadeType.isRemote() && thrower instanceof Player player)
            PlayerData.getInstance(player).getRemoteExplosives().add(this);
        // A device placed while a Teams round runs belongs to that round and goes with it when it ends.
        if (!level.isClientSide)
            FlansMod.teamsManager.stampRoundDevice(this);
    }

    /**
     * A hold-to-throw grenade released by hand, from the Labjac Edition: overhand when the attack button was
     * held, underhand when the use button was, at the given charge of its full speed.
     */
    public static Grenade thrownByHand(Level level, GrenadeType grenadeType, @NotNull LivingEntity thrower, boolean underhand, float charge)
    {
        Grenade grenade = new Grenade(level, grenadeType, thrower.getEyePosition(), thrower.getXRot(), thrower.getYRot(), thrower);
        grenade.setDeltaMovement(grenadeType.handThrowVelocity(grenade.getDeltaMovement(), underhand, charge));
        grenade.inheritDeckMotion(thrower);
        return grenade;
    }

    private void inheritDeckMotion(LivingEntity thrower)
    {
        if (!level().isClientSide)
            setDeltaMovement(getDeltaMovement().add(EmplacementFrame.releaseVelocity(thrower, position())));
    }

    @Override
    public GrenadeType getConfigType()
    {
        if (configType == null && InfoType.getInfoType(getShortName()) instanceof GrenadeType gType)
        {
            configType = gType;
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
        return config == null ? RENDER_DISTANCE : config.grenadeRenderDistance;
    }

    @Override
    public boolean isPickable()
    {
        return !isRemoved() && getConfigType().isDeployableBag();
    }

    @Override
    @NotNull
    public EntityDimensions getDimensions(@NotNull Pose pose)
    {
        if (getConfigType().isDeployableBag())
        {
            return EntityDimensions.fixed(1.0F, 0.5F);
        }
        return super.getDimensions(pose);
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
        buf.writeInt(Optional.ofNullable(thrower).map(Entity::getId).orElse(0));
        buf.writeFloat(axes.getYaw());
        buf.writeFloat(axes.getPitch());
        buf.writeFloat(axes.getRoll());
    }

    @Override
    public void readSpawnData(PacketBuffer buf)
    {
        try
        {
            super.readSpawnData(buf);
            int throwerId = buf.readInt();
            float yaw = buf.readFloat();
            float pitch = buf.readFloat();
            float roll = buf.readFloat();

            if (InfoType.getInfoType(shortname) instanceof GrenadeType gType)
                configType = gType;
            if (configType == null)
            {
                FlansLog.log.warn("Unknown grenade type {}, discarding.", shortname);
                discard();
                return;
            }

            Level level = level();
            if (throwerId != 0 && level.getEntity(throwerId) instanceof LivingEntity living)
            {

                thrower = living;
                throwerUUID = living.getUUID();
            }

            setRot(yaw, pitch);
            yRotO = yaw;
            xRotO = pitch;
            axes.setAngles(yaw, pitch, roll);

            if (entityData.get(DATA_STATIONARY_PLACEMENT))
                angularVelocity = Vec3.ZERO;
            else if (configType.isSpinWhenThrown())
                angularVelocity = new Vec3(0, 0, 10);
        }
        catch (Exception e)
        {
            discard();
            FlansLog.log.warn("Failed to read grenade spawn data", e);
        }
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        if (InfoType.getInfoType(shortname) instanceof GrenadeType gType)
        {
            configType = gType;
            setPaintjobId(tag.getInt(IPaintableItem.NBT_PAINTJOB_ID));
            numUsesRemaining = tag.contains(NBT_USES) ? Math.max(0, Math.min(gType.getNumUses(), tag.getInt(NBT_USES))) : gType.getNumUses();
            if (tag.contains(NBT_DECK_ATTACHMENT))
                entityData.set(DATA_DECK_ATTACHMENT, tag.getCompound(NBT_DECK_ATTACHMENT));
            else if (tag.contains(NBT_SUPPORT))
            {
                stuck = true;
                stuckPos = BlockPos.of(tag.getLong(NBT_SUPPORT));
                angularVelocity = Vec3.ZERO;
                setStationaryPlacement(true);
            }

            if (tag.hasUUID(NBT_THROWER))
            {
                throwerUUID = tag.getUUID(NBT_THROWER);
                checkForUUIDs = true;
            }

            // Orientation
            float yaw = tag.getFloat(NBT_YAW);
            float pitch = tag.getFloat(NBT_PITCH);
            setYRot(yaw);
            setXRot(pitch);
            yRotO = yaw;
            xRotO = pitch;
            axes.setAngles(yaw, pitch, tag.getFloat(NBT_ROLL));
        }
        else
        {
            discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);

        if (thrower != null)
            throwerUUID = thrower.getUUID();
        if (throwerUUID != null)
            tag.putUUID(NBT_THROWER, throwerUUID);

        tag.putInt(NBT_USES, numUsesRemaining);
        if (getPaintjobId() != 0)
            tag.putInt(IPaintableItem.NBT_PAINTJOB_ID, getPaintjobId());
        if (deckAttachment != null)
            tag.put(NBT_DECK_ATTACHMENT, entityData.get(DATA_DECK_ATTACHMENT).copy());
        else if (stuck && stuckPos != null)
            tag.putLong(NBT_SUPPORT, stuckPos.asLong());
        tag.putFloat(NBT_YAW, axes.getYaw());
        tag.putFloat(NBT_PITCH, axes.getPitch());
        tag.putFloat(NBT_ROLL, axes.getRoll());
    }

    @Override
    @NotNull
    public InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand)
    {
        if (!configType.isDeployableBag())
            return InteractionResult.PASS;

        Level level = level();
        if (!level.isClientSide)
        {
            ItemStack weapon = player.getMainHandItem();
            if (!(weapon.getItem() instanceof GunItem gun) || !gun.getConfigType().isAllowRearm())
                weapon = player.getOffhandItem();
            GrenadeDeviceSupport.useSupply(this, player, weapon, stack -> player.getInventory().add(stack));
        }

        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount)
    {
        if (configType.isDetonateWhenShot() && !configType.isBulletProof())
        {
            detonate(level());
            return true;
        }
        return false;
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
            if (shouldDespawn())
            {
                detonated = true;
                discard();
                return;
            }

            resolveUUID(level);
            decrementMotionTime();
            updateStuckState(level);
            spawnTrailParticles(level);
            handleSmoke(level);
            if (isRemoved())
                return;
            handleDetonationConditions(level);
            Vec3 impactMotion = getDeltaMovement();
            handlePhysicsAndMotion(level);
            updateStickToThrower();
            handleStickToEntity(level);
            handleStickToDriveable(level);
            handleStickToEntityAfter(level);
            handleImpactDamage(level, impactMotion);
            if (deckAttachment == null)
                applyDragAndGravity();

            // Fire glitch fix
            if (level.isClientSide)
                clearFire();
        }
        catch (Exception ex)
        {
            FlansLog.log.error("Error ticking grenade {}", shortname, ex);
            discard();
        }
    }

    /** Whether the grenade flies or rolls freely, so that it can be thrown back. */
    public boolean canBeTurned()
    {
        return !stuck && !detonated && stickedEntity == null && deckAttachment == null;
    }

    /** Throws the grenade again with this velocity, as if by whoever turned it. Server side. */
    public void turnBack(LivingEntity by, Vec3 velocity)
    {
        thrower = by;
        throwerUUID = by.getUUID();
        setDeltaMovement(velocity);
        hasImpulse = true;
        hurtMarked = true;
    }

    /** Resolve UUID of thrower */
    protected void resolveUUID(Level level)
    {
        if (level.isClientSide || !checkForUUIDs)
            return;

        if (thrower == null && throwerUUID != null && ((ServerLevel) level).getEntity(throwerUUID) instanceof LivingEntity living)
            thrower = living;

        checkForUUIDs = false;
    }

    protected void decrementMotionTime()
    {
        if (motionTime > 0)
            motionTime--;
    }

    protected void spawnTrailParticles(Level level)
    {
        if (!level.isClientSide || !configType.isTrailParticles())
            return;

        double dx = (getX() - xo) / 10.0;
        double dy = (getY() - yo) / 10.0;
        double dz = (getZ() - zo) / 10.0;

        for (int i = 0; i < 10; i++)
        {
            double x = xo + dx * i;
            double y = yo + dy * i;
            double z = zo + dz * i;

            ClientHooks.RENDER.spawnParticle(configType.getTrailParticleType(), x, y, z, 1F);
        }
    }

    protected boolean handleEntityInProximityTriggerRange(Level level, Entity entity)
    {
        GrenadeProximityEvent event = new GrenadeProximityEvent(this, entity);
        PlatformEvents.post(event);
        if (event.isCanceled())
            return false;

        if (getConfigType().getDamageToTriggerer() > 0F)
            entity.hurt(getDamageSource(), getConfigType().getDamageToTriggerer());

        return true;
    }

    @Override
    public boolean isShooterEntity(Entity entity)
    {
        return entity == thrower;
    }

    @Override
    public Optional<LivingEntity> getOwner()
    {
        return Optional.ofNullable(thrower);
    }

    protected void updateStuckState(Level level)
    {
        if (deckAttachment != null)
        {
            EmplacementFrame frame = attachmentFrame();
            if (frame != EmplacementFrame.TERRAIN && !level.isEmptyBlock(stuckPos))
                setPos(frame.worldPosition(deckAttachment.position()));
            else if (!level.isClientSide)
                entityData.set(DATA_DECK_ATTACHMENT, new CompoundTag());
            return;
        }
        if (stuck && stuckPos != null && level.isEmptyBlock(stuckPos))
        {
            stuck = false;
            setStationaryPlacement(false);
        }
    }

    public EmplacementFrame attachmentFrame()
    {
        if (deckAttachment == null)
            return EmplacementFrame.TERRAIN;
        EmplacementFrame frame = EmplacementFrame.at(level(), deckAttachment.support());
        return deckAttachment.deck().equals(frame.deckId()) ? frame : EmplacementFrame.TERRAIN;
    }

    protected void handlePhysicsAndMotion(Level level)
    {
        if (stuck || configType.isStickToThrower())
            return;

        // Update rotation from axes + angular velocity
        yRotO = axes.getYaw();
        xRotO = axes.getPitch();
        prevRotationRoll = axes.getRoll();

        if (angularVelocity.lengthSqr() > 0.00000001)
            axes.rotateLocal((float) angularVelocity.length(), JomlUtils.fromVec3(angularVelocity.normalize()));

        Vec3 posVec = position(); // current position
        Vec3 nextPosVec = posVec.add(velocity);

        BlockHitResult result = level.clip(new ClipContext(posVec, nextPosVec, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));

        if (result.getType() == HitResult.Type.BLOCK)
            handleBlockHit(level, posVec, velocity, result);
        else
        {
            // No hit, just move. Scaling by the default drag of 1 changes nothing.
            velocity = velocity.scale(configType.getGrenadeAirDrag());
            setPos(getX() + velocity.x, getY() + velocity.y, getZ() + velocity.z);
        }
    }

    protected void handleBlockHit(Level level, Vec3 posVec, Vec3 motionVec, BlockHitResult hit)
    {
        BlockPos blockPos = hit.getBlockPos();
        BlockState state = level.getBlockState(blockPos);

        // If the shape is empty, the block doesn't collide (air, some plants, etc.)
        boolean blocksMovement = !state.getCollisionShape(level(), blockPos, CollisionContext.empty()).isEmpty();

        if (!blocksMovement)
        {
            // Just move if block doesn't stop motion
            setPos(getX() + motionVec.x, getY() + motionVec.y, getZ() + motionVec.z);
            return;
        }

        // Explode on impact
        if (configType.isExplodeOnImpact())
        {
            detonate(level);
            return;
        }

        // Break glass
        ShootingHelper.handleGlassBreak(level, blockPos, state, thrower, configType);

        // Bounce / stick if not penetrating blocks
        if (!configType.isPenetratesBlocks())
            handleBounceAndSticky(posVec, motionVec, hit);
    }

    protected void handleBounceAndSticky(Vec3 posVec, Vec3 motionVec, BlockHitResult hit)
    {
        EmplacementFrame frame = EmplacementFrame.at(level(), hit.getBlockPos());
        if (frame.deckId() != null && (configType.isSticky() || configType.isDeployableBag() && hit.getDirection() == Direction.UP))
        {
            if (!level().isClientSide)
            {
                alignToFace(hit.getDirection());
                attachToDeck(frame, hit.getBlockPos(), hit.getLocation());
            }
            return;
        }

        // The hit and its face are in the support's coordinates. Subtract before converting to float to preserve precision in distant Sable plots.
        Vec3 start = frame.localPosition(posVec);
        Vec3 travel = frame == EmplacementFrame.TERRAIN ? motionVec : frame.localPosition(posVec.add(motionVec)).subtract(start);
        Vector3f motVecF = JomlUtils.fromVec3(travel);
        Vector3f postHitMotVec = JomlUtils.fromVec3(travel.subtract(hit.getLocation().subtract(start)));

        // Reflect based on side hit
        Direction sideHit = hit.getDirection();
        switch (sideHit)
        {
            case UP, DOWN :
                postHitMotVec.y = -postHitMotVec.y;
                break;
            case EAST, WEST :
                postHitMotVec.x = -postHitMotVec.x;
                break;
            case NORTH, SOUTH :
                postHitMotVec.z = -postHitMotVec.z;
                break;
        }

        float motLenSq = motVecF.lengthSquared();
        float lambda = Math.abs(motLenSq) < 0.00000001F ? 1F : postHitMotVec.length() / (float) Math.sqrt(motLenSq);

        // Scale by bounciness
        postHitMotVec.mul(configType.getBounciness() / 2F);
        // Floors and ceilings brake the slide, walls and flight lose speed to drag
        if (sideHit.getAxis() == Direction.Axis.Y)
        {
            postHitMotVec.x *= configType.getGrenadeGroundFriction();
            postHitMotVec.z *= configType.getGrenadeGroundFriction();
        }
        else
            postHitMotVec.mul(configType.getGrenadeAirDrag());

        // Move grenade along path including reflection
        Vec3 rebound = new Vec3(postHitMotVec);
        setPos(frame.worldPosition(hit.getLocation().add(rebound)));

        Vec3 outgoing = lambda > 0F ? rebound.scale(1D / lambda) : Vec3.ZERO;
        velocity = frame == EmplacementFrame.TERRAIN || outgoing.lengthSqr() == 0D ? outgoing : frame.worldDirection(outgoing).scale(outgoing.length());
        setDeltaMovement(velocity);

        // A slow enough bounce comes to rest
        float stopSpeed = configType.getGrenadeStopSpeed();
        boolean cameToRest = stopSpeed > 0F && velocity.lengthSqr() < stopSpeed * stopSpeed;
        if (cameToRest)
            setDeltaMovement(Vec3.ZERO);

        // Random spin
        float randomSpinner = 90F;
        angularVelocity = angularVelocity.add(random.nextGaussian() * randomSpinner, random.nextGaussian() * randomSpinner, random.nextGaussian() * randomSpinner);
        if (cameToRest)
            angularVelocity = Vec3.ZERO;

        // Slow spin based on motion
        angularVelocity = angularVelocity.scale(velocity.lengthSqr());

        // Bounce sound
        if (velocity.lengthSqr() > 0.01D)
        {
            FlansMod.getSoundEvent(configType.getBounceSound()).ifPresent(soundEvent -> playSound(soundEvent.get(), 1.0F, 1.2F / (random.nextFloat() * 0.2F + 0.9F)));
        }

        // Sticky grenades
        if (configType.isSticky())
        {
            // Move to exact hit position
            setPos(hit.getLocation().x, hit.getLocation().y, hit.getLocation().z);

            // Stop all motion
            velocity = Vec3.ZERO;
            setDeltaMovement(velocity);
            angularVelocity = new Vec3(0, 0, 0);

            alignToFace(hit.getDirection());
            stuck = true;
            stuckPos = hit.getBlockPos();
        }
    }

    @Nullable
    public BlockPos supplyBagSupport()
    {
        if (configType == null || !configType.isDeployableBag())
            return null;
        if (stuck && stuckPos != null)
            return stuckPos;
        // Thrown bags resting on ordinary terrain can still have a small downward gravity step.
        BlockPos below = BlockPos.containing(position().subtract(0, 0.05D, 0));
        return getDeltaMovement().lengthSqr() < 0.01D && !level().isEmptyBlock(below) ? below : null;
    }

    public Vec3 supplyBagLocalPosition()
    {
        return deckAttachment == null ? position() : deckAttachment.position();
    }

    public void moveSupplyBag(BlockPos support, Vec3 point, float yawOffset)
    {
        axes.setAngles(axes.getYaw() + yawOffset, axes.getPitch(), axes.getRoll());
        EmplacementFrame destination = EmplacementFrame.at(level(), support);
        if (destination.deckId() != null)
        {
            setStationaryPlacement(false);
            setDeckAttachment(destination, support, point);
        }
        else
        {
            entityData.set(DATA_DECK_ATTACHMENT, new CompoundTag());
            stuckPos = support;
            setStationaryPlacement(true);
            setPos(point);
        }
    }

    void attachToDeck(EmplacementFrame frame, BlockPos support, Vec3 localPoint)
    {
        setDeckAttachment(frame, support, localPoint);
        setPos(frame.worldPosition(localPoint));
    }

    private void setDeckAttachment(EmplacementFrame frame, BlockPos support, Vec3 localPoint)
    {
        var attachment = new DeckAttachment(frame.deckId(), support, localPoint, new Vec3(axes.getYaw(), axes.getPitch(), axes.getRoll()));
        entityData.set(DATA_DECK_ATTACHMENT, (CompoundTag) DeckAttachment.CODEC.encodeStart(NbtOps.INSTANCE, attachment).result().orElseThrow());
    }

    private void alignToFace(Direction face)
    {
        float yaw = axes.getYaw();
        switch (face)
        {
            case DOWN :
                axes.setAngles(yaw, 180F, 0F);
                break;
            case UP :
                axes.setAngles(yaw, 0F, 0F);
                break;
            case NORTH :
                axes.setAngles(270F, 90F, 0F);
                axes.rotateLocalYaw(yaw);
                break;
            case SOUTH :
                axes.setAngles(90F, 90F, 0F);
                axes.rotateLocalYaw(yaw);
                break;
            case WEST :
                axes.setAngles(180F, 90F, 0F);
                axes.rotateLocalYaw(yaw);
                break;
            case EAST :
                axes.setAngles(0F, 90F, 0F);
                axes.rotateLocalYaw(yaw);
                break;
        }
    }

    protected void updateStickToThrower()
    {
        if (!configType.isStickToThrower())
            return;

        if (thrower == null || !thrower.isAlive())
            discard();
        else
            setPos(thrower.getX(), thrower.getY(), thrower.getZ());
    }

    protected void handleStickToEntity(Level level)
    {
        if (!configType.isStickToEntity())
            return;

        if (stickedEntity == null && !stuck)
        {
            ModUtils.queryEntities(level, this, getBoundingBox(), entity -> entity != thrower && !(entity instanceof Grenade)).stream().findFirst().ifPresent(entity -> stickedEntity = entity);
        }

        if (stickedEntity != null)
        {
            setPos(stickedEntity.getX(), stickedEntity.getY(), stickedEntity.getZ());
            if (!stickedEntity.isAlive())
                discard();
        }
    }

    protected void handleStickToDriveable(Level level)
    {
        if (!configType.isStickToDriveable())
            return;

        if (stickedEntity == null && !stuck)
        {
            ModUtils.queryEntities(level, null, getBoundingBox(), Driveable.class, null).stream().findFirst().ifPresent(driveable -> stickedEntity = driveable);
        }

        if (stickedEntity != null)
        {
            setPos(stickedEntity.getX(), stickedEntity.getY(), stickedEntity.getZ());
            if (!stickedEntity.isAlive())
                discard();
        }
    }

    protected void handleStickToEntityAfter(Level level)
    {
        if (!configType.isStickToEntityAfter())
            return;

        if (stickedEntity == null)
        {
            ModUtils.queryEntities(level, this, getBoundingBox(), entity -> entity != thrower && !(entity instanceof Grenade)).stream().findFirst().ifPresent(entity ->
            {
                if (configType.isAllowStickSound())
                {
                    PacketPlaySound.sendSoundPacket(this, configType.getStickSoundRange(), configType.getStickSound(), true);
                }
                stickedEntity = entity;
            });
        }

        if (stickedEntity != null)
        {
            setPos(stickedEntity.getX(), stickedEntity.getY(), stickedEntity.getZ());
            if (!stickedEntity.isAlive())
                discard();
        }
    }

    protected void handleImpactDamage(Level level, Vec3 impactMotion)
    {
        if (stuck || (!configType.useKineticDamageSystem() && configType.getDamage().getDamageVsLiving() <= 0F && configType.getDamage().getDamageVsPlayer() <= 0F))
            return;

        double speedSq = impactMotion.lengthSqr();
        if (speedSq < 0.01)
            return;

        List<LivingEntity> list = ModUtils.queryLivingEntities(level, this, getBoundingBox());
        for (LivingEntity living : list)
        {
            if (living == thrower && tickCount < 10)
                continue;

            float damage = configType.useKineticDamageSystem() ? ShootingHelper.getKineticDamage(configType.getMass(), impactMotion.length()) : ShootingHelper.getDamage(living, this, null);
            living.hurt(getDamageSource(), damage);
        }
    }

    @Override
    public void detonate(Level level)
    {
        if (level.isClientSide || detonated || isRemoved() || tickCount < configType.getPrimeDelay())
            return;

        if (deckAttachment != null)
            updateStuckState(level);
        detonate(level, thrower);
        if (configType.isSmokerino())
            PacketHandler.sendToAllAround(new PacketFlak(position(), SMOKE_BURST_PUFFS, FlanParticles.FM_SMOKE_SHELL), position(), ModCommonConfig.smokeParticlesRange(), level.dimension());
        startSmokeCounter();
        handleFlashbang(level);
    }

    protected void startSmokeCounter()
    {
        if (!startSmoke())
            discard();
    }

    protected void handleFlashbang(Level level)
    {
        if (!configType.isFlashBang() || level.isClientSide)
            return;

        PacketHandler.sendToAllAround(new PacketParticle(FlanParticles.FM_NU_FLASH, getX(), getY(), getZ(), 0D, 0D, 0D), position(), 128D, level.dimension());
        PacketHandler.sendToAllAround(new PacketParticle(FlanParticles.FM_FLASHER, getX(), getY(), getZ(), 0D, 0.1D, 0D), position(), 128D, level.dimension());
        double smokeRadius = configType.getSmokeRadius();
        AABB aabb = getBoundingBox().inflate(smokeRadius, smokeRadius, smokeRadius);

        List<LivingEntity> list = ModUtils.queryLivingEntities(level, aabb);
        for (LivingEntity entity : list)
        {
            if (entity.distanceTo(this) < configType.getFlashRange() && configType.isFlashDamageEnable())
            {
                if (configType.isFlashEffects())
                {
                    configType.getFlashEffectInstances().forEach(effect -> EffectPlatform.apply(entity, effect, this, getOwner().orElse(null)));
                }
                entity.hurt(getDamageSource(), configType.getFlashDamage());
            }
        }

        PacketHandler.sendToAllAround(new PacketFlak(position(), configType.getSmokeParticlesCount(), configType.getSmokeParticleType()), position(), ModCommonConfig.smokeParticlesRange(),
            level.dimension());

        if (configType.isFlashSoundEnable())
            PacketPlaySound.sendSoundPacket(this, configType.getFlashSoundRange(), configType.getFlashSound(), true);

        PacketHandler.sendToAllAround(new PacketFlashBang(configType.getFlashTime()), position(), configType.getFlashRange(), level.dimension());

        discard();
    }

    protected DamageSource getDamageSource()
    {
        return FlanDamageSources.createDamageSource(level(), this, thrower, FlanDamageSources.SHOOTABLE);
    }
}
