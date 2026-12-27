package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Draws the life out of those in front of the caster, and at high levels out of everyone around, and gives the caster a share of it.
 * Whoever uses abilities loses energy as well.
 */
final class AbilityDrain implements AbilityStream
{
    private static final int AIM_TICKS = 4;
    private static final int STRIKE_TICKS = 10;
    private static final float TICKS_PER_SECOND = 20F;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private List<LivingEntity> victims = List.of();
    private List<AbilityLink> links = List.of();

    AbilityDrain(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
    }

    @Override
    public void tick(int age)
    {
        if ((age - 1) % AIM_TICKS == 0)
            aim();
        if (age % STRIKE_TICKS == 0)
            drain();
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return links;
    }

    private void aim()
    {
        Vec3 origin = caster.getEyePosition();
        Vec3 look = AbilityTargets.look(caster);
        float angle = type.getAngle(level);
        float range = type.getRange(level);
        List<LivingEntity> found = new ArrayList<>(caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && AbilityTargets.canHarm(target, caster)
                && AbilityTargets.reaches(target, origin, look, angle) && AbilityTargets.isInSight(caster, origin, target)));
        // Whoever is drained already stays so while they are within reach, so that the threads do not jump about.
        found.sort(Comparator.comparingDouble(target -> target.distanceTo(caster) + (angle >= 180F ? 0D : AbilityTargets.offLine(target, origin, look)) - (victims.contains(target) ? 2D : 0D)));
        List<LivingEntity> reached = new ArrayList<>();
        List<AbilityLink> next = new ArrayList<>();
        for (LivingEntity target : found.subList(0, Math.min(found.size(), type.getTargets(level))))
        {
            boolean blocked = BarrierShells.isShielded(target, origin);
            if (!blocked)
                reached.add(target);
            next.add(new AbilityLink(caster.getId(), target.getId(), blocked));
        }
        victims = reached;
        links = next;
    }

    private void drain()
    {
        float damage = type.getDamage(level) * STRIKE_TICKS / TICKS_PER_SECOND;
        float loss = type.getEnergyLoss(level) * STRIKE_TICKS / TICKS_PER_SECOND;
        float taken = 0F;
        for (LivingEntity victim : victims)
        {
            if (!victim.isAlive() || victim.level() != caster.level())
                continue;
            taken += AbilityDamage.strike(victim, caster, type, damage, Vec3.ZERO);
            AbilityEnergy energy = loss > 0F ? AbilityLight.energy(victim) : null;
            if (energy != null)
            {
                energy.spend(Math.min(loss, energy.getEnergy()));
                if (victim instanceof ServerPlayer player)
                    AbilitySupport.sendEnergy(player);
            }
        }
        if (taken > 0F)
            caster.heal(taken * type.getLifeShare(level));
    }
}
