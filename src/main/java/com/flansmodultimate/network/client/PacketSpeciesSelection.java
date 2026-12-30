package com.flansmodultimate.network.client;

import com.flansmodultimate.client.gui.centre.SpeciesScreen;
import com.flansmodultimate.common.species.EnumArmorOffer;
import com.flansmodultimate.common.species.EnumChangeVerdict;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.PacketIO;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.LinkedHashMap;
import java.util.Map;

/** Opens the species selection screen, or answers what was picked on it, with what the player may pick now. */
@Getter
@NoArgsConstructor
public class PacketSpeciesSelection implements IClientPacket
{
    private boolean open;
    /** The block the player uses, or null for none. */
    @Nullable
    private BlockPos block;
    private EnumChangeVerdict verdict = EnumChangeVerdict.ALLOWED;
    /** Every armor that is the body of a species, by its short name. */
    private Map<String, EnumArmorOffer> armors = Map.of();
    /** Why the choice could not be carried out, or null when it was. */
    @Nullable
    private Component refusal;

    public PacketSpeciesSelection(boolean open, @Nullable BlockPos block, EnumChangeVerdict verdict, Map<String, EnumArmorOffer> armors, @Nullable Component refusal)
    {
        this.open = open;
        this.block = block;
        this.verdict = verdict;
        this.armors = armors;
        this.refusal = refusal;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeBoolean(open);
        data.writeBoolean(block != null);
        if (block != null)
            data.writeBlockPos(block);
        data.writeEnum(verdict);
        data.writeVarInt(armors.size());
        armors.forEach((armor, offer) ->
        {
            data.writeUtf(armor);
            data.writeEnum(offer);
        });
        data.writeBoolean(refusal != null);
        if (refusal != null)
            PacketIO.writeComponent(data, refusal);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        open = data.readBoolean();
        block = data.readBoolean() ? data.readBlockPos() : null;
        verdict = data.readEnum(EnumChangeVerdict.class);
        int count = data.readVarInt();
        Map<String, EnumArmorOffer> decoded = new LinkedHashMap<>();
        for (int i = 0; i < count; i++)
            decoded.put(data.readUtf(), data.readEnum(EnumArmorOffer.class));
        armors = decoded;
        refusal = data.readBoolean() ? PacketIO.readComponent(data) : null;
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        SpeciesScreen.accept(this);
    }
}
