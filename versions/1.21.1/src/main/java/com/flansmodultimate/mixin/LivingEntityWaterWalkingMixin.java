package com.flansmodultimate.mixin;

import com.flansmodultimate.common.abilities.AbilityRoots;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.species.ISpeciesHolder;
import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.species.SpeciesSize;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.event.handler.CommonEventHandler;
import com.flansmodultimate.platform.neoforge.NeoForgeDamageContext;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import java.util.Stack;

/**
 * Hooks on {@link LivingEntity}.
 *
 * <ul>
 * <li>Hurt timing: restores Forge pre-armor hurt timing after shields and cooldown.</li>
 * <li>Water walking: lets {@code OnWaterWalking} armor stand on still water. Vanilla asks
 * {@code canStandOnFluid}, as it does for striders on lava, when building a liquid source's
 * collision shape and when choosing fluid or land movement. Both sides run it, so the local
 * player's client-side movement needs no sync.</li>
 * <li>Underwater air: {@code AirSupply} and {@code SnorkelDepth} armor slow or replace the air
 * loss of {@code decreaseAirSupply}; the server's air value is synced to the client as usual.
 * NeoForge's {@code baseTick} derives the {@code LivingBreatheEvent} consume amount from
 * {@code decreaseAirSupply} every tick, so a snorkel's refill becomes a negative consumption.</li>
 * <li>Held in place: whoever an ability holds counts as immobile, so that neither the AI of a mob nor the input
 * of a player moves them. The local player's own client asks too.</li>
 * <li>Rooted: whoever roots hold by the feet neither walks nor jumps, but still turns, strikes and shoots. The local
 * player's own client asks too.</li>
 * <li>Species: keeps the body and traits a species has given the entity and sizes its box after that body. The size events
 * of the loaders are not enough: the check whether a pose has room never asks them.</li>
 * </ul>
 */
@Mixin(LivingEntity.class)
@SuppressWarnings("DataFlowIssue") // Mixin merges this class into the target, so the self-cast is valid.
public abstract class LivingEntityWaterWalkingMixin implements ISpeciesHolder
{
    @Shadow(remap = false)
    protected Stack<DamageContainer> damageContainers;
    @Unique
    private SpeciesBody flansmodultimateCollisionBody;
    @Unique
    private SpeciesType flansmodultimateTraitSpecies;

    // NeoForge hurt timing: keep the shared pre-armor behavior after shield and cooldown handling.
    @Inject(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Ljava/util/Stack;peek()Ljava/lang/Object;", ordinal = 0, remap = false), cancellable = true)
    private void flansmodultimateApplyLivingHurt(DamageSource source, float amount, CallbackInfo callback)
    {
        LivingEntity entity = (LivingEntity) (Object) this;
        NeoForgeDamageContext damage = new NeoForgeDamageContext(entity, damageContainers.peek());
        CommonEventHandler.applyLivingHurt(damage);
        if (damage.isCanceled() || damage.amount() <= 0F)
            callback.cancel();
    }

    // Size and traits of a species

    @Override
    public SpeciesBody flansmodultimateCollisionBody()
    {
        return flansmodultimateCollisionBody;
    }

    @Override
    public void flansmodultimateSetCollisionBody(SpeciesBody body)
    {
        flansmodultimateCollisionBody = body;
    }

    @Override
    public SpeciesType flansmodultimateTraitSpecies()
    {
        return flansmodultimateTraitSpecies;
    }

    @Override
    public void flansmodultimateSetTraitSpecies(SpeciesType species)
    {
        flansmodultimateTraitSpecies = species;
    }

    @ModifyReturnValue(method = "getDimensions", at = @At("RETURN"))
    private EntityDimensions flansmodultimateSpeciesSize(EntityDimensions dimensions)
    {
        return SpeciesSize.scale((LivingEntity) (Object) this, dimensions);
    }

    // Water-walking armor collision and movement.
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

    // Held by the feet

    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 flansmodultimateRootedTravel(Vec3 input)
    {
        return AbilityRoots.isRooted((LivingEntity) (Object) this) ? Vec3.ZERO : input;
    }

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateRootedJump(CallbackInfo callback)
    {
        if (AbilityRoots.isRooted((LivingEntity) (Object) this))
            callback.cancel();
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
