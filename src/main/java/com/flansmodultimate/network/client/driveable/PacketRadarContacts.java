package com.flansmodultimate.network.client.driveable;

import com.flansmodultimate.client.render.hud.RadarClient;
import com.flansmodultimate.common.driveables.radar.RadarContact;
import com.flansmodultimate.common.driveables.radar.RadarRules;
import com.flansmodultimate.common.driveables.radar.RadarStatus;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** What the radar of the driveable a player sits in saw on its last sweep. Every send replaces the previous one. */
@NoArgsConstructor
@Getter
public class PacketRadarContacts implements IClientPacket
{
    private int driveableId;
    private RadarStatus status = RadarStatus.OFFLINE;
    /** Ticks until the next sweep. */
    private int interval;
    private float range;
    private List<RadarContact> contacts = List.of();

    public PacketRadarContacts(int driveableId, RadarStatus status, int interval, float range, List<RadarContact> contacts)
    {
        this.driveableId = driveableId;
        this.status = status;
        this.interval = interval;
        this.range = range;
        this.contacts = List.copyOf(contacts);
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(driveableId);
        data.writeVarInt(status.ordinal());
        data.writeVarInt(interval);
        data.writeFloat(range);
        data.writeVarInt(contacts.size());
        for (RadarContact contact : contacts)
        {
            data.writeVarInt(contact.kind().ordinal());
            data.writeBoolean(contact.friendly());
            data.writeDouble(contact.x());
            data.writeDouble(contact.y());
            data.writeDouble(contact.z());
        }
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        driveableId = data.readVarInt();
        status = constant(RadarStatus.values(), data.readVarInt());
        interval = data.readVarInt();
        range = data.readFloat();
        int count = data.readVarInt();
        if (count < 0 || count > RadarRules.MAX_CONTACTS)
            throw new IllegalStateException("Too many radar contacts: " + count);

        List<RadarContact> decoded = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            decoded.add(new RadarContact(constant(RadarContact.Kind.values(), data.readVarInt()), data.readBoolean(), data.readDouble(), data.readDouble(), data.readDouble()));
        contacts = List.copyOf(decoded);
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        RadarClient.accept(this, level.getGameTime());
    }

    private static <T> T constant(T[] values, int index)
    {
        if (index < 0 || index >= values.length)
            throw new IllegalStateException("Unknown radar value: " + index);
        return values[index];
    }
}
