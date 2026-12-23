package com.flansmodultimate.compat.sable;

import com.flansmodultimate.common.explosions.CraterStructure;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class SableBlast
{
    private SableBlast() {}

    public static List<CraterStructure> near(ServerLevel level, Vec3 center, float radius)
    {
        var reach = new BoundingBox3d(center.x - radius, center.y - radius, center.z - radius, center.x + radius, center.y + radius, center.z + radius);
        List<CraterStructure> structures = new ArrayList<>();
        for (SubLevel structure : Sable.HELPER.getAllIntersecting(level, reach))
        {
            if (!(structure instanceof ServerSubLevel hull) || hull.isRemoved())
                continue;
            var bounds = hull.getPlot().getBoundingBox();
            if (bounds != null)
                structures.add(new CraterStructure(new SableEmplacementFrame(hull.logicalPose()), bounds.toMojang(), (origin, lost) -> push(hull, origin, lost)));
        }
        return structures;
    }

    private static void push(ServerSubLevel hull, Vec3 origin, Map<BlockPos, Double> borne)
    {
        double blockImpulse = SableTuning.blastBlockImpulse();
        if (hull.isRemoved() || blockImpulse <= 0D)
            return;
        RigidBodyHandle body = RigidBodyHandle.of(hull);
        if (body == null || !body.isValid())
            return;
        borne.forEach((block, share) ->
        {
            Vec3 impulse = impulse(origin, block, blockImpulse * share);
            if (impulse != null)
                body.applyImpulseAtPoint(block.getCenter(), impulse);
        });
    }

    /** In the structure's own grid, as the point it is applied at. */
    static Vec3 impulse(Vec3 origin, BlockPos block, double strength)
    {
        Vec3 away = block.getCenter().subtract(origin);
        return away.lengthSqr() < 1.0E-8D ? null : away.normalize().scale(strength);
    }
}
