package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.PackBlockType;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.Map;
import java.util.function.UnaryOperator;

/** A full block of a content pack that loses its frame towards blocks of its own kind, such as the glass of a large window. */
@SuppressWarnings("java:S110") // The class extends Minecraft's existing block hierarchy.
public class PackConnectedBlock extends PackCubeBlock
{
    /** Whether the block beside it, in each direction, is of the same kind. */
    private static final Map<Direction, BooleanProperty> CONNECTIONS = PipeBlock.PROPERTY_BY_DIRECTION;

    public PackConnectedBlock(PackBlockType type)
    {
        super(type);
        BlockState state = stateDefinition.any();
        for (BooleanProperty connection : CONNECTIONS.values())
            state = state.setValue(connection, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        CONNECTIONS.values().forEach(builder::add);
    }

    @Override
    public BlockState getStateForPlacement(@NotNull BlockPlaceContext context)
    {
        BlockState state = defaultBlockState();
        for (Direction direction : Direction.values())
            state = state.setValue(CONNECTIONS.get(direction), context.getLevel().getBlockState(context.getClickedPos().relative(direction)).is(this));
        return state;
    }

    @Override
    @NotNull
    public BlockState updateShape(@NotNull BlockState state, @NotNull Direction direction, @NotNull BlockState neighborState, @NotNull LevelAccessor level, @NotNull BlockPos pos,
        @NotNull BlockPos neighborPos)
    {
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos).setValue(CONNECTIONS.get(direction), neighborState.is(this));
    }

    /** A block that has fallen still holds the connections of the place it left. */
    @Override
    public void onLand(@NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState state, @NotNull BlockState replaced, @NotNull FallingBlockEntity entity)
    {
        super.onLand(level, pos, state, replaced, entity);
        level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_ALL);
    }

    @Override
    @NotNull
    public BlockState rotate(@NotNull BlockState state, @NotNull Rotation rotation)
    {
        return turn(state, rotation::rotate);
    }

    @Override
    @NotNull
    @SuppressWarnings("deprecation") // Supported 1.20.1 hook.
    public BlockState mirror(@NotNull BlockState state, @NotNull Mirror mirror)
    {
        return turn(state, mirror::mirror);
    }

    private static BlockState turn(BlockState state, UnaryOperator<Direction> turn)
    {
        BlockState turned = state;
        for (Direction direction : Direction.values())
            turned = turned.setValue(CONNECTIONS.get(turn.apply(direction)), state.getValue(CONNECTIONS.get(direction)));
        return turned;
    }
}
