package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.PackBlockType;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

/** Stairs of a content pack, with the corners and the upside-down placement of Minecraft's stairs. */
@SuppressWarnings({"deprecation", "java:S110"}) // Supported 1.20.1 hooks; the class extends Minecraft's existing block hierarchy.
public class PackStairBlock extends StairBlock implements IFlanBlock<PackBlockType>
{
    @Getter
    protected final PackBlockType configType;

    public PackStairBlock(PackBlockType type)
    {
        super(Blocks.STONE.defaultBlockState(), PackBlockBehaviour.properties(type));
        configType = type;
    }

    @Override
    @NotNull
    public PackStairBlock asBlock()
    {
        return this;
    }

    /** Minecraft's stairs take the resistance of the block they are cut from. */
    @Override
    public float getExplosionResistance()
    {
        return configType.getBlastResistance();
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
