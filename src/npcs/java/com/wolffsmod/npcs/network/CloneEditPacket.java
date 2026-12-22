package com.wolffsmod.npcs.network;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Tells a client that a clone it asked for is open, or closed again.
 *
 * @param entityId
 *            the id of the NPC the clone was loaded as, which is not in the world
 * @param type
 *            the NPC's entity type; empty once the clone is closed
 * @param data
 *            what clients get of an NPC; for a closed clone the player's client has to save, the clone, and {@code null} for any other
 */
public record CloneEditPacket(int entityId, String type, @Nullable CompoundTag data)
{
    private static final int MAX_TYPE_LENGTH = 256;

    public static CloneEditPacket opened(int entityId, String type, CompoundTag spawnData)
    {
        return new CloneEditPacket(entityId, type, spawnData);
    }

    public static CloneEditPacket closed(int entityId, @Nullable CompoundTag clone)
    {
        return new CloneEditPacket(entityId, "", clone);
    }

    public boolean isOpen()
    {
        return !type.isEmpty();
    }

    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(entityId);
        buffer.writeUtf(type, MAX_TYPE_LENGTH);
        buffer.writeNbt(data);
    }

    public static CloneEditPacket read(FriendlyByteBuf buffer)
    {
        return new CloneEditPacket(buffer.readVarInt(), buffer.readUtf(MAX_TYPE_LENGTH), buffer.readNbt());
    }
}
