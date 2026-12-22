package com.wolffsmod.npcs.presets;

import com.wolffsmod.npcs.network.CloneCatalogPacket;
import com.wolffsmod.npcs.network.CloneFolderRequestPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.CustomItems;
import noppes.npcs.CustomNpcsPermissions;
import noppes.npcs.controllers.ServerCloneController;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The cloner's folders and tags: names for its tabs, tags on clones and moving clones between tabs. Works on a clone directory
 * through Custom NPCs' clone controller, the server's or a player's own.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CloneFolders
{
    /** Tabs the cloner shows. */
    public static final int TABS = 9;
    private static final String MESSAGE = "wolffsmodnpcs.clone_folders.";

    /** What became of a clone that was to move. */
    public enum Move
    {
        MOVED, MISSING, EXISTS, FAILED;

        public String key()
        {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** @return the catalog of the controller's directory, without the tags of clones that are gone */
    public static CloneCatalog catalog(ServerCloneController clones)
    {
        Path directory = clones.getDir().toPath();
        CloneCatalog catalog = CloneCatalog.load(directory);
        if (catalog.prune((tab, name) -> clones.getClones(tab).contains(name)))
            catalog.save(directory);
        return catalog;
    }

    /** Moves a clone to another tab, with its tags; a clone of that name already there is kept. */
    public static Move move(ServerCloneController clones, int tab, String name, int target)
    {
        if (tab == target)
            return Move.MOVED;
        CompoundTag data = clones.getCloneData(null, name, tab);
        if (data == null || !clones.getClones(tab).contains(name))
            return Move.MISSING;
        if (clones.getClones(target).contains(name))
            return Move.EXISTS;
        clones.saveClone(target, name, data);
        if (!clones.getClones(target).contains(name))
            return Move.FAILED;
        clones.removeClone(name, tab);
        Path directory = clones.getDir().toPath();
        CloneCatalog catalog = CloneCatalog.load(directory);
        catalog.move(tab, name, target);
        catalog.save(directory);
        return Move.MOVED;
    }

    /** A request about the server's clones, from a player with the cloner in hand. */
    public static void request(ServerPlayer player, CloneFolderRequestPacket packet)
    {
        ServerCloneController clones = ServerCloneController.Instance;
        if (clones == null)
            return;
        if (player.getMainHandItem().getItem() != CustomItems.cloner || !CustomNpcsPermissions.hasPermission(player, CustomNpcsPermissions.NPC_CLONE))
        {
            if (packet.action() != CloneFolderRequestPacket.Action.GET)
                player.displayClientMessage(Component.translatable(MESSAGE + "denied"), false);
            return;
        }
        if (packet.tab() >= 1 && packet.tab() <= TABS)
            apply(player, clones, packet);
        NpcNetwork.sendTo(player, new CloneCatalogPacket(catalog(clones).toTag()));
    }

    private static void apply(ServerPlayer player, ServerCloneController clones, CloneFolderRequestPacket packet)
    {
        switch (packet.action())
        {
            case GET ->
            {
                // Only answered.
            }
            case NAME_TAB -> change(clones, catalog -> catalog.setTabName(packet.tab(), packet.text()));
            case TAGS ->
            {
                if (clones.getClones(packet.tab()).contains(packet.name()))
                    change(clones, catalog -> catalog.setTags(packet.tab(), packet.name(), CloneCatalog.parseTags(packet.text())));
            }
            case MOVE ->
            {
                Move result = packet.target() >= 1 && packet.target() <= TABS ? move(clones, packet.tab(), packet.name(), packet.target()) : Move.MISSING;
                if (result != Move.MOVED)
                    player.displayClientMessage(Component.translatable(MESSAGE + result.key(), packet.name()), false);
            }
        }
    }

    private static void change(ServerCloneController clones, Consumer<CloneCatalog> change)
    {
        CloneCatalog catalog = catalog(clones);
        change.accept(catalog);
        catalog.save(clones.getDir().toPath());
    }
}
