package com.flansmodultimate.network.client;

import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.common.species.SpeciesChoices;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Tells clients which species players are, not counting what their armor makes of them, which every client sees itself. */
@NoArgsConstructor
public class PacketSpeciesChoices implements IClientPacket
{
    private Map<UUID, SpeciesChoice> choices = Map.of();
    private boolean everyone;

    /**
     * @param everyone
     *            whether players who are not listed are human, instead of staying what they were
     */
    public PacketSpeciesChoices(Map<UUID, SpeciesChoice> choices, boolean everyone)
    {
        this.choices = choices;
        this.everyone = everyone;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeBoolean(everyone);
        data.writeVarInt(choices.size());
        choices.forEach((player, choice) ->
        {
            data.writeUUID(player);
            data.writeUtf(choice.species());
            data.writeUtf(choice.skin());
            data.writeUtf(choice.look().text());
        });
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        everyone = data.readBoolean();
        int count = data.readVarInt();
        Map<UUID, SpeciesChoice> decoded = new HashMap<>();
        for (int i = 0; i < count; i++)
            decoded.put(data.readUUID(), new SpeciesChoice(data.readUtf(), data.readUtf(), SpeciesLook.parse(data.readUtf())));
        choices = decoded;
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        SpeciesChoices.receive(choices, everyone);
    }
}
