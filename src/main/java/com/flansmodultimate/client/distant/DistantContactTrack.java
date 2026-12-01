package com.flansmodultimate.client.distant;

import com.flansmodultimate.network.client.driveable.PacketDistantContacts;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The path a driveable only the server reports is shown along between two updates. It is carried on from where the
 * update puts it along the reported velocity, and what separated that from where the driveable was shown when the
 * update arrived is taken out over one interval rather than at once, so that the shape never jumps: an update that
 * arrives early or late, or with a changed course, is eased into. A first sighting has nothing to ease from.
 *
 * @param start
 *            where the driveable was shown when the update arrived, or null for a first sighting
 * @param startYaw
 *            the yaw it was shown with then, in degrees, as are the other angles
 */
record DistantContactTrack(PacketDistantContacts.Contact contact, long receivedTick, @Nullable Vec3 start, float startYaw, float startPitch, float startRoll, float startTurretYaw)
{
    /** A jump longer than this many blocks per tick of the interval is a teleport, which nothing is shown crossing. */
    private static final double MAX_BLEND_SPEED = 40D;

    /** The track of a contact seen for the first time, or again after its last track ran out. */
    static DistantContactTrack first(PacketDistantContacts.Contact contact, long receivedTick)
    {
        return new DistantContactTrack(contact, receivedTick, null, contact.yaw(), contact.pitch(), contact.roll(), contact.turretYaw());
    }

    /**
     * The track of the update that follows this one, starting where this one shows the driveable now.
     *
     * @param tick
     *            the tick the new update arrived in
     * @param interval
     *            ticks between two updates, as this track was shown with
     */
    // The negated comparison also rejects NaN.
    @SuppressWarnings("java:S1940")
    DistantContactTrack next(PacketDistantContacts.Contact update, long tick, int interval)
    {
        double age = tick - receivedTick;
        Vec3 shown = position(age, interval);
        double jump = shown.distanceTo(new Vec3(update.x(), update.y(), update.z()));
        // Written so that a NaN jump starts afresh
        if (!(jump <= MAX_BLEND_SPEED * Math.max(1, interval)))
            return first(update, tick);
        return new DistantContactTrack(update, tick, shown, yaw(age, interval), pitch(age, interval), roll(age, interval), turretYaw(age, interval));
    }

    /**
     * Where the driveable is shown.
     *
     * @param age
     *            ticks since the update arrived, partial tick included
     * @param interval
     *            ticks between two updates
     */
    Vec3 position(double age, int interval)
    {
        Vec3 reported = new Vec3(contact.x(), contact.y(), contact.z());
        Vec3 velocity = new Vec3(contact.velocityX(), contact.velocityY(), contact.velocityZ());
        // Carry on along the last reported velocity until the next update, but not indefinitely
        Vec3 carried = reported.add(velocity.scale(Mth.clamp(age, 0D, Math.max(1, interval) * 2D)));
        if (start == null)
            return carried;
        return carried.add(start.subtract(reported).scale(1D - share(age, interval)));
    }

    float yaw(double age, int interval)
    {
        return Mth.rotLerp(share(age, interval), startYaw, contact.yaw());
    }

    float pitch(double age, int interval)
    {
        return Mth.rotLerp(share(age, interval), startPitch, contact.pitch());
    }

    float roll(double age, int interval)
    {
        return Mth.rotLerp(share(age, interval), startRoll, contact.roll());
    }

    float turretYaw(double age, int interval)
    {
        return Mth.rotLerp(share(age, interval), startTurretYaw, contact.turretYaw());
    }

    /** How much of what separated the shown pose from the reported one is taken out, between none and all. */
    private float share(double age, int interval)
    {
        return start == null ? 1F : (float) Mth.clamp(age / Math.max(1, interval), 0D, 1D);
    }
}
