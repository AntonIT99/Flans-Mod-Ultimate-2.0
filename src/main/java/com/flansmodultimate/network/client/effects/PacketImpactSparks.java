package com.flansmodultimate.network.client.effects;

import com.flansmodultimate.common.guns.ImpactSparks;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Sprays the {@link ImpactSparks} of a round from the point it struck. */
@NoArgsConstructor
public class PacketImpactSparks implements IClientPacket
{
    private Vec3 position;
    private Vec3 spray;
    private Vec3 normal;
    private ImpactSparks sparks;

    public PacketImpactSparks(Vec3 position, Vec3 spray, Vec3 normal, ImpactSparks sparks)
    {
        this.position = position;
        this.spray = spray;
        this.normal = normal;
        this.sparks = sparks;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeDouble(position.x);
        data.writeDouble(position.y);
        data.writeDouble(position.z);
        data.writeFloat((float) spray.x);
        data.writeFloat((float) spray.y);
        data.writeFloat((float) spray.z);
        data.writeFloat((float) normal.x);
        data.writeFloat((float) normal.y);
        data.writeFloat((float) normal.z);
        data.writeVarInt(sparks.count());
        data.writeFloat(sparks.red());
        data.writeFloat(sparks.green());
        data.writeFloat(sparks.blue());
        data.writeFloat(sparks.size());
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        position = new Vec3(data.readDouble(), data.readDouble(), data.readDouble());
        spray = new Vec3(data.readFloat(), data.readFloat(), data.readFloat());
        normal = new Vec3(data.readFloat(), data.readFloat(), data.readFloat());
        // The record clamps every value it is given
        sparks = new ImpactSparks(data.readVarInt(), data.readFloat(), data.readFloat(), data.readFloat(), data.readFloat());
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        if (!sparks.visible())
            return;
        Vec3 origin = position.add(normal.scale(0.03D));
        double speed = 0.3D * Math.sqrt(sparks.size());
        for (int i = 0; i < sparks.count(); i++)
        {
            Vec3 scatter = new Vec3(level.random.nextGaussian(), level.random.nextGaussian(), level.random.nextGaussian()).scale(0.45D);
            Vec3 direction = spray.add(scatter);
            // Sparks stay on the outer side of the surface
            double inward = direction.dot(normal);
            if (inward < 0D)
                direction = direction.subtract(normal.scale(2D * inward));
            Vec3 velocity = direction.scale(speed * (0.6D + 0.8D * level.random.nextDouble()));
            ClientHooks.RENDER.spawnImpactSpark(origin, velocity, sparks);
        }
    }
}
