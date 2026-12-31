package com.flansmodultimate.network.client.effects;

import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.network.SoundNameCodec;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Plays what an aircraft is heard doing, such as taking off, and fades out what it was heard doing before. */
@NoArgsConstructor
public class PacketManoeuvreSound implements IClientPacket
{
    /** Shared by everything an aircraft is heard doing, of which only one plays at a time. */
    public static final String CHANNEL = "manoeuvre";

    private int entityId;
    private String sound;
    private float range;

    public PacketManoeuvreSound(Entity entity, String sound, float range)
    {
        entityId = entity.getId();
        this.sound = sound;
        this.range = range;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(entityId);
        SoundNameCodec.write(data, sound);
        data.writeFloat(range);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        entityId = data.readVarInt();
        sound = SoundNameCodec.read(data);
        range = data.readFloat();
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        Entity entity = level.getEntity(entityId);
        if (entity != null)
            ClientHooks.SOUND.crossfadeEntitySound(entity, CHANNEL, sound, range);
    }
}
