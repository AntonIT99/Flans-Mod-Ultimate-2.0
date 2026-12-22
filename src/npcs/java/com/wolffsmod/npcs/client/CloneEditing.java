package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.network.CloneEditPacket;
import com.wolffsmod.npcs.network.CloneEditRequestPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.presets.CloneEditor;
import io.netty.buffer.Unpooled;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.client.controllers.ClientCloneController;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.shared.client.gui.components.GuiMenuTopButton;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;

import java.util.Arrays;

/**
 * The client's side of {@link CloneEditor}: keeps the client's copy of the clone being edited, which is not in the world
 * either, and tells the server when the player has left the editor.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CloneEditing
{
    /** Client ticks without a screen after which the editor counts as left; its pages close one before the next opens. */
    private static final int LEFT_TICKS = 10;
    /** Most bytes a clone of the player's own may take to reach the server; the game disconnects a client that sends 32767. */
    private static final int MAX_BYTES = 32000;
    /** Id of Custom NPCs' Delete button. */
    private static final int DELETE = 66;

    @Nullable
    private static EntityNPCInterface clone;
    private static int tab;
    private static String name = "";
    /** The clone last asked for; the one still open keeps its own name until it is saved. */
    private static int requestedTab;
    private static String requestedName = "";
    private static int withoutScreen;

    /**
     * Asks the server to open the editor on a clone.
     *
     * @param own
     *            one of the player's own clones; {@code null} for one in the server's files
     */
    public static void request(int cloneTab, String cloneName, @Nullable CompoundTag own)
    {
        CloneEditRequestPacket packet = CloneEditRequestPacket.open(cloneTab, cloneName, own);
        if (own != null && size(packet) > MAX_BYTES)
        {
            tell("too_large", cloneName);
            return;
        }
        requestedTab = cloneTab;
        requestedName = cloneName;
        NpcNetwork.sendToServer(packet);
    }

    private static int size(CloneEditRequestPacket packet)
    {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try
        {
            packet.write(buffer);
            return buffer.readableBytes();
        }
        finally
        {
            buffer.release();
        }
    }

    public static void receive(CloneEditPacket packet)
    {
        if (packet.isOpen())
            open(packet);
        else if (clone != null && clone.getId() == packet.entityId())
            close(packet.data());
    }

    private static void open(CloneEditPacket packet)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || packet.data() == null
            || !(EntityType.byString(packet.type()).map(type -> type.create(minecraft.level)).orElse(null) instanceof EntityNPCInterface npc))
        {
            NpcNetwork.sendToServer(CloneEditRequestPacket.done(packet.entityId()));
            return;
        }
        npc.setId(packet.entityId());
        npc.moveTo(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ(), 0F, 0F);
        npc.readSpawnData(packet.data());
        clone = npc;
        tab = requestedTab;
        name = requestedName;
        withoutScreen = 0;
    }

    private static void close(@Nullable CompoundTag changed)
    {
        clone = null;
        if (changed != null)
            tell(CloneEditor.store(ClientCloneController.Instance, tab, name, changed) ? "saved" : "failed", name);
    }

    /** At the end of every client tick. */
    public static void tick()
    {
        if (clone == null)
            return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null && minecraft.player != null && minecraft.player.isAlive())
        {
            withoutScreen = 0;
            return;
        }
        // Asked once; the server's answer drops the clone.
        if (++withoutScreen == LEFT_TICKS)
            NpcNetwork.sendToServer(CloneEditRequestPacket.done(clone.getId()));
    }

    public static void clear()
    {
        clone = null;
        withoutScreen = 0;
    }

    /** @return the clone being edited if it has this entity id, which the client's level does not know */
    @Nullable
    public static EntityNPCInterface find(int entityId)
    {
        return clone != null && clone.getId() == entityId ? clone : null;
    }

    /** @return the buttons of the editor's menu for this NPC; a clone has no Delete, which removes an NPC from the world */
    public static GuiMenuTopButton[] menu(EntityNPCInterface npc, GuiMenuTopButton[] buttons)
    {
        return npc == clone ? Arrays.stream(buttons).filter(button -> button.id != DELETE).toArray(GuiMenuTopButton[]::new) : buttons;
    }

    private static void tell(String message, String cloneName)
    {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null)
            minecraft.player.displayClientMessage(Component.translatable("wolffsmodnpcs.clone_edit." + message, cloneName), false);
    }
}
