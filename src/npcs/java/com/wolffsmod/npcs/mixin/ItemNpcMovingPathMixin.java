package com.wolffsmod.npcs.mixin;

import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.items.ItemNpcMovingPath;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Shows a point the pather adds to an NPC's path to players at once. Custom NPCs only tells them of a path saved from its
 * screen. CNPC-plus-Fix sends the same update; with both, it goes out twice and nothing else changes.
 */
@Mixin(value = ItemNpcMovingPath.class, remap = false)
public abstract class ItemNpcMovingPathMixin
{
    @Shadow
    private EntityNPCInterface getNpc(ItemStack stack, Level level)
    {
        throw new AssertionError();
    }

    /** Success means that the point was added, which happens on the server only. */
    @Inject(method = {"useOn", "m_6225_"}, at = @At("RETURN"))
    private void wolffsmodnpcsShowNewPoint(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback)
    {
        if (callback.getReturnValue() != InteractionResult.SUCCESS)
            return;
        EntityNPCInterface npc = getNpc(context.getItemInHand(), context.getLevel());
        if (npc != null)
            npc.updateClient();
    }
}
