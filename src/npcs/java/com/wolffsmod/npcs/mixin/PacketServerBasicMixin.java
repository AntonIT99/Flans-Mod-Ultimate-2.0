package com.wolffsmod.npcs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wolffsmod.npcs.presets.CloneEditor;
import noppes.npcs.CustomItems;
import noppes.npcs.packets.PacketServerBasic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.item.ItemStack;

/**
 * Lets a player editing a saved clone use the editor with the cloner in hand, which opened it: whatever the wand may do, the
 * cloner then may too. Permissions are still checked. CNPC-plus-Fix redirects the same check for its own clone editor; this
 * wraps around it.
 */
@SuppressWarnings("java:S1118") // Mixin class; its static injector is merged into the target, not instantiated.
@Mixin(value = PacketServerBasic.class, remap = false)
public abstract class PacketServerBasicMixin
{
    @WrapOperation(method = "lambda$handle$0", at = @At(value = "INVOKE", target = "Lnoppes/npcs/packets/PacketServerBasic;toolAllowed(Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean wolffsmodnpcsClonerAsWand(PacketServerBasic packet, ItemStack held, Operation<Boolean> allowed)
    {
        return allowed.call(packet, held) || held.getItem() == CustomItems.cloner && CloneEditor.holdsTool(packet.player) && allowed.call(packet, new ItemStack(CustomItems.wand));
    }
}
