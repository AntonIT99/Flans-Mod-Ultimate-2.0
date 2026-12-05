package com.wolffsmod.npcs.gametest;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Reads Sable structures for {@link SableDeckGameTests}. Loaded only when Sable is present. */
final class SableProbe
{
    /** A structure as the physics left it last tick. {@code tiltZ} is the z part of its orientation quaternion. */
    record Deck(double mass, Vec3 velocity, Vec3 position, double tiltZ) {}

    private SableProbe() {}

    static List<Deck> decks(ServerLevel level, AABB box)
    {
        List<Deck> decks = new ArrayList<>();
        for (SubLevel structure : Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)))
        {
            if (!(structure instanceof ServerSubLevel hull) || hull.isRemoved())
                continue;
            var pose = hull.logicalPose();
            decks.add(new Deck(hull.getMassTracker().getMass(), new Vec3(hull.latestLinearVelocity.x, hull.latestLinearVelocity.y, hull.latestLinearVelocity.z),
                new Vec3(pose.position().x(), pose.position().y(), pose.position().z()), pose.orientation().z()));
        }
        return decks;
    }

    static void clear(ServerLevel level, AABB box)
    {
        for (SubLevel structure : Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)))
            structure.markRemoved();
    }
}
