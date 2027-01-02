package com.flansmodultimate.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** Lets packets about the world outside a ship act on that world instead of the one the player is in. */
@Mixin(ClientPacketListener.class)
public interface ClientPacketListenerAccessor
{
    @Accessor("level")
    void flansmodultimateSetLevel(ClientLevel level);
}
