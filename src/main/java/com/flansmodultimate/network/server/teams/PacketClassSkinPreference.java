package com.flansmodultimate.network.server.teams;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Announces whether the player wants to wear the skin of their class, on login and whenever it changes. The
 * server leaves players who do not out of the class skins it tells everyone about.
 */
@NoArgsConstructor
public class PacketClassSkinPreference implements IServerPacket
{
    private boolean classSkinWanted;

    public PacketClassSkinPreference(boolean classSkinWanted)
    {
        this.classSkinWanted = classSkinWanted;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeBoolean(classSkinWanted);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        classSkinWanted = data.readBoolean();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        PlayerData.getInstance(player).setClassSkinWanted(classSkinWanted);
        TeamsManager.getInstance().syncPlayerClassSkins(false);
    }
}
