package com.flansmodultimate.mixin;

import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.item.CustomArmorItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hooks on {@link LivingEntity}.
 *
 * <ul>
 * <li>Water walking: lets {@code OnWaterWalking} armor stand on still water. Vanilla asks
 * {@code canStandOnFluid}, as it does for striders on lava, when building a liquid source's
 * collision shape and when choosing fluid or land movement. Both sides run it, so the local
 * player's client-side movement needs no sync.</li>
 * <li>Underwater air: {@code AirSupply} and {@code SnorkelDepth} armor slow or replace the air
 * loss of {@code decreaseAirSupply}; the server's air value is synced to the client as usual.</li>
 * <li>Held in place: whoever an ability holds counts as immobile, so that neither the AI of a mob nor the input
 * of a player moves them. The local player's own client asks too.</li>
 * </ul>
 */
@Mixin(LivingEntity.class)
@SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
public abstract class LivingEntityWaterWalkingMixin
{
    // Water walking

    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateWalkOnWater(FluidState fluid, CallbackInfoReturnable<Boolean> callback)
    {
        if (CustomArmorItem.canWalkOnFluid((LivingEntity) (Object) this, fluid))
            callback.setReturnValue(true);
    }

    // Held in place by an ability

    @Inject(method = "isImmobile", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateHeldInPlace(CallbackInfoReturnable<Boolean> callback)
    {
        if (AbilityVictims.isHeld((LivingEntity) (Object) this))
            callback.setReturnValue(true);
    }

    // Underwater air

    @Inject(method = "decreaseAirSupply", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateArmorAirSupply(int air, CallbackInfoReturnable<Integer> callback)
    {
        int adjusted = CustomArmorItem.adjustUnderwaterAir((LivingEntity) (Object) this, air);
        if (adjusted >= 0)
            callback.setReturnValue(adjusted);
    }
}
