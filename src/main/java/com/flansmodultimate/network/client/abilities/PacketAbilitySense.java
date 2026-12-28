package com.flansmodultimate.network.client.abilities;

import com.flansmodultimate.client.abilities.AbilityEffects;
import com.flansmodultimate.common.abilities.AbilitySense.Kind;
import com.flansmodultimate.common.abilities.AbilitySense.Sign;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What a player senses at the moment, for that player only. Repeated while it goes on. */
@NoArgsConstructor
public class PacketAbilitySense implements IClientPacket
{
    private static final int MAX_SIGNS = 512;

    private String ability;
    private int level;
    /** Ticks the sense still lasts, 0 when it is over */
    private int left;
    private List<Sign> signs = List.of();

    public PacketAbilitySense(AbilityType type, int level, int left, List<Sign> signs)
    {
        ability = type.getShortName();
        this.level = level;
        this.left = Math.max(1, left);
        this.signs = signs.size() > MAX_SIGNS ? signs.subList(0, MAX_SIGNS) : signs;
    }

    public static PacketAbilitySense over(AbilityType type, int level)
    {
        PacketAbilitySense packet = new PacketAbilitySense(type, level, 1, List.of());
        packet.left = 0;
        return packet;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeUtf(ability);
        data.writeByte(level);
        data.writeVarInt(left);
        data.writeVarInt(signs.size());
        for (Sign sign : signs)
        {
            data.writeEnum(sign.kind());
            data.writeVarInt(sign.entity());
            // The client knows where the entities are, except those it is told only the place of.
            if (sign.entity() != 0)
                continue;
            data.writeDouble(sign.place().x);
            data.writeDouble(sign.place().y);
            data.writeDouble(sign.place().z);
        }
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        ability = data.readUtf();
        level = data.readByte();
        left = data.readVarInt();
        int count = Math.min(MAX_SIGNS, data.readVarInt());
        signs = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
        {
            Kind kind = data.readEnum(Kind.class);
            int entity = data.readVarInt();
            signs.add(new Sign(kind, entity, entity == 0 ? new Vec3(data.readDouble(), data.readDouble(), data.readDouble()) : Vec3.ZERO));
        }
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        AbilityType type = AbilityType.get(ability);
        if (type != null)
            AbilityEffects.sensed(player, type, this.level, left, signs);
    }
}
