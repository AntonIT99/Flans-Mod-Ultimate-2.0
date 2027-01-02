package com.flansmodultimate.network.client.driveable;

import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.IClientPacket;
import com.flansmodultimate.platform.network.PacketBuffer;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A driveable near this player fired a bank with a Labjac simple screen shake: the field-of-view punch of the infantry
 * guns. With a falloff range it fades from full strength at the driveable to nothing at that range, as the fork's shake
 * carried by the shot sound did; without one, as for {@code cannonRecoil}, it lands at full strength.
 */
@NoArgsConstructor
public class PacketDriveableShakePunch implements IClientPacket
{
    private double x;
    private double y;
    private double z;
    private float falloffRange;
    private int strength;

    public PacketDriveableShakePunch(Vec3 source, double falloffRange, int strength)
    {
        x = source.x;
        y = source.y;
        z = source.z;
        this.falloffRange = (float) falloffRange;
        this.strength = strength;
    }

    @Override
    public void encodeInto(PacketBuffer data)
    {
        data.writeDouble(x);
        data.writeDouble(y);
        data.writeDouble(z);
        data.writeFloat(falloffRange);
        data.writeVarInt(strength);
    }

    @Override
    public void decodeInto(PacketBuffer data)
    {
        x = data.readDouble();
        y = data.readDouble();
        z = data.readDouble();
        falloffRange = data.readFloat();
        strength = data.readVarInt();
    }

    /** @return the share of the punch a player this far away feels */
    @SuppressWarnings("java:S1940") // the negated comparison also treats a NaN range as none
    static float share(double distance, float falloffRange)
    {
        if (!(falloffRange > 0F))
            return 1F;
        return Mth.clamp((float) ((falloffRange - distance) / falloffRange), 0F, 1F);
    }

    @Override
    public void handleClientSide(@NotNull Player player, @NotNull Level level)
    {
        float felt = strength * share(player.position().distanceTo(new Vec3(x, y, z)), falloffRange);
        if (felt > 0F)
            ClientHooks.RENDER.addScreenShakePunch(felt);
    }

    @Override
    public boolean isSeenFromShips()
    {
        return false;
    }
}
