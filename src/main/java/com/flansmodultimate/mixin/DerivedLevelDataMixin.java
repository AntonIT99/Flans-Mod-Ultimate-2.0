package com.flansmodultimate.mixin;

import com.flansmodultimate.common.world.DayClock;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.level.storage.DerivedLevelData;

/** Lets a dimension have a time of day of its own, where Minecraft always gives it that of the Overworld. */
@Mixin(DerivedLevelData.class)
public abstract class DerivedLevelDataMixin implements DayClock.Holder
{
    @Unique
    @Nullable
    private DayClock flansmodultimateDayClock;

    @Override
    public void flansmodultimateSetDayClock(@Nullable DayClock clock)
    {
        flansmodultimateDayClock = clock;
    }

    @ModifyReturnValue(method = "getDayTime", at = @At("RETURN"))
    private long flansmodultimateOwnDayTime(long dayTime)
    {
        return flansmodultimateDayClock == null ? dayTime : flansmodultimateDayClock.dayTime();
    }

    @Inject(method = "setDayTime", at = @At("HEAD"))
    private void flansmodultimateSetOwnDayTime(long dayTime, CallbackInfo callback)
    {
        if (flansmodultimateDayClock != null)
            flansmodultimateDayClock.setDayTime(dayTime);
    }
}
