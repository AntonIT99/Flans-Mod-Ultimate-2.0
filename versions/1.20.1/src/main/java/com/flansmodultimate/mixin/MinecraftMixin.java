package com.flansmodultimate.mixin;

import com.flansmodultimate.client.search.CreativeSearchPreparation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Lets the search of the creative tabs use the tooltips {@link CreativeSearchPreparation} read beforehand.
 *
 * <p>
 * They are read in a compiler-generated static lambda, hence the wildcard target and the static handler. The one for the recipe book
 * asks for tooltips outside the creative mode and is left alone.
 * </p>
 */
@Mixin(Minecraft.class)
@SuppressWarnings("java:S1118") // Mixin classes are never instantiated and must not declare constructors
public abstract class MinecraftMixin
{
    @WrapOperation(method = "*", expect = 2, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getTooltipLines(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/TooltipFlag;)Ljava/util/List;"))
    private static List<Component> flansmodultimateUsePreparedTooltip(ItemStack stack, Player player, TooltipFlag flag, Operation<List<Component>> original)
    {
        List<Component> prepared = flag.isCreative() ? CreativeSearchPreparation.preparedTooltip(stack) : null;
        return prepared != null ? prepared : original.call(stack, player, flag);
    }
}
