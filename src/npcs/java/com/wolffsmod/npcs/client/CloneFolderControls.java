package com.wolffsmod.npcs.client;

import com.wolffsmod.npcs.network.CloneCatalogPacket;
import com.wolffsmod.npcs.network.CloneFolderRequestPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.presets.CloneCatalog;
import com.wolffsmod.npcs.presets.CloneFolders;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.client.controllers.ClientCloneController;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Set;

/**
 * The client's side of the cloner's folders and tags. A player's own clones are named, tagged and moved here, in their own
 * clone directory; the server's are changed by asking the server, which answers with their catalog.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CloneFolderControls
{
    private static final String MESSAGE = "wolffsmodnpcs.clone_folders.";
    private static CloneCatalog server = new CloneCatalog();
    private static CloneCatalog own = new CloneCatalog();

    /** Reads the player's own catalog again and asks the server for its own. */
    public static void refresh(boolean serverTab)
    {
        own = CloneFolders.catalog(ClientCloneController.Instance);
        if (serverTab)
            NpcNetwork.sendToServer(CloneFolderRequestPacket.get());
    }

    public static void receive(CloneCatalogPacket packet)
    {
        server = CloneCatalog.fromTag(packet.catalog());
        if (Minecraft.getInstance().screen instanceof CloneFolderScreen screen)
            screen.wolffsmodnpcsFoldersChanged(false);
    }

    public static CloneCatalog catalog(boolean serverTab)
    {
        return serverTab ? server : own;
    }

    /** @return the clones of the list that fit the filter by their names and tags */
    public static List<String> filter(List<String> clones, boolean serverTab, int tab, String filter)
    {
        if (filter.isBlank())
            return clones;
        CloneCatalog catalog = catalog(serverTab);
        return clones.stream().filter(clone -> CloneCatalog.matches(clone, tab < 1 ? Set.of() : catalog.tags(tab, clone), filter)).toList();
    }

    public static void nameTab(boolean serverTab, int tab, String name)
    {
        if (serverTab)
            NpcNetwork.sendToServer(new CloneFolderRequestPacket(CloneFolderRequestPacket.Action.NAME_TAB, tab, "", name, 0));
        else
            saveOwn(() -> own.setTabName(tab, name));
    }

    public static void setTags(boolean serverTab, int tab, String clone, String tags)
    {
        if (serverTab)
            NpcNetwork.sendToServer(new CloneFolderRequestPacket(CloneFolderRequestPacket.Action.TAGS, tab, clone, tags, 0));
        else
            saveOwn(() -> own.setTags(tab, clone, CloneCatalog.parseTags(tags)));
    }

    public static void move(boolean serverTab, int tab, String clone, int target)
    {
        if (serverTab)
        {
            NpcNetwork.sendToServer(new CloneFolderRequestPacket(CloneFolderRequestPacket.Action.MOVE, tab, clone, "", target));
            return;
        }
        CloneFolders.Move result = CloneFolders.move(ClientCloneController.Instance, tab, clone, target);
        if (result != CloneFolders.Move.MOVED && Minecraft.getInstance().player != null)
            Minecraft.getInstance().player.displayClientMessage(Component.translatable(MESSAGE + result.key(), clone), false);
        own = CloneFolders.catalog(ClientCloneController.Instance);
        if (Minecraft.getInstance().screen instanceof CloneFolderScreen screen)
            screen.wolffsmodnpcsFoldersChanged(true);
    }

    /** @return the tab's name, or Custom NPCs' own label for it */
    public static String tabLabel(boolean serverTab, int tab)
    {
        String name = catalog(serverTab).tabName(tab);
        return name.isEmpty() ? "Tab " + tab : name;
    }

    private static void saveOwn(Runnable change)
    {
        change.run();
        own.save(ClientCloneController.Instance.getDir().toPath());
        if (Minecraft.getInstance().screen instanceof CloneFolderScreen screen)
            screen.wolffsmodnpcsFoldersChanged(false);
    }
}
