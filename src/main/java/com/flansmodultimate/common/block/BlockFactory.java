package com.flansmodultimate.common.block;

import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PropType;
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
            if (config instanceof PropType prop)
            {
                return switch (prop.getShape())
                {
                    case MODEL -> new PropBlock(prop);
                    case CUBE -> new PropCubeBlock(prop);
                    case STAIRS -> new PropStairBlock(prop);
                    case SLAB -> new PropSlabBlock(prop);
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
}
