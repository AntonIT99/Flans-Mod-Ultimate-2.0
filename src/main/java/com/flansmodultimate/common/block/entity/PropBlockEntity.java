package com.flansmodultimate.common.block.entity;

import com.flansmodultimate.FlansModBlocks;
import com.flansmodultimate.common.block.PropBlock;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.platform.block.FlanBlockEntity;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Lets a prop draw its 3D model. It stores nothing: the block knows the type and the facing. */
public class PropBlockEntity extends FlanBlockEntity
{
    /** Models may be several blocks larger than their block, such as a telephone pole or a wrecked car. */
    private static final double RENDER_REACH = 8D;

    public PropBlockEntity(BlockPos pos, BlockState state)
    {
        super(FlansModBlocks.propBlockEntity.get(), pos, state);
    }

    @Nullable
    public PackBlockType getPackBlockType()
    {
        return getBlockState().getBlock() instanceof PropBlock block ? block.getConfigType() : null;
    }

    /** Overrides a Forge method on 1.20.1; on 1.21.1 the renderer passes it on, so there is no annotation. */
    @SuppressWarnings("java:S1161") // The overridden method exists on Forge only.
    public AABB getRenderBoundingBox()
    {
        return new AABB(worldPosition).inflate(RENDER_REACH);
    }
}
