package com.flansmodultimate.mixin;

import com.flansmodultimate.common.outside.OutsideViews;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Passes sounds and effects that are sent to the players around a place on to people in the rooms of ships there. */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin
{
    @Inject(method = "broadcast", at = @At("HEAD"))
    // The signature of the target.
    @SuppressWarnings("java:S107")
    private void flansmodultimatePassOnToShips(@Nullable Player except, double x, double y, double z, double radius, ResourceKey<Level> dimension, Packet<?> packet, CallbackInfo callback)
    {
        OutsideViews.send(dimension, new Vec3(x, y, z), 0D, radius, packet);
    }
}
