package com.flansmodultimate.mixin;

import com.flansmodultimate.common.blockfront.BlockFrontRounds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Resolves the hits BlockFront's bullets score on Flan's driveables, which that mod's server drops as they are not
 * living. The target is its obfuscated server side of a bullet, and the hooked method deals with all hits of one. Applies
 * only to the release these names come from, see {@code OptionalModMixinPlugin}.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "com.boehmod.blockfront.pR", remap = false)
public abstract class BlockFrontBulletHitsMixin
{
    // The match and the hits are classes of the other mod, which are not on the compile path.
    @Inject(method = "a(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lcom/boehmod/blockfront/kT;Ljava/util/List;)V", at = @At("HEAD"), remap = false, require = 0)
    private static void flansmodultimateHitDriveables(Level level, LivingEntity shooter, @Coerce Object match, List<?> hits, CallbackInfo callback)
    {
        for (Object hit : hits)
            BlockFrontRounds.resolve(level, shooter, hit, shooter.getItemInHand(InteractionHand.MAIN_HAND));
    }
}
