package com.wolffsmod.npcs.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/** The folder names and tags of the server's clones, for the cloner of a client. */
public record CloneCatalogPacket(CompoundTag catalog)
{
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeNbt(catalog);
    }

    public static CloneCatalogPacket read(FriendlyByteBuf buffer)
    {
        CompoundTag catalog = buffer.readNbt();
        return new CloneCatalogPacket(catalog == null ? new CompoundTag() : catalog);
    }
}
