package com.flansmodultimate.network.client.effects;

import com.flansmodultimate.common.guns.MuzzlePath;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

@NoArgsConstructor
public class PacketBulletTrail implements IClientPacket
{
    /** A shot that strikes nothing has a stub of one block for a trail, which only shows its direction from the origin. */
    private static final double MIN_DISTANCE_FROM_MUZZLE = 1.5D;

    private Vec3 origin;
    private Vec3 hitPos;
    private float width;
    private float length;
    private float bulletSpeed;
    private String trailTexture;
    private int shooterId;
    @Nullable
    private InteractionHand firingHand;

    /**
     * @param shooter
     *            who fired the shot, if known
     * @param firingHand
     *            the hand whose weapon the trail is seen to leave, or {@code null} to draw it from {@code origin}
     */
    @SuppressWarnings("java:S107") // Everything the trail is drawn from
    public PacketBulletTrail(Vec3 origin, Vec3 hitPos, float width, float length, float bulletSpeed, String trailTexture, @Nullable Entity shooter, @Nullable InteractionHand firingHand)
    {
        this.origin = origin;
        this.hitPos = hitPos;
        this.width = width;
        this.length = length;
        this.bulletSpeed = bulletSpeed;
        this.trailTexture = trailTexture;
        this.shooterId = shooter == null ? 0 : shooter.getId();
        this.firingHand = shooter == null ? null : firingHand;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeFloat((float) origin.x);
        data.writeFloat((float) origin.y);
        data.writeFloat((float) origin.z);
        data.writeFloat((float) hitPos.x);
        data.writeFloat((float) hitPos.y);
        data.writeFloat((float) hitPos.z);
        data.writeFloat(width);
        data.writeFloat(length);
        data.writeFloat(bulletSpeed);
        data.writeUtf(trailTexture);
        data.writeBoolean(firingHand != null);
        if (firingHand != null)
        {
            data.writeInt(shooterId);
            data.writeEnum(firingHand);
        }
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        origin = new Vec3(data.readFloat(), data.readFloat(), data.readFloat());
        hitPos = new Vec3(data.readFloat(), data.readFloat(), data.readFloat());
        width = data.readFloat();
        length = data.readFloat();
        bulletSpeed = data.readFloat();
        trailTexture = data.readUtf();
        firingHand = null;
        if (data.readBoolean())
        {
            shooterId = data.readInt();
            firingHand = data.readEnum(InteractionHand.class);
        }
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        ClientHooks.RENDER.spawnTrail(trailTexture, origin, () -> visibleOrigin(level), hitPos, width, length, bulletSpeed);
    }

    /** The muzzle of the weapon that fired, unless the trail is too short to be led from there to where it ends. */
    private Vec3 visibleOrigin(Level level)
    {
        double distance = origin.distanceTo(hitPos);
        if (firingHand == null || distance < MIN_DISTANCE_FROM_MUZZLE || !(level.getEntity(shooterId) instanceof LivingEntity shooter))
            return origin;
        MuzzlePath path = new MuzzlePath(origin, hitPos.subtract(origin), distance);
        path.aimFrom(ClientHooks.RENDER.heldMuzzle(shooter, firingHand));
        return origin.add(path.offsetAt(0D));
    }
}
