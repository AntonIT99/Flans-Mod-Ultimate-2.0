package com.flansmodultimate.mixin;

import com.flansmodultimate.api.world.LevelWeather;
import com.flansmodultimate.common.world.LevelWeatherHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.WeatherCommand;

/** {@code /weather} in a dimension with a weather of its own sets that one, and not that of the Overworld. */
// A mixin is never made, and a constructor of its own would be merged into the command.
@SuppressWarnings("java:S1118")
@Mixin(WeatherCommand.class)
public abstract class WeatherCommandMixin
{
    @Inject(method = "setClear", at = @At("HEAD"), cancellable = true)
    private static void flansmodultimateSetClear(CommandSourceStack source, int time, CallbackInfoReturnable<Integer> callback)
    {
        flansmodultimateOrder(source, time, false, false, "commands.weather.set.clear", callback);
    }

    @Inject(method = "setRain", at = @At("HEAD"), cancellable = true)
    private static void flansmodultimateSetRain(CommandSourceStack source, int time, CallbackInfoReturnable<Integer> callback)
    {
        flansmodultimateOrder(source, time, true, false, "commands.weather.set.rain", callback);
    }

    @Inject(method = "setThunder", at = @At("HEAD"), cancellable = true)
    private static void flansmodultimateSetThunder(CommandSourceStack source, int time, CallbackInfoReturnable<Integer> callback)
    {
        flansmodultimateOrder(source, time, true, true, "commands.weather.set.thunder", callback);
    }

    @Unique
    private static void flansmodultimateOrder(CommandSourceStack source, int time, boolean raining, boolean thundering, String answer, CallbackInfoReturnable<Integer> callback)
    {
        LevelWeather weather = LevelWeatherHolder.of(source.getLevel());
        if (weather == null)
            return;
        weather.order(raining, thundering, time);
        source.sendSuccess(() -> Component.translatable(answer), true);
        callback.setReturnValue(time);
    }
}
