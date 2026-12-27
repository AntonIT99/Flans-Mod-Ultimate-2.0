package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.api.driveables.IEmplacement;
import com.flansmodultimate.common.FlanEntityPermissions;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.geometry.DeployedGunMuzzleGeometry;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.handler.DeployableGunShootingHandler;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.item.ToolItem;
import com.flansmodultimate.common.teams.RoundRule;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.entity.*;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.common.eras.EraEntities;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class DeployedGun extends FlanSpawnEntity implements SpawnDataEntity, IFlanEntity<GunType>, IEmplacement
{
    private final EmplacementControl automation = new EmplacementControl();
    private boolean suppressRemovalDrops;
    private float combatHealth = 20F;
    public static final int RENDER_DISTANCE = 64;
    public static final float DEFAULT_HITBOX_SIZE = 1F;

    /** A surface this far above or below the gun's foot still counts as level with it. */
    private static final double STEP_HEIGHT = 0.5D;
    private static final double SURFACE_TOLERANCE = 1.0E-4D;
    /** Width and height of a lying operator. */
    private static final double PRONE_SIZE = 0.6D;
    /** How much further back than a standing operator a lying one is placed, best first. */
    private static final double[] PRONE_SETBACKS = {0.6D, 0.3D, 0D};

    public static final String NBT_TYPE_NAME = "type";
    public static final String NBT_AMMO = "ammo";
    public static final String NBT_BLOCK_X = "block_x";
    public static final String NBT_BLOCK_Y = "block_y";
    public static final String NBT_BLOCK_Z = "block_z";
    public static final String NBT_DIRECTION = "direction";

    protected static final EntityDataAccessor<String> DATA_GUN_TYPE = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.STRING);
    protected static final EntityDataAccessor<Boolean> DATA_HAS_AMMO = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.BOOLEAN);
    protected static final EntityDataAccessor<Integer> DATA_RELOAD_TIMER = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Integer> DATA_GUN_DIRECTION = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.INT);
    /** Remaining ticks for the client-side flash drawn on the deployed model. */
    protected static final EntityDataAccessor<Integer> DATA_MUZZLE_FLASH_TICKS = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.INT);
    /** Stable random frame of a three-frame flash for the current shot. */
    protected static final EntityDataAccessor<Integer> DATA_MUZZLE_FLASH_FRAME = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.INT);
    /** Rounds the loaded ammunition still has to fire, for the gunner's HUD. */
    protected static final EntityDataAccessor<Integer> DATA_ROUNDS_LEFT = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.INT);
    /** What a full magazine of the loaded ammunition holds. */
    protected static final EntityDataAccessor<Integer> DATA_MAGAZINE_SIZE = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.INT);
    /** The reload countdown the gunner's HUD shows; see {@link ShotCooldown#hudReloadTicks}. */
    protected static final EntityDataAccessor<Integer> DATA_HUD_RELOAD_TICKS = SynchedEntityData.defineId(DeployedGun.class, EntityDataSerializers.INT);

    protected GunType configType;
    protected String shortname = StringUtils.EMPTY;
    protected BlockPos blockPos;
    /** Local yaw used for the operator's position around the fixed emplacement. */
    protected float riderYawOffset;
    private boolean operatorProne;
    private double operatorSetback;
    @Getter
    protected ItemStack ammo = ItemStack.EMPTY;
    protected int reloadTimer;
    protected int soundTimer;
    protected float shootTimer;
    protected int ticksSinceUsed;
    @Getter @Setter
    protected boolean shootKeyPressed;
    @Getter @Setter
    protected boolean prevShootKeyPressed;
    private boolean pendingShootPress;

    private record OperatorStance(Vec3 position, boolean prone, double setback) {}

    public DeployedGun(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    /** @param base the centre of the gun's foot, on the surface of its supporting block */
    public DeployedGun(Level level, Vec3 base, Direction direction, GunType gunType)
    {
        super(FlansModEntities.deployedGunEntity.get(), level);
        setShortName(gunType.getShortName());
        setGunDirection(direction.get2DDataValue());
        configType = gunType;
        setPos(base);
        blockPos = mountCell();
        resetToPlacementFacing();
        setXRot(-60F);
    }

    @Override
    public GunType getConfigType()
    {
        if (configType == null && InfoType.getInfoType(getShortName()) instanceof GunType gType)
        {
            configType = gType;
        }
        return configType;
    }

    public String getShortName()
    {
        return entityData.get(DATA_GUN_TYPE);
    }

    public void setShortName(String s)
    {
        shortname = s;
        entityData.set(DATA_GUN_TYPE, shortname);
    }

    public int getReloadTimer()
    {
        return entityData.get(DATA_RELOAD_TIMER);
    }

    public void setReloadTimer(int v)
    {
        reloadTimer = v;
        entityData.set(DATA_RELOAD_TIMER, v);
    }

    /** Ticks the gunner's HUD counts down as a reload, which includes a long delay between shots. */
    public int getHudReloadTicks()
    {
        return entityData.get(DATA_HUD_RELOAD_TICKS);
    }

    public boolean hasAmmo()
    {
        return entityData.get(DATA_HAS_AMMO);
    }

    public void setHasAmmo(boolean v)
    {
        entityData.set(DATA_HAS_AMMO, v);
    }

    public int getGunDirection()
    {
        return entityData.get(DATA_GUN_DIRECTION);
    }

    public BlockPos assemblySupport()
    {
        return (blockPos == null ? blockPosition() : blockPos).below();
    }

    public void moveMount(BlockPos support, net.minecraft.world.level.block.Rotation rotation)
    {
        // The blocks move after the gun, so the surface it stands on is still read at the old place.
        double surface = DeployedGunPlacement.surfaceHeight(level(), assemblySupport());
        blockPos = support.above();
        setPos(Vec3.atBottomCenterOf(support).add(0D, surface > 0D ? surface : 1D, 0D));
        setGunDirection(rotation.rotate(Direction.from2DDataValue(getGunDirection())).get2DDataValue());
        resetToPlacementFacing();
    }

    /** The cell above the block whose surface carries the gun, even where that surface is lower than the block's full height. */
    private BlockPos mountCell()
    {
        return BlockPos.containing(getX(), getY() - SURFACE_TOLERANCE, getZ()).above();
    }

    private void setGunDirection(int d)
    {
        entityData.set(DATA_GUN_DIRECTION, Direction.from2DDataValue(d).get2DDataValue());
    }

    private void resetToPlacementFacing()
    {
        float baseYaw = Direction.from2DDataValue(getGunDirection()).toYRot();
        setYRot(baseYaw);
        yRotO = baseYaw;
        riderYawOffset = 0F;
    }

    @Override
    public boolean isPickable()
    {
        return isAlive();
    }

    @Override
    public boolean shouldRiderSit()
    {
        return false;
    }

    @Override
    public ItemStack getPickedResult(HitResult target)
    {
        return ModUtils.getItemStack(configType).orElse(ItemStack.EMPTY);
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
        return config == null ? RENDER_DISTANCE : config.deployedGunRenderDistance;
    }

    @Override
    @NotNull
    public AABB getBoundingBoxForCulling()
    {
        // No frustum-culling within the render distance
        double r = getRenderDistance();
        return new AABB(getX() - r, getY() - r, getZ() - r, getX() + r, getY() + r, getZ() + r);
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_GUN_TYPE, StringUtils.EMPTY);
        data.define(DATA_HAS_AMMO, false);
        data.define(DATA_RELOAD_TIMER, 0);
        data.define(DATA_GUN_DIRECTION, 0);
        data.define(DATA_MUZZLE_FLASH_TICKS, 0);
        data.define(DATA_MUZZLE_FLASH_FRAME, 0);
        data.define(DATA_ROUNDS_LEFT, 0);
        data.define(DATA_MAGAZINE_SIZE, 0);
        data.define(DATA_HUD_RELOAD_TICKS, 0);
    }

    public int getMuzzleFlashTicks()
    {
        return entityData.get(DATA_MUZZLE_FLASH_TICKS);
    }

    public int getMuzzleFlashFrame()
    {
        return entityData.get(DATA_MUZZLE_FLASH_FRAME);
    }

    public int getRoundsLeft()
    {
        return entityData.get(DATA_ROUNDS_LEFT);
    }

    public void setAmmo(ItemStack stack)
    {
        ammo = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack;
        updateAmmoState();
    }

    /** Keeps the synced ammunition state in step with the stack the gun is firing. */
    protected void updateAmmoState()
    {
        int rounds = ShootableItem.getTotalRounds(ammo);
        // The capacity to count down from is what went in at the last reload, so a
        // belt reads 247/300 rather than against one item's worth.
        if (rounds > entityData.get(DATA_ROUNDS_LEFT))
            entityData.set(DATA_MAGAZINE_SIZE, rounds);
        if (entityData.get(DATA_ROUNDS_LEFT) != rounds)
            entityData.set(DATA_ROUNDS_LEFT, rounds);
        setHasAmmo(rounds > 0);
    }

    public int getMagazineSize()
    {
        return entityData.get(DATA_MAGAZINE_SIZE);
    }

    @Override
    public void writeSpawnData(PacketBuffer buf)
    {
        buf.writeUtf(shortname);
        buf.writeInt(getGunDirection());
        buf.writeInt(blockPos.getX());
        buf.writeInt(blockPos.getY());
        buf.writeInt(blockPos.getZ());
        buf.writeBoolean(!ammo.isEmpty());
    }

    @Override
    public void readSpawnData(PacketBuffer buf)
    {
        try
        {
            setShortName(buf.readUtf());
            if (InfoType.getInfoType(shortname) instanceof GunType gType)
                configType = gType;
            if (configType == null)
            {
                FlansLog.log.warn("Unknown gun type {}, discarding.", shortname);
                discard();
            }
            setGunDirection(buf.readInt());
            blockPos = new BlockPos(buf.readInt(), buf.readInt(), buf.readInt());
            setHasAmmo(buf.readBoolean());
            resetToPlacementFacing();
        }
        catch (Exception e)
        {
            discard();
            FlansLog.log.warn("Failed to read deployable gun spawn data", e);
        }
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        combatHealth = tag.contains("combatHealth", Tag.TAG_ANY_NUMERIC) ? tag.getFloat("combatHealth") : 20F;
        setShortName(tag.getString(NBT_TYPE_NAME));

        if (InfoType.getInfoType(shortname) instanceof GunType gType)
            configType = gType;
        else
            discard();

        setGunDirection(tag.getInt(NBT_DIRECTION));
        blockPos = new BlockPos(tag.getInt(NBT_BLOCK_X), tag.getInt(NBT_BLOCK_Y), tag.getInt(NBT_BLOCK_Z));
        resetToPlacementFacing();

        if (tag.contains(NBT_AMMO, Tag.TAG_COMPOUND))
            ammo = ItemStackData.parse(level().registryAccess(), tag.getCompound(NBT_AMMO));
        else
            ammo = ItemStack.EMPTY;
        setHasAmmo(!ammo.isEmpty());
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        if (configType == null)
        {
            discard();
            return;
        }

        tag.putFloat("combatHealth", combatHealth);
        tag.putString(NBT_TYPE_NAME, shortname);
        tag.putInt(NBT_DIRECTION, getGunDirection());
        tag.putInt(NBT_BLOCK_X, blockPos.getX());
        tag.putInt(NBT_BLOCK_Y, blockPos.getY());
        tag.putInt(NBT_BLOCK_Z, blockPos.getZ());

        if (!ammo.isEmpty() && !automation.isVirtual(ammo))
        {
            CompoundTag ammoTag = new CompoundTag();
            ItemStackData.save(ammo, level().registryAccess(), ammoTag);
            tag.put(NBT_AMMO, ammoTag);
        }
    }

    @Override
    public void remove(@NotNull RemovalReason reason)
    {
        try
        {
            ammo = automation.finite(ammo);
            Level level = level();

            // Only do "death drops" on the server, and not when the entity is merely being unloaded
            if (!suppressRemovalDrops && !level.isClientSide && reason != RemovalReason.UNLOADED_TO_CHUNK)
            {
                if (FlansMod.teamsManager.getWeaponDrops() == TeamsManager.EnumWeaponDrop.SMART_DROPS)
                {
                    level.addFreshEntity(new GunItemEntity(level, getX(), getY(), getZ(), ModUtils.getItemStack(configType).orElse(ItemStack.EMPTY), Collections.singletonList(ammo)));
                }
                else if (FlansMod.teamsManager.getWeaponDrops() == TeamsManager.EnumWeaponDrop.DROPS)
                {
                    spawnAtLocation(ModUtils.getItemStack(configType).orElse(ItemStack.EMPTY), 0F);
                    if (!ammo.isEmpty())
                        spawnAtLocation(ammo.copy(), 0.5F);
                }
            }
        }
        catch (Exception e)
        {
            FlansLog.log.error("Error removing deployable gun entity", e);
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
        Entity entity = source.getEntity();
        if (entity instanceof Player player && !FlanEntityPermissions.allows(player, FlanEntityPermissions.DEPLOYED_GUN_ATTACK))
            return false;
        Entity gunner = getFirstPassenger();

        // If the gunner left-clicked the gun: ignore
        if (gunner != null && gunner == entity)
            return true;

        if (level().isClientSide)
            return true;

        if (FlansMod.teamsManager.isRoundRunning() && FlansMod.teamsManager.getRoundRuleRuntime().rules().enabled(RoundRule.DESTROYABLE_DEPLOYED_GUNS))
        {
            if (amount > 0F && Float.isFinite(amount))
            {
                combatHealth -= amount;
                if (combatHealth <= 0F)
                    discardWithoutDrops();
            }
            return true;
        }

        // If someone else hits the gun while someone is mounted: forward damage to gunner
        if (gunner != null)
            return gunner.hurt(source, amount);

        // If unmounted and allowed to break guns: remove it
        if (FlansMod.teamsManager.isCanBreakGuns() && (!(entity instanceof Player player) || FlanEntityPermissions.allows(player, FlanEntityPermissions.DEPLOYED_GUN_PICKUP)))
            discard();

        return true;
    }

    @Override
    @NotNull
    public InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand)
    {
        Level level = level();
        Entity gunner = getFirstPassenger();

        if (ToolItem.isHoldingRepairTool(player))
            return InteractionResult.PASS;

        // If someone else is mounted, ignore
        if (!SeatOccupants.canEnter(this, player, false))
            return InteractionResult.sidedSuccess(level.isClientSide);

        // Client: just return success so the hand animates; server does the logic
        if (level.isClientSide)
            return InteractionResult.SUCCESS;

        PlayerData data = PlayerData.getInstance(player);

        // If this is the player currently using this MG, dismount
        if (player == gunner)
        {
            player.stopRiding();
            return InteractionResult.CONSUME;
        }

        if (!FlanEntityPermissions.allows(player, FlanEntityPermissions.DEPLOYED_GUN_ENTER))
            return InteractionResult.CONSUME;

        // If this person is already mounting something else, dismount it first
        if (player.getVehicle() != null)
        {
            player.stopRiding();
            return InteractionResult.CONSUME;
        }

        // Spectators can't mount guns
        if (FlansMod.teamsManager.getCurrentRound().isPresent() && Team.SPECTATORS.equals(data.getTeam()))
            return InteractionResult.CONSUME;

        if (configType == null || blockPos == null)
            return InteractionResult.CONSUME;

        float baseYaw = Direction.from2DDataValue(getGunDirection()).toYRot();
        OperatorStance stance = findStance(player, baseYaw);
        if (stance == null)
            return InteractionResult.CONSUME;
        Vec3 behind = stance.position();

        // A player operating the gun from its front must move clear of the
        // tripod before mounting, rather than being pulled through it later.
        double yawRad = baseYaw * Mth.DEG_TO_RAD;
        EmplacementFrame frame = mountFrame();
        Vec3 localPlayer = frame.localPosition(player.position());
        double rearDot = (localPlayer.x - getX()) * Math.sin(yawRad) - (localPlayer.z - getZ()) * Math.cos(yawRad);
        if (rearDot < 0D)
        {
            behind = frame.worldPosition(behind);
            float approachYaw = frame == EmplacementFrame.TERRAIN ? baseYaw : ModUtils.getYawFromDirection(frame.worldDirection(ModUtils.getDirectionFromPitchAndYaw(0F, baseYaw)));
            if (player instanceof ServerPlayer serverPlayer)
                serverPlayer.teleportTo((ServerLevel) level, behind.x, behind.y, behind.z, approachYaw, player.getXRot());
            else
            {
                player.setPos(behind);
                player.setYRot(approachYaw);
            }
        }

        // None of the above applied, so mount the gun
        if (!SeatOccupants.makeRoom(this, player, false))
            return InteractionResult.CONSUME;
        player.startRiding(this, true);
        // Auto-reload if ammo empty
        reloadGun(level, player);

        return InteractionResult.CONSUME;
    }

    @Override
    protected boolean canAddPassenger(@NotNull Entity passenger)
    {
        return super.canAddPassenger(passenger) && (!(passenger instanceof Player player) || FlanEntityPermissions.allows(player, FlanEntityPermissions.DEPLOYED_GUN_ENTER))
            && EraEntities.mayBoard(passenger, this);
    }

    @Override
    protected void positionRider(@NotNull Entity passenger, @NotNull MoveFunction move)
    {
        if (!(passenger instanceof LivingEntity p) || configType == null || blockPos == null)
            return;

        float baseYaw = Direction.from2DDataValue(getGunDirection()).toYRot();
        float side = configType.getSideViewLimit();
        Optional<Vec3> automatedAim = p instanceof Player ? Optional.empty() : automation.aim(level().getGameTime(), p);
        float yaw = automatedAim.map(ModUtils::getYawFromDirection).orElse(p.getYRot());
        float requestedYaw = Mth.clamp(Mth.wrapDegrees(yaw - baseYaw), -side, side);
        riderYawOffset = limitRiderYaw(p, baseYaw, riderYawOffset, requestedYaw);

        // Clamp pitch
        float top = configType.getTopViewLimit();
        float bottom = configType.getBottomViewLimit();
        if (top > bottom)
        {
            float tmp = top;
            top = bottom;
            bottom = tmp;
        }
        float pitch = Mth.clamp(automatedAim.map(ModUtils::getPitchFromDirection).orElse(p.getXRot()), top, bottom);

        float gunYaw = baseYaw + requestedYaw;
        setYRot(gunYaw);
        setXRot(pitch);
        // The weapon keeps traversing within its own limits even when an
        // obstruction prevents the operator from following it around.
        if (Math.abs(Mth.wrapDegrees(p.getYRot() - gunYaw)) > 0.01F)
            p.setYRot(gunYaw);

        float riderYaw = baseYaw + riderYawOffset;
        OperatorStance stance = findStance(passenger, riderYaw);
        if (stance == null)
        {
            if (!level().isClientSide)
                p.stopRiding();
            return;
        }
        applyStance(p, stance);
        Vec3 position = stance.position();
        move.accept(passenger, position.x, position.y, position.z);
        p.yBodyRot += Mth.wrapDegrees(riderYaw - p.yBodyRot);

        // Prevent sliding / falling weirdness while mounted
        passenger.setDeltaMovement(Vec3.ZERO);
        passenger.fallDistance = 0.0F;
    }

    /** Stop only the operator at the first yaw where their body hits an obstruction. */
    private float limitRiderYaw(Entity passenger, float baseYaw, float currentYaw, float requestedYaw)
    {
        float delta = requestedYaw - currentYaw;
        int steps = Math.max(1, Mth.ceil(Math.abs(delta) / 5F));
        float safeYaw = currentYaw;
        for (int step = 1; step <= steps; step++)
        {
            float candidate = currentYaw + delta * step / steps;
            if (findStance(passenger, baseYaw + candidate) == null)
            {
                float blockedYaw = candidate;
                for (int refine = 0; refine < 6; refine++)
                {
                    float middle = (safeYaw + blockedYaw) * 0.5F;
                    if (findStance(passenger, baseYaw + middle) == null)
                        blockedYaw = middle;
                    else
                        safeYaw = middle;
                }
                return safeYaw;
            }
            safeYaw = candidate;
        }
        return requestedYaw;
    }

    /**
     * Where the operator stands or lies behind the gun, or null without ground or room. A gun more than half a block above
     * the ground behind it is manned standing; one level with it, such as a gun on open ground, is manned lying down. The
     * ground straight behind decides, so an operator who turns stops at the block under the gun rather than climbing it.
     */
    @Nullable
    private OperatorStance findStance(Entity passenger, float yaw)
    {
        double distance = configType.getStandBackDist();
        Vec3 behind = groundBehind(passenger.getBbWidth(), Direction.from2DDataValue(getGunDirection()).toYRot(), distance, true);
        boolean raised = behind != null && !isLevelWithGun(behind.y);
        Vec3 standing = groundBehind(passenger.getBbWidth(), yaw, distance, !raised);
        if (standing == null)
            return null;
        if (!isLevelWithGun(standing.y))
        {
            AABB box = passenger instanceof Player player ? player.getDimensions(Pose.STANDING).makeBoundingBox(standing)
                : passenger.getBoundingBox().move(standing.x - passenger.getX(), standing.y - passenger.getY(), standing.z - passenger.getZ());
            return level().noCollision(passenger, box) ? new OperatorStance(standing, false, 0D) : null;
        }
        // A lying body reaches forward from its position, so it lies further back, less so where the ground ends or a wall stands.
        Vec3 forward = Vec3.directionFromRotation(0F, yaw);
        for (double setback : PRONE_SETBACKS)
        {
            Vec3 lying = groundBehind(PRONE_SIZE, yaw, distance + setback, true);
            if (lying == null || !isLevelWithGun(lying.y))
                continue;
            AABB box = new AABB(lying.x - PRONE_SIZE / 2D, lying.y, lying.z - PRONE_SIZE / 2D, lying.x + PRONE_SIZE / 2D, lying.y + PRONE_SIZE, lying.z + PRONE_SIZE / 2D);
            if (level().noCollision(passenger, box) && level().noCollision(passenger, box.move(forward.scale(setback))))
                return new OperatorStance(lying, true, setback);
        }
        return null;
    }

    private boolean isLevelWithGun(double surface)
    {
        return surface > getY() - STEP_HEIGHT;
    }

    /** The ground this far behind the gun, or null if there is none within reach; without level ground, only what lies more than half a block lower. */
    @Nullable
    private Vec3 groundBehind(double width, float yaw, double distance, boolean level)
    {
        double yawRad = yaw * Mth.DEG_TO_RAD;
        double x = getX() + distance * Math.sin(yawRad);
        double z = getZ() - distance * Math.cos(yawRad);
        double y = getStandingY(width, x, z, level);
        return Double.isFinite(y) ? new Vec3(x, y, z) : null;
    }

    /**
     * Surface under the operator, or NaN if no support is within one block below the gun. Where the ground is level with the
     * gun, a surface up to half a block higher counts too.
     */
    private double getStandingY(double width, double x, double z, boolean level)
    {
        double gunY = getY();
        double halfWidth = width * 0.5D;
        double low = Double.NEGATIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (int blockY = Mth.floor(gunY + STEP_HEIGHT); blockY >= Mth.floor(gunY) - 2; blockY--)
        {
            for (int blockX = Mth.floor(x - halfWidth); blockX <= Mth.floor(x + halfWidth); blockX++)
            {
                for (int blockZ = Mth.floor(z - halfWidth); blockZ <= Mth.floor(z + halfWidth); blockZ++)
                {
                    BlockPos support = new BlockPos(blockX, blockY, blockZ);
                    VoxelShape shape = level().getBlockState(support).getCollisionShape(level(), support);
                    double localX = x - blockX;
                    double localZ = z - blockZ;
                    for (AABB box : shape.toAabbs())
                    {
                        double top = blockY + box.maxY;
                        if (!isUnder(box, localX, localZ, halfWidth) || !level && isLevelWithGun(top))
                            continue;
                        if (top >= gunY - 1D - SURFACE_TOLERANCE && top <= gunY + SURFACE_TOLERANCE)
                            low = Math.max(low, top);
                        else if (top > gunY && top <= gunY + STEP_HEIGHT + SURFACE_TOLERANCE)
                            high = Math.max(high, top);
                    }
                }
            }
        }
        if (Double.isFinite(high) && (!Double.isFinite(low) || isLevelWithGun(low)))
            return high;
        return Double.isFinite(low) ? low : Double.NaN;
    }

    private static boolean isUnder(AABB box, double x, double z, double halfWidth)
    {
        return box.maxX > x - halfWidth && box.minX < x + halfWidth && box.maxZ > z - halfWidth && box.minZ < z + halfWidth;
    }

    /** Lays the operator down or lets them stand up. Both sides place the operator, so both work out the same posture. */
    private void applyStance(LivingEntity operator, OperatorStance stance)
    {
        operatorProne = stance.prone();
        operatorSetback = stance.setback();
        if (operator instanceof Player player && operatorProne != (player.getForcedPose() == Pose.SWIMMING))
            ProneSupport.apply(player, operatorProne);
    }

    @Override
    public boolean isEmplacementOperatorProne(LivingEntity operator)
    {
        return operatorProne && getFirstPassenger() == operator;
    }

    /** How far the operator's view moves forward from their position: a lying player's head is well ahead of it. */
    public Vec3 getOperatorViewShift(LivingEntity operator, float partialTick)
    {
        return operatorProne ? Vec3.directionFromRotation(0F, Mth.rotLerp(partialTick, operator.yBodyRotO, operator.yBodyRot)).scale(operatorSetback) : Vec3.ZERO;
    }

    /** First-person eye height above the gun's foot that sees past the gun. */
    public double getOperatorViewHeight(Vec3 muzzle, float modelScale)
    {
        return operatorProne ? DeployedGunMuzzleGeometry.proneCameraHeight(muzzle, modelScale) : DeployedGunMuzzleGeometry.recommendedCameraHeight(muzzle, modelScale);
    }

    @Override
    protected void addPassenger(@NotNull Entity passenger)
    {
        super.addPassenger(passenger);

        resetToPlacementFacing();

        shootKeyPressed = false;
        prevShootKeyPressed = false;
    }

    @Override
    protected void removePassenger(@NotNull Entity passenger)
    {
        super.removePassenger(passenger);
        automation.clearAim();
        if (operatorProne && passenger instanceof Player player)
            ProneSupport.apply(player, false);
        operatorProne = false;
        operatorSetback = 0D;

        resetToPlacementFacing();

        shootKeyPressed = false;
        prevShootKeyPressed = false;
        pendingShootPress = false;
        if (!level().isClientSide)
        {
            automation.firing(level().getGameTime(), null, false);
            ammo = automation.retain(ammo, null);
            updateAmmoState();
        }
    }

    @Override
    @NotNull
    public Vec3 getDismountLocationForPassenger(@NotNull LivingEntity passenger)
    {
        Level level = level();

        if (blockPos != null)
        {
            // The barrel recenters when the operator leaves; keep the player
            // at their own last grounded position instead of following it.
            Vec3 local = mountFrame().localPosition(passenger.position());
            double x = local.x;
            double z = local.z;
            double standingY = getStandingY(passenger.getBbWidth(), x, z, true);
            if (Double.isFinite(standingY))
            {
                Vec3 preferred = new Vec3(x, standingY, z);

                // Make it safe: must not collide at that position.
                if (isSafeDismount(level, passenger, preferred))
                    return preferred;
            }
        }

        return super.getDismountLocationForPassenger(passenger);
    }

    private boolean isSafeDismount(Level level, LivingEntity passenger, Vec3 targetPos)
    {
        // Move passenger BB to targetPos
        Vec3 delta = targetPos.subtract(passenger.position());
        AABB movedBB = passenger.getBoundingBox().move(delta);

        // No collision with blocks/entities
        return level.noCollision(passenger, movedBB);
    }

    @Override
    public void tick()
    {
        super.tick();

        Level level = level();
        Entity gunner = getFirstPassenger();

        // Sable assembly can move a retained entity and its support into a new block grid.
        blockPos = mountCell();

        if (gunner == null || !gunner.isAlive())
        {
            shootKeyPressed = false;
            resetToPlacementFacing();
        }

        if (level.isClientSide)
            ClientHooks.GUN.tickDeployedGun(this);
        else
            serverTick(level);
    }

    /** Accepts current intent; press edges belong to the server, including a press released within one tick. */
    public void receiveShootInput(boolean pressed)
    {
        pendingShootPress |= pressed && !shootKeyPressed;
        shootKeyPressed = pressed;
    }

    protected void serverTick(Level level)
    {
        ammo = automation.retain(ammo, getFirstPassenger());
        // Type must exist
        if (configType == null)
        {
            discard();
            return;
        }

        if (getFirstPassenger() != null)
            ticksSinceUsed = 0;
        else
            ticksSinceUsed++;

        // Lifetime expiry
        int mgLife = FlansMod.teamsManager.getMgLife();
        if (mgLife > 0 && ticksSinceUsed > mgLife * 20)
        {
            discard();
            return;
        }

        // Check supporting block
        BlockPos supportPos = blockPos.below();
        if (level.isEmptyBlock(supportPos))
        {
            discard();
            return;
        }

        // Timers
        shootTimer = ShotCooldown.tick(shootTimer);
        if (soundTimer > 0)
            soundTimer--;
        if (reloadTimer > 0)
            setReloadTimer(reloadTimer - 1);
        int muzzleFlashTicks = getMuzzleFlashTicks();
        if (muzzleFlashTicks > 0)
            entityData.set(DATA_MUZZLE_FLASH_TICKS, muzzleFlashTicks - 1);

        // Ammo broken/empty
        if (!ammo.isEmpty() && ammo.isDamageableItem() && ammo.getDamageValue() >= ammo.getMaxDamage())
            ammo = ItemStack.EMPTY;
        updateAmmoState();

        if (getFirstPassenger() instanceof LivingEntity living)
        {
            // Auto-reload if mounted by a player and ammo empty (takes ammo from inventory)
            if (living instanceof Player player)
                reloadGun(level, player);
            fireGun(level, living);
        }
        prevShootKeyPressed = shootKeyPressed;
        pendingShootPress = false;

        int hudReloadTicks = ShotCooldown.hudReloadTicks(reloadTimer, shootTimer, configType.getShootDelay(null));
        if (entityData.get(DATA_HUD_RELOAD_TICKS) != hudReloadTicks)
            entityData.set(DATA_HUD_RELOAD_TICKS, hudReloadTicks);
    }

    protected int findAmmo(Player player)
    {
        List<ShootableType> allowed = configType.getAmmoTypes();
        Inventory inv = player.getInventory();

        int selected = inv.selected;
        ItemStack selectedStack = inv.getItem(selected);
        if (selectedStack.getItem() instanceof ShootableItem shootableItem && allowed.contains(shootableItem.getConfigType()))
            return selected;

        int bestSlot = -1;
        int bestScore = Integer.MIN_VALUE;

        for (int i = 0; i < inv.getContainerSize(); i++)
        {
            ItemStack stack = inv.getItem(i);
            if (!(stack.getItem() instanceof ShootableItem shootableItem) || !allowed.contains(shootableItem.getConfigType()))
                continue;

            int score = getPreferredAmmoScore(i, stack, selected);

            if (score > bestScore)
            {
                bestScore = score;
                bestSlot = i;
            }
        }

        return bestSlot;
    }

    protected static int getPreferredAmmoScore(int i, ItemStack stack, int selected)
    {
        int score = 0;

        // Prefer hotbar strongly
        if (i < 9)
            score += 1_000_000;

        // Prefer "fuller" ammo:
        if (stack.isDamageableItem())
        {
            int remaining = stack.getMaxDamage() - stack.getDamageValue(); // higher = fuller
            score += remaining * 1000;
        }
        else
        {
            score += stack.getCount() * 1000;
        }

        // Tie-breaker: closer to selected slot
        if (i < 9)
            score -= Math.abs(i - selected);
        return score;
    }

    public void fireGun(Level level, LivingEntity gunner)
    {
        if (level.isClientSide || !gunner.isAlive() || !ShootableItem.hasRoundsLeft(ammo) || reloadTimer > 0 || !ShotCooldown.isReady(shootTimer)
            || !(ammo.getItem() instanceof ShootableItem shootableItem))
            return;

        boolean automaticFire = configType.getFireMode(null).isAutomaticFire();
        if (!requestsFire(automaticFire))
            return;
        float shootDelay = ShotCooldown.clampDelay(configType.getShootDelay(null));
        while (ShotCooldown.isReady(shootTimer) && ShootableItem.hasRoundsLeft(ammo))
        {
            ShootingHelper.fireGun(level, gunner, this, shootableItem.getConfigType(), ammo, new DeployableGunShootingHandler(ammo));
            ExternalProjectileSupport.firingEffects(this, configType, getShootingOrigin(), getShootingDirection(), 1F, false);
            entityData.set(DATA_MUZZLE_FLASH_FRAME, random.nextInt(3));
            entityData.set(DATA_MUZZLE_FLASH_TICKS, 2);
            playShootSound(level);
            shootTimer += shootDelay;
            if (!automaticFire)
                break;
        }
    }

    private boolean requestsFire(boolean automaticFire)
    {
        if (!(getFirstPassenger() instanceof Player))
            return automation.firing(level().getGameTime(), getFirstPassenger());
        return automaticFire ? shootKeyPressed : pendingShootPress || shootKeyPressed && !prevShootKeyPressed;
    }

    @Override
    public Optional<IContentType> getEmplacementType()
    {
        return Optional.ofNullable(getConfigType());
    }

    @Override
    public boolean hasEmplacementAmmunition()
    {
        return hasAmmo();
    }

    @Override
    public Vec3 getEmplacementOrigin()
    {
        return getShootingOrigin();
    }

    @Override
    public Vec3 getEmplacementOriginToward(Vec3 point)
    {
        EmplacementFrame frame = mountFrame();
        Vec3 pivot = position().add(0D, configType.getPivotHeight(), 0D);
        Vec3 direction = frame.localDirection(point.subtract(frame.worldPosition(pivot)));
        return frame.worldPosition(localMuzzle(ModUtils.getYawFromDirection(direction), ModUtils.getPitchFromDirection(direction)));
    }

    @Override
    public Vec3 getEmplacementDirection()
    {
        return getShootingDirection();
    }

    @Override
    public Optional<Vec3> getEmplacementOperatorPosition(LivingEntity operator)
    {
        return configType == null || blockPos == null ? Optional.empty() : Optional.ofNullable(findStance(operator, Direction.from2DDataValue(getGunDirection()).toYRot())).map(OperatorStance::position).map(mountFrame()::worldPosition);
    }

    @Override
    public boolean canEmplacementAimAt(Vec3 point)
    {
        if (getConfigType() == null)
            return false;
        Vec3 direction = mountFrame().localDirection(point.subtract(getEmplacementOriginToward(point)));
        float yaw = ModUtils.getYawFromDirection(direction);
        float pitch = ModUtils.getPitchFromDirection(direction);
        float base = Direction.from2DDataValue(getGunDirection()).toYRot();
        return Math.abs(Mth.wrapDegrees(yaw - base)) <= configType.getSideViewLimit() && pitch >= Math.min(configType.getTopViewLimit(), configType.getBottomViewLimit())
            && pitch <= Math.max(configType.getTopViewLimit(), configType.getBottomViewLimit());
    }

    @Override
    public void aimEmplacement(LivingEntity operator, Vec3 point)
    {
        if (level().isClientSide || getFirstPassenger() != operator)
            return;
        Vec3 direction = mountFrame().localDirection(point.subtract(getShootingOrigin()));
        automation.aim(level().getGameTime(), operator, direction);
        operator.setYRot(ModUtils.getYawFromDirection(direction));
        operator.setXRot(ModUtils.getPitchFromDirection(direction));
        positionRider(operator, Entity::setPos);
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
            ammo = automation.finite(ammo);
        if (ShootableItem.hasRoundsLeft(ammo) || getReloadTimer() > 0)
            return;
        ItemStack supplied = ammunition.get();
        if (!(supplied.getItem() instanceof ShootableItem shootable) || !configType.getAmmoTypes().contains(shootable.getConfigType()) || !ShootableItem.hasRoundsLeft(supplied))
            return;
        reloadGun(level(), operator, supplied);
        automation.supplied(ammo, operator, virtual);
    }

    private void playShootSound(Level level)
    {
        if (soundTimer > 0)
            return;
        if (StringUtils.isNotBlank(configType.getShootSound()))
        {
            PacketPlaySound.sendSoundPacket(mountFrame().worldPosition(position()), configType.getGunSoundRange(), level.dimension(), configType.getShootSound(), configType.isDistortSound(), configType.isSilencedSound(null), this);
            soundTimer = configType.getShootSoundLength();
        }
        if (StringUtils.isNotBlank(configType.getDistantShootSound()))
            PacketHandler.sendToDonut(level.dimension(), position(), configType.getGunSoundRange(), configType.getDistantSoundRange(),
                new PacketPlaySound(position(), configType.getDistantSoundRange(), configType.getDistantShootSound(), false, false, null));
    }

    public void reloadGun(Level level, Player gunner)
    {
        // The gun reloads once the loaded item has no rounds left in it, which is
        // not the same as the slot being empty: a spent belt is still an item.
        if (level.isClientSide || !gunner.isAlive() || ShootableItem.hasRoundsLeft(ammo) || reloadTimer > 0)
            return;

        int slot = findAmmo(gunner); // you port this to modern inventory below
        if (slot >= 0)
        {
            // Take the stack from inventory
            ItemStack taken = gunner.getInventory().getItem(slot);
            if (!taken.isEmpty())
            {
                if (!gunner.getAbilities().instabuild)
                    gunner.getInventory().setItem(slot, ItemStack.EMPTY);

                reloadGun(level, gunner, taken);
            }
        }
    }

    public void reloadGun(Level level, LivingEntity gunner, ItemStack newAmmo)
    {
        if (level.isClientSide || !gunner.isAlive() || ShootableItem.hasRoundsLeft(ammo) || reloadTimer > 0)
            return;

        ammo = newAmmo.copy();
        setHasAmmo(true);
        float reloadFactor = ammo.getItem() instanceof ShootableItem shootableItem ? shootableItem.getConfigType().getReloadTimeMultiplier() : 1F;
        // A single-round gun waits the shorter of its reload and its cadence, since
        // it reloads after every shot; a larger magazine never outruns the cadence.
        int rounds = ShootableItem.getMaxRounds(ammo);
        float wait = GunHandlingTiming.reloadWait(configType.getReloadTime() * reloadFactor, configType.getShootDelay(null), rounds);
        setReloadTimer(Mth.ceil(wait));
        if (rounds <= 1)
            shootTimer = Math.min(shootTimer, wait);
        String reloadSound = configType.getReloadSound(null);

        // Play reload sound
        if (StringUtils.isNotBlank(reloadSound))
            PacketPlaySound.sendSoundPacket(gunner, configType.getReloadSoundRange(), reloadSound, false, false);
    }

    public EmplacementFrame mountFrame()
    {
        return EmplacementFrame.at(level(), blockPosition());
    }

    public Vec3 getShootingOrigin()
    {
        return mountFrame().worldPosition(localMuzzle(getShootingYaw(), getShootingPitch()));
    }

    private Vec3 localMuzzle(float yaw, float pitch)
    {
        if (configType.hasMeasuredDeployableMuzzle())
        {
            Vec3 pivot = configType.getMeasuredDeployableMuzzlePivot();
            Vec3 muzzle = configType.getMeasuredDeployableMuzzle();
            if (pivot != null && muzzle != null)
                return position().add(DeployedGunMuzzleGeometry.modelMuzzleOffset(pivot, muzzle, configType.getModelScale(), yaw, pitch));
        }
        return position().add(0D, configType.getPivotHeight(), 0D);
    }

    public Vec3 getShootingDirection()
    {
        return mountFrame().worldDirection(ModUtils.getDirectionFromPitchAndYaw(getShootingPitch(), getShootingYaw()));
    }

    public float getShootingPitch()
    {
        return getXRot();
    }

    public float getShootingYaw()
    {
        return getYRot();
    }
}
