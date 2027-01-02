package com.flansmodultimate.network.client.driveable;

import com.flansmodultimate.common.driveables.DriveablePart;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.*;

/** Compact authoritative snapshot of the driveable parts that changed this tick. */
public final class PacketDriveableDamage implements IClientPacket
{
    /** The world outside a ship has its own. */
    private static final Map<Level, Map<Integer, PendingDamage>> PENDING = new WeakHashMap<>();

    private record PendingDamage(PacketDriveableDamage packet, long expiresAt)
    {}

    private int driveableId;
    private int[] partOrdinals = new int[0];
    private float[] health = new float[0];
    private int[] fireTicks = new int[0];
    private byte[] flags = new byte[0];

    public PacketDriveableDamage()
    {}

    public PacketDriveableDamage(int driveableId, @NotNull List<DriveablePart> parts)
    {
        this.driveableId = driveableId;
        int count = Math.min(parts.size(), EnumDriveablePart.values().length);
        partOrdinals = new int[count];
        health = new float[count];
        fireTicks = new int[count];
        flags = new byte[count];
        for (int index = 0; index < count; index++)
        {
            DriveablePart part = parts.get(index);
            partOrdinals[index] = part.getType().ordinal();
            health[index] = part.getHealth();
            fireTicks[index] = part.getFireTime();
            flags[index] = (byte) ((part.isOnFire() ? 1 : 0) | (part.isDead() ? 2 : 0));
        }
    }

    @Override
    public void encodeInto(PacketBuffer buffer)
    {
        buffer.writeVarInt(driveableId);
        buffer.writeVarInt(partOrdinals.length);
        for (int index = 0; index < partOrdinals.length; index++)
        {
            buffer.writeVarInt(partOrdinals[index]);
            buffer.writeFloat(health[index]);
            buffer.writeVarInt(fireTicks[index]);
            buffer.writeByte(flags[index]);
        }
    }

    @Override
    public void decodeInto(PacketBuffer buffer)
    {
        driveableId = buffer.readVarInt();
        int count = buffer.readVarInt();
        if (count < 0 || count > EnumDriveablePart.values().length)
            throw new IllegalArgumentException("Invalid driveable part count " + count);
        partOrdinals = new int[count];
        health = new float[count];
        fireTicks = new int[count];
        flags = new byte[count];
        for (int index = 0; index < count; index++)
        {
            partOrdinals[index] = buffer.readVarInt();
            health[index] = buffer.readFloat();
            fireTicks[index] = buffer.readVarInt();
            flags[index] = buffer.readByte();
        }
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        Map<Integer, PendingDamage> pending = PENDING.computeIfAbsent(level, ignored -> new HashMap<>());
        Entity entity = level.getEntity(driveableId);
        if (entity instanceof Driveable driveable)
        {
            pending.remove(driveableId);
            driveable.applyPartNetworkState(partOrdinals, health, fireTicks, flags);
        }
        else if (entity == null)
            // A tracking snapshot may reach the client before its entity spawn is installed.
            pending.put(driveableId, new PendingDamage(this, level.getGameTime() + 100));
    }

    /** Applies early tracking snapshots once their driveables exist on the client. */
    public static void applyPending(@Nullable Level level)
    {
        Map<Integer, PendingDamage> pending = level == null ? null : PENDING.get(level);
        if (pending == null)
            return;
        for (Iterator<Map.Entry<Integer, PendingDamage>> it = pending.entrySet().iterator(); it.hasNext();)
        {
            Map.Entry<Integer, PendingDamage> entry = it.next();
            Entity entity = level.getEntity(entry.getKey());
            if (entity instanceof Driveable driveable)
            {
                PacketDriveableDamage packet = entry.getValue().packet();
                driveable.applyPartNetworkState(packet.partOrdinals, packet.health, packet.fireTicks, packet.flags);
                it.remove();
            }
            else if (entity != null || level.getGameTime() >= entry.getValue().expiresAt())
                it.remove();
        }
    }
}
