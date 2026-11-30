package com.flansmodultimate.compat.sable;

import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.entity.Grenade;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.AssemblyTransform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.Set;

public final class SableEquipmentTransfer
{
    private SableEquipmentTransfer() {}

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
        AABB bags = source;
        if (deck != null)
        {
            // Simulated may already have repositioned retained entities before moving the blocks.
            BlockPos min = transform.apply(new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ()));
            BlockPos max = transform.apply(new BlockPos(bounds.maxX(), bounds.maxY(), bounds.maxZ()));
            guns.addAll(level.getEntitiesOfClass(DeployedGun.class, AABB.encapsulatingFullBlocks(min, max).inflate(2D)));
            var box = deck.boundingBox();
            bags = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()).inflate(2D);
        }
        for (DeployedGun gun : guns)
        {
            BlockPos support = gun.assemblySupport();
            if (moved.contains(support))
                gun.moveMount(transform.apply(support), transform.getRotation());
        }
        for (Grenade grenade : level.getEntitiesOfClass(Grenade.class, bags))
        {
            BlockPos support = grenade.supplyBagSupport();
            if (support != null && moved.contains(support))
                grenade.moveSupplyBag(transform.apply(support), transform.apply(grenade.supplyBagLocalPosition()), transform.getRotation().rotate(Direction.SOUTH).toYRot());
        }
    }
}
