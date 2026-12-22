package com.flansmodultimate.apocalyse.common.entity;

import com.flansmodultimate.config.ModApocalypseConfig;
import com.flansmodultimate.platform.entity.FlanEntity;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import org.jetbrains.annotations.NotNull;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;

public class NukeDropEntity extends FlanEntity
{
    private static final String NBT_EXPLODED_TICKS = "exploded_ticks";
    private static final EntityDataAccessor<Integer> DATA_EXPLODED_TICKS = SynchedEntityData.defineId(NukeDropEntity.class, EntityDataSerializers.INT);

    public NukeDropEntity(EntityType<? extends NukeDropEntity> type, Level level)
    {
        super(type, level);
        setNoGravity(false);
        noCulling = true;
    }

    @Override
    public void tick()
    {
        super.tick();

        int explodedTicks = getExplodedTicks();
        if (explodedTicks > 0)
        {
            setDeltaMovement(0.0D, 0.0D, 0.0D);
            if (!level().isClientSide)
            {
                setExplodedTicks(explodedTicks + 1);
                if (explodedTicks > ModApocalypseConfig.apocalypseNukeVisualTicks())
                    discard();
            }
            return;
        }

        if (!onGround())
        {
            setDeltaMovement(getDeltaMovement().add(0.0D, -0.01D, 0.0D));
            move(MoverType.SELF, getDeltaMovement());
            return;
        }

        if (!level().isClientSide)
            impact(level());
    }

    public int getExplodedTicks()
    {
        return entityData.get(DATA_EXPLODED_TICKS);
    }

    /** Radius in blocks of the blast sphere, zero until the bomb lands. */
    public float getBlastRadius(float partialTick)
    {
        return blastRadius(getExplodedTicks(), partialTick);
    }

    /** How opaque the blast is, fading out over its configured visual lifetime. */
    public float getBlastAlpha(float partialTick)
    {
        return blastAlpha(getExplodedTicks(), partialTick, ModApocalypseConfig.apocalypseNukeVisualTicks());
    }

    static float blastRadius(int explodedTicks, float partialTick)
    {
        if (explodedTicks <= 0)
            return 0F;
        float growth = 1F - 1F / ((explodedTicks + partialTick) / 5F + 1F);
        return growth * growth * 100F;
    }

    static float blastAlpha(int explodedTicks, float partialTick, int lifetime)
    {
        if (explodedTicks <= 0)
            return 0F;
        float progress = Mth.clamp((explodedTicks + partialTick) / lifetime, 0F, 1F);
        return (1F - progress * progress) * 0.5F;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance)
    {
        // The blast grows far beyond the falling bomb's one-block bounding box.
        return true;
    }

    private void setExplodedTicks(int ticks)
    {
        entityData.set(DATA_EXPLODED_TICKS, ticks);
    }

    private void impact(Level level)
    {
        setExplodedTicks(1);
        if (level.isClientSide || !ModApocalypseConfig.apocalypseNukeDropsEnabled())
            return;

        float power = ModApocalypseConfig.apocalypseNukeExplosionPower();
        if (power > 0.0F && level instanceof ServerLevel serverLevel)
            serverLevel.explode(this, getX(), getY(), getZ(), power, false, Level.ExplosionInteraction.MOB);
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_EXPLODED_TICKS, 0);
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        setExplodedTicks(tag.getInt(NBT_EXPLODED_TICKS));
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        tag.putInt(NBT_EXPLODED_TICKS, getExplodedTicks());
    }
}
