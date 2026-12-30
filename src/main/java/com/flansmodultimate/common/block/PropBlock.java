package com.flansmodultimate.common.block;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.common.block.entity.PropBlockEntity;
import com.flansmodultimate.common.entity.PropSeat;
import com.flansmodultimate.common.inventory.PartWorkbenchMenu;
import com.flansmodultimate.common.species.SpeciesSelection;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.platform.block.FlanEntityBlock;
import com.flansmodultimate.platform.menu.MenuPlatform;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** A block of a content pack that shows a 3D model. It faces the way its placer looked; a wall prop hangs on the block in that direction. */
@SuppressWarnings({"deprecation", "java:S110"}) // Supported 1.20.1 hooks; the class extends Minecraft's existing block hierarchy.
public class PropBlock extends FlanEntityBlock implements IFlanBlock<PackBlockType>
{
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    @Getter
    protected final PackBlockType configType;
    /** Indexed by {@link Direction#get2DDataValue()}. */
    private final VoxelShape[] shapes = new VoxelShape[4];

    public PropBlock(PackBlockType type)
    {
        super(PackBlockBehaviour.properties(type).noOcclusion());
        configType = type;
        for (Direction facing : Direction.Plane.HORIZONTAL)
            shapes[facing.get2DDataValue()] = shape(type.getHitbox(), facing);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** Turns a hitbox written for a prop facing north to another facing. */
    static VoxelShape shape(float[] hitbox, Direction facing)
    {
        double x1 = hitbox[0];
        double z1 = hitbox[2];
        double x2 = hitbox[3];
        double z2 = hitbox[5];
        return switch (facing)
        {
            case EAST -> box(16D - z2, hitbox[1], x1, 16D - z1, hitbox[4], x2);
            case SOUTH -> box(16D - x2, hitbox[1], 16D - z2, 16D - x1, hitbox[4], 16D - z1);
            case WEST -> box(z1, hitbox[1], 16D - x2, z2, hitbox[4], 16D - x1);
            default -> box(x1, hitbox[1], z1, x2, hitbox[4], z2);
        };
    }

    @Override
    @NotNull
    public PropBlock asBlock()
    {
        return this;
    }

    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state)
    {
        return new PropBlockEntity(pos, state);
    }

    /** Only props with particles need to tick, and only on the client. */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type)
    {
        return level.isClientSide && !configType.getEmitters().isEmpty() ? createTickerHelper(type, FlansModBlocks.propBlockEntity.get(), PropBlockEntity::clientTick) : null;
    }

    @Override
    @NotNull
    public RenderShape getRenderShape(@NotNull BlockState state)
    {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING);
    }

    @Override
    @NotNull
    public BlockState rotate(@NotNull BlockState state, @NotNull Rotation rotation)
    {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    @NotNull
    public BlockState mirror(@NotNull BlockState state, @NotNull Mirror mirror)
    {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    @NotNull
    public VoxelShape getShape(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos, @NotNull CollisionContext context)
    {
        return shapes[state.getValue(FACING).get2DDataValue()];
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(@NotNull BlockPlaceContext context)
    {
        if (configType.getMount() != PackBlockType.Mount.WALL)
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        for (Direction direction : context.getNearestLookingDirections())
        {
            if (!direction.getAxis().isHorizontal())
                continue;
            BlockState state = defaultBlockState().setValue(FACING, direction);
            if (state.canSurvive(context.getLevel(), context.getClickedPos()))
                return state;
        }
        return null;
    }

    /** Opens the screen of the prop or sits down on its seat; a sneaking player uses the item in their hand instead. */
    @Override
    protected InteractionResult interact(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand)
    {
        if (configType.getOpens() == PackBlockType.Screen.PART_WORKBENCH && !player.isShiftKeyDown())
        {
            if (player instanceof ServerPlayer serverPlayer)
                MenuPlatform.open(serverPlayer, new SimpleMenuProvider((containerId, inventory, user) -> new PartWorkbenchMenu(containerId, inventory, pos), getName()), pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (configType.getOpens() == PackBlockType.Screen.SPECIES_SELECTION && !player.isShiftKeyDown())
        {
            if (player instanceof ServerPlayer serverPlayer && hand == InteractionHand.MAIN_HAND)
                SpeciesSelection.open(serverPlayer, pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (configType.getSeat() == null || hand != InteractionHand.MAIN_HAND || player.isPassenger() || player.isShiftKeyDown())
            return super.interact(state, level, pos, player, hand);
        if (!level.isClientSide)
            PropSeat.sitDown(player, pos, state, configType);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The direction of the block this prop rests on, or {@code null} when it needs none. */
    @Nullable
    private Direction supportDirection(BlockState state)
    {
        return switch (configType.getMount())
        {
            case FREE -> null;
            case FLOOR -> Direction.DOWN;
            case WALL -> state.getValue(FACING);
        };
    }

    @Override
    public boolean canSurvive(@NotNull BlockState state, @NotNull LevelReader level, @NotNull BlockPos pos)
    {
        Direction direction = supportDirection(state);
        if (direction == null)
            return true;
        BlockPos support = pos.relative(direction);
        return level.getBlockState(support).isFaceSturdy(level, support, direction.getOpposite());
    }

    @Override
    @NotNull
    public BlockState updateShape(@NotNull BlockState state, @NotNull Direction direction, @NotNull BlockState neighborState, @NotNull LevelAccessor level, @NotNull BlockPos pos,
        @NotNull BlockPos neighborPos)
    {
        if (direction == supportDirection(state) && !state.canSurvive(level, pos))
            return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    @NotNull
    public List<ItemStack> getDrops(@NotNull BlockState state, @NotNull LootParams.Builder params)
    {
        return PackBlockBehaviour.drops(this, configType, params, 1);
    }

    @Override
    public void spawnAfterBreak(@NotNull BlockState state, @NotNull ServerLevel level, @NotNull BlockPos pos, @NotNull ItemStack tool, boolean dropExperience)
    {
        super.spawnAfterBreak(state, level, pos, tool, dropExperience);
        PackBlockBehaviour.dropExperience(this, configType, level, pos, tool);
    }

    @Override
    public void entityInside(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Entity entity)
    {
        PackBlockBehaviour.touch(configType, state, level, entity);
    }

    @Override
    public void stepOn(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull Entity entity)
    {
        super.stepOn(level, pos, state, entity);
        PackBlockBehaviour.hurt(configType, level, entity);
    }

    @Override
    public void fallOn(@NotNull Level level, @NotNull BlockState state, @NotNull BlockPos pos, @NotNull Entity entity, float distance)
    {
        PackBlockBehaviour.land(configType, level, entity, distance);
    }

    @Override
    public void updateEntityAfterFallOn(@NotNull BlockGetter level, @NotNull Entity entity)
    {
        if (!PackBlockBehaviour.bounce(configType, entity))
            super.updateEntityAfterFallOn(level, entity);
    }

    @Override
    public boolean isSignalSource(@NotNull BlockState state)
    {
        return configType.getRedstonePower() > 0;
    }

    @Override
    public int getSignal(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos, @NotNull Direction direction)
    {
        return configType.getRedstonePower();
    }

    @Override
    public int getFlammability(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos, @NotNull Direction direction)
    {
        return configType.getFlammability();
    }

    @Override
    public int getFireSpreadSpeed(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos, @NotNull Direction direction)
    {
        return configType.getFireSpread();
    }
}
