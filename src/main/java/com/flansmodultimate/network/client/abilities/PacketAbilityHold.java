package com.flansmodultimate.network.client.abilities;

import com.flansmodultimate.client.abilities.AbilityEffects;
import com.flansmodultimate.common.abilities.AbilityLink;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;

/** An ability someone holds: that it began, whom it reaches now, or that it ended. Repeated while it goes on. */
@NoArgsConstructor
public class PacketAbilityHold implements IClientPacket
{
    public enum Stage
    {
        RUNNING,
        /** It runs and gathers a storm meanwhile. */
        CHARGING,
        STOPPED
    }

    private static final int MAX_NUMBERS = 768;

    private int entityId;
    private String ability;
    private int level;
    private Stage stage;
    private int seed;
    private int[] links;

    public PacketAbilityHold(LivingEntity caster, AbilityType type, int level, Stage stage, int seed, List<AbilityLink> links)
    {
        entityId = caster.getId();
        ability = type.getShortName();
        this.level = level;
        this.stage = stage;
        this.seed = seed;
        this.links = AbilityLink.pack(links);
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(entityId);
        data.writeUtf(ability);
        data.writeByte(level);
        data.writeEnum(stage);
        data.writeInt(seed);
        data.writeVarIntArray(links);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        entityId = data.readVarInt();
        ability = data.readUtf();
        level = data.readByte();
        stage = data.readEnum(Stage.class);
        seed = data.readInt();
        links = data.readVarIntArray(MAX_NUMBERS);
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        AbilityType type = AbilityType.get(ability);
        if (type != null && level.getEntity(entityId) instanceof LivingEntity caster)
            AbilityEffects.hold(caster, type, this.level, stage, seed, AbilityLink.unpack(links));
    }
}
