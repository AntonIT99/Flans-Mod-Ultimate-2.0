package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/**
 * Catches shots with the open hand and turns them into energy, from a level on lightning and blasts too. What was gathered leaves the
 * hand in one blast at the end, from a level on; more than the caster can take ends it. Server side.
 */
public final class AbilityTutaminis implements AbilityStream, BarrierKeeper
{
    /** Farthest a projectile is looked for, as fast ones cross many blocks in a tick. */
    private static final double PROJECTILE_SEARCH = 6D;
    /** Damage of a blast that counts as one hit. */
    private static final float BLAST_PER_HIT = 8F;
    /** Hits every aim of a lightning counts as. */
    private static final float LIGHTNING_WEIGHT = 0.35F;
    /** Hits shown to the clients per tick. */
    private static final int MOST_SHOWN = 3;
    private static final double POINTS_PER_HIT = 0.5D;
    /** Degrees to either side the blast at the end reaches. */
    public static final float BLAST_ANGLE = 24F;
    /** Share of the damage and the strength a blast of a single hit has. */
    private static final float LEAST_BLAST = 0.25F;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private final BarrierShells.Shell shell;
    private float gathered;
    private int shown;
    private Vec3 lastBlast = Vec3.ZERO;
    private long lastBlastTime = -1L;

    AbilityTutaminis(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
        shell = BarrierShells.raise(caster, type.getRadius(level), type.getAngle(level), this);
    }

    @Override
    public void tick(int age)
    {
        shown = 0;
        double search = (type.getRadius(level) + PROJECTILE_SEARCH) * 2D;
        Vec3 centre = shell.centre();
        for (Entity entity : caster.level().getEntities(caster, AABB.ofSize(centre, search, search, search), AbilityBarrier::isStopped))
        {
            BarrierShells.Meeting meeting = BarrierShells.meet(caster.level(), entity.position(), entity.getDeltaMovement());
            if (meeting == null || meeting.shell() != shell)
                continue;
            Entity owner = AbilityBarrier.ownerOf(entity);
            // A grenade holds no energy yet that could be taken from it.
            if (entity instanceof Grenade)
                AbilityBarrier.throwOff(entity, meeting.at(), centre);
            else
                entity.discard();
            take(meeting.at(), 1F, owner);
        }
    }

    @Override
    public void take(Vec3 at, float weight, @Nullable Entity attacker)
    {
        gathered += weight;
        if (attacker instanceof LivingEntity living && AbilityTargets.canHarm(living, caster))
            AbilityPoints.earn(caster, living, type, (float) (weight * POINTS_PER_HIT));
        AbilityEnergy energy = type.getEnergyPerHit(level) > 0F ? AbilityLight.energy(caster) : null;
        if (energy != null)
            energy.setEnergy(energy.getEnergy() + type.getEnergyPerHit(level) * weight);
        if (shown++ < MOST_SHOWN)
            PacketHandler.sendToTracking(PacketAbilityCast.absorbed(caster, type, level, at, share()), caster);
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

    @Override
    public void takeLightning(Vec3 at, LivingEntity attacker)
    {
        take(at, LIGHTNING_WEIGHT, attacker);
    }

    @Override
    public boolean wards()
    {
        return false;
    }

    @Override
    public boolean stopsBlasts()
    {
        return type.catchesLightning(level);
    }

    /** How much of what the caster can take was gathered, from 0 to 1. */
    private float share()
    {
        return Math.min(1F, gathered / type.getHits(level));
    }

    @Override
    public boolean isInterrupted()
    {
        return gathered >= type.getHits(level);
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
        if (type.throwsAtEnd(level) && gathered >= 1F && AbilitySupport.canUse(caster) && !AbilityVictims.isHeld(caster))
            blast();
        else if (isInterrupted())
        {
            PacketHandler.sendToTracking(PacketAbilityCast.shattered(caster, type, level, shell.centre()), caster);
            AbilitySupport.play(caster, type, type.getBreakSound(level));
        }
    }

    /** @return the share of the damage and the strength for what was gathered */
    static float blastShare(float share)
    {
        return LEAST_BLAST + (1F - LEAST_BLAST) * Math.max(0F, Math.min(1F, share));
    }

    private void blast()
    {
        Vec3 origin = caster.getEyePosition();
        Vec3 look = AbilityTargets.look(caster);
        float range = type.getRange(level);
        float power = blastShare(share());
        List<LivingEntity> targets = caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && AbilityTargets.canHarm(target, caster)
                && AbilityTargets.reaches(target, origin, look, BLAST_ANGLE) && AbilityTargets.isInSight(caster, origin, target))
            .stream().sorted(Comparator.comparingDouble(caster::distanceToSqr)).limit(type.getTargets(level)).toList();
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, origin, look, List.copyOf(targets)), caster);
        AbilitySupport.play(caster, type, type.getThrowSound(level));
        for (LivingEntity target : targets)
        {
            if (BarrierShells.stopsLightning(target, origin, caster))
                continue;
            Vec3 push = look.scale(type.getStrength(level) * power * AbilityTargets.give(target)).add(0D, 0.2D * power, 0D);
            AbilityDamage.strike(target, caster, type, type.getDamage(level) * power, push);
            AbilityImpacts.watch(target, caster, type, level, push);
        }
    }
}
