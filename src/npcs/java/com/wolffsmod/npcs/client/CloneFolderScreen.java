package com.wolffsmod.npcs.client;

/** Added to Custom NPCs' cloner screen: shows the folder names and tags again once they change. */
public interface CloneFolderScreen
{
    /**
     * @param relist
     *            whether the clones of the tab have to be listed again, as after one moved
     */
    void wolffsmodnpcsFoldersChanged(boolean relist);
}
