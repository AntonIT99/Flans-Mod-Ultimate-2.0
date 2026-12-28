package com.flansmodultimate.common.entity;

import com.flansmodultimate.common.abilities.AbilityProjection;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.platform.entity.FlanPathfinderMob;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * An image of somebody that an ability made: it looks like them, keeps its place beside them, and draws those who are after them. A few
 * hits, or the end of its time, and it is gone. {@link AbilityProjection} decides what it does. Never saved.
 */
// The depth comes from the Minecraft entity hierarchy.
@SuppressWarnings("java:S110")
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class ProjectedImage extends FlanPathfinderMob implements OwnableEntity
{
    /** Attribute with which it walks as fast as a player */
    private static final double SPEED = 0.32D;
    private static final double CHARGE = 1.18D;

    private static final EntityDataAccessor<Integer> DATA_CASTER = SynchedEntityData.defineId(ProjectedImage.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_LEVEL = SynchedEntityData.defineId(ProjectedImage.class, EntityDataSerializers.INT);

    /** Whom it looks like, server side; it goes when this is not set */
    @Getter
    @Nullable
    private LivingEntity caster;
    @Getter
    @Nullable
    private AbilityType ability;
    /** Its place in the line beside the caster */
    @Getter
    private int place;
    private int ticksLeft;
    private float hitsLeft;
    private int hitAt = -1;

    public ProjectedImage(EntityType<? extends ProjectedImage> type, Level level)
    {
        super(type, level);
        setSilent(true);
    }

    public static AttributeSupplier.Builder createAttributes()
    {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, SPEED).add(Attributes.ATTACK_DAMAGE, 1D).add(Attributes.FOLLOW_RANGE, 32D).add(Attributes.KNOCKBACK_RESISTANCE, 0.6D);
    }

    /** Server side, before it joins the world. */
    public void show(LivingEntity whom, AbilityType type, int level, int beside)
    {
        caster = whom;
        ability = type;
        place = beside;
        ticksLeft = type.getDurationTicks(level);
        hitsLeft = type.getHits(level);
        entityData.set(DATA_CASTER, whom.getId());
        entityData.set(DATA_LEVEL, level);
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        data.define(DATA_CASTER, -1);
        data.define(DATA_LEVEL, 1);
    }

    @Override
    protected void registerGoals()
    {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, CHARGE, true));
    }

    /** @return the level of the ability that made it. Either side. */
    public int getAbilityLevel()
    {
        return entityData.get(DATA_LEVEL);
    }

    /** @return whom it looks like, or null while this side does not know them */
    @Nullable
    public LivingEntity getOriginal()
    {
        if (caster != null)
            return caster;
        return level().getEntity(entityData.get(DATA_CASTER)) instanceof LivingEntity living ? living : null;
    }

    /** Unlike a monster, a mob of this kind does not move its arm by itself. */
    @Override
    public void aiStep()
    {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    public void tick()
    {
        super.tick();
        if (level().isClientSide)
            return;
        if (caster == null || ability == null || --ticksLeft <= 0 || !caster.isAlive() || caster.isRemoved() || caster.level() != level())
        {
            vanish();
            return;
        }
        AbilityProjection.guide(this, caster, ability, getAbilityLevel());
    }

    /** It goes in a last glimmer. Server side. */
    public void vanish()
    {
        if (isRemoved())
            return;
        AbilityProjection.fade(this);
        discard();
    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount)
    {
        if (level().isClientSide || isRemoved())
            return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
        {
            vanish();
            return true;
        }
        // Fire, falls and the like find nothing to hurt.
        Entity attacker = source.getEntity();
        if (attacker == null || caster == null || ability == null || attacker == caster || attacker instanceof LivingEntity living && FriendlyFireRules.spares(caster, living))
            return false;
        // All pellets of a shot are one hit.
        if (hitAt == tickCount)
            return true;
        hitAt = tickCount;
        hitsLeft -= 1F;
        level().broadcastDamageEvent(this, source);
        Vec3 from = source.getSourcePosition();
        AbilityProjection.struck(this, ability, getAbilityLevel(), from == null ? position() : from, Math.max(0F, hitsLeft / ability.getHits(getAbilityLevel())));
        if (hitsLeft <= 0F)
            vanish();
        return true;
    }

    @Override
    public boolean doHurtTarget(@NotNull Entity target)
    {
        return caster != null && ability != null && target instanceof LivingEntity living && AbilityProjection.strike(this, living, caster, ability, getAbilityLevel());
    }

    @Override
    @Nullable
    public UUID getOwnerUUID()
    {
        return caster == null ? null : caster.getUUID();
    }

    @Override
    @Nullable
    public LivingEntity getOwner()
    {
        return caster;
    }

    /** It is on the side of its caster. */
    @Override
    public boolean isAlliedTo(@NotNull Entity entity)
    {
        return caster == null ? super.isAlliedTo(entity) : entity == caster || caster.isAlliedTo(entity);
    }

    @Override
    public boolean isPushable()
    {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer)
    {
        return false;
    }

    @Override
    public boolean shouldBeSaved()
    {
        return false;
    }
}
