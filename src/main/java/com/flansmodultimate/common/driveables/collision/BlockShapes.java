package com.flansmodultimate.common.driveables.collision;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Looks up what blocks a mover collides with, one position at a time, so a large hull reads only the positions it needs. */
@FunctionalInterface
interface BlockShapes
{
    BlockShapes NONE = (x, y, z, tallOnly) -> Shapes.empty();

    /**
     * @param tallOnly
     *            only answer for blocks whose shape may reach out of their own position, such as fences
     * @return the collision shape relative to the block position
     */
    VoxelShape at(int x, int y, int z, boolean tallOnly);

    /** The blocks around an entity; positions in chunks that are not loaded are empty, as they are for vanilla movement. */
    static BlockShapes around(Entity mover)
    {
        Level level = mover.level();
        CollisionContext context = CollisionContext.of(mover);
        return new BlockShapes()
        {
            private final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
            private BlockGetter chunk;
            private int chunkX = Integer.MAX_VALUE;
            private int chunkZ = Integer.MAX_VALUE;

            @Override
            public VoxelShape at(int x, int y, int z, boolean tallOnly)
            {
                int nextX = SectionPos.blockToSectionCoord(x);
                int nextZ = SectionPos.blockToSectionCoord(z);
                if (nextX != chunkX || nextZ != chunkZ)
                {
                    chunkX = nextX;
                    chunkZ = nextZ;
                    chunk = level.getChunkForCollisions(nextX, nextZ);
                }
                if (chunk == null)
                    return Shapes.empty();
                BlockState state = chunk.getBlockState(position.set(x, y, z));
                if (state.isAir() || tallOnly && !state.hasLargeCollisionShape())
                    return Shapes.empty();
                return state.getCollisionShape(level, position, context);
            }
        };
    }
}
