package com.wolffsmod.npcs.network;

import com.wolffsmod.npcs.presets.CloneFolders;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * A client asks for the folder names and tags of the server's clones, or changes them.
 *
 * @param text
 *            the tab's new name, or a clone's comma-separated tags
 * @param target
 *            the tab a clone moves to
 */
public record CloneFolderRequestPacket(Action action, int tab, String name, String text, int target)
{
    private static final int MAX_TEXT_LENGTH = 256;

    public enum Action
    {
        GET, NAME_TAB, TAGS, MOVE
    }

    public static CloneFolderRequestPacket get()
    {
        return new CloneFolderRequestPacket(Action.GET, 0, "", "", 0);
    }

    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeEnum(action);
        buffer.writeVarInt(tab);
        buffer.writeUtf(name, MAX_TEXT_LENGTH);
        buffer.writeUtf(text, MAX_TEXT_LENGTH);
        buffer.writeVarInt(target);
    }

    public static CloneFolderRequestPacket read(FriendlyByteBuf buffer)
    {
        return new CloneFolderRequestPacket(buffer.readEnum(Action.class), buffer.readVarInt(), buffer.readUtf(MAX_TEXT_LENGTH), buffer.readUtf(MAX_TEXT_LENGTH), buffer.readVarInt());
    }

    public void handle(ServerPlayer player)
    {
        CloneFolders.request(player, this);
    }
}
