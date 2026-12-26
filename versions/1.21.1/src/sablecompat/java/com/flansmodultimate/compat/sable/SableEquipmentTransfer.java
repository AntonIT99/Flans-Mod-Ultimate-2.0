package com.flansmodultimate.compat.sable;

import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.entity.PlacedFlag;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.AssemblyTransform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

public final class SableEquipmentTransfer
{
    /** How far a secured vehicle's root may sit outside its deck's bounds. */
    private static final double TIE_DOWN_REACH = 16D;

    private SableEquipmentTransfer() {}

    /** Turns a direction the way the rotation turns block positions. */
    static Vec3 turn(Rotation rotation, Vec3 direction)
    {
        return switch (rotation)
        {
            case NONE -> direction;
            case CLOCKWISE_90 -> new Vec3(-direction.z, direction.y, direction.x);
            case CLOCKWISE_180 -> new Vec3(-direction.x, direction.y, -direction.z);
            case COUNTERCLOCKWISE_90 -> new Vec3(direction.z, direction.y, -direction.x);
        };
    }

    public static void move(ServerLevel level, AssemblyTransform transform, Iterable<BlockPos> blocks)
    {
        Set<BlockPos> moved = new HashSet<>();
        for (BlockPos block : blocks)
            moved.add(block.immutable());
        if (moved.isEmpty())
            return;
        BoundingBox bounds = BoundingBox.encapsulatingPositions(moved).orElseThrow();
        AABB source = AABB.of(bounds).inflate(2D);
        Set<DeployedGun> guns = new HashSet<>(level.getEntitiesOfClass(DeployedGun.class, source));
        var deck = Sable.HELPER.getContaining(level, moved.iterator().next());
        Set<PlacedFlag> flags = new HashSet<>(level.getEntitiesOfClass(PlacedFlag.class, source));
        AABB bags = source;
        if (deck != null)
        {
            // Simulated may already have repositioned retained entities before moving the blocks.
            BlockPos min = transform.apply(new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ()));
            BlockPos max = transform.apply(new BlockPos(bounds.maxX(), bounds.maxY(), bounds.maxZ()));
            AABB target = AABB.encapsulatingFullBlocks(min, max).inflate(2D);
            guns.addAll(level.getEntitiesOfClass(DeployedGun.class, target));
            flags.addAll(level.getEntitiesOfClass(PlacedFlag.class, target));
            var box = deck.boundingBox();
            bags = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()).inflate(2D);
            // Secured vehicles stand in the world on the deck; only their tie-down is kept in its grid.
            for (Driveable vehicle : level.getEntitiesOfClass(Driveable.class, bags.inflate(TIE_DOWN_REACH)))
            {
                BlockPos support = vehicle.tieDownSupport();
                if (support == null || !moved.contains(support))
                    continue;
                BlockPos tiePoint = transform.apply(support);
                var destination = Sable.HELPER.getContaining(level, tiePoint);
                Rotation rotation = transform.getRotation();
                vehicle.moveTieDown(destination == null ? null : destination.getUniqueId(), tiePoint, transform.apply(vehicle.tieDownPosition()), direction -> turn(rotation, direction));
            }
        }
        for (DeployedGun gun : guns)
        {
            BlockPos support = gun.assemblySupport();
            if (moved.contains(support))
                gun.moveMount(transform.apply(support), transform.getRotation());
        }
        for (PlacedFlag flag : flags)
        {
            if (moved.contains(flag.support()))
                flag.moveMount(transform.apply(flag.mountPosition()), transform.getRotation());
        }
        for (Grenade grenade : level.getEntitiesOfClass(Grenade.class, bags))
        {
            BlockPos support = grenade.supplyBagSupport();
            if (support != null && moved.contains(support))
                grenade.moveSupplyBag(transform.apply(support), transform.apply(grenade.supplyBagLocalPosition()), transform.getRotation().rotate(Direction.SOUTH).toYRot());
        }
    }
}
