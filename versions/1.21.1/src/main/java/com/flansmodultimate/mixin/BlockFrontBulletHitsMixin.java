package com.flansmodultimate.mixin;

import com.flansmodultimate.common.blockfront.BlockFrontRounds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Resolves the hits BlockFront's bullets score on Flan's driveables, which that mod's server drops as they are not
 * living. The target is its obfuscated server side of a bullet, and the hooked method deals with a single hit. Applies
 * only to the release these names come from, see {@code OptionalModMixinPlugin}.
 */
// Mixin classes are never instantiated and must not declare a constructor.
@SuppressWarnings("java:S1118")
@Pseudo
@Mixin(targets = "com.boehmod.blockfront.afH", remap = false)
public abstract class BlockFrontBulletHitsMixin
{
    // The first two and the hit are classes of the other mod, which are not on the compile path.
    @Inject(
        method = "a(Lcom/boehmod/blockfront/TL;Lcom/boehmod/blockfront/common/player/c;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lcom/boehmod/blockfront/afj;Lnet/minecraft/world/item/ItemStack;)Z",
        at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void flansmodultimateHitDriveable(@Coerce Object match, @Coerce Object players, Level level, LivingEntity shooter, @Coerce Object hit, ItemStack gun,
        CallbackInfoReturnable<Boolean> callback)
    {
        if (BlockFrontRounds.resolve(level, shooter, hit, gun))
            callback.setReturnValue(true);
    }
}
