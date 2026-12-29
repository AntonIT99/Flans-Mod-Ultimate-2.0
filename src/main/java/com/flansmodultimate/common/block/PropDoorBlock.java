package com.flansmodultimate.common.block;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.common.block.entity.PropBlockEntity;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A prop that opens and lets everybody through. The server decides whether it is open; each client moves the model itself. */
@SuppressWarnings({"deprecation", "java:S110"}) // Supported 1.20.1 hooks; the class extends Minecraft's existing block hierarchy.
public class PropDoorBlock extends PropBlock
{
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

    private static final int WATCH_INTERVAL = 2;
    private static final double SOUND_RANGE = 24D;
    /** Height of what remains to be aimed at in the way of an open automatic door, in sixteenths of a block. */
    private static final float THRESHOLD = 1F;

    /** Indexed by {@link Direction#get2DDataValue()}. */
    private final VoxelShape[] thresholds = new VoxelShape[4];

    public PropDoorBlock(PackBlockType type)
    {
        super(type);
        float[] hitbox = type.getHitbox().clone();
        hitbox[4] = Math.min(hitbox[4], hitbox[1] + THRESHOLD);
        for (Direction facing : Direction.Plane.HORIZONTAL)
            thresholds[facing.get2DDataValue()] = shape(hitbox, facing);
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    /** A door that is opened by hand can still be clicked when open. One that opens by itself is out of the way, but can be broken at its threshold. */
    @Override
    @NotNull
    public VoxelShape getShape(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos, @NotNull CollisionContext context)
    {
        if (state.getValue(OPEN) && configType.getDoor() == PackBlockType.Door.AUTOMATIC)
            return thresholds[state.getValue(FACING).get2DDataValue()];
        return super.getShape(state, level, pos, context);
    }

    @Override
    @NotNull
    public VoxelShape getCollisionShape(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos, @NotNull CollisionContext context)
    {
        return state.getValue(OPEN) || !configType.isSolid() ? Shapes.empty() : super.getShape(state, level, pos, context);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type)
    {
        if (level.isClientSide)
            return createTickerHelper(type, FlansModBlocks.propBlockEntity.get(), PropBlockEntity::clientTick);
        return configType.getDoor() == PackBlockType.Door.AUTOMATIC ? createTickerHelper(type, FlansModBlocks.propBlockEntity.get(), (world, pos, current, prop) -> watch(world, pos, current)) : null;
    }

    @Override
    protected InteractionResult interact(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand)
    {
        if (configType.getDoor() != PackBlockType.Door.CLICK || hand != InteractionHand.MAIN_HAND)
            return super.interact(state, level, pos, player, hand);
        if (!level.isClientSide)
            setOpen(state, level, pos, !state.getValue(OPEN));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private void watch(Level level, BlockPos pos, BlockState state)
    {
        if (level.getGameTime() % WATCH_INTERVAL != 0)
            return;
        Direction facing = state.getValue(FACING);
        AABB area = watchedArea(super.getShape(state, level, pos, CollisionContext.empty()).bounds(), facing, configType.getDoorRange()).move(pos);
        boolean open = !isWalledUp(level, pos, facing) && !level.getEntitiesOfClass(LivingEntity.class, area, entity -> entity.isAlive() && !entity.isSpectator() && !(entity instanceof ArmorStand)).isEmpty();
        if (open != state.getValue(OPEN))
            setOpen(state, level, pos, open);
    }

    /** Whether a full block stands right in front of the door or behind it. Such a door is decoration and leads nowhere, so it stays shut. */
    static boolean isWalledUp(BlockGetter level, BlockPos pos, Direction facing)
    {
        BlockPos behind = pos.relative(facing);
        BlockPos front = pos.relative(facing.getOpposite());
        return level.getBlockState(behind).isCollisionShapeFullBlock(level, behind) || level.getBlockState(front).isCollisionShapeFullBlock(level, front);
    }

    /** Reaches only in front of the door and behind it, so that it stays shut when somebody passes beside it. */
    static AABB watchedArea(AABB door, Direction facing, double range)
    {
        return facing.getAxis() == Direction.Axis.X ? door.inflate(range, 0D, 0D) : door.inflate(0D, 0D, range);
    }

    private void setOpen(BlockState state, Level level, BlockPos pos, boolean open)
    {
        level.setBlock(pos, state.setValue(OPEN, open), Block.UPDATE_CLIENTS);
        String sound = open ? configType.getDoorOpenSound() : configType.getDoorCloseSound();
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(Vec3.atCenterOf(pos), SOUND_RANGE, level.dimension(), sound, false, null);
    }
}
