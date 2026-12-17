package com.flansmodultimate.mixin;

import com.flansmodultimate.common.entity.PillagerGunAttackGoal;
import com.flansmodultimate.common.entity.PillagerGuns;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.level.Level;

/** Adds a gun attack goal and keeps held guns in the illager's two-handed aiming pose. */
@Mixin(Pillager.class)
@SuppressWarnings("DataFlowIssue") // These casts resolve to the mixin target at runtime.
public abstract class PillagerMixin extends AbstractIllager
{
    protected PillagerMixin(EntityType<? extends AbstractIllager> type, Level level)
    {
        super(type, level);
    }

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void flansmodultimateRegisterGunGoal(CallbackInfo ci)
    {
        goalSelector.addGoal(3, new PillagerGunAttackGoal((Pillager) (Object) this));
    }

    @Inject(method = "getArmPose", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateHoldGun(CallbackInfoReturnable<IllagerArmPose> cir)
    {
        if (PillagerGuns.isHoldingGun((Pillager) (Object) this))
            cir.setReturnValue(IllagerArmPose.CROSSBOW_HOLD);
    }
}
