package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.abilities.AbilitySaberThrow;
import com.flansmodultimate.platform.entity.FlanEntity;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What is to be seen of a blade thrown with an ability: a copy of the weapon that spins through the air. The weapon itself stays with
 * whoever threw it, and {@link AbilitySaberThrow} moves this one on the server.
 */
// Entities are compared by their id, so the added fields need no equals.
@SuppressWarnings("java:S2160")
public class ThrownSaber extends FlanEntity
{
    /** Radians it turns in a tick */
    private static final float SPIN = 0.95F;
    /** Ticks without a move after which it is gone, as nothing guides it any more */
    private static final int LOST_TICKS = 40;

    private static final EntityDataAccessor<ItemStack> DATA_WEAPON = SynchedEntityData.defineId(ThrownSaber.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> DATA_THROWER = SynchedEntityData.defineId(ThrownSaber.class, EntityDataSerializers.INT);

    /** Where the server last had it, client side */
    @Nullable
    private Vec3 goal;
    private Vec3 last = Vec3.ZERO;
    private int still;

    public ThrownSaber(EntityType<? extends ThrownSaber> type, Level level)
    {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public ThrownSaber(Level level, ItemStack weapon, LivingEntity thrower)
    {
        this(FlansModEntities.thrownSaberEntity.get(), level);
        entityData.set(DATA_WEAPON, weapon);
        entityData.set(DATA_THROWER, thrower.getId());
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_WEAPON, ItemStack.EMPTY);
        data.define(DATA_THROWER, -1);
    }

    public ItemStack getWeapon()
    {
        return entityData.get(DATA_WEAPON);
    }

    /** @return the direction the blade points in, in radians around the vertical */
    public float getSpin(float partialTick)
    {
        return (tickCount + partialTick) * SPIN;
    }

    @Override
    protected void lerpEntity(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport)
    {
        // Moved in the next tick, so that it is drawn on the way there.
        goal = new Vec3(x, y, z);
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
        {
            if (goal != null)
                setPos(goal);
            if (level().getEntity(entityData.get(DATA_THROWER)) instanceof LivingEntity thrower)
                AbilitySaberThrow.follow(thrower, this);
            return;
        }
        still = position().equals(last) ? still + 1 : 0;
        last = position();
        if (still > LOST_TICKS)
            discard();
    }

    @Override
    public boolean isPickable()
    {
        return false;
    }

    @Override
    public boolean isPushable()
    {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        // Never saved
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        // Never saved
    }
}
