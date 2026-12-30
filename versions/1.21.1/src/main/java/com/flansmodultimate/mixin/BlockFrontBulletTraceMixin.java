package com.flansmodultimate.mixin;

import com.flansmodultimate.common.blockfront.BlockFrontRounds;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Makes the bullets of BlockFront meet Flan's driveables, where that mod's own search skips everything but living
 * entities and its own vehicles. The target is its obfuscated bullet trace, and the hooked method searches one stretch
 * of a flight: it returns where the bullet stopped, or null when it flies on. Applies only to the release these names
 * come from, see {@code OptionalModMixinPlugin}.
 */
@Pseudo
@Mixin(targets = "com.boehmod.blockfront.afD", remap = false)
public abstract class BlockFrontBulletTraceMixin
{
    @Unique
    private static final String FLANSMODULTIMATE_SEARCH = "a(Lcom/boehmod/blockfront/TL;Lnet/minecraft/world/entity/LivingEntity;Lcom/boehmod/blockfront/ajJ;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;";

    /** The hits of this shot. */
    // The element type belongs to the other mod and is not on the compile path.
    @Shadow
    @Final
    protected List<Object> kP;
    /** What the bullet has lost to the blocks it went through. */
    @Shadow
    protected float aH;

    @Unique
    @Nullable
    private BlockFrontRounds.Contact flansmodultimateContact;

    /** Ends the stretch at the hull, so that nothing behind it is hit. */
    @ModifyVariable(method = FLANSMODULTIMATE_SEARCH, at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false, require = 0)
    private Vec3 flansmodultimateStopAtHull(Vec3 to, @Local(argsOnly = true) LivingEntity shooter, @Local(argsOnly = true, ordinal = 0) Vec3 from)
    {
        flansmodultimateContact = BlockFrontRounds.contact(shooter, from, to);
        return flansmodultimateContact == null ? to : flansmodultimateContact.at();
    }

    /** Reports the hull as hit unless something in front of it stopped the bullet. */
    @ModifyReturnValue(method = FLANSMODULTIMATE_SEARCH, at = @At("RETURN"), remap = false, require = 0)
    @Nullable
    private Vec3 flansmodultimateHitHull(@Nullable Vec3 stop, @Local(argsOnly = true) LivingEntity shooter)
    {
        BlockFrontRounds.Contact contact = flansmodultimateContact;
        flansmodultimateContact = null;
        if (stop != null || contact == null)
            return stop;
        Object hit = BlockFrontRounds.report(contact, shooter, aH);
        if (hit != null)
            kP.add(hit);
        return contact.at();
    }
}
