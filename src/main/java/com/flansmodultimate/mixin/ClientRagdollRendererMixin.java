package com.flansmodultimate.mixin;

import com.flansmodultimate.compat.ragdollified.RagdollifiedCompat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Makes the armour on the bodies of Ragdollified follow strongly bent limbs, by giving it the right angles. Applies only
 * when that mod is installed.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "com.raiiiden.ragdollified.client.ClientRagdollRenderer", remap = false)
public abstract class ClientRagdollRendererMixin
{
    // The target belongs to another mod and may change: without it armour comes off strongly bent limbs, as before.
    @WrapOperation(method = "poseFromPhysics", at = @At(value = "INVOKE", target = "Lorg/joml/Quaternionf;getEulerAnglesZYX(Lorg/joml/Vector3f;)Lorg/joml/Vector3f;", remap = false),
        remap = false, require = 0)
    private static Vector3f flansmodultimatePartAngles(Quaternionf rotation, Vector3f target, Operation<Vector3f> original)
    {
        return RagdollifiedCompat.partAngles(rotation, target);
    }
}
