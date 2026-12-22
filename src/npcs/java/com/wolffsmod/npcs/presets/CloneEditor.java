package com.wolffsmod.npcs.presets;

import com.wolffsmod.npcs.NpcsMod;
import com.wolffsmod.npcs.crew.CrewSource;
import com.wolffsmod.npcs.network.CloneEditPacket;
import com.wolffsmod.npcs.network.CloneEditRequestPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.CustomItems;
import noppes.npcs.CustomNpcsPermissions;
import noppes.npcs.NoppesUtilServer;
import noppes.npcs.constants.EnumGuiType;
import noppes.npcs.controllers.ServerCloneController;
import noppes.npcs.controllers.VisibilityController;
import noppes.npcs.controllers.data.MarkData;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.packets.Packets;
import noppes.npcs.packets.client.PacketNpcUpdate;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Edits saved clones in the NPC editor without spawning them. The clone is loaded as an NPC that never enters the world, and
 * Custom NPCs opens its editor on it as on any other. When the player leaves the editor, the clone is saved if it changed.
 * Server side.
 *
 * <p>
 * CNPC-plus-Fix has an editor of its own that works on a copy of the clone. The two have separate buttons and keep to the
 * NPCs they opened themselves.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CloneEditor
{
    private static final String MESSAGE = "wolffsmodnpcs.clone_edit.";
    private static final String PASSENGERS = "Passengers";

    /**
     * @param local
     *            whether the clone is one of the player's own files, which only their client can save
     * @param passengers
     *            what the clone carries, which the editor does not show
     * @param before
     *            the clone as it would have been saved when the editor opened
     */
    private record Session(EntityNPCInterface npc, int tab, String name, boolean local, @Nullable Tag passengers, CompoundTag before)
    {
        /** @return the clone as edited, in full health as an edited NPC is; empty when nothing was changed */
        private Optional<CompoundTag> changed()
        {
            if (snapshot(npc, passengers).filter(after -> !after.equals(before)).isEmpty())
                return Optional.empty();
            npc.setHealth(npc.getMaxHealth());
            return snapshot(npc, passengers);
        }
    }

    private static final Map<UUID, Session> sessions = new HashMap<>();

    public static void request(ServerPlayer player, CloneEditRequestPacket packet)
    {
        if (packet.done())
        {
            Session session = sessions.get(player.getUUID());
            if (session != null && session.npc().getId() == packet.entityId())
                NoppesUtilServer.setEditingNpc(player, null);
            return;
        }
        // Saves a clone the player still has open, which may be this one.
        NoppesUtilServer.setEditingNpc(player, null);
        if (selected(player) != CustomItems.cloner || !CustomNpcsPermissions.hasPermission(player, CustomNpcsPermissions.NPC_GUI)
            || !CustomNpcsPermissions.hasPermission(player, CustomNpcsPermissions.NPC_CLONE))
        {
            tell(player, "denied");
            return;
        }
        String name = packet.name();
        boolean local = packet.own() != null;
        if (!local && sessions.values().stream().anyMatch(session -> !session.local() && session.tab() == packet.tab() && session.name().equals(name)))
        {
            tell(player, "busy", name);
            return;
        }
        CompoundTag clone = local ? packet.own() : stored(player, packet.tab(), name);
        if (clone == null)
            tell(player, "missing", name);
        else
            open(player, packet.tab(), name, local, clone);
    }

    /** @return the clone in the server's files. Only listed names are looked up, so a request cannot point outside the folder. */
    @Nullable
    private static CompoundTag stored(ServerPlayer player, int tab, String name)
    {
        ServerCloneController clones = ServerCloneController.Instance;
        if (tab < 1 || tab > CrewSource.MAX_CLONE_TAB || !clones.getClones(tab).contains(name))
            return null;
        return clones.getCloneData(player.createCommandSourceStack(), name, tab);
    }

    private static void open(ServerPlayer player, int tab, String name, boolean local, CompoundTag source)
    {
        CompoundTag clone = source.copy();
        ServerCloneController.Instance.cleanTags(clone);
        if (!(EntityType.create(clone, player.serverLevel()).orElse(null) instanceof EntityNPCInterface npc))
        {
            tell(player, "not_npc", name);
            return;
        }
        npc.moveTo(player.getX(), player.getY(), player.getZ(), 0F, 0F);
        npc.ais.setStartPos(player.blockPosition());
        // Loading its display listed it among the NPCs shown and hidden by availability, which would send it to clients.
        VisibilityController.instance.remove(npc);
        // Custom NPCs adds the list of marks to an NPC that has none once it is asked for, which is no change of the player's.
        MarkData.get(npc).save();
        Tag passengers = clone.get(PASSENGERS);
        Optional<CompoundTag> before = snapshot(npc, passengers);
        if (before.isEmpty())
        {
            tell(player, "not_npc", name);
            return;
        }
        sessions.put(player.getUUID(), new Session(npc, tab, name, local, passengers, before.get()));
        // The client makes its copy first, so the editor finds it.
        NpcNetwork.sendTo(player, CloneEditPacket.opened(npc.getId(), BuiltInRegistries.ENTITY_TYPE.getKey(npc.getType()).toString(), npc.writeSpawnData()));
        NoppesUtilServer.sendOpenGui(player, EnumGuiType.MainMenuDisplay, npc);
        tell(player, "opened", name);
    }

    private static Optional<CompoundTag> snapshot(EntityNPCInterface npc, @Nullable Tag passengers)
    {
        CompoundTag tag = new CompoundTag();
        if (!npc.saveAsPassenger(tag))
            return Optional.empty();
        ServerCloneController.Instance.cleanTags(tag);
        if (passengers != null)
            tag.put(PASSENGERS, passengers.copy());
        return Optional.of(tag);
    }

    /** Called before Custom NPCs records another NPC, or none, as the one the player edits. */
    public static void editingChanged(ServerPlayer player, @Nullable EntityNPCInterface npc)
    {
        Session session = sessions.get(player.getUUID());
        if (session != null && session.npc() != npc)
            finish(player);
    }

    /** Closes the clone the player has open, if any, and saves it if it changed. */
    public static void finish(ServerPlayer player)
    {
        Session session = sessions.remove(player.getUUID());
        if (session == null)
            return;
        Optional<CompoundTag> changed = session.changed();
        NpcNetwork.sendTo(player, CloneEditPacket.closed(session.npc().getId(), session.local() ? changed.orElse(null) : null));
        if (!session.local())
            changed.ifPresent(clone -> tell(player, store(ServerCloneController.Instance, session.tab(), session.name(), clone) ? "saved" : "failed", session.name()));
    }

    /** @return whether the clone was written; Custom NPCs itself only logs a failure */
    public static boolean store(ServerCloneController clones, int tab, String name, CompoundTag clone)
    {
        long loaded = clones.lastLoaded;
        // Set to the current time once the file is in place.
        clones.lastLoaded = 0L;
        clones.saveClone(tab, name, clone);
        if (clones.lastLoaded != 0L)
            return true;
        clones.lastLoaded = loaded;
        NpcsMod.log.error("Cannot save clone {} of tab {}", name, tab);
        return false;
    }

    /** Sends clients what NPCs in the world send when they tick. */
    public static void serverTick(MinecraftServer server)
    {
        sessions.forEach((id, session) ->
        {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null || !session.npc().updateClient)
                return;
            session.npc().updateClient = false;
            Packets.send(player, new PacketNpcUpdate(session.npc().getId(), session.npc().writeSpawnData()));
        });
    }

    public static void serverStopping(MinecraftServer server)
    {
        List.copyOf(server.getPlayerList().getPlayers()).forEach(CloneEditor::finish);
        sessions.clear();
    }

    /** @return whether the NPC is a clone open in an editor rather than an NPC in the world */
    public static boolean isClone(EntityNPCInterface npc)
    {
        return !npc.level().isClientSide && !sessions.isEmpty() && sessions.values().stream().anyMatch(session -> session.npc() == npc);
    }

    /** @return the open clone with this entity id, which its level does not know */
    public static Optional<EntityNPCInterface> find(int entityId)
    {
        return sessions.values().stream().map(Session::npc).filter(npc -> npc.getId() == entityId).findFirst();
    }

    /** @return whether the player holds what editing their current NPC takes: the wand, or the cloner while that NPC is a clone they opened */
    public static boolean holdsTool(ServerPlayer player)
    {
        Item held = selected(player);
        return held == CustomItems.wand || held == CustomItems.cloner && editsClone(player);
    }

    private static boolean editsClone(ServerPlayer player)
    {
        Session session = sessions.get(player.getUUID());
        return session != null && session.npc() == NoppesUtilServer.getEditingNpc(player);
    }

    private static Item selected(ServerPlayer player)
    {
        return player.getInventory().getSelected().getItem();
    }

    private static void tell(ServerPlayer player, String message, Object... arguments)
    {
        player.displayClientMessage(Component.translatable(MESSAGE + message, arguments), false);
    }
}
