package com.flansmodultimate.mixin;

import com.flansmodultimate.api.world.WorldAddition;
import com.flansmodultimate.client.world.WorldAdditionChoices;
import com.flansmodultimate.client.world.WorldSetupScreen;
import com.flansmodultimate.util.FlansLog;
import com.mojang.datafixers.util.Pair;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.WorldDataConfiguration;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/**
 * Makes the player decide which additional dimensions a new world gets before it is created.
 *
 * <p>
 * Creating the world is held back until the player answers. The answer is applied through the
 * same data pack reload the Data Packs screen uses, so the world is validated and created exactly
 * as if the player had moved the packs there by hand.
 * </p>
 */
@SuppressWarnings("AddedMixinMembersNamePattern")
@Mixin(CreateWorldScreen.class)
public abstract class CreateWorldScreenMixin extends Screen
{
    @Shadow
    public abstract WorldCreationUiState getUiState();

    /** Set while re-entering {@code onCreate} after the player has answered. */
    @Unique
    private boolean flansmodultimateAnswered;

    /** The answer waiting for its data pack reload to finish, or null. */
    @Unique @Nullable
    private Map<WorldAddition, Boolean> flansmodultimatePendingChoices;

    protected CreateWorldScreenMixin(Component title)
    {
        super(title);
    }

    @Shadow
    private void onCreate()
    {}

    @Shadow
    @Nullable
    private Pair<Path, PackRepository> getDataPackSelectionSettings(WorldDataConfiguration configuration)
    {
        return null;
    }

    @Shadow
    private void tryApplyNewDataPacks(PackRepository repository, boolean shouldConfirm, Consumer<WorldDataConfiguration> callback)
    {}

    @Inject(method = "onCreate", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateAskAboutAdditions(CallbackInfo callback)
    {
        if (flansmodultimateAnswered)
        {
            flansmodultimateAnswered = false;
            return;
        }
        WorldCreationContext settings = getUiState().getSettings();
        Map<WorldAddition, Boolean> offered = WorldAdditionChoices.offered(settings.dataConfiguration().dataPacks(), settings.selectedDimensions().levels());
        if (offered.isEmpty())
            return;
        callback.cancel();
        Screen createScreen = this;
        if (minecraft != null)
            minecraft.setScreen(WorldSetupScreen.forNewWorld(offered, this::flansmodultimateApplyChoices, () -> Optional.ofNullable(minecraft).ifPresent(m -> m.setScreen(createScreen))));
    }

    /**
     * Once the data packs have reloaded with the player's answer, carries on creating the world.
     * The reload returns to this screen without initialising it again, so this waits for the
     * screen's first render after it is shown once more.
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void flansmodultimateResumeAfterReload(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo callback)
    {
        Map<WorldAddition, Boolean> pending = flansmodultimatePendingChoices;
        if (pending == null)
            return;
        flansmodultimatePendingChoices = null;
        // A failed reload returns here with the old packs: the player is back on this screen
        // to try again, and nothing is created with a configuration they did not choose.
        // Created outside the screen tick, as a click on Create would be.
        if (WorldAdditionChoices.isApplied(getUiState().getSettings().dataConfiguration().dataPacks(), pending) && minecraft != null)
            minecraft.tell(this::flansmodultimateCreateAnswered);
    }

    // The shadowed vanilla method returns null when the data packs cannot be prepared.
    @SuppressWarnings("java:S2589")
    @Unique
    private void flansmodultimateApplyChoices(Map<WorldAddition, Boolean> choices)
    {
        Screen createScreen = this;
        WorldDataConfiguration configuration = getUiState().getSettings().dataConfiguration();
        if (WorldAdditionChoices.isApplied(configuration.dataPacks(), choices))
        {
            if (minecraft != null)
                minecraft.setScreen(createScreen);
            flansmodultimateCreateAnswered();
            return;
        }

        Pair<Path, PackRepository> selection = getDataPackSelectionSettings(configuration);
        if (selection == null)
        {
            FlansLog.log.warn("Could not prepare the data packs for the dimensions chosen for the new world");
            if (minecraft != null)
                minecraft.setScreen(createScreen);
            return;
        }
        PackRepository repository = selection.getSecond();
        repository.setSelected(WorldAdditionChoices.select(repository.getSelectedIds(), choices));
        flansmodultimatePendingChoices = choices;
        tryApplyNewDataPacks(repository, false, ignored -> Optional.ofNullable(minecraft).ifPresent(m -> m.setScreen(createScreen)));
    }

    @Unique
    private void flansmodultimateCreateAnswered()
    {
        flansmodultimateAnswered = true;
        onCreate();
    }
}
