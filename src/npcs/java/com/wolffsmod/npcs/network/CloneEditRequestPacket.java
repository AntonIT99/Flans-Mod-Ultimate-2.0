package com.wolffsmod.npcs.network;

import com.wolffsmod.npcs.presets.CloneEditor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * A client asks to edit a saved clone, or says that it has left the editor.
 *
 * @param done
 *            whether the player has left the editor
 * @param entityId
 *            the clone that was edited, for a player who is done
 * @param own
 *            one of the player's own clones; {@code null} for one in the server's files
 */
public record CloneEditRequestPacket(boolean done, int entityId, int tab, String name, @Nullable CompoundTag own)
{
    private static final int MAX_NAME_LENGTH = 256;

    public static CloneEditRequestPacket open(int tab, String name, @Nullable CompoundTag own)
    {
        return new CloneEditRequestPacket(false, 0, tab, name, own);
    }

    public static CloneEditRequestPacket done(int entityId)
    {
        return new CloneEditRequestPacket(true, entityId, 0, "", null);
    }

    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeBoolean(done);
        if (done)
        {
            buffer.writeVarInt(entityId);
            return;
        }
        buffer.writeVarInt(tab);
        buffer.writeUtf(name, MAX_NAME_LENGTH);
        buffer.writeNbt(own);
    }

    public static CloneEditRequestPacket read(FriendlyByteBuf buffer)
    {
        if (buffer.readBoolean())
            return done(buffer.readVarInt());
        return open(buffer.readVarInt(), buffer.readUtf(MAX_NAME_LENGTH), buffer.readNbt());
    }

    public void handle(ServerPlayer player)
    {
        CloneEditor.request(player, this);
    }
}
