package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.LogUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.block.Block;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BlockFactory
{
    @Nullable
    public static Block createBlock(InfoType config)
    {
        try
        {
            if (config instanceof PackBlockType block)
            {
                return switch (block.getShape())
                {
                    case MODEL -> block.getDoor() == PackBlockType.Door.NONE ? new PropBlock(block) : new PropDoorBlock(block);
                    case CUBE -> createCube(block);
                    case STAIRS -> new PackStairBlock(block);
                    case SLAB -> new PackSlabBlock(block);
                };
            }

            Class<? extends InfoType> typeClass = config.getType().getTypeClass();
            Class<? extends IFlanBlock<?>> blockClass = config.getType().getBlockClass();
            return blockClass.getConstructor(typeClass).newInstance(typeClass.cast(config)).asBlock();
        }
        catch (Exception e)
        {
            FlansLog.log.error("Failed to instantiate Block for {}", config);
            LogUtils.logErrorWithoutStacktrace(e);
            return null;
        }
    }

    /** Minecraft builds the states of a block before the block knows its type, so each orientation needs its own class. */
    private static Block createCube(PackBlockType type)
    {
        return switch (type.getOrientation())
        {
            case NONE -> type.isConnected() ? new PackConnectedBlock(type) : new PackCubeBlock(type);
            case AXIS -> new PackPillarBlock(type);
            case HORIZONTAL -> new PackFacingBlock(type);
        };
    }
}
