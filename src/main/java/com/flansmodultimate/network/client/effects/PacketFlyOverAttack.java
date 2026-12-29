package com.flansmodultimate.network.client.effects;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A missile's fly-over top attack: the vehicle it attacks, or none once the attack is called off, and the missile's motion */
@NoArgsConstructor
public class PacketFlyOverAttack implements IClientPacket
{
    public static final int NO_TARGET = -1;

    private int entityId;
    private int targetId;
    private Vec3 position;
    private Vec3 velocity;

    public PacketFlyOverAttack(int entityId, int targetId, Vec3 position, Vec3 velocity)
    {
        this.entityId = entityId;
        this.targetId = targetId;
        this.position = position;
        this.velocity = velocity;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeVarInt(entityId);
        data.writeInt(targetId);
        data.writeDouble(position.x);
        data.writeDouble(position.y);
        data.writeDouble(position.z);
        data.writeDouble(velocity.x);
        data.writeDouble(velocity.y);
        data.writeDouble(velocity.z);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        entityId = data.readVarInt();
        targetId = data.readInt();
        position = new Vec3(data.readDouble(), data.readDouble(), data.readDouble());
        velocity = new Vec3(data.readDouble(), data.readDouble(), data.readDouble());
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        if (level.getEntity(entityId) instanceof Bullet bullet && position.lengthSqr() < Double.MAX_VALUE && velocity.lengthSqr() < Double.MAX_VALUE)
            bullet.syncFlyOver(targetId != NO_TARGET && level.getEntity(targetId) instanceof Driveable driveable ? driveable : null, position, velocity);
    }
}
