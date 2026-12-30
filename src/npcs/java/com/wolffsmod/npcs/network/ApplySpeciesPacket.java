package com.wolffsmod.npcs.network;

import com.wolffsmod.npcs.soldier.NpcSpecies;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * A species picked in the model picker: a client asks the server to give the NPC it is editing its body, health and speed. The
 * species travels with the request because one that is an armour changes the NPC's inventory, not the model the picker saves.
 *
 * @param entityId
 *            the NPC being edited, so a request that arrives for another NPC is refused
 * @param species
 *            the species, as {@link com.flansmodultimate.api.species.FlansSpecies} writes it, or {@link NpcSpecies#NONE}
 */
public record ApplySpeciesPacket(int entityId, String species)
{
    /** Longest species accepted; two content-pack short names and a look with everything chosen are shorter. */
    private static final int MAX_NAME_LENGTH = 4096;

    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(entityId);
        buffer.writeUtf(species, MAX_NAME_LENGTH);
    }

    public static ApplySpeciesPacket read(FriendlyByteBuf buffer)
    {
        return new ApplySpeciesPacket(buffer.readVarInt(), buffer.readUtf(MAX_NAME_LENGTH));
    }

    /** Checks that the player may edit the NPC, then makes it the species. */
    public void handle(ServerPlayer player)
    {
        NpcSpecies.request(player, entityId, species);
    }
}
