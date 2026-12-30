package com.flansmodultimate.network.server;

import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.species.SpeciesSelection;
import com.flansmodultimate.network.IServerPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Asks the server for the species selection screen, or tells it what the player picked there. */
@Getter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class PacketSpeciesRequest implements IServerPacket
{
    private static final int MAX_NAME = 256;

    /** The species picked, or empty to open the screen. */
    private String species = StringUtils.EMPTY;
    /** The skin of the species, or the armor when it is a worn armor. */
    private String detail = StringUtils.EMPTY;
    /** What else they chose about their look, as text. */
    private String look = StringUtils.EMPTY;
    /** The block the player uses, or null for none. */
    @Nullable
    private BlockPos block;

    public static PacketSpeciesRequest open()
    {
        return new PacketSpeciesRequest(StringUtils.EMPTY, StringUtils.EMPTY, StringUtils.EMPTY, null);
    }

    public static PacketSpeciesRequest choose(SpeciesChoice choice, @Nullable BlockPos block)
    {
        return new PacketSpeciesRequest(choice.species(), choice.skin(), choice.look().text(), block);
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeUtf(species, MAX_NAME);
        data.writeUtf(detail, MAX_NAME);
        data.writeUtf(look, SpeciesLook.MAX_TEXT);
        data.writeBoolean(block != null);
        if (block != null)
            data.writeBlockPos(block);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        species = data.readUtf(MAX_NAME);
        detail = data.readUtf(MAX_NAME);
        look = data.readUtf(SpeciesLook.MAX_TEXT);
        block = data.readBoolean() ? data.readBlockPos() : null;
    }

    @Override
    public void handleServerSide(@NotNull ServerPlayer player, @NotNull ServerLevel level)
    {
        if (species.isEmpty())
            SpeciesSelection.open(player, null);
        else
            SpeciesSelection.choose(player, new SpeciesChoice(species, detail, SpeciesLook.parse(look)), block);
    }
}
