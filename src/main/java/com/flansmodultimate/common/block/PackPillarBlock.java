package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.PackBlockType;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** A full block of a content pack that lies along the axis it was placed on, like a log. */
@SuppressWarnings("java:S110") // The class extends Minecraft's existing block hierarchy.
public class PackPillarBlock extends PackCubeBlock
{
    public static final EnumProperty<Direction.Axis> AXIS = RotatedPillarBlock.AXIS;

    public PackPillarBlock(PackBlockType type)
    {
        super(type);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Y));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(AXIS);
    }

    @Override
    public BlockState getStateForPlacement(@NotNull BlockPlaceContext context)
    {
        return defaultBlockState().setValue(AXIS, context.getClickedFace().getAxis());
    }

    @Override
    @NotNull
    public BlockState rotate(@NotNull BlockState state, @NotNull Rotation rotation)
    {
        return RotatedPillarBlock.rotatePillar(state, rotation);
    }
}
