package com.flansmodultimate.mixin;

import com.flansmodultimate.common.blockfront.BlockFrontRounds;
import com.llamalad7.mixinextras.sugar.Local;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Makes the bullets of BlockFront meet Flan's driveables, where that mod's own search skips everything but living
 * entities and its own vehicles. The target is its obfuscated bullet trace, one object per bullet, and the hooked method
 * searches one stretch of the flight. Applies only to the release these names come from, see {@code OptionalModMixinPlugin}.
 */
@Pseudo
@Mixin(targets = "com.boehmod.blockfront.pM", remap = false)
public abstract class BlockFrontBulletTraceMixin
{
    @Unique
    private static final String FLANSMODULTIMATE_SEARCH = "a(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;DLnet/minecraft/world/entity/LivingEntity;)V";
    /** What that mod lets a bullet lose to one of its own vehicles; no gun has as much. */
    @Unique
    private static final float FLANSMODULTIMATE_VEHICLE_LOSS = 100F;

    /** The hits of this bullet. */
    // The element type belongs to the other mod and is not on the compile path.
    @Shadow
    @Final
    private List<Object> bU;
    /** What the bullet has lost on its way. */
    @Shadow
    private float fx;

    @Unique
    @Nullable
    private BlockFrontRounds.Contact flansmodultimateContact;
    @Unique
    private boolean flansmodultimateStopped;

    /** Ends the stretch at the hull, so that nothing behind it is hit, and skips what follows. */
    @ModifyVariable(method = FLANSMODULTIMATE_SEARCH, at = @At("HEAD"), argsOnly = true, ordinal = 2, remap = false, require = 0)
    private Vec3 flansmodultimateStopAtHull(Vec3 to, @Local(argsOnly = true) LivingEntity shooter, @Local(argsOnly = true, ordinal = 1) Vec3 from)
    {
        if (flansmodultimateStopped)
            return from;
        flansmodultimateContact = BlockFrontRounds.contact(shooter, from, to);
        return flansmodultimateContact == null ? to : flansmodultimateContact.at();
    }

    /** Reports the hull as hit once everything in front of it has been. */
    @Inject(method = FLANSMODULTIMATE_SEARCH, at = @At("RETURN"), remap = false, require = 0)
    private void flansmodultimateHitHull(Vec3 direction, Vec3 from, Vec3 to, double length, LivingEntity shooter, CallbackInfo callback)
    {
        BlockFrontRounds.Contact contact = flansmodultimateContact;
        if (contact == null)
            return;
        flansmodultimateContact = null;
        flansmodultimateStopped = true;
        Object hit = BlockFrontRounds.report(contact, shooter, fx);
        if (hit != null)
            bU.add(hit);
        fx += FLANSMODULTIMATE_VEHICLE_LOSS;
    }
}
