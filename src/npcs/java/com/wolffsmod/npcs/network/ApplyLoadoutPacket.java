package com.wolffsmod.npcs.network;

import com.wolffsmod.npcs.soldier.FlanSoldierLoadout;
import com.wolffsmod.npcs.soldier.FlanSoldierSelection;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * The model picker's class loadout and horse toggles: a client asks the server to equip the NPC it is editing with the
 * loadout of a Flan's player class, to mount it as that class is, or both. The names travel with the request because the picker only saves the model, and with
 * it the selection, when it is closed.
 *
 * @param entityId
 *            the NPC being edited, so a request that arrives for another NPC is refused
 * @param team
 *            short name of the team
 * @param playerClass
 *            the class and its uniform, as {@link FlanSoldierSelection#classKey()} names them
 * @param loadout
 *            whether the NPC gets the armour and items of the class
 * @param horse
 *            whether the NPC rides the horse of the class, if that has one; otherwise it goes on foot
 */
public record ApplyLoadoutPacket(int entityId, String team, String playerClass, boolean loadout, boolean horse)
{
    /** Longest name accepted, which for a class can have a species with its whole look behind it. */
    private static final int MAX_NAME_LENGTH = 4096;

    public static ApplyLoadoutPacket of(int entityId, FlanSoldierSelection selection, boolean loadout, boolean horse)
    {
        return new ApplyLoadoutPacket(entityId, selection.teamKey(), selection.classKey(), loadout, horse);
    }

    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(entityId);
        buffer.writeUtf(team, MAX_NAME_LENGTH);
        buffer.writeUtf(playerClass, MAX_NAME_LENGTH);
        buffer.writeBoolean(loadout);
        buffer.writeBoolean(horse);
    }

    public static ApplyLoadoutPacket read(FriendlyByteBuf buffer)
    {
        return new ApplyLoadoutPacket(buffer.readVarInt(), buffer.readUtf(MAX_NAME_LENGTH), buffer.readUtf(MAX_NAME_LENGTH), buffer.readBoolean(), buffer.readBoolean());
    }

    /** Checks that the player may edit the NPC, then equips it. */
    public void handle(ServerPlayer player)
    {
        FlanSoldierLoadout.request(player, entityId, team, playerClass, loadout, horse);
    }
}
