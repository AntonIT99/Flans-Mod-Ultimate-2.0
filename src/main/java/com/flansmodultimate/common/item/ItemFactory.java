package com.flansmodultimate.common.item;

import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.LogUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.Item;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ItemFactory
{
    @Nullable
    public static Item createItem(InfoType config)
    {
        try
        {
            if (config instanceof PackBlockType block && block.isHeldModel())
                return new PropItem(block);
            Class<? extends InfoType> typeClass = config.getType().getTypeClass();
            Class<? extends IFlanItem<?>> itemClass = config.getType().getItemClass();
            return itemClass.getConstructor(typeClass).newInstance(typeClass.cast(config)).asItem();
        }
        catch (Exception e)
        {
            FlansLog.log.error("Failed to instantiate Item for {}", config);
            LogUtils.logErrorWithoutStacktrace(e);
            return null;
        }
    }
}
