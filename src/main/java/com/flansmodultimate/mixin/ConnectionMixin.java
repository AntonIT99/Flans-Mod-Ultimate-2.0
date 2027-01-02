package com.flansmodultimate.mixin;

import com.flansmodultimate.common.outside.OutsideWatcher;
import com.flansmodultimate.platform.network.ContentPackDiagnostics;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;

/**
 * Hooks into the connection:
 * <ul>
 * <li>Replaces verbose registry disconnect reasons with bounded, per-connection content-pack diagnostics.</li>
 * <li>Marks what is sent about an entity outside a ship to somebody in its rooms.</li>
 * </ul>
 */
@SuppressWarnings("DataFlowIssue") // Mixin instances are Connections at runtime.
@Mixin(Connection.class)
public abstract class ConnectionMixin
{
    @ModifyVariable(method = "disconnect(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), argsOnly = true)
    private Component flansmodultimateRegistryDisconnectReason(Component reason)
    {
        return ContentPackDiagnostics.disconnectReason((Connection) (Object) this, reason);
    }

    /** Everything passes here, whichever way a loader or mod sends it. */
    @Inject(method = "sendPacket", at = @At("HEAD"), cancellable = true)
    private void flansmodultimateSendThroughWindow(CallbackInfo callback, @Local(argsOnly = true) Packet<?> packet)
    {
        if (OutsideWatcher.takes((Connection) (Object) this, packet))
            callback.cancel();
    }
}
