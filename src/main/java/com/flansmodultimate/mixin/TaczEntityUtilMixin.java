package com.flansmodultimate.mixin;

import com.flansmodultimate.common.ForeignHullHits;
import com.flansmodultimate.common.entity.Driveable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * Makes the bullets of Timeless and Classics Zero meet a driveable's rotated part boxes instead of its plain
 * bounding box. Runs after TACZ's own checks, so that entities its config lets bullets pass through stay ignored.
 * Applies only when that mod is installed and is skipped when its hit test changes shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "com.tacz.guns.util.EntityUtil", remap = false)
public abstract class TaczEntityUtilMixin
{
    // The target belongs to another mod and may change: without it TACZ keeps its own test. Its result type is not on the compile path.
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Inject(method = "getHitResult", at = @At(value = "INVOKE", remap = false,
        target = "Lcom/tacz/guns/util/HitboxHelper;getFixedBoundingBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/AABB;"),
        cancellable = true, remap = false, require = 0)
    private static void flansmodultimateClipDriveableHull(Projectile bullet, Entity entity, Vec3 start, Vec3 end, CallbackInfoReturnable callback)
    {
        if (!(entity instanceof Driveable driveable))
            return;
        Vec3 hit = ForeignHullHits.clip(driveable, start, end);
        if (hit == null)
        {
            callback.setReturnValue(null);
            return;
        }
        Object result = ForeignHullHits.taczResult(bullet.getClass(), entity, hit);
        if (result != null)
            callback.setReturnValue(result);
    }
}
