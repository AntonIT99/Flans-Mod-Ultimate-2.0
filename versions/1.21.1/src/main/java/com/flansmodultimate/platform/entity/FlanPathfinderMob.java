package com.flansmodultimate.platform.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;

/** Version boundary for pathfinder-mob synchronized data and custom death loot. */
// The depth comes from the Minecraft entity hierarchy.
@SuppressWarnings("java:S110")
public abstract class FlanPathfinderMob extends PathfinderMob
{
    protected FlanPathfinderMob(EntityType<? extends PathfinderMob> type, Level level)
    {
        super(type, level);
    }

    @Override
    protected final void defineSynchedData(SynchedEntityData.Builder builder)
    {
        super.defineSynchedData(builder);
        defineEntityData(new SynchedDataDefinition(builder));
    }

    /** Shared hook for synchronized data; 1.21 defines it on the builder that this bridge receives. */
    protected void defineEntityData(SynchedDataDefinition data)
    {}

    @Override
    protected final void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit)
    {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        dropEntityDeathLoot(source, recentlyHit);
    }

    protected void dropEntityDeathLoot(DamageSource source, boolean recentlyHit)
    {}

}
