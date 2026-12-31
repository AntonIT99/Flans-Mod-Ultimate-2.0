package com.wolffsmod.npcs.mixin;

import com.wolffsmod.npcs.teams.PredefinedFactions;
import noppes.npcs.api.handler.data.IFaction;
import noppes.npcs.controllers.FactionController;
import noppes.npcs.controllers.data.Faction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Custom NPCs' list of factions.
 *
 * <ul>
 * <li>Predefined factions: those content packs bring are not deleted, by the editor, commands or scripts, and keep their
 * names; a builder's other changes to them reach the main mod. See {@link PredefinedFactions}.</li>
 * </ul>
 */
@Mixin(value = FactionController.class, remap = false)
public abstract class FactionControllerMixin
{
    @Inject(method = "delete", at = @At("HEAD"), cancellable = true)
    private void wolffsmodnpcsKeepPredefined(int id, CallbackInfoReturnable<IFaction> callback)
    {
        if (PredefinedFactions.isPredefined(id))
            callback.setReturnValue(null);
    }

    @Inject(method = "saveFaction", at = @At("HEAD"))
    private void wolffsmodnpcsKeepName(Faction faction, CallbackInfo callback)
    {
        PredefinedFactions.saving(faction);
    }

    @Inject(method = "saveFaction", at = @At("RETURN"))
    private void wolffsmodnpcsHandOver(Faction faction, CallbackInfo callback)
    {
        PredefinedFactions.saved(faction);
    }
}
