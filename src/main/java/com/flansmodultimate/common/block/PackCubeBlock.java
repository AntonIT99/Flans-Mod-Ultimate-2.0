package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.PackBlockType;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

/** A full building block of a content pack. */
@SuppressWarnings({"deprecation", "java:S110"}) // Supported 1.20.1 hooks; the class extends Minecraft's existing block hierarchy.
public class PackCubeBlock extends Block implements IFlanBlock<PackBlockType>, Fallable
{
    /** Ticks between losing its support and falling, as with sand. */
    private static final int FALL_DELAY = 2;

    @Getter
    protected final PackBlockType configType;

    public PackCubeBlock(PackBlockType type)
    {
        super(PackBlockBehaviour.properties(type));
        configType = type;
    }

    @Override
    @NotNull
    public PackCubeBlock asBlock()
    {
        return this;
    }

    @Override
    public boolean skipRendering(@NotNull BlockState state, @NotNull BlockState neighborState, @NotNull Direction direction)
    {
        return PackBlockBehaviour.isSeeThrough(configType) && neighborState.is(this) || super.skipRendering(state, neighborState, direction);
    }

    @Override
    public boolean propagatesSkylightDown(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos)
    {
        return PackBlockBehaviour.isSeeThrough(configType) || super.propagatesSkylightDown(state, level, pos);
    }

    @Override
    public float getShadeBrightness(@NotNull BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos)
    {
        return PackBlockBehaviour.isSeeThrough(configType) ? 1F : super.getShadeBrightness(state, level, pos);
    }

    @Override
    public void onPlace(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull BlockState oldState, boolean movedByPiston)
    {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (configType.isFalling())
            level.scheduleTick(pos, this, FALL_DELAY);
    }

    @Override
    @NotNull
    public BlockState updateShape(@NotNull BlockState state, @NotNull Direction direction, @NotNull BlockState neighborState, @NotNull LevelAccessor level, @NotNull BlockPos pos,
        @NotNull BlockPos neighborPos)
    {
        if (configType.isFalling())
            level.scheduleTick(pos, this, FALL_DELAY);
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public void tick(@NotNull BlockState state, @NotNull ServerLevel level, @NotNull BlockPos pos, @NotNull RandomSource random)
    {
        if (configType.isFalling() && FallingBlock.isFree(level.getBlockState(pos.below())) && pos.getY() >= level.getMinBuildHeight())
            FallingBlockEntity.fall(level, pos, state);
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
    public void playerDestroy(@NotNull Level level, @NotNull Player player, @NotNull BlockPos pos, @NotNull BlockState state, @Nullable BlockEntity blockEntity, @NotNull ItemStack tool)
    {
        if (PackBlockBehaviour.isSetOff(configType, level.getRandom(), tool))
            PackBlockBehaviour.goOff(configType, level, pos);
        else
            super.playerDestroy(level, player, pos, state, blockEntity, tool);
    }

    @Override
    public boolean dropFromExplosion(@NotNull Explosion explosion)
    {
        return configType.getVolatilePower() <= 0F && super.dropFromExplosion(explosion);
    }

    @Override
    public void wasExploded(@NotNull Level level, @NotNull BlockPos pos, @NotNull Explosion explosion)
    {
        super.wasExploded(level, pos, explosion);
        PackBlockBehaviour.goOff(configType, level, pos);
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
