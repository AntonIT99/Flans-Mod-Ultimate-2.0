package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.projectiles.IProximityTarget;
import com.flansmodultimate.common.guns.ShootingHelper;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.physics.ModPhysics;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketFlak;
import com.flansmodultimate.platform.entity.*;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.util.ModUtils;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public abstract class Shootable extends FlanSpawnEntity implements SpawnDataEntity
{
    public static final float DEFAULT_HITBOX_SIZE = 0.5F;

    public static final String NBT_TYPE_NAME = "type";
    public static final String NBT_SMOKE_TIME = "smoke_time";
    public static final String NBT_DETONATED = "detonated";
    public static final String NBT_SPARES_ALLIES = "spares_allies";
    /** Ticks between the instant effects, such as Instant Damage, that a smoke cloud repeats. */
    private static final int SMOKE_INSTANT_EFFECT_INTERVAL = 20;

    protected static final EntityDataAccessor<String> DATA_SHOOTABLE_TYPE = SynchedEntityData.defineId(Shootable.class, EntityDataSerializers.STRING);
    protected static final EntityDataAccessor<Float> DATA_HITBOX_SIZE = SynchedEntityData.defineId(Shootable.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Boolean> DATA_SMOKING = SynchedEntityData.defineId(Shootable.class, EntityDataSerializers.BOOLEAN);

    protected String shortname = StringUtils.EMPTY;
    protected Vec3 velocity = new Vec3(0, 0, 0);
    /** Stop repeat detonations */
    @Getter
    protected boolean detonated;
    /** Remaining server-side lifetime of the smoke source after detonation. */
    protected int smokeTime;
    /**
     * Whether allies of the owner never set off this one's proximity trigger, whatever the server allows for proximity
     * friendly fire. Devices placed on behalf of a living entity by an addon, such as a soldier laying a mine, are set this
     * way so that the owner's own friendly fire rules decide alone.
     */
    @Getter
    @Setter
    protected boolean sparesAllies;

    protected Shootable(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    protected Shootable(EntityType<?> entityType, Level level, ShootableType type)
    {
        this(entityType, level);
        setShortName(type.getShortName());
        setHitboxSize(type.getHitBoxSize());
    }

    public abstract ShootableType getConfigType();

    public String getShortName()
    {
        return shortname;
    }

    public void setShortName(String s)
    {
        shortname = s;
        entityData.set(DATA_SHOOTABLE_TYPE, shortname);
    }

    public float getHitboxSize()
    {
        return entityData.get(DATA_HITBOX_SIZE);
    }

    public void setHitboxSize(float hitboxSize)
    {
        hitboxSize = Math.max(0.01F, hitboxSize);
        entityData.set(DATA_HITBOX_SIZE, hitboxSize);
        if (!level().isClientSide)
            refreshDimensions();
    }

    @Override
    @NotNull
    public Vec3 getDeltaMovement()
    {
        return velocity;
    }

    @Override
    public void setDeltaMovement(@NotNull Vec3 deltaMovement)
    {
        super.setDeltaMovement(deltaMovement);
        velocity = deltaMovement;
        hasImpulse = true;
    }

    @Override
    public void setDeltaMovement(double pX, double pY, double pZ)
    {
        super.setDeltaMovement(pX, pY, pZ);
        velocity = new Vec3(pX, pY, pZ);
        hasImpulse = true;
    }

    @Override
    public void lerpMotion(double pX, double pY, double pZ)
    {
        // no-op: ignore vanilla client interpolation
    }

    @Override
    @NotNull
    public EntityDimensions getDimensions(@NotNull Pose pose)
    {
        float hitboxSize = getHitboxSize();
        return EntityDimensions.fixed(hitboxSize, hitboxSize);
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_SHOOTABLE_TYPE, StringUtils.EMPTY);
        data.define(DATA_HITBOX_SIZE, DEFAULT_HITBOX_SIZE);
        data.define(DATA_SMOKING, false);
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key)
    {
        super.onSyncedDataUpdated(key);
        if (DATA_HITBOX_SIZE.equals(key))
            refreshDimensions();
    }

    @Override
    public void writeSpawnData(PacketBuffer buf)
    {
        buf.writeUtf(shortname);
        buf.writeFloat(getHitboxSize());
        buf.writeDouble(velocity.x);
        buf.writeDouble(velocity.y);
        buf.writeDouble(velocity.z);
    }

    @Override
    public void readSpawnData(PacketBuffer buf)
    {
        setShortName(buf.readUtf());
        setHitboxSize(buf.readFloat());
        double vx = buf.readDouble();
        double vy = buf.readDouble();
        double vz = buf.readDouble();
        velocity = new Vec3(vx, vy, vz);
        setDeltaMovement(velocity);
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        setShortName(tag.getString(NBT_TYPE_NAME));
        smokeTime = tag.getInt(NBT_SMOKE_TIME);
        entityData.set(DATA_SMOKING, smokeTime > 0);
        detonated = tag.getBoolean(NBT_DETONATED) || smokeTime > 0;
        sparesAllies = tag.getBoolean(NBT_SPARES_ALLIES);
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        tag.putString(NBT_TYPE_NAME, shortname);
        if (smokeTime > 0)
            tag.putInt(NBT_SMOKE_TIME, smokeTime);
        if (detonated)
            tag.putBoolean(NBT_DETONATED, true);
        if (sparesAllies)
            tag.putBoolean(NBT_SPARES_ALLIES, true);
    }

    protected boolean isSmoking()
    {
        return entityData.get(DATA_SMOKING);
    }

    /** Starts the common smoke-cloud lifecycle for bullets and grenades. */
    protected boolean startSmoke()
    {
        int duration = getConfigType().getSmokeTime();
        if (duration <= 0)
            return false;

        smokeTime = duration;
        entityData.set(DATA_SMOKING, true);
        return true;
    }

    /**
     * Emits smoke and applies its configured effects. Particle and gameplay work is server-authoritative;
     * clients merely retain the projectile while the synchronized smoking flag is set.
     *
     * @return whether this shootable is currently acting as a smoke source
     */
    protected boolean handleSmoke(Level level)
    {
        if (!isSmoking())
            return false;
        if (level.isClientSide)
            return true;

        ShootableType type = getConfigType();
        PacketHandler.sendToAllAround(new PacketFlak(position(), type.getSmokeParticlesCount(), type.getSmokeParticleType(), getId(), type.getSmokeRadius()), position(),
            ModCommonConfig.smokeParticlesRange(), level.dimension());

        double radius = type.getSmokeRadius();
        double radiusSquared = radius * radius;
        AABB bounds = getBoundingBox().inflate(radius, radius, radius);
        LivingEntity owner = getOwner().orElse(null);
        // Like a lingering potion's cloud, the smoke repeats an instant effect once a second rather than every tick
        boolean instantTick = smokeTime % SMOKE_INSTANT_EFFECT_INTERVAL == 0;
        for (LivingEntity entity : ModUtils.queryLivingEntities(level, bounds))
        {
            if (entity.distanceToSqr(this) >= radiusSquared || hasSmokeProtection(entity))
                continue;
            type.getSmokeEffects().stream()
                .filter(effect -> instantTick || !effect.getEffect().value().isInstantenous())
                .forEach(effect -> EffectPlatform.apply(entity, effect, this, owner));
        }

        if (--smokeTime <= 0)
        {
            entityData.set(DATA_SMOKING, false);
            discard();
        }
        return true;
    }

    private static boolean hasSmokeProtection(LivingEntity entity)
    {
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof CustomArmorItem armour && !armour.isInactive(stack, entity) && armour.getConfigType().isSmokeProtection())
                return true;
        }
        return false;
    }

    protected void applyDragAndGravity()
    {
        double gravity = ModPhysics.gravity(ShootableType.FALL_SPEED_COEFFICIENT * getConfigType().getFallSpeed(), level());
        float drag = ProjectileDrag.factor(this, ShootableType.AIR_DEFAULT_DRAG, ShootableType.WATER_DEFAULT_DRAG);
        velocity = velocity.scale(drag).add(0, -gravity, 0);
        setDeltaMovement(velocity);
    }

    protected boolean shouldDespawn()
    {
        int despawnTime = getConfigType().getDespawnTime();
        if (ModCommonConfig.get().shootableDefaultRespawnTime() > 0)
        {
            despawnTime = Math.min(despawnTime, ModCommonConfig.get().shootableDefaultRespawnTime());
        }
        return despawnTime > 0 && tickCount > despawnTime;
    }

    protected void handleDetonationConditions(Level level)
    {
        ShootableType configType = getConfigType();

        if (level.isClientSide || tickCount < configType.getPrimeDelay())
            return;

        // Fuse
        if (configType.getFuse() > 0 && tickCount > configType.getFuse())
            detonate(level);

        // Proximity triggers
        if (configType.getLivingProximityTrigger() <= 0 && configType.getDriveableProximityTrigger() <= 0)
            return;

        float checkRadius = Math.max(configType.getLivingProximityTrigger(), configType.getDriveableProximityTrigger());
        List<Entity> list = ModUtils.queryEntities(level, this, getBoundingBox().inflate(checkRadius, checkRadius, checkRadius));
        for (Entity entity : list)
        {
            if (triggersProximity(level, configType, entity))
            {
                detonate(level);
                break;
            }
        }
    }

    private boolean triggersProximity(Level level, ShootableType type, Entity entity)
    {
        return !(isShooterEntity(entity) && tickCount < 10) && withinProximityTrigger(type, entity) && permitsProximityTrigger(entity) && handleEntityInProximityTriggerRange(level, entity);
    }

    private boolean withinProximityTrigger(ShootableType type, Entity entity)
    {
        boolean driveable = entity instanceof Driveable || entity instanceof IProximityTarget target && target.flansmodultimateDriveableProximityTarget();
        float radius = 0F;
        if (driveable)
            radius = type.getDriveableProximityTrigger();
        else if (entity instanceof LivingEntity)
            radius = type.getLivingProximityTrigger();
        return radius > 0F && entity.distanceToSqr(this) < radius * radius;
    }

    /**
     * Whether proximity rules permit triggering: allies the owner's fire spares and driveables carrying them are excluded
     * unless proximity friendly fire is enabled. A device that {@link #sparesAllies} keeps them excluded even then, so that
     * the owner's friendly fire rules alone decide.
     */
    private boolean permitsProximityTrigger(Entity entity)
    {
        LivingEntity owner = getOwner().orElse(null);
        if (owner == null || ModCommonConfig.get().shootableProximityTriggerFriendlyFire() && !sparesAllies)
            return true;
        if (entity instanceof LivingEntity living)
            return !FriendlyFireRules.spares(living, owner);
        if (entity instanceof Driveable driveable && driveable.getSeats() != null)
            return Arrays.stream(driveable.getSeats()).noneMatch(seat -> seat != null && seat.getRiddenByEntity() instanceof LivingEntity rider && FriendlyFireRules.spares(rider, owner));
        return true;
    }

    protected abstract boolean handleEntityInProximityTriggerRange(Level level, Entity entity);

    public abstract boolean isShooterEntity(Entity entity);

    public abstract Optional<LivingEntity> getOwner();

    public abstract void detonate(Level level);

    protected void detonate(Level level, LivingEntity causingEntity)
    {
        detonated = true;
        ShootingHelper.onDetonate(level, getConfigType(), position(), this, causingEntity);
    }
}
