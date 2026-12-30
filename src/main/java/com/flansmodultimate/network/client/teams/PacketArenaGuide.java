package com.flansmodultimate.network.client.teams;

import com.flansmodultimate.client.teams.ArenaGuideState;
import com.flansmodultimate.common.teams.centre.ArenaCheck;
import com.flansmodultimate.common.teams.centre.ArenaGuide;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The next step of setting up an arena and what stands around, for an operator who holds one of the tools. */
@NoArgsConstructor
public final class PacketArenaGuide implements IClientPacket
{
    private static final ArenaGuide.Step[] STEPS = ArenaGuide.Step.values();
    private static final ArenaCheck.Problem[] PROBLEMS = ArenaCheck.Problem.values();

    @Getter
    private ArenaGuide.Guide guide = new ArenaGuide.Guide(null, "", 0, List.of());

    public PacketArenaGuide(ArenaGuide.Guide guide)
    {
        this.guide = guide;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(guide.step() == null ? 0 : guide.step().ordinal() + 1);
        data.writeUtf(guide.map());
        data.writeVarInt(guide.open());
        data.writeVarInt(guide.markers().size());
        for (ArenaGuide.Marker marker : guide.markers())
        {
            writePosition(data, marker.position());
            data.writeUtf(marker.label());
            data.writeInt(marker.colour());
            data.writeVarInt(marker.problem() == null ? 0 : marker.problem().ordinal() + 1);
            data.writeBoolean(marker.base() != null);
            if (marker.base() != null)
                writePosition(data, marker.base());
        }
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        ArenaGuide.Step step = read(STEPS, data.readVarInt());
        String map = data.readUtf();
        int open = data.readVarInt();
        int count = Math.min(data.readVarInt(), ArenaGuide.MOST_MARKERS);
        List<ArenaGuide.Marker> markers = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            markers.add(new ArenaGuide.Marker(readPosition(data), data.readUtf(), data.readInt(), read(PROBLEMS, data.readVarInt()), data.readBoolean() ? readPosition(data) : null));
        guide = new ArenaGuide.Guide(step, map, open, List.copyOf(markers));
    }

    @Nullable
    private static <T> T read(T[] values, int number)
    {
        return number < 1 || number > values.length ? null : values[number - 1];
    }

    private static void writePosition(PacketBuffer data, Vec3 position)
    {
        data.writeDouble(position.x);
        data.writeDouble(position.y);
        data.writeDouble(position.z);
    }

    private static Vec3 readPosition(PacketBuffer data)
    {
        return new Vec3(data.readDouble(), data.readDouble(), data.readDouble());
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        ArenaGuideState.accept(guide, level.getGameTime());
    }
}
