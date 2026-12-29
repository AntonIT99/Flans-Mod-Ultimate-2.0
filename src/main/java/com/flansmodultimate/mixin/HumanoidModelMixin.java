package com.flansmodultimate.mixin;

import com.flansmodultimate.client.model.EquipmentAnimationSupport;
import com.flansmodultimate.client.model.SpeciesPose;
import com.flansmodultimate.common.guns.GunArmPoses;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

/**
 * Keeps off-hand shields steady through attacks, holds the guns of a prone entity forward along its lying body, and applies
 * explicit held-item arm rotations after native animation. Gives the model the proportions of an entity's species.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin
{
    @Shadow @Final
    public ModelPart rightArm;
    @Shadow @Final
    public ModelPart leftArm;

    @Unique
    private ModelPart flansmodultimateSteadyArm;
    @Unique
    private PartPose flansmodultimateSteadyArmPose;
    @Unique
    private SpeciesPose flansmodultimateSpeciesPose;

    @Inject(method = "setupAttackAnimation", at = @At("HEAD"))
    private void flansmodultimateSaveSteadyArm(LivingEntity entity, float ageInTicks, CallbackInfo callback)
    {
        flansmodultimateSteadyArm = null;
        flansmodultimateSteadyArmPose = null;
        InteractionHand steadyHand = GunArmPoses.steadyHand(entity);
        if (steadyHand != null)
        {
            flansmodultimateSteadyArm = (steadyHand == InteractionHand.MAIN_HAND) == (entity.getMainArm() == HumanoidArm.RIGHT) ? rightArm : leftArm;
            flansmodultimateSteadyArmPose = flansmodultimateSteadyArm.storePose();
        }
    }

    @Inject(method = "setupAttackAnimation", at = @At("RETURN"))
    private void flansmodultimateRestoreSteadyArm(LivingEntity entity, float ageInTicks, CallbackInfo callback)
    {
        if (flansmodultimateSteadyArm != null && flansmodultimateSteadyArmPose != null)
            flansmodultimateSteadyArm.loadPose(flansmodultimateSteadyArmPose);
        flansmodultimateSteadyArm = null;
        flansmodultimateSteadyArmPose = null;
    }

    @SuppressWarnings("java:S107") // The callback matches the target signature.
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void flansmodultimateResetSpeciesProportions(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch, CallbackInfo callback)
    {
        if (flansmodultimateSpeciesPose != null)
            flansmodultimateSpeciesPose.reset();
    }

    @SuppressWarnings({"DataFlowIssue", "java:S107"}) // Merged into HumanoidModel; callback matches the target signature.
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void flansmodultimateCustomArmRotations(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch, CallbackInfo callback)
    {
        HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
        EquipmentAnimationSupport.prone(model, entity, yaw, pitch);
        EquipmentAnimationSupport.customArms(model, entity);
        // Last, so that everything drawn after the pose has the same proportions.
        if (flansmodultimateSpeciesPose == null)
            flansmodultimateSpeciesPose = new SpeciesPose(model);
        flansmodultimateSpeciesPose.apply(entity);
    }
}
