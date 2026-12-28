package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.Bullet;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import org.jetbrains.annotations.Nullable;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A shell in front of the caster, and at high levels all around, that stops what comes in from outside until it has taken too many
 * hits. One that was held for long enough and still stands bursts outwards at the end, from a level on.
 */
public final class AbilityBarrier implements AbilityStream, BarrierKeeper
{
    /** Farthest a projectile is looked for, as fast ones cross many blocks in a tick. */
    private static final double PROJECTILE_SEARCH = 6D;
    /** How much of its speed a projectile keeps when it bounces off. */
    private static final double BOUNCE = 0.25D;
    /** Damage of a blast that counts as one hit. */
    private static final float BLAST_PER_HIT = 8F;
    /** Projectile mass in grams that counts as one hit, and how slowly the hits grow with it. */
    private static final double MASS_PER_HIT = 12D;
    private static final double MASS_GROWTH = 0.4D;
    /** Ticks a barrier has to stand for before it can burst. */
    private static final int BURST_AFTER = 20;
    /** Hits shown to the clients per tick. */
    private static final int MOST_SHOWN = 3;
    private static final double POINTS_PER_HIT = 0.5D;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private final BarrierShells.Shell shell;
    private float left;
    private int age;
    private int shown;
    /** The place and time of the last blast, which reaches many but is one hit */
    private Vec3 lastBlast = Vec3.ZERO;
    private long lastBlastTime = -1L;

    AbilityBarrier(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
        left = type.getHits(level);
        shell = BarrierShells.raise(caster, type.getRadius(level), type.getAngle(level), this);
    }

    @Override
    public void tick(int age)
    {
        this.age = age;
        shown = 0;
        double search = (type.getRadius(level) + PROJECTILE_SEARCH) * 2D;
        Vec3 centre = shell.centre();
        for (Entity entity : caster.level().getEntities(caster, AABB.ofSize(centre, search, search, search), AbilityBarrier::isStopped))
        {
            BarrierShells.Meeting meeting = BarrierShells.meet(caster.level(), entity.position(), entity.getDeltaMovement());
            if (meeting == null || meeting.shell() != shell)
                continue;
            throwOff(entity, meeting.at(), centre);
            take(meeting.at(), 1F, ownerOf(entity));
        }
    }

    /** Bullets of this mod end at the barrier themselves. */
    static boolean isStopped(Entity entity)
    {
        if (entity instanceof Grenade grenade)
            return grenade.canBeTurned();
        return entity instanceof Projectile && !(entity instanceof Bullet) && !(entity instanceof FishingHook);
    }

    /** @return who shot or threw something that is stopped */
    @Nullable
    static Entity ownerOf(Entity entity)
    {
        return entity instanceof Projectile projectile ? projectile.getOwner() : ((Grenade) entity).getOwner().orElse(null);
    }

    static void throwOff(Entity entity, Vec3 at, Vec3 centre)
    {
        if (entity instanceof AbstractHurtingProjectile)
        {
            entity.discard();
            return;
        }
        Vec3 outwards = at.subtract(centre).normalize();
        Vec3 motion = entity.getDeltaMovement();
        entity.setPos(at);
        entity.setDeltaMovement(motion.subtract(outwards.scale(2D * motion.dot(outwards))).scale(BOUNCE));
        entity.hasImpulse = true;
        entity.hurtMarked = true;
    }

    @Override
    public void take(Vec3 at, float weight, @Nullable Entity attacker)
    {
        left -= weight;
        if (attacker instanceof LivingEntity living && AbilityTargets.canHarm(living, caster))
            AbilityPoints.earn(caster, living, type, (float) (weight * POINTS_PER_HIT));
        if (shown++ >= MOST_SHOWN)
            return;
        PacketHandler.sendToTracking(PacketAbilityCast.absorbed(caster, type, level, at, getShareLeft()), caster);
    }

    private float getShareLeft()
    {
        return Math.max(0F, left / type.getHits(level));
    }

    @Override
    public boolean isInterrupted()
    {
        return left <= 0F;
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return List.of();
    }

    @Override
    public void end()
    {
        BarrierShells.lower(shell);
        if (left <= 0F)
        {
            PacketHandler.sendToTracking(PacketAbilityCast.shattered(caster, type, level, shell.centre()), caster);
            AbilitySupport.play(caster, type, type.getBreakSound(level));
        }
        else if (type.throwsAtEnd(level) && age >= BURST_AFTER && AbilitySupport.canUse(caster) && !AbilityVictims.isHeld(caster))
        {
            AbilityPush.cast(caster, type, level);
            AbilitySupport.play(caster, type, type.getThrowSound(level));
        }
    }

    /** How many hits a shot counts as: one for a rifle round, and a dozen or so for the shell of a tank. */
    public static float weigh(@Nullable FiredShot shot)
    {
        return shot == null ? 1F : weigh(shot.getProjectileMass());
    }

    static float weigh(double grams)
    {
        return (float) Math.max(1D, Math.pow(Math.max(0D, grams) / MASS_PER_HIT, MASS_GROWTH));
    }

    /** Server side: whether a barrier keeps this blast from the entity, which costs it hits by the damage. */
    public static boolean stopsBlast(LivingEntity entity, DamageSource source, float amount)
    {
        Vec3 at = source.getSourcePosition();
        if (at == null || !source.is(DamageTypeTags.IS_EXPLOSION))
            return false;
        return stopsBlast(entity, at, amount, source.getEntity());
    }

    /** The same for a blast at a known point. */
    public static boolean stopsBlast(LivingEntity entity, Vec3 at, float amount, @Nullable Entity attacker)
    {
        BarrierShells.Shell shell = BarrierShells.against(entity, at);
        if (shell == null)
            return false;
        shell.takeBlast(at, amount, attacker);
        return true;
    }

    /** Whether a barrier stands between the entity and a blast at the point. Server side. */
    public static boolean isGuarded(LivingEntity entity, Vec3 at)
    {
        return BarrierShells.against(entity, at) != null;
    }

    @Override
    public void takeBlast(Vec3 at, float amount, @Nullable Entity attacker)
    {
        long time = caster.level().getGameTime();
        if (time == lastBlastTime && at.equals(lastBlast))
            return;
        lastBlast = at;
        lastBlastTime = time;
        Vec3 centre = shell.centre();
        take(centre.add(at.subtract(centre).normalize().scale(type.getRadius(level))), Math.max(1F, amount / BLAST_PER_HIT), attacker);
    }
}
