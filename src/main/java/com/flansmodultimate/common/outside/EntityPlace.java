package com.flansmodultimate.common.outside;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Internal bridge into an entity, to let it stand elsewhere for a moment without the world it is in noticing. */
public interface EntityPlace
{
    void flansmodultimateStandIn(Level level, Vec3 position);
}
