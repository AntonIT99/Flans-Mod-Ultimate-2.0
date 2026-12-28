package com.flansmodultimate.network.server;

import com.flansmodultimate.common.recipe.CraftingChoices;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The result a player wants from a crafting grid that fits several recipes. */
@NoArgsConstructor
@AllArgsConstructor
public class PacketCraftingChoice implements IServerPacket
{
    private int containerId;
    private ResourceLocation recipe;

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(containerId);
        data.writeResourceLocation(recipe);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        containerId = data.readVarInt();
        recipe = data.readResourceLocation();
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        CraftingChoices.chooseResult(player, containerId, recipe);
    }
}
