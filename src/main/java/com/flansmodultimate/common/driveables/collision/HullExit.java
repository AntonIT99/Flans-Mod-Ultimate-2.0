package com.flansmodultimate.common.driveables.collision;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.hooks.ClientHooks;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Puts the local player who gets up from a seat on the deck of a large hull in flight.
 *
 * <p>
 * The server chooses the spot where it sees the ship, but a client moves its own player against the ship it sees, which is some
 * blocks away at speed. On a sloping deck the player would begin inside the hull, which lets through whoever is that deep in it,
 * or in the air, where the ship flies away below. So for a moment after the seat was left, the same spot is looked up in the
 * hull as this client sees it, until the player stands on it.
 * </p>
 *
 * <p>
 * Client only, one per hull.
 * </p>
 */
final class HullExit
{
    /** Ticks after leaving the seat, enough for the server's position to arrive. */
    static final int SETTLE_TICKS = 10;
    /** Whoever is farther from the seat than this was taken somewhere else on purpose, in blocks. */
    static final double MAX_DISTANCE = 64D;

    private int seat;
    private int ticksLeft;

    /** Called once per tick after the hull was posed. */
    void tick(Driveable driveable, DriveableCollisionHelper hull)
    {
        Player player = localPlayer(driveable);
        if (player == null)
        {
            ticksLeft = 0;
            return;
        }
        Seat taken = driveable.getSeat(player);
        if (taken != null)
        {
            seat = taken.getSeatIndex();
            ticksLeft = SETTLE_TICKS;
            return;
        }
        if (ticksLeft <= 0)
            return;
        ticksLeft--;
        Vec3 from = driveable.getSeatWorldPosition(seat);
        if (player.isPassenger() || player.isSpectator() || player.distanceToSqr(from) > MAX_DISTANCE * MAX_DISTANCE || hull.supports(player))
        {
            ticksLeft = 0;
            return;
        }
        Vec3 deck = hull.findTopDismount(player, from);
        if (deck == null)
            return;
        player.setPos(deck);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    @Nullable
    private static Player localPlayer(Driveable driveable)
    {
        for (Player player : driveable.level().players())
        {
            if (ClientHooks.PLAYER.isLocalPlayer(player))
                return player;
        }
        return null;
    }
}
