package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.driveables.HoverManoeuvre;
import com.flansmodultimate.common.driveables.physics.HoverFlight;
import com.flansmodultimate.common.driveables.physics.HoverManoeuvres;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketManoeuvreSound;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

/** Has an aircraft be heard taking off, flying away, approaching and landing, and tells addons of it. Server thread. */
public final class HoverManoeuvreSounds
{
    /** How far a sound carries that only one player hears, who is at its source. */
    private static final float OWN_RANGE = 16F;
    private static final List<BiConsumer<Entity, HoverManoeuvre>> LISTENERS = new CopyOnWriteArrayList<>();

    private final HoverManoeuvres manoeuvres = new HoverManoeuvres();

    public static void addListener(BiConsumer<Entity, HoverManoeuvre> listener)
    {
        LISTENERS.add(listener);
    }

    /** Plays a sound to one player alone, wherever they go. It fades out the one before it. */
    public static void playTo(ServerPlayer player, String sound)
    {
        PacketHandler.sendTo(new PacketManoeuvreSound(player, sound, OWN_RANGE), player);
    }

    void tick(Plane plane, PlaneType type)
    {
        if (plane.isHeld() || plane.isWreck() || !plane.isAlive())
        {
            manoeuvres.reset();
            return;
        }
        HoverManoeuvre begun = manoeuvres.tick(plane.getHoverState(), plane.getDeltaMovement().length(), plane.getDeltaMovement().y,
            () -> plane.isNearGround(type.getLandingSoundHeight()) && !plane.isNearGround(HoverFlight.WAITING_CLEARANCE));
        if (begun == null)
            return;
        String sound = type.getManoeuvreSound(begun);
        if (StringUtils.isNotBlank(sound))
            PacketHandler.sendToTracking(new PacketManoeuvreSound(plane, sound, type.getManoeuvreSoundRange(begun)), plane);
        LISTENERS.forEach(listener -> listener.accept(plane, begun));
    }
}
