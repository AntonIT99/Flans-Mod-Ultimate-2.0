package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.driveables.autopilot.FlightHull;
import com.flansmodultimate.common.driveables.autopilot.FlightHull.Part;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch;
import com.flansmodultimate.common.driveables.autopilot.LandingSearch.Spot;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.PlaneType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** Finds open ground next to somebody where a new vehicle or aircraft can stand. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ParkingSearch
{
    /** How much higher or lower than the rider a vehicle is set down at most, in blocks. */
    private static final double LEVEL_DIFFERENCE = 6D;
    /** Height of the room that has to be free of others, in blocks. */
    private static final double ROOM = 4D;

    /**
     * Searches all at once, which a radius of a few chunks is small enough for.
     *
     * @param radius
     *            how far from the rider to look, in blocks
     * @return the nearest place in sight of the rider, if there is one
     */
    public static Optional<Spot> find(ServerLevel level, DriveableType type, LivingEntity rider, int radius)
    {
        FlightHull hull = hull(type);
        LandingSearch search = new LandingSearch(hull, rider.getX(), rider.getZ(), radius, rider.getYRot(), spot -> isFree(level, hull, rider, spot));
        search.run(new WorldTerrain(level), Long.MAX_VALUE);
        return Optional.ofNullable(search.getFound());
    }

    /** The outline of an aircraft, or for anything else a square that holds it whichever way it is turned. */
    static FlightHull hull(DriveableType type)
    {
        FlightHull hull = FlightHull.of(type);
        if (type instanceof PlaneType)
            return hull;
        double reach = hull.radius();
        return new FlightHull(List.of(new Part(-reach, reach, -reach, reach, hull.legBottom(), ROOM)), hull.legs(), hull.legBottom());
    }

    private static boolean isFree(ServerLevel level, FlightHull hull, LivingEntity rider, Spot spot)
    {
        double reach = hull.radius();
        double floor = spot.y() + hull.legBottom();
        if (Math.abs(floor - rider.getY()) > LEVEL_DIFFERENCE || level.getWorldBorder().getDistanceToBorder(spot.x(), spot.z()) < reach)
            return false;
        AABB room = new AABB(spot.x() - reach, floor, spot.z() - reach, spot.x() + reach, floor + ROOM, spot.z() + reach);
        if (!level.getEntities(rider, room, ParkingSearch::isInTheWay).isEmpty())
            return false;
        Vec3 above = new Vec3(spot.x(), floor + 1.5D, spot.z());
        return level.clip(new ClipContext(rider.getEyePosition(), above, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, rider)).getType() == HitResult.Type.MISS;
    }

    private static boolean isInTheWay(Entity entity)
    {
        return entity instanceof Driveable || entity instanceof LivingEntity && !entity.isSpectator();
    }
}
