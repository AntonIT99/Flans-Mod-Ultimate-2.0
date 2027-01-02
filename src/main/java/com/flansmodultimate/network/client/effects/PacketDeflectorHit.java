package com.flansmodultimate.network.client.effects;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Something struck the deflector shield of a driveable, at a point of its model so that the light moves along with it. */
@NoArgsConstructor
public class PacketDeflectorHit implements IClientPacket
{
    private static final float MAX_RADIUS = 2048F;

    private int entityId;
    private Vec3 point;
    private Vec3 normal;
    private float radius;
    private float strength;
    private boolean broke;

    public PacketDeflectorHit(int entityId, Vec3 point, Vec3 normal, float radius, float strength, boolean broke)
    {
        this.entityId = entityId;
        this.point = point;
        this.normal = normal;
        this.radius = radius;
        this.strength = strength;
        this.broke = broke;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(entityId);
        writeVector(data, point);
        writeVector(data, normal);
        data.writeFloat(radius);
        data.writeFloat(strength);
        data.writeBoolean(broke);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        entityId = data.readVarInt();
        point = readVector(data);
        normal = readVector(data);
        radius = data.readFloat();
        strength = data.readFloat();
        broke = data.readBoolean();
    }

    private static void writeVector(PacketBuffer data, Vec3 vector)
    {
        data.writeFloat((float) vector.x);
        data.writeFloat((float) vector.y);
        data.writeFloat((float) vector.z);
    }

    private static Vec3 readVector(PacketBuffer data)
    {
        return new Vec3(data.readFloat(), data.readFloat(), data.readFloat());
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        if (!Float.isFinite(radius) || radius <= 0F || radius > MAX_RADIUS || !Float.isFinite(strength) || normal.lengthSqr() < 1.0E-6D)
            return;
        if (level.getEntity(entityId) instanceof Driveable driveable)
            ClientHooks.RENDER.deflectorHit(driveable, point, normal.normalize(), radius, strength, broke);
    }
}
