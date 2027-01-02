package com.flansmodultimate.client.outside;

import net.minecraft.client.multiplayer.ClientLevel;

/** Internal bridge into parts of the client that keep the world they work on to themselves. Render thread. */
public interface LevelSwitch
{
    /** Changes nothing else, while the game would start afresh with another world. */
    void flansmodultimateSwitchLevel(ClientLevel level);
}
