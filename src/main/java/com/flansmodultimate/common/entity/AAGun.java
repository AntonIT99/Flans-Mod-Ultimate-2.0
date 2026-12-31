package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.immersivevehicles.ImmersiveVehicles;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.IEmplacement;
import com.flansmodultimate.common.FlanEntityPermissions;
import com.flansmodultimate.common.driveables.DriveableRepairRules;
import com.flansmodultimate.common.driveables.collision.AAGunCollisionHelper;
import com.flansmodultimate.common.driveables.physics.ExternalImpulseTracker;
import com.flansmodultimate.common.driveables.visual.AAGunVisual;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.entity.geometry.AAGunBarrelGeometry;
import com.flansmodultimate.common.entity.geometry.AAGunTraverse;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.item.ToolItem;
import com.flansmodultimate.common.physics.ModPhysics;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.entity.*;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.PacketIO;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.common.eras.EraEntities;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.IntStream;

@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class AAGun extends FlanSpawnEntity implements SpawnDataEntity, IFlanEntity<AAGunType>, IMassiveEntity, AAGunVisual, IEmplacement
{
    private final EmplacementControl automation = new EmplacementControl();
    private boolean suppressRemovalDrops;
    private int wreckTicks = -1;
    private static final EntityDataAccessor<Boolean> DATA_WRECK = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.BOOLEAN);
    @Nullable
    private AAGunCollisionHelper collisionHelper;
    public static final int RENDER_DISTANCE = 128;
    public static final float DEFAULT_HITBOX_SIZE = 2F;

    private static final double LEGACY_PLAYER_EYE_HEIGHT = 1.62D;
    private static final int TARGET_ACQUIRE_INTERVAL = 10;

    public static final String NBT_TYPE_NAME = "type";
    public static final String NBT_HEALTH = "health";
    private static final String NBT_WRECK_AGE = "wreck_age";
    public static final String NBT_GUN_YAW = "gun_yaw";
    public static final String NBT_GUN_PITCH = "gun_pitch";
    public static final String NBT_RELOAD_TIMER = "reload_timer";
    public static final String NBT_CURRENT_BARREL = "current_barrel";
    public static final String NBT_SHOTS_FIRED = "shots_fired";
    public static final String NBT_PLACER = "placer";
    public static final String NBT_AMMO = "ammo";
    public static final String NBT_AMMO_SLOT = "slot";
    public static final String NBT_AMMO_STACK = "stack";

    protected static final EntityDataAccessor<String> DATA_AA_TYPE = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.STRING);
    protected static final EntityDataAccessor<Float> DATA_GUN_YAW = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Float> DATA_GUN_PITCH = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.FLOAT);
    protected static final EntityDataAccessor<Integer> DATA_AMMO_MASK = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_RELOAD_TIMER = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_CURRENT_BARREL = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_HEALTH = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Component> DATA_CURRENT_AMMO_NAME = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.COMPONENT);
    protected static final EntityDataAccessor<Integer> DATA_MAGAZINE_LEFT = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_MAGAZINE_SIZE = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.INT);
    /** The reload countdown the gunner's HUD shows; see {@link ShotCooldown#hudReloadTicks}. */
    protected static final EntityDataAccessor<Integer> DATA_HUD_RELOAD_TICKS = SynchedEntityData.defineId(AAGun.class, EntityDataSerializers.INT);

    protected AAGunType configType;
    protected String shortname = StringUtils.EMPTY;
    protected float shootDelay;
    protected int soundTimer;
    protected int currentBarrel;
    protected int ticksSinceUsed;
    protected int shotsFired;
    @Getter
    protected float prevGunYaw;
    @Getter
    protected float prevGunPitch;
    private boolean clientAimInitialized;
    private float clientVisualGunYaw;
    private float clientVisualGunPitch;
    private float clientTargetGunYaw;
    private float clientTargetGunPitch;
    private int clientAimLerpSteps;
    @Getter
    protected float[] barrelRecoil = new float[0];
    protected ItemStack[] ammo = new ItemStack[0];
    @Getter @Setter
    protected boolean shootKeyPressed;
    @Getter @Setter
    protected boolean prevShootKeyPressed;
    @Nullable
    protected UUID placerId;
    @Nullable
    protected Entity target;
    /** Tells the gun's own motion apart from outside pushes, which are weighed against its mass. Server only. */
    private final ExternalImpulseTracker externalImpulses = new ExternalImpulseTracker();

    public AAGun(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    public AAGun(Level level, AAGunType type, double x, double y, double z, @Nullable Player placer)
    {
        super(FlansModEntities.aaGunEntity.get(), level);
        configType = type;
        setShortName(type.getShortName());
        initType();
        setPos(x, y, z);
        if (placer != null)
        {
            placerId = placer.getUUID();
            EmplacementFrame frame = mountFrame();
            setGunYaw(frame == EmplacementFrame.TERRAIN ? placer.getYRot() : ModUtils.getYawFromDirection(frame.localDirection(placer.getLookAngle())));
        }
        setGunPitch(0F);
        setYRot(getGunYaw());
        setXRot(getGunPitch());
    }

    @Override
    public AAGunType getConfigType()
    {
        if (configType == null && InfoType.getInfoType(getShortName()) instanceof AAGunType aaGunType)
        {
            configType = aaGunType;
            initType();
        }
        return configType;
    }

    private void initType()
    {
        if (configType == null)
            return;

        setHealth(configType.getHealth());
        barrelRecoil = new float[configType.getNumBarrels()];

        ItemStack[] previousAmmo = ammo;
        ammo = new ItemStack[configType.getAmmoSlotCount()];
        Arrays.fill(ammo, ItemStack.EMPTY);
        System.arraycopy(previousAmmo, 0, ammo, 0, Math.min(previousAmmo.length, ammo.length));

        updateAmmoMask();
        refreshDimensions();
        if (collisionHelper != null)
            collisionHelper.unregister();
        collisionHelper = new AAGunCollisionHelper(this, configType.getHitBoxWidth(), configType.getHitBoxHeight());
    }

    @Override
    @NotNull
    public EntityDimensions getDimensions(@NotNull Pose pose)
    {
        AAGunType type = configType;
        if (type == null)
            return super.getDimensions(pose);
        // Enclose every yaw of the square hull for broad entity queries.
        return EntityDimensions.scalable(type.getHitBoxWidth() * Mth.SQRT_OF_TWO, type.getHitBoxHeight());
    }

    @Nullable
    public Vec3 clipCollisionBox(Vec3 start, Vec3 end, double inflation)
    {
        return collisionHelper == null ? null : collisionHelper.clipSegment(start, end, inflation);
    }

    @Nullable
    public double[] getCollisionBoxWorldVertices()
    {
        return collisionHelper == null ? null : collisionHelper.copyWorldVertices();
    }

    @Override
    public String getShortName()
    {
        return entityData.get(DATA_AA_TYPE);
    }

    public void setShortName(String s)
    {
        shortname = s;
        entityData.set(DATA_AA_TYPE, shortname);
    }

    public float getGunYaw()
    {
        return entityData.get(DATA_GUN_YAW);
    }

    public void setGunYaw(float yaw)
    {
        entityData.set(DATA_GUN_YAW, Mth.wrapDegrees(yaw));
    }

    public float getGunPitch()
    {
        return entityData.get(DATA_GUN_PITCH);
    }

    /** Client-only visual aim; gameplay and shooting continue to use the synced angles. */
    public float getRenderGunYaw()
    {
        initializeClientAim();
        return level().isClientSide ? clientVisualGunYaw : getGunYaw();
    }

    public float getRenderGunPitch()
    {
        initializeClientAim();
        return level().isClientSide ? clientVisualGunPitch : getGunPitch();
    }

    public void setGunPitch(float pitch)
    {
        entityData.set(DATA_GUN_PITCH, clampPitch(pitch));
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key)
    {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && (DATA_GUN_YAW.equals(key) || DATA_GUN_PITCH.equals(key)))
        {
            initializeClientAim();
            clientTargetGunYaw = getGunYaw();
            clientTargetGunPitch = getGunPitch();
            clientAimLerpSteps = Math.max(clientAimLerpSteps, 2);
        }
    }

    private void initializeClientAim()
    {
        if (!level().isClientSide || clientAimInitialized)
            return;
        clientAimInitialized = true;
        clientVisualGunYaw = clientTargetGunYaw = getGunYaw();
        clientVisualGunPitch = clientTargetGunPitch = getGunPitch();
        prevGunYaw = clientVisualGunYaw;
        prevGunPitch = clientVisualGunPitch;
        clientAimLerpSteps = 0;
    }

    private void tickClientAimInterpolation()
    {
        if (clientAimLerpSteps <= 0)
            return;
        float divisor = clientAimLerpSteps;
        clientVisualGunYaw = Mth.wrapDegrees(clientVisualGunYaw + Mth.wrapDegrees(clientTargetGunYaw - clientVisualGunYaw) / divisor);
        clientVisualGunPitch += (clientTargetGunPitch - clientVisualGunPitch) / divisor;
        --clientAimLerpSteps;
    }

    public int getReloadTimer()
    {
        return entityData.get(DATA_RELOAD_TIMER);
    }

    public void setReloadTimer(int v)
    {
        entityData.set(DATA_RELOAD_TIMER, v);
    }

    /** Ticks the gunner's HUD counts down as a reload, which includes a long delay between shots. */
    public int getHudReloadTicks()
    {
        return entityData.get(DATA_HUD_RELOAD_TICKS);
    }

    public int getHealth()
    {
        return entityData.get(DATA_HEALTH);
    }

    public void setHealth(int value)
    {
        entityData.set(DATA_HEALTH, value);
    }

    /** Repairs a surviving mounting on the server, with the same per-use health cap as driveables. */
    public boolean repairFromTool(int amount)
    {
        AAGunType type = getConfigType();
        if (level().isClientSide || !isAlive() || type == null || amount <= 0 || getHealth() <= 0 || getHealth() >= type.getHealth())
            return false;
        int restored = Math.min(type.getHealth() - getHealth(), (int) DriveableRepairRules.toolAmount(type.getHealth(), amount));
        setHealth(getHealth() + restored);
        return restored > 0;
    }

    public Component getCurrentAmmoName()
    {
        return entityData.get(DATA_CURRENT_AMMO_NAME);
    }

    public void setCurrentBarrel(int barrel)
    {
        AAGunType type = getConfigType();
        int barrelCount = type == null ? 0 : type.getNumBarrels();
        currentBarrel = barrelCount <= 0 ? 0 : Math.floorMod(barrel, barrelCount);
        entityData.set(DATA_CURRENT_BARREL, currentBarrel);
        updateCurrentAmmoName();
    }

    public int getAmmoMask()
    {
        return entityData.get(DATA_AMMO_MASK);
    }

    public int getAmmoSlotCount()
    {
        return ammo.length;
    }

    public ItemStack getAmmo(int slot)
    {
        return slot >= 0 && slot < ammo.length ? ammo[slot] : ItemStack.EMPTY;
    }

    public void setAmmo(int slot, ItemStack stack)
    {
        if (slot < 0 || slot >= ammo.length)
            return;
        ammo[slot] = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack;
        updateAmmoMask();
    }

    public void setAmmoMask(int mask)
    {
        entityData.set(DATA_AMMO_MASK, mask);
    }

    public boolean hasAmmo(int barrelIndex)
    {
        AAGunType type = getConfigType();
        if (type == null)
            return false;

        int slot = ammoSlotForBarrel(barrelIndex);
        return slot >= 0 && slot < Integer.SIZE && (getAmmoMask() & (1 << slot)) != 0;
    }

    private void updateAmmoMask()
    {
        // The client never holds the ammunition stacks, only what the server
        // syncs about them. Recomputing here on the client - initType does, when
        // a loaded gun comes back into view - would publish "no ammo" over the
        // real state until the server next changed it.
        if (level().isClientSide)
            return;
        int mask = 0;
        for (int i = 0; i < Math.min(ammo.length, Integer.SIZE); i++)
        {
            if (!ammo[i].isEmpty())
                mask |= (1 << i);
        }
        setAmmoMask(mask);
        updateCurrentAmmoName();
        updateMagazineState();
    }

    private void updateCurrentAmmoName()
    {
        int currentSlot = ammoSlotForBarrel(getCurrentBarrelIndex());
        if (currentSlot >= 0 && currentSlot < ammo.length && !ammo[currentSlot].isEmpty())
        {
            entityData.set(DATA_CURRENT_AMMO_NAME, ammo[currentSlot].getHoverName());
            return;
        }
        for (ItemStack stack : ammo)
        {
            if (!stack.isEmpty())
            {
                entityData.set(DATA_CURRENT_AMMO_NAME, stack.getHoverName());
                return;
            }
        }
        entityData.set(DATA_CURRENT_AMMO_NAME, Component.empty());
    }

    /**
     * Rounds the whole mounting still has, and what it holds when full. Every
     * barrel reloads together, so the crew is shown the mounting's total rather
     * than whichever barrel happens to be next.
     */
    private void updateMagazineState()
    {
        int left = 0;
        for (ItemStack stack : ammo)
            left += ShootableItem.getTotalRounds(stack);

        // The capacity to count down from is whatever went aboard at the last
        // restock, which is the only figure that means anything here: the gun
        // reloads when every barrel is dry, so a mounting loaded with three
        // forty-round drums is forty short after forty rounds, not after one item.
        if (left > entityData.get(DATA_MAGAZINE_LEFT))
            entityData.set(DATA_MAGAZINE_SIZE, left);
        if (entityData.get(DATA_MAGAZINE_LEFT) != left)
            entityData.set(DATA_MAGAZINE_LEFT, left);
    }

    public int getMagazineLeft()
    {
        return entityData.get(DATA_MAGAZINE_LEFT);
    }

    public int getMagazineSize()
    {
        return entityData.get(DATA_MAGAZINE_SIZE);
    }

    @Override
    public boolean isPickable()
    {
        return !isRemoved();
    }

    /** Physical collision is provided by the yaw-rotated hull. */
    @Override
    public boolean canBeCollidedWith()
    {
        return false;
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
        return config == null ? RENDER_DISTANCE : config.aaGunRenderDistance;
    }

    @Override
    @NotNull
    public AABB getBoundingBoxForCulling()
    {
        double r = getRenderDistance();
        return new AABB(getX() - r, getY() - r, getZ() - r, getX() + r, getY() + r, getZ() + r);
    }

    @Override
    public ItemStack getPickedResult(HitResult target)
    {
        return ModUtils.getItemStack(getConfigType()).orElse(ItemStack.EMPTY);
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_AA_TYPE, StringUtils.EMPTY);
        data.define(DATA_GUN_YAW, 0F);
        data.define(DATA_GUN_PITCH, 0F);
        data.define(DATA_AMMO_MASK, 0);
        data.define(DATA_RELOAD_TIMER, 0);
        data.define(DATA_CURRENT_BARREL, 0);
        data.define(DATA_HEALTH, 0);
        data.define(DATA_WRECK, false);
        data.define(DATA_CURRENT_AMMO_NAME, Component.empty());
        data.define(DATA_MAGAZINE_LEFT, 0);
        data.define(DATA_MAGAZINE_SIZE, 0);
        data.define(DATA_HUD_RELOAD_TICKS, 0);
    }

    @Override
    public void writeSpawnData(PacketBuffer buf)
    {
        buf.writeUtf(getShortName());
        buf.writeFloat(getGunYaw());
        buf.writeFloat(getGunPitch());
        buf.writeInt(getAmmoMask());
        buf.writeInt(getReloadTimer());
        buf.writeInt(getCurrentBarrelIndex());
        buf.writeInt(getHealth());
        PacketIO.writeComponent(buf, getCurrentAmmoName());
        buf.writeInt(getMagazineLeft());
        buf.writeInt(getMagazineSize());
    }

    @Override
    public void readSpawnData(PacketBuffer buf)
    {
        try
        {
            setShortName(buf.readUtf());
            if (InfoType.getInfoType(shortname) instanceof AAGunType aaGunType)
                configType = aaGunType;
            if (configType == null)
            {
                FlansLog.log.warn("Unknown AA gun type {}, discarding.", shortname);
                discard();
                return;
            }
            initType();
            setGunYaw(buf.readFloat());
            setGunPitch(buf.readFloat());
            setAmmoMask(buf.readInt());
            setReloadTimer(buf.readInt());
            setCurrentBarrel(buf.readInt());
            setHealth(buf.readInt());
            entityData.set(DATA_CURRENT_AMMO_NAME, PacketIO.readComponent(buf));
            entityData.set(DATA_MAGAZINE_LEFT, buf.readInt());
            entityData.set(DATA_MAGAZINE_SIZE, buf.readInt());
            // Spawn data gives both angles together; begin at that pose.
            clientAimInitialized = false;
            initializeClientAim();
        }
        catch (Exception e)
        {
            discard();
            FlansLog.log.warn("Failed to read AA gun spawn data", e);
        }
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        setShortName(tag.getString(NBT_TYPE_NAME));

        if (InfoType.getInfoType(shortname) instanceof AAGunType aaGunType)
            configType = aaGunType;
        else
        {
            discard();
            return;
        }

        initType();
        setHealth(tag.contains(NBT_HEALTH, Tag.TAG_INT) ? tag.getInt(NBT_HEALTH) : configType.getHealth());
        setGunYaw(tag.getFloat(NBT_GUN_YAW));
        setGunPitch(tag.getFloat(NBT_GUN_PITCH));
        setReloadTimer(tag.getInt(NBT_RELOAD_TIMER));
        setCurrentBarrel(tag.getInt(NBT_CURRENT_BARREL));
        shotsFired = tag.getInt(NBT_SHOTS_FIRED);
        if (tag.contains(NBT_WRECK_AGE, Tag.TAG_INT))
        {
            wreckTicks = Math.max(0, tag.getInt(NBT_WRECK_AGE));
            entityData.set(DATA_WRECK, true);
            suppressRemovalDrops = true;
            setHealth(0);
        }
        if (tag.hasUUID(NBT_PLACER))
            placerId = tag.getUUID(NBT_PLACER);

        if (tag.contains(NBT_AMMO, Tag.TAG_LIST))
        {
            ListTag ammoList = tag.getList(NBT_AMMO, Tag.TAG_COMPOUND);
            for (int i = 0; i < ammoList.size(); i++)
            {
                CompoundTag ammoTag = ammoList.getCompound(i);
                int slot = ammoTag.getInt(NBT_AMMO_SLOT);
                if (slot >= 0 && slot < ammo.length && ammoTag.contains(NBT_AMMO_STACK, Tag.TAG_COMPOUND))
                    ammo[slot] = ItemStackData.parse(level().registryAccess(), ammoTag.getCompound(NBT_AMMO_STACK));
            }
        }
        updateAmmoMask();
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        AAGunType type = getConfigType();
        if (type == null)
            return;

        tag.putString(NBT_TYPE_NAME, getShortName());
        tag.putInt(NBT_HEALTH, getHealth());
        if (isWreck())
            tag.putInt(NBT_WRECK_AGE, wreckTicks);
        tag.putFloat(NBT_GUN_YAW, getGunYaw());
        tag.putFloat(NBT_GUN_PITCH, getGunPitch());
        tag.putInt(NBT_RELOAD_TIMER, getReloadTimer());
        tag.putInt(NBT_CURRENT_BARREL, getCurrentBarrelIndex());
        tag.putInt(NBT_SHOTS_FIRED, shotsFired);
        if (placerId != null)
            tag.putUUID(NBT_PLACER, placerId);

        ListTag ammoList = new ListTag();
        for (int i = 0; i < ammo.length; i++)
        {
            if (ammo[i].isEmpty() || automation.isVirtual(ammo[i]))
                continue;

            CompoundTag ammoTag = new CompoundTag();
            CompoundTag stackTag = new CompoundTag();
            ItemStackData.save(ammo[i], level().registryAccess(), stackTag);
            ammoTag.putInt(NBT_AMMO_SLOT, i);
            ammoTag.put(NBT_AMMO_STACK, stackTag);
            ammoList.add(ammoTag);
        }
        tag.put(NBT_AMMO, ammoList);
    }

    @Override
    public void remove(@NotNull RemovalReason reason)
    {
        if (collisionHelper != null)
            collisionHelper.unregister();
        try
        {
            Level level = level();
            AAGunType type = getConfigType();

            if (!suppressRemovalDrops && !level.isClientSide && reason != RemovalReason.UNLOADED_TO_CHUNK && type != null && FlansMod.teamsManager.getWeaponDrops() != TeamsManager.EnumWeaponDrop.NONE)
            {
                if (type.isDropThis())
                    spawnAtLocation(ModUtils.getItemStack(type).orElse(ItemStack.EMPTY), 0F);
                for (ItemStack stack : ammo)
                {
                    if (!stack.isEmpty() && !automation.isVirtual(stack))
                        spawnAtLocation(stack.copy(), 0.5F);
                }
            }
        }
        catch (Exception e)
        {
            FlansLog.log.error("Error removing AA gun entity", e);
        }

        super.remove(reason);
    }

    /** Removes this gun for an administrative cleanup without creating item drops. */
    public void discardWithoutDrops()
    {
        suppressRemovalDrops = true;
        discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount)
    {
        if (level().isClientSide || isRemoved() || isWreck())
            return false;
        Entity attacker = source.getEntity();
        if (attacker instanceof Player player && !FlanEntityPermissions.allows(player, FlanEntityPermissions.AA_GUN_ATTACK))
            return false;
        Entity gunner = getFirstPassenger();

        if (gunner != null && attacker == gunner)
            return true;
        if (gunner != null)
            return gunner.hurt(source, amount);

        if (attacker instanceof Player player && source.is(DamageTypes.PLAYER_ATTACK) && FlansMod.teamsManager.isCanBreakAAGuns())
        {
            if (FlanEntityPermissions.allows(player, FlanEntityPermissions.AA_GUN_PICKUP))
                discard();
            return true;
        }

        setHealth(getHealth() - (int) amount);
        if (getHealth() <= 0)
            becomeWreck();

        return true;
    }

    @Override
    @NotNull
    public InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand)
    {
        AAGunType type = getConfigType();
        if (type == null || isWreck() || ToolItem.isHoldingRepairTool(player))
            return InteractionResult.PASS;

        Level level = level();
        Entity gunner = getFirstPassenger();

        if (!SeatOccupants.canEnter(this, player, false))
            return InteractionResult.sidedSuccess(level.isClientSide);
        if (level.isClientSide)
            return InteractionResult.SUCCESS;

        if (player == gunner)
        {
            player.stopRiding();
            return InteractionResult.CONSUME;
        }

        if (!type.isSentry() && !FlanEntityPermissions.allows(player, FlanEntityPermissions.AA_GUN_ENTER))
            return InteractionResult.CONSUME;

        if (!type.isSentry())
        {
            if (!SeatOccupants.makeRoom(this, player, false))
                return InteractionResult.CONSUME;
            if (player.getVehicle() != null)
                player.stopRiding();
            player.startRiding(this, true);
        }

        reloadGun(level, player);
        return InteractionResult.CONSUME;
    }

    @Override
    protected boolean canAddPassenger(@NotNull Entity passenger)
    {
        return !isWreck() && super.canAddPassenger(passenger) && (!(passenger instanceof Player player) || FlanEntityPermissions.allows(player, FlanEntityPermissions.AA_GUN_ENTER))
            && EraEntities.mayBoard(passenger, this);
    }

    @Override
    protected void removePassenger(@NotNull Entity passenger)
    {
        super.removePassenger(passenger);
        automation.clearAim();
        shootKeyPressed = false;
        prevShootKeyPressed = false;
        if (!level().isClientSide)
        {
            automation.firing(level().getGameTime(), null, false);
            for (int slot = 0; slot < ammo.length; slot++)
                ammo[slot] = automation.retain(ammo[slot], null);
            updateAmmoMask();
        }
    }

    @Override
    protected void positionRider(@NotNull Entity passenger, @NotNull MoveFunction move)
    {
        AAGunType type = getConfigType();
        if (!(passenger instanceof LivingEntity player) || type == null)
            return;

        Vec3 riderPosition = getGunnerRiderPosition();
        move.accept(passenger, riderPosition.x, riderPosition.y, riderPosition.z);
        // Keep the torso with the traversing seat when the view turns faster
        // than this mount can follow.
        player.yBodyRot += Mth.wrapDegrees(getGunYaw() - player.yBodyRot);
        passenger.setDeltaMovement(Vec3.ZERO);
        passenger.fallDistance = 0F;
    }

    @Override
    @NotNull
    public Vec3 getDismountLocationForPassenger(@NotNull LivingEntity passenger)
    {
        float yawRad = getGunYaw() * Mth.DEG_TO_RAD;
        // Clear of the gun's own box, which is solid once the gunner is off, whatever the yaw.
        double distance = Math.max(1.5D, (getBbWidth() + passenger.getBbWidth()) * 0.5D + 0.1D);
        Vec3 preferred = position().add(distance * Mth.sin(yawRad), 0D, -distance * Mth.cos(yawRad));
        AABB movedBB = passenger.getBoundingBox().move(preferred.subtract(passenger.position()));
        if (level().noCollision(passenger, movedBB))
            return preferred;
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    public void tick()
    {
        super.tick();

        AAGunType type = getConfigType();
        if (type == null)
        {
            discard();
            return;
        }

        if (level().isClientSide)
        {
            initializeClientAim();
            prevGunYaw = clientVisualGunYaw;
            prevGunPitch = clientVisualGunPitch;
            tickClientAimInterpolation();
        }
        else
        {
            prevGunYaw = getGunYaw();
            prevGunPitch = getGunPitch();
        }

        if (!level().isClientSide && mountFrame() != EmplacementFrame.TERRAIN && level().isEmptyBlock(blockPosition().below()))
        {
            discard();
            return;
        }

        if (isWreck())
        {
            tickWreckState();
            return;
        }

        Entity passenger = getFirstPassenger();
        if (passenger instanceof LivingEntity living)
        {
            updateAimFromPassenger(living);
            if (level().isClientSide)
            {
                clientVisualGunYaw = clientTargetGunYaw = getGunYaw();
                clientVisualGunPitch = clientTargetGunPitch = getGunPitch();
                clientAimLerpSteps = 0;
            }
        }

        for (int i = 0; i < barrelRecoil.length; i++)
            barrelRecoil[i] *= 0.9F;

        if (level().isClientSide)
        {
            ClientHooks.GUN.tickAAGun(this);
            if (collisionHelper != null)
                collisionHelper.tick();
            return;
        }

        serverTick(level());
        if (collisionHelper != null)
            collisionHelper.tick();
    }

    private void serverTick(Level level)
    {
        for (int slot = 0; slot < ammo.length; slot++)
            ammo[slot] = automation.retain(ammo[slot], getFirstPassenger());
        AAGunType type = getConfigType();
        if (type == null)
        {
            discard();
            return;
        }

        ticksSinceUsed++;
        if (getFirstPassenger() != null)
            ticksSinceUsed = 0;

        int aaLife = FlansMod.teamsManager.getAaLife();
        if (aaLife > 0 && ticksSinceUsed > aaLife * 20)
        {
            discard();
            return;
        }

        shootDelay = ShotCooldown.tick(shootDelay);
        if (soundTimer > 0)
            soundTimer--;
        if (getReloadTimer() > 0)
            setReloadTimer(getReloadTimer() - 1);

        clearSpentAmmo();

        if (getFirstPassenger() == null && type.isSentry())
            updateSentryTarget(level);
        else
            target = null;

        if (getFirstPassenger() instanceof LivingEntity living)
        {
            if (living instanceof Player player)
                reloadGun(level, player);
            fireGun(level, living, true);
        }
        else if (target != null)
        {
            fireGun(level, getPlacer(level).orElse(null), false);
        }

        int hudReloadTicks = ShotCooldown.hudReloadTicks(getReloadTimer(), shootDelay, type.getShootDelay());
        if (entityData.get(DATA_HUD_RELOAD_TICKS) != hudReloadTicks)
            entityData.set(DATA_HUD_RELOAD_TICKS, hudReloadTicks);

        absorbExternalImpulses();
        applyMotion();
        externalImpulses.settle(getDeltaMovement());
    }

    /** Weighs every velocity change the gun did not make itself since its last tick against its mass. */
    private void absorbExternalImpulses()
    {
        Vec3 current = getDeltaMovement();
        if (ModCommonConfig.forceLegacyVehicleKnockback())
        {
            externalImpulses.settle(current);
            return;
        }
        Vec3 absorbed = externalImpulses.absorb(current, getImpulseMassKg(), ModCommonConfig.vehicleKnockbackReferenceMassKg());
        if (absorbed != current)
            setDeltaMovement(absorbed);
    }

    @Override
    public double getImpulseMassKg()
    {
        AAGunType type = getConfigType();
        return type == null ? ModCommonConfig.fallbackAAGunMassKg() : type.getImpulseMass().massKg();
    }

    @Override
    public void applyResolvedImpulse(@NotNull Vec3 impulse)
    {
        setDeltaMovement(getDeltaMovement().add(impulse));
        externalImpulses.addResolvedImpulse(impulse);
    }

    private void updateAimFromPassenger(LivingEntity passenger)
    {
        float speed = configType == null ? 0F : configType.getTraverseSpeed();
        Optional<Vec3> automatedAim = passenger instanceof Player ? Optional.empty() : automation.aim(level().getGameTime(), passenger);
        float yaw = automatedAim.map(ModUtils::getYawFromDirection).orElse(passenger.getYRot());
        float pitch = automatedAim.map(ModUtils::getPitchFromDirection).orElse(passenger.getXRot());
        setGunYaw(AAGunTraverse.yaw(getGunYaw(), yaw, speed));
        setGunPitch(AAGunTraverse.pitch(getGunPitch(), clampPitch(pitch), speed));
        setYRot(getGunYaw());
        setXRot(getGunPitch());
    }

    private void updateSentryTarget(Level level)
    {
        if (target != null && (!target.isAlive() || !isValidTarget(target)))
            target = null;
        if (target == null && tickCount % TARGET_ACQUIRE_INTERVAL == 0)
            target = findValidTarget(level).orElse(null);
        if (target != null)
            aimAtTarget(target);
    }

    private Optional<Entity> findValidTarget(Level level)
    {
        double range = getConfigType().getTargetRange();
        Vec3 origin = mountFrame().worldPosition(position());
        AABB search = getBoundingBox().move(origin.subtract(position())).inflate(range);
        return level.getEntities(this, search, this::isValidTarget).stream().min(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(origin)));
    }

    private boolean isValidTarget(Entity candidate)
    {
        AAGunType type = getConfigType();
        if (type == null || candidate == this || !candidate.isAlive() || candidate == getFirstPassenger())
            return false;
        if (placerId != null && placerId.equals(candidate.getUUID()))
            return false;
        if (candidate.distanceToSqr(mountFrame().worldPosition(position())) > type.getTargetRange() * type.getTargetRange())
            return false;
        if (!canSeeTarget(candidate))
            return false;

        if (type.isTargetPlayers() && candidate instanceof Player player)
            return !player.isSpectator();
        if (type.isTargetMobs() && candidate instanceof Enemy)
            return true;
        if (type.isTargetPlanes() && (candidate instanceof Plane || ModUtils.isPlaneLike(candidate)))
            return true;
        if (type.isTargetVehicles() && (candidate instanceof Vehicle || ModUtils.isVehicleLike(candidate)))
            return true;
        return type.isTargetMechas() && candidate instanceof Mecha;
    }

    private void aimAtTarget(Entity targetEntity)
    {
        Vec3 origin = mountFrame().worldPosition(position().add(0D, 1.5D, 0D));
        Vec3 targetPos = targetEntity instanceof LivingEntity living ? living.getEyePosition() : ImmersiveVehicles.targetPoint(targetEntity, targetEntity.position().add(0D, targetEntity.getBbHeight() * 0.5D, 0D));
        Vec3 direction = mountFrame().localDirection(targetPos.subtract(origin));
        float targetYaw = ModUtils.getYawFromDirection(direction);
        float targetPitch = ModUtils.getPitchFromDirection(direction);

        if (!getConfigType().isCanShootHomingMissile())
        {
            targetYaw = Mth.rotLerp(0.25F, getGunYaw(), targetYaw);
            targetPitch = Mth.lerp(0.25F, getGunPitch(), targetPitch);
        }
        float speed = getConfigType().getTraverseSpeed();
        setGunYaw(AAGunTraverse.yaw(getGunYaw(), targetYaw, speed));
        setGunPitch(AAGunTraverse.pitch(getGunPitch(), clampPitch(targetPitch), speed));
        setYRot(getGunYaw());
        setXRot(getGunPitch());
    }

    private boolean canSeeTarget(Entity candidate)
    {
        Vec3 start = mountFrame().worldPosition(position().add(0D, 1.5D, 0D));
        Vec3 end = candidate instanceof LivingEntity living ? living.getEyePosition() : ImmersiveVehicles.targetPoint(candidate, candidate.position().add(0D, candidate.getBbHeight() * 0.5D, 0D));
        return level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    private void fireGun(Level level, @Nullable LivingEntity attacker, boolean requireInput)
    {
        AAGunType type = getConfigType();
        if (type == null || !ShotCooldown.isReady(shootDelay) || getReloadTimer() > 0)
            return;
        if (requireInput && !(attacker instanceof Player ? shootKeyPressed : automation.firing(level.getGameTime(), attacker)))
            return;
        if (!requireInput && target == null)
            return;

        // A delay shorter than a tick puts more than one volley into this tick.
        // Charging the delay rather than assigning it carries the remainder, so a
        // rate that does not divide evenly into ticks stays honest over time.
        while (ShotCooldown.isReady(shootDelay))
        {
            if (!fireVolley(level, attacker, requireInput))
                return;
            shootDelay = ShotCooldown.charge(shootDelay, type.getShootDelay());
        }
    }

    /**
     * One pass over the barrels. Returns false when the gun fired nothing, either
     * because no barrel had ammunition or because the gun destroyed itself.
     */
    private boolean fireVolley(Level level, @Nullable LivingEntity attacker, boolean requireInput)
    {
        AAGunType type = getConfigType();
        boolean attempted = false;
        for (int barrel = 0; barrel < type.getNumBarrels(); barrel++)
        {
            if (type.isFireAlternately() && barrel != getCurrentBarrelIndex())
                continue;

            int slot = ammoSlotForBarrel(barrel);
            if (slot < 0 || slot >= ammo.length || ammo[slot].isEmpty())
                continue;

            attempted = true;
            if (fireBarrel(level, attacker, barrel, slot, !requireInput) && type.getCountExplodeAfterShoot() != -1 && shotsFired >= type.getCountExplodeAfterShoot())
            {
                becomeWreck();
                return false;
            }
        }

        if (attempted)
            setCurrentBarrel(getCurrentBarrelIndex() + 1);
        return attempted;
    }

    private boolean fireBarrel(Level level, @Nullable LivingEntity attacker, int barrel, int slot, boolean sentryShot)
    {
        AAGunType type = getConfigType();
        ItemStack ammoStack = ammo[slot];
        if (type == null || !(ammoStack.getItem() instanceof ShootableItem shootableItem) || !(shootableItem.getConfigType() instanceof BulletType bulletType))
            return false;

        // The AA gun declares no velocity of its own, so it hands over the default as a fallback and
        // lets the ammunition's MuzzleVelocity win.
        FireableGun fireableGun = new FireableGun(type, type.getDamage(), type.getBulletSpread(), BulletType.DEFAULT_BULLET_SPEED, type.getSpreadPattern());
        fireableGun.applyAmmunition(bulletType);
        FiredShot firedShot = new FiredShot(fireableGun, bulletType, this, attacker, ShootableItem.getRoundsFired(ammoStack));

        Vec3 shootingDir = getShootingDirection();
        Vec3 barrelOrigin = getBarrelOrigin(barrel, sentryShot);

        ShootingHelper.fireGun(level, firedShot, type.getNumBullets(), barrelOrigin, shootingDir, () -> damageAmmo(slot));

        barrelRecoil[barrel] = type.getRecoil() * bulletType.getRecoilMultiplier();
        shotsFired++;
        ExternalProjectileSupport.firingEffects(this, null, barrelOrigin, shootingDir, 1F, true);

        if (soundTimer <= 0 && StringUtils.isNotBlank(type.getShootSound()))
        {
            PacketPlaySound.sendSoundPacket(barrelOrigin, type.getGunSoundRange(), level.dimension(), type.getShootSound(), true, this);
            soundTimer = type.getShootSoundLength();
        }

        return true;
    }

    private void damageAmmo(int slot)
    {
        if (slot < 0 || slot >= ammo.length || ammo[slot].isEmpty())
            return;

        ItemStack stack = ammo[slot];
        if (stack.getItem() instanceof ShootableItem)
        {
            // Spending a round is the item's own business: a magazine or belt
            // holding several rounds has to move on to the next item of the stack
            // when the current one runs dry, rather than throwing the rest away.
            if (!ShootableItem.consumeRound(stack) || !ShootableItem.hasRoundsLeft(stack))
                ammo[slot] = ItemStack.EMPTY;
        }
        else
        {
            stack.shrink(1);
            if (stack.isEmpty())
                ammo[slot] = ItemStack.EMPTY;
        }
        updateAmmoMask();
    }

    private void reloadGun(Level level, Player player)
    {
        reloadGun(level, () ->
        {
            int slot = findAmmo(player);
            return slot < 0 ? ItemStack.EMPTY : takeAmmoStack(player, slot);
        }, player, false);
    }

    private void reloadGun(Level level, Supplier<ItemStack> ammunition, LivingEntity operator, boolean virtual)
    {
        AAGunType type = getConfigType();
        if (level.isClientSide || type == null || getReloadTimer() > 0 || !isFullySpent())
            return;

        boolean loadedAny = false;
        float reloadFactor = 1F;
        int perItem = 1;
        for (int i : IntStream.range(0, ammo.length).filter(slot -> ammo[slot].isEmpty()).toArray())
        {
            ItemStack loaded = ammunition.get();
            if (!type.isAmmo(loaded) || !ShootableItem.hasRoundsLeft(loaded))
                break;
            ammo[i] = automation.supplied(loaded, operator, virtual);
            loadedAny = true;
            // A slower round to load holds up the whole reload, so the heaviest factor among what went in wins.
            perItem = Math.max(perItem, ShootableItem.getMaxRounds(loaded));
            if (loaded.getItem() instanceof ShootableItem shootableItem)
                reloadFactor = Math.max(reloadFactor, shootableItem.getConfigType().getReloadTimeMultiplier());
        }

        if (loadedAny)
        {
            updateAmmoMask();
            // A gun one volley empties waits the shorter of its reload and its cadence,
            // since it reloads after every volley; otherwise it never outruns the cadence.
            int volleys = type.volleysPerReload(perItem);
            float wait = GunHandlingTiming.reloadWait(type.getReloadTime() * reloadFactor, type.getShootDelay(), volleys);
            setReloadTimer(Mth.ceil(wait));
            if (volleys <= 1)
                shootDelay = Math.min(shootDelay, wait);
            if (StringUtils.isNotBlank(type.getReloadSound()))
                PacketPlaySound.sendSoundPacket(mountFrame().worldPosition(position()), type.getReloadSoundRange(), level.dimension(), type.getReloadSound(), false, this);
        }
    }

    /**
     * Whether every barrel has run dry.
     *
     * <p>
     * A multi-barrel mount is worked as one weapon, so the crew reloads it in
     * one go once nothing is left to fire. Reloading the moment a single barrel
     * emptied would stand the whole mount down while its other barrels still had
     * rounds in them, which is the opposite of what a second barrel is for.
     */
    private boolean isFullySpent()
    {
        for (ItemStack stack : ammo)
        {
            if (ShootableItem.hasRoundsLeft(stack))
                return false;
        }
        return true;
    }

    @Override
    public Optional<IContentType> getEmplacementType()
    {
        return Optional.ofNullable(getConfigType());
    }

    @Override
    public boolean hasEmplacementAmmunition()
    {
        return level().isClientSide ? getMagazineLeft() > 0 : !isFullySpent();
    }

    @Override
    public Vec3 getEmplacementOrigin()
    {
        return getBarrelOrigin(getCurrentBarrelIndex(), false);
    }

    @Override
    public Vec3 getEmplacementDirection()
    {
        return getShootingDirection();
    }

    @Override
    public Optional<Vec3> getEmplacementOperatorPosition(LivingEntity operator)
    {
        return getConfigType() == null || configType.isSentry() ? Optional.empty() : Optional.of(mountFrame().worldPosition(getGunnerRiderPosition()));
    }

    @Override
    public boolean canEmplacementAimAt(Vec3 point)
    {
        float pitch = ModUtils.getPitchFromDirection(mountFrame().localDirection(point.subtract(getEmplacementOrigin())));
        return getConfigType() != null && Math.abs(pitch - clampPitch(pitch)) < 0.01F;
    }

    @Override
    public void aimEmplacement(LivingEntity operator, Vec3 point)
    {
        if (level().isClientSide || getFirstPassenger() != operator)
            return;
        Vec3 direction = mountFrame().localDirection(point.subtract(getEmplacementOrigin()));
        automation.aim(level().getGameTime(), operator, direction);
        operator.setYRot(ModUtils.getYawFromDirection(direction));
        operator.setXRot(ModUtils.getPitchFromDirection(direction));
    }

    @Override
    public void setEmplacementFiring(boolean firing)
    {
        if (!level().isClientSide)
            automation.firing(level().getGameTime(), getFirstPassenger(), firing);
    }

    @Override
    public void reloadEmplacement(LivingEntity operator, Supplier<ItemStack> ammunition, boolean virtual)
    {
        if (level().isClientSide || getFirstPassenger() != operator || !operator.isAlive())
            return;
        if (!virtual)
            for (int slot = 0; slot < ammo.length; slot++)
                ammo[slot] = automation.finite(ammo[slot]);
        clearSpentAmmo();
        reloadGun(level(), ammunition, operator, virtual);
    }

    private int findAmmo(Player player)
    {
        AAGunType type = getConfigType();
        if (type == null)
            return -1;

        Inventory inv = player.getInventory();
        ItemStack selected = inv.getItem(inv.selected);
        if (type.isAmmo(selected))
            return inv.selected;

        for (int i = 0; i < inv.getContainerSize(); i++)
        {
            if (type.isAmmo(inv.getItem(i)))
                return i;
        }
        return -1;
    }

    private static ItemStack takeAmmoStack(Player player, int slot)
    {
        Inventory inv = player.getInventory();
        ItemStack source = inv.getItem(slot);
        if (source.isEmpty())
            return ItemStack.EMPTY;

        ItemStack loaded = source.copy();
        loaded.setCount(1);

        if (!player.getAbilities().instabuild)
        {
            source.shrink(1);
            if (source.isEmpty())
                inv.setItem(slot, ItemStack.EMPTY);
            inv.setChanged();
        }

        return loaded;
    }

    private void clearSpentAmmo()
    {
        boolean changed = false;
        for (int i = 0; i < ammo.length; i++)
        {
            ItemStack stack = ammo[i];
            if (stack.isEmpty())
                continue;

            boolean spent;
            if (stack.getItem() instanceof ShootableItem shootableItem && shootableItem.getConfigType().getRoundsPerItem() > 1)
                spent = ShootableItem.getRoundsRemaining(stack) <= 0;
            else
                spent = stack.isEmpty();

            if (spent)
            {
                ammo[i] = ItemStack.EMPTY;
                changed = true;
            }
        }
        if (changed)
            updateAmmoMask();
    }

    /** Destroyed mountings retain their hull but cannot be operated or recovered as working guns. */
    public boolean isWreck()
    {
        return entityData.get(DATA_WRECK);
    }

    @Override
    public boolean isAlive()
    {
        return super.isAlive() && !isWreck();
    }

    private void becomeWreck()
    {
        if (level().isClientSide || isWreck() || isRemoved())
            return;
        suppressRemovalDrops = true;
        setHealth(0);
        entityData.set(DATA_WRECK, true);
        wreckTicks = 0;
        FlansMod.teamsManager.stampWreck(this);
        ejectPassengers();
        target = null;
        shootKeyPressed = false;
        automation.firing(level().getGameTime(), null, false);
        Arrays.fill(ammo, ItemStack.EMPTY);
        updateAmmoMask();
        if (ModCommonConfig.driveableWreckLifetimeTicks() <= 0)
            discard();
    }

    private void tickWreckState()
    {
        if (!level().isClientSide)
            tickWreck();
        if (collisionHelper != null)
            collisionHelper.tick();
    }

    private void tickWreck()
    {
        int lifetime = ModCommonConfig.driveableWreckLifetimeTicks();
        if (++wreckTicks >= lifetime)
        {
            discard();
            return;
        }
        applyMotion();
        if (!(level() instanceof ServerLevel server) || isInWater() || wreckTicks > Math.min(600, lifetime / 2))
            return;
        double height = Math.min(0.8D, getBbHeight() * 0.5D);
        if (wreckTicks % 4 == 0)
            server.sendParticles(ParticleTypes.SMOKE, getX(), getY() + height, getZ(), 2, 0.2D, 0.15D, 0.2D, 0.025D);
        if (wreckTicks % 6 == 0)
            server.sendParticles(ParticleTypes.FLAME, getX(), getY() + height * 0.5D, getZ(), 1, 0.15D, 0.1D, 0.15D, 0.01D);
    }

    private void applyMotion()
    {
        if (mountFrame() != EmplacementFrame.TERRAIN)
        {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 motion = getDeltaMovement();
        if (!onGround())
            motion = motion.add(0D, -ModPhysics.gravity(9.8D / 400D, level()), 0D);

        move(MoverType.SELF, motion);
        if (onGround())
            setDeltaMovement(motion.x * 0.5D, 0D, motion.z * 0.5D);
        else
            setDeltaMovement(motion.multiply(ModPhysics.dragRetention(0.5D, level()), ModPhysics.dragRetention(0.98D, level()), ModPhysics.dragRetention(0.5D, level())));
    }

    private int ammoSlotForBarrel(int barrel)
    {
        AAGunType type = getConfigType();
        if (type == null)
            return -1;
        return type.isShareAmmo() ? 0 : barrel;
    }

    public int getCurrentBarrelIndex()
    {
        AAGunType type = getConfigType();
        int barrelCount = type == null ? 0 : type.getNumBarrels();
        return barrelCount <= 0 ? 0 : Math.floorMod(entityData.get(DATA_CURRENT_BARREL), barrelCount);
    }

    /**
     * The gunner's seat, where a seated rider's hips rest: the same anchor a
     * driveable seat marks, {@link Seat#LEGACY_PLAYER_RIDING_OFFSET} above the
     * rider's feet.
     */
    public Vec3 getGunnerSeatPosition()
    {
        return mountFrame().worldPosition(getGunnerRiderPosition().subtract(0D, Seat.LEGACY_PLAYER_RIDING_OFFSET, 0D));
    }

    /** Where the gunner's feet are placed. */
    public Vec3 getGunnerRiderPosition()
    {
        AAGunType type = getConfigType();
        if (type == null)
            return position();

        // Map legacy position to actual position
        double x = type.getGunnerZ() / 16D;
        double y = type.getGunnerY() / 16D;
        double z = -type.getGunnerX() / 16D;

        double yaw = -getGunYaw() * Mth.DEG_TO_RAD;
        double cosYaw = Math.cos(yaw);
        double sinYaw = Math.sin(yaw);
        double x2 = x * cosYaw + z * sinYaw;
        double z2 = -x * sinYaw + z * cosYaw;

        // 1.7.10 placed the local player's eye point (feet + 1.62) at the gunner position.
        return new Vec3(getX() + x2, getY() + y - LEGACY_PLAYER_EYE_HEIGHT, getZ() + z2);
    }

    public EmplacementFrame mountFrame()
    {
        return EmplacementFrame.at(level(), blockPosition());
    }

    public Vec3 getBarrelOrigin(int barrel, boolean sentryShot)
    {
        return mountFrame().worldPosition(localBarrelOrigin(barrel, sentryShot));
    }

    private Vec3 localBarrelOrigin(int barrel, boolean sentryShot)
    {
        AAGunType type = getConfigType();
        if (type == null || barrel < 0 || barrel >= type.getNumBarrels())
            return position();

        // Only server measurements and authored Barrel lines determine projectile origins.
        Vec3[] pivots = type.hasMeasuredBarrels() ? type.getMeasuredBarrelPivots() : new Vec3[0];
        Vec3[] muzzles = type.hasMeasuredBarrels() ? type.getMeasuredBarrelMuzzles() : new Vec3[0];
        if (type.firesFromBarrelLine(barrel))
        {
            // A trusted line fires as written, elevating round the model's pivot like the barrel drawn on it.
            Vec3 pivot = type.hasMeasuredBarrels() && barrel < pivots.length ? pivots[barrel] : null;
            return position().add(authoredBarrelOffset(type, barrel, sentryShot, pivot, getGunYaw(), getGunPitch()));
        }
        if (barrel < pivots.length && barrel < muzzles.length)
            return position().add(AAGunBarrelGeometry.modelBarrelOffset(pivots[barrel], muzzles[barrel], getGunYaw(), getGunPitch()));
        return position().add(authoredBarrelOffset(type, barrel, sentryShot, null, getGunYaw(), getGunPitch()));
    }

    /**
     * Where a type-file {@code Barrel} line puts the round. Without a model
     * this remains the authoritative firing origin; with
     * the model's barrel pivot it elevates round that pivot, as the model's
     * muzzles do, so the line can be compared with them at any aim.
     */
    public Vec3 getAuthoredBarrelOrigin(int barrel, boolean sentryShot, @Nullable Vec3 modelPivot)
    {
        AAGunType type = getConfigType();
        if (type == null || barrel < 0 || barrel >= type.getNumBarrels())
            return mountFrame().worldPosition(position());
        return mountFrame().worldPosition(position().add(authoredBarrelOffset(type, barrel, sentryShot, modelPivot, getGunYaw(), getGunPitch())));
    }

    private static Vec3 authoredBarrelOffset(AAGunType type, int barrel, boolean sentryShot, @Nullable Vec3 modelPivot, float gunYaw, float gunPitch)
    {
        Vec3 lift = sentryShot && type.isSentry() ? new Vec3(0D, AAGunBarrelGeometry.SENTRY_ORIGIN_Y_OFFSET, 0D) : Vec3.ZERO;
        if (modelPivot != null)
        {
            Vec3 rest = AAGunBarrelGeometry.legacyBarrelOffset(type.getBarrelX()[barrel], type.getBarrelY()[barrel], type.getBarrelZ()[barrel], gunYaw, 0F).add(lift);
            return AAGunBarrelGeometry.pitchAboutModelPivot(rest, modelPivot, gunYaw, gunPitch);
        }
        return AAGunBarrelGeometry.legacyBarrelOffset(type.getBarrelX()[barrel], type.getBarrelY()[barrel], type.getBarrelZ()[barrel], gunYaw, gunPitch).add(lift);
    }

    public Vec3 getShootingDirection()
    {
        return mountFrame().worldDirection(ModUtils.getDirectionFromPitchAndYaw(getGunPitch(), getGunYaw()));
    }

    private float clampPitch(float pitch)
    {
        AAGunType type = configType;
        if (type == null && InfoType.getInfoType(getShortName()) instanceof AAGunType aaGunType)
            type = aaGunType;
        if (type == null)
            return pitch;

        float top = -Math.abs(type.getTopViewLimit());
        float bottom = type.getBottomViewLimit();
        if (top > bottom)
        {
            float tmp = top;
            top = bottom;
            bottom = tmp;
        }
        return Mth.clamp(pitch, top, bottom);
    }

    private Optional<LivingEntity> getPlacer(Level level)
    {
        if (placerId == null)
            return Optional.empty();
        return Optional.ofNullable(level.getPlayerByUUID(placerId)).map(LivingEntity.class::cast);
    }
}
