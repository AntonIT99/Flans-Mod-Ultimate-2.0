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
            if (config instanceof PropType prop && prop.getShape() != PropType.Shape.MODEL)
                return prop.getShape() == PropType.Shape.STAIRS ? new PropStairBlock(prop) : new PropCubeBlock(prop);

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
