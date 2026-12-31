package com.flansmodultimate.common.immersivevehicles;

import net.minecraft.world.entity.Entity;

/** Named and built like the class of Immersive Vehicles, which is looked up in the package of its wrapped world. */
public class WrapperEntity
{
    protected final Entity entity;

    protected WrapperEntity(Entity entity)
    {
        this.entity = entity;
    }

    public static WrapperEntity getWrapperFor(Entity entity)
    {
        return new WrapperEntity(entity);
    }
}
