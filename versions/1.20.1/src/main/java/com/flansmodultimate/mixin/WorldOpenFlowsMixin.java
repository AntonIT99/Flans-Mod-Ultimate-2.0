package com.flansmodultimate.mixin;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.client.world.WorldAdditionChoices;
import com.flansmodultimate.client.world.WorldSetupScreen;
import com.flansmodultimate.util.FlansLog;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;

import java.io.IOException;
import java.util.Map;

/**
 * Asks once, before a saved world is opened that could have additional dimensions, whether to add them.
 * Every way of opening a saved world from the client, the world list and quick play alike, goes
 * through {@code loadLevel}.
 */
@Mixin(WorldOpenFlows.class)
@SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
public abstract class WorldOpenFlowsMixin
{
    @Shadow @Final
    private Minecraft minecraft;

    @Inject(method = "loadLevel(Lnet/minecraft/client/gui/screens/Screen;Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateAskAboutAdditions(Screen lastScreen, String levelId, CallbackInfo callback)
    {
        Map<WorldAddition, Boolean> undecided = WorldAdditionChoices.undecided(minecraft, levelId);
        if (undecided.isEmpty())
            return;
        callback.cancel();
        minecraft.setScreen(WorldSetupScreen.forExistingWorld(undecided, choices -> flansmodultimateRecordAndLoad(lastScreen, levelId, choices), () -> minecraft.setScreen(lastScreen)));
    }

    @Unique
    private void flansmodultimateRecordAndLoad(Screen lastScreen, String levelId, Map<WorldAddition, Boolean> choices)
    {
        try
        {
            WorldAdditionChoices.store(minecraft, levelId, choices);
        }
        catch (IOException | RuntimeException exception)
        {
            FlansLog.log.error("Could not record the dimensions chosen for world '{}'", levelId, exception);
            minecraft.setScreen(new AlertScreen(() -> minecraft.setScreen(lastScreen), WorldSetupScreen.title(), WorldSetupScreen.saveFailed(exception)));
            return;
        }
        // The choices are now in the world's data pack lists, so this load is not asked about again.
        ((WorldOpenFlows) (Object) this).loadLevel(lastScreen, levelId);
    }
}
