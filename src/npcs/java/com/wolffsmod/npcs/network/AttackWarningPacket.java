package com.wolffsmod.npcs.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/**
 * Where an explosive round an NPC launched comes down.
 *
 * @param entityId
 *            the round, which the marking follows once it lies still and which ends the marking when it goes off
 * @param impact
 *            where the round lands, in world coordinates
 * @param radius
 *            blocks round that point the round harms
 * @param ticks
 *            ticks until it lands
 */
public record AttackWarningPacket(int entityId, Vec3 impact, float radius, int ticks)
{
    public void write(FriendlyByteBuf buffer)
    {
        buffer.writeVarInt(entityId);
        buffer.writeDouble(impact.x);
        buffer.writeDouble(impact.y);
        buffer.writeDouble(impact.z);
        buffer.writeFloat(radius);
        buffer.writeVarInt(ticks);
    }

    public static AttackWarningPacket read(FriendlyByteBuf buffer)
    {
        return new AttackWarningPacket(buffer.readVarInt(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readFloat(), buffer.readVarInt());
    }
}
