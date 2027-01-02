package com.flansmodultimate.network.client.outside;

import com.flansmodultimate.client.outside.OutsideScene;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The world around the ship whose rooms the player is in, which is empty at first. Without a dimension it ends. */
public class PacketOutsideWorld implements IClientPacket
{
    @Nullable
    private ResourceLocation dimension;
    @Nullable
    private ResourceLocation dimensionType;

    public PacketOutsideWorld()
    {}

    public PacketOutsideWorld(ResourceLocation dimension, ResourceLocation dimensionType)
    {
        this.dimension = dimension;
        this.dimensionType = dimensionType;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        boolean begins = dimension != null && dimensionType != null;
        data.writeBoolean(begins);
        if (begins)
        {
            data.writeResourceLocation(dimension);
            data.writeResourceLocation(dimensionType);
        }
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        if (data.readBoolean())
        {
            dimension = data.readResourceLocation();
            dimensionType = data.readResourceLocation();
        }
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        if (dimension == null || dimensionType == null)
            OutsideScene.end();
        else
            OutsideScene.begin(dimension, dimensionType);
    }
}
