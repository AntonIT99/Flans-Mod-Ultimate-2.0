package com.flansmodultimate.compat.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class SableGunfire
{
    private SableGunfire() {}

    public static void impact(Level level, BlockPos block, Vec3 worldPoint, Vec3 momentum)
    {
        if (Sable.HELPER.getContaining(level, block) instanceof ServerSubLevel hull)
            push(hull, worldPoint, momentum);
    }

    /** Emplacements live in their deck's grid; crews and vehicles stand in the world and are tracked by the deck carrying them. */
    public static void recoil(Entity shooter, Vec3 muzzle, Vec3 momentum)
    {
        Entity carried = shooter.getRootVehicle();
        var deck = Sable.HELPER.getContaining(carried);
        if (deck == null)
            deck = Sable.HELPER.getTrackingOrVehicleSubLevel(carried);
        if (deck instanceof ServerSubLevel hull)
            push(hull, muzzle, momentum);
    }

    private static void push(ServerSubLevel hull, Vec3 point, Vec3 momentum)
    {
        double massUnitKg = SableTuning.massUnitKg();
        if (hull.isRemoved() || massUnitKg <= 0D)
            return;
        RigidBodyHandle body = RigidBodyHandle.of(hull);
        if (body == null || !body.isValid())
            return;
        var pose = hull.logicalPose();
        // A muzzle of an emplacement may already be given in the deck's grid.
        Vec3 local = hull.getPlot().contains(point) ? point : pose.transformPositionInverse(point);
        body.applyImpulseAtPoint(local, pose.transformNormalInverse(momentum).scale(1D / massUnitKg));
    }
}
