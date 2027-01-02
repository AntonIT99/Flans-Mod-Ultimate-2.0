package com.flansmodultimate.mixin;

import com.flansmodultimate.api.world.DayClock;
import com.flansmodultimate.api.world.LevelWeather;
import com.flansmodultimate.common.world.DayClockHolder;
import com.flansmodultimate.common.world.LevelWeatherHolder;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.level.storage.DerivedLevelData;

/** Lets a dimension have a time of day and a weather of its own, where Minecraft always gives it those of the Overworld. */
@Mixin(DerivedLevelData.class)
public abstract class DerivedLevelDataMixin implements DayClockHolder, LevelWeatherHolder
{
    @Unique
    @Nullable
    private DayClock flansmodultimateDayClock;
    @Unique
    @Nullable
    private LevelWeather flansmodultimateWeather;

    // Time of day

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

    // Weather

    @Override
    public void flansmodultimateSetWeather(@Nullable LevelWeather weather)
    {
        flansmodultimateWeather = weather;
    }

    @Override
    @Nullable
    public LevelWeather flansmodultimateGetWeather()
    {
        return flansmodultimateWeather;
    }

    @ModifyReturnValue(method = "isRaining", at = @At("RETURN"))
    private boolean flansmodultimateOwnRain(boolean raining)
    {
        return flansmodultimateWeather == null ? raining : flansmodultimateWeather.isRaining();
    }

    @ModifyReturnValue(method = "isThundering", at = @At("RETURN"))
    private boolean flansmodultimateOwnThunder(boolean thundering)
    {
        return flansmodultimateWeather == null ? thundering : flansmodultimateWeather.isThundering();
    }
}
