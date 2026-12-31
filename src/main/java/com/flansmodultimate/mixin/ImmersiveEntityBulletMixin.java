package com.flansmodultimate.mixin;

import com.flansmodultimate.common.immersivevehicles.ImmersiveBullets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Deals the damage of a bullet of Immersive Vehicles to the driveable it struck, once the point of impact is known.
 * Applies only when that mod is installed and is skipped when its hit handling changes shape.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "minecrafttransportsimulator.entities.instances.EntityBullet", remap = false)
public abstract class ImmersiveEntityBulletMixin
{
    @Inject(method = "performGenericHitLogic(Lminecrafttransportsimulator/entities/instances/PartGun;ILminecrafttransportsimulator/baseclasses/Point3D;Lminecrafttransportsimulator/baseclasses/RotationMatrix;"
        + "Lminecrafttransportsimulator/blocks/components/ABlockBase$Axis;Lminecrafttransportsimulator/entities/instances/EntityBullet$HitType;)V", at = @At("HEAD"), remap = false, require = 0)
    private static void flansmodultimateLand(@Coerce Object gun, int bulletNumber, @Coerce Object position, @Coerce Object orientation, @Coerce Object hitSide, @Coerce Object hitType,
        CallbackInfo callback)
    {
        ImmersiveBullets.land(gun, bulletNumber, position, orientation);
    }

    /** Releases before August 2026 do not tell the orientation. */
    @Inject(method = "performGenericHitLogic(Lminecrafttransportsimulator/entities/instances/PartGun;ILminecrafttransportsimulator/baseclasses/Point3D;"
        + "Lminecrafttransportsimulator/blocks/components/ABlockBase$Axis;Lminecrafttransportsimulator/entities/instances/EntityBullet$HitType;)V", at = @At("HEAD"), remap = false, require = 0)
    private static void flansmodultimateLandWithoutOrientation(@Coerce Object gun, int bulletNumber, @Coerce Object position, @Coerce Object hitSide, @Coerce Object hitType,
        CallbackInfo callback)
    {
        ImmersiveBullets.land(gun, bulletNumber, position, null);
    }
}
