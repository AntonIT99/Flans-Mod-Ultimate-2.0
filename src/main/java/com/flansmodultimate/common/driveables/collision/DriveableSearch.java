package com.flansmodultimate.common.driveables.collision;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds driveables by their hull. A level finds an entity by the small box at its centre, so a search for hulls has to be
 * widened by how far they can reach. That suits vehicles and aircraft, but a single warship of hundreds of metres would make
 * every shot search the whole neighbourhood. The large hulls of a level are kept in a list of their own instead.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DriveableSearch
{
    /** Notes a driveable with a large hull in its level. Cheap to call every tick, and does nothing for any other driveable. */
    public static void register(@NotNull Driveable driveable)
    {
        if (!driveable.hasLargeHull() || driveable.isRemoved())
            return;
        DriveableCollisionWorld.LevelHulls hulls = DriveableCollisionWorld.hulls(driveable.level());
        if (hulls != null && !hulls.largeHulls().contains(driveable))
            hulls.largeHulls().add(driveable);
    }

    /** The loaded driveables of a level that have a large hull. */
    public static List<Driveable> largeHulls(@NotNull Level level)
    {
        DriveableCollisionWorld.LevelHulls hulls = DriveableCollisionWorld.hulls(level);
        return hulls == null ? List.of() : List.copyOf(hulls.largeHulls());
    }

    /** The living driveables whose hull may reach into a box. */
    public static List<Driveable> reaching(@NotNull Level level, @Nullable Entity except, @NotNull AABB box)
    {
        List<Driveable> found = new ArrayList<>(
            ModUtils.queryEntities(level, except, box.inflate(DriveableType.getMaxBulletDetectionRadius()), Driveable.class, driveable -> !driveable.hasLargeHull()));
        for (Driveable driveable : largeHulls(level))
        {
            if (driveable != except && driveable.isAlive() && driveable.getBoundingBoxForCulling().intersects(box))
                found.add(driveable);
        }
        return found;
    }
}
