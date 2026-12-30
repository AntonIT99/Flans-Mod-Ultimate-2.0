package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.common.driveables.radar.RadarContact;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.network.client.driveable.PacketRadarContacts;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

/** Keeps the last sweep of the radar the player sits at. Client thread only. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RadarClient
{
    /** Ticks a sweep may be late before the screen empties. */
    private static final int GRACE_TICKS = 20;

    @Nullable
    private static PacketRadarContacts latest;
    private static long receivedAt;
    private static int shownFor;
    private static float shownRange;

    public static void accept(PacketRadarContacts sweep, long gameTime)
    {
        latest = sweep;
        receivedAt = gameTime;
    }

    /** @return the last sweep of this driveable's radar, or null when there is none or it is out of date */
    @Nullable
    static PacketRadarContacts sweep(Driveable driveable, long gameTime)
    {
        PacketRadarContacts sweep = latest;
        if (sweep == null || sweep.getDriveableId() != driveable.getId())
            return null;
        long age = gameTime - receivedAt;
        return age >= 0 && age <= 2L * sweep.getInterval() + GRACE_TICKS ? sweep : null;
    }

    /** @return how many blocks the screen reaches with these contacts */
    static float shownRange(Driveable driveable, PacketRadarContacts sweep)
    {
        double furthest = 0D;
        for (RadarContact contact : sweep.getContacts())
            furthest = Math.max(furthest, Math.hypot(contact.x() - driveable.getX(), contact.z() - driveable.getZ()));
        shownRange = RadarLayout.shownRange(sweep.getRange(), furthest, shownFor == driveable.getId() ? shownRange : 0F);
        shownFor = driveable.getId();
        return shownRange;
    }
}
