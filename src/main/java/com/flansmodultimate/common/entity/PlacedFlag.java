package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.entity.FlanSpawnEntity;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import com.flansmodultimate.platform.item.ItemStackData;
import lombok.EqualsAndHashCode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A gun item with {@code Placeable True}, such as a flag, standing on the ground or mounted on a wall. It is
 * decoration only: it keeps the placed stack and drops it when a player breaks it or its block disappears.
 * Its yaw is the direction the cloth points to, which on a wall is away from the wall.
 */
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public final class PlacedFlag extends FlanSpawnEntity
{
    public static final float POLE_WIDTH = 0.35F;
    public static final float POLE_HEIGHT = 3F;
    /** How far the middle of a wall flag's hitbox stands off the wall its pole starts at. */
    public static final float WALL_OFFSET = 0.4F;

    private static final String NBT_STACK = "stack";
    private static final String NBT_WALL = "wall";
    private static final EntityDimensions STANDING = EntityDimensions.scalable(POLE_WIDTH, POLE_HEIGHT);
    private static final EntityDimensions ON_WALL = EntityDimensions.scalable(WALL_OFFSET * 2F, 1F);
    private static final int SUPPORT_CHECK_INTERVAL = 10;
    private static final double SUPPORT_REACH = 0.05D;

    private static final EntityDataAccessor<ItemStack> DATA_STACK = SynchedEntityData.defineId(PlacedFlag.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> DATA_WALL = SynchedEntityData.defineId(PlacedFlag.class, EntityDataSerializers.BOOLEAN);

    /** Where the flag last stood; a structure being assembled may move the entity before its blocks. */
    @Nullable
    private Vec3 mount;

    public PlacedFlag(EntityType<?> type, Level level)
    {
        super(type, level);
        noPhysics = true;
    }

    private PlacedFlag(Level level, ItemStack stack, boolean onWall, Vec3 position, float yaw)
    {
        this(FlansModEntities.placedFlagEntity.get(), level);
        entityData.set(DATA_STACK, stack);
        stand(onWall, position, yaw);
    }

    /** Stands the used flag on the clicked block, or mounts it on the clicked wall. */
    public static InteractionResult place(UseOnContext context, GunType type)
    {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        Direction face = context.getClickedFace();
        BlockPos support = context.getClickedPos();
        // Grass and thin snow give way: the flag stands on the block below them
        if (level.getBlockState(support).canBeReplaced())
        {
            support = support.below();
            face = Direction.UP;
        }
        if (face == Direction.DOWN || player != null && EraEnforcement.refuses(player, type))
            return InteractionResult.FAIL;

        BlockState state = level.getBlockState(support);
        boolean onWall = face != Direction.UP;
        Vec3 position;
        float yaw;
        if (onWall)
        {
            if (!state.isFaceSturdy(level, support, face))
                return InteractionResult.FAIL;
            position = wallPosition(support, face);
            yaw = face.toYRot();
        }
        else
        {
            VoxelShape shape = state.getCollisionShape(level, support);
            if (shape.isEmpty())
                return InteractionResult.FAIL;
            position = new Vec3(support.getX() + 0.5D, support.getY() + shape.max(Direction.Axis.Y), support.getZ() + 0.5D);
            Vec3 look = player == null ? Vec3.atLowerCornerOf(context.getHorizontalDirection().getNormal()) : player.getLookAngle();
            yaw = standingYaw(EmplacementFrame.at(level, support).localDirection(look));
        }

        PlacedFlag flag = new PlacedFlag(level, context.getItemInHand().copyWithCount(1), onWall, position, yaw);
        return flag.isObstructed() ? InteractionResult.FAIL : flag.finishPlacing(player, context.getItemInHand());
    }

    private boolean isObstructed()
    {
        return !level().noCollision(this, getBoundingBox().deflate(0.01D)) || !level().getEntitiesOfClass(PlacedFlag.class, getBoundingBox()).isEmpty();
    }

    private InteractionResult finishPlacing(@Nullable Player player, ItemStack used)
    {
        Level level = level();
        if (level.isClientSide)
            return InteractionResult.SUCCESS;
        if (!level.addFreshEntity(this))
            return InteractionResult.FAIL;

        level.playSound(null, getX(), getY(), getZ(), SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1F, 1F);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, position());
        if (player == null || !player.getAbilities().instabuild)
            used.shrink(1);
        return InteractionResult.CONSUME;
    }

    /** The cloth points to the right of whoever places the flag, in sixteenths of a turn like a banner. */
    static float standingYaw(Vec3 look)
    {
        float right = (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG) + 90F;
        return Mth.wrapDegrees(Math.round(right / 22.5F) * 22.5F);
    }

    static Vec3 wallPosition(BlockPos wall, Direction face)
    {
        double out = 0.5D + WALL_OFFSET;
        return new Vec3(wall.getX() + 0.5D + face.getStepX() * out, wall.getY() + 0.25D, wall.getZ() + 0.5D + face.getStepZ() * out);
    }

    private void stand(boolean onWall, Vec3 position, float yaw)
    {
        entityData.set(DATA_WALL, onWall);
        setYRot(yaw);
        yRotO = yaw;
        setPos(position);
        mount = position;
        refreshDimensions();
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_STACK, ItemStack.EMPTY);
        data.define(DATA_WALL, false);
    }

    public ItemStack getStack()
    {
        return entityData.get(DATA_STACK);
    }

    public boolean isOnWall()
    {
        return entityData.get(DATA_WALL);
    }

    @Nullable
    public GunType getGunType()
    {
        return getStack().getItem() instanceof GunItem gunItem ? gunItem.getConfigType() : null;
    }

    public Vec3 mountPosition()
    {
        return mount == null ? position() : mount;
    }

    /** The block the flag stands on or hangs from. */
    public BlockPos support()
    {
        Vec3 position = mountPosition();
        if (!isOnWall())
            return BlockPos.containing(position.x, position.y - SUPPORT_REACH, position.z);
        Direction face = Direction.fromYRot(getYRot());
        double back = WALL_OFFSET + SUPPORT_REACH;
        return BlockPos.containing(position.x - face.getStepX() * back, position.y, position.z - face.getStepZ() * back);
    }

    /** Follows a support that was moved into another block grid. */
    public void moveMount(Vec3 position, Rotation rotation)
    {
        float turn = rotation.rotate(Direction.SOUTH).toYRot();
        stand(isOnWall(), position, Mth.wrapDegrees(getYRot() + turn));
    }

    private boolean isSupported()
    {
        BlockPos support = support();
        if (!level().isLoaded(support))
            return true;
        BlockState state = level().getBlockState(support);
        return isOnWall() ? state.isFaceSturdy(level(), support, Direction.fromYRot(getYRot())) : !state.getCollisionShape(level(), support).isEmpty();
    }

    @Override
    public void tick()
    {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        mount = position();
        if (level().isClientSide || isRemoved())
            return;
        if (getStack().isEmpty())
            discard();
        else if (tickCount % SUPPORT_CHECK_INTERVAL == 0 && !isSupported())
            breakFlag(true);
    }

    private void breakFlag(boolean drop)
    {
        playSound(SoundEvents.WOOD_BREAK, 1F, 1F);
        if (drop)
            spawnAtLocation(getStack().copy());
        discard();
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount)
    {
        if (level().isClientSide || isRemoved() || isInvulnerableTo(source))
            return false;
        // Shots and stray hits leave it alone; it falls to a player's own blow or an explosion
        boolean struck = source.getDirectEntity() instanceof Player player && player.mayBuild();
        if (!struck && !source.is(DamageTypeTags.IS_EXPLOSION))
            return false;
        breakFlag(!(struck && ((Player) source.getDirectEntity()).getAbilities().instabuild));
        return true;
    }

    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key)
    {
        super.onSyncedDataUpdated(key);
        if (DATA_WALL.equals(key))
            refreshDimensions();
    }

    @NotNull
    @Override
    public EntityDimensions getDimensions(@NotNull Pose pose)
    {
        return isOnWall() ? ON_WALL : STANDING;
    }

    @Override
    public boolean isPickable()
    {
        return !isRemoved();
    }

    @NotNull
    @Override
    public PushReaction getPistonPushReaction()
    {
        return PushReaction.IGNORE;
    }

    @Override
    public ItemStack getPickedResult(HitResult target)
    {
        return getStack().copy();
    }

    @NotNull
    @Override
    protected Component getTypeName()
    {
        return getStack().isEmpty() ? super.getTypeName() : getStack().getHoverName();
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        entityData.set(DATA_STACK, tag.contains(NBT_STACK, Tag.TAG_COMPOUND) ? ItemStackData.parse(level().registryAccess(), tag.getCompound(NBT_STACK)) : ItemStack.EMPTY);
        stand(tag.getBoolean(NBT_WALL), position(), getYRot());
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        if (!getStack().isEmpty())
            tag.put(NBT_STACK, ItemStackData.save(getStack(), level().registryAccess()));
        tag.putBoolean(NBT_WALL, isOnWall());
    }
}
