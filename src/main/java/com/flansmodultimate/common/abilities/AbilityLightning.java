package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.guns.MeleeBlocking;
import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * A stream of lightning from the hands of the caster. It takes whoever stands near the line of sight, jumps on from them to others
 * close by, and ends at a blade raised against it.
 */
final class AbilityLightning implements AbilityStream
{
    private static final int AIM_TICKS = 4;
    private static final int STRIKE_TICKS = 10;
    private static final float TICKS_PER_SECOND = 20F;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private final List<LivingEntity> struck = new ArrayList<>();
    private List<AbilityLink> links = List.of();

    AbilityLightning(LivingEntity caster, AbilityType type, int level)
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
            strike();
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return links;
    }

    private void aim()
    {
        struck.clear();
        List<AbilityLink> found = new ArrayList<>();
        List<LivingEntity> reached = new ArrayList<>();
        Vec3 origin = caster.getEyePosition();
        Vec3 look = AbilityTargets.look(caster);
        float angle = type.getAngle(level);
        float range = type.getRange(level);
        int most = type.getTargets(level);

        List<LivingEntity> direct = around(origin, range, target -> AbilityTargets.reaches(target, origin, look, angle) && AbilityTargets.isInSight(caster, origin, target));
        direct.sort(Comparator.comparingDouble(target -> target.distanceTo(caster) + AbilityTargets.offLine(target, origin, look)));
        for (LivingEntity target : direct.subList(0, Math.min(most, direct.size())))
            reach(caster, target, reached, found);

        // What is left of the number of targets is reached by jumps, first from those hit first.
        float jump = type.getJumpRange(level);
        for (int i = 0; jump > 0F && i < struck.size() && reached.size() < most; i++)
        {
            LivingEntity from = struck.get(i);
            Vec3 centre = from.getBoundingBox().getCenter();
            List<LivingEntity> next = around(centre, jump, target -> !reached.contains(target) && AbilityTargets.isInSight(from, centre, target));
            next.sort(Comparator.comparingDouble(target -> target.distanceToSqr(from)));
            for (LivingEntity target : next.subList(0, Math.min(most - reached.size(), next.size())))
                reach(from, target, reached, found);
        }
        links = found;
    }

    private List<LivingEntity> around(Vec3 centre, float range, Predicate<LivingEntity> filter)
    {
        return new ArrayList<>(caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(centre, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), centre).distanceTo(centre) <= range && AbilityTargets.canHarm(target, caster) && filter.test(target)));
    }

    private void reach(LivingEntity from, LivingEntity target, List<LivingEntity> reached, List<AbilityLink> found)
    {
        reached.add(target);
        boolean blocked = MeleeBlocking.meetsDeflectingBlock(target, target.position().subtract(from.position())) || BarrierShells.stopsLightning(target, from.getBoundingBox().getCenter(), caster);
        if (!blocked)
            struck.add(target);
        found.add(new AbilityLink(from.getId(), target.getId(), blocked));
    }

    private void strike()
    {
        float damage = type.getDamage(level) * STRIKE_TICKS / TICKS_PER_SECOND;
        float strength = type.getStrength(level);
        for (LivingEntity target : struck)
        {
            if (!target.isAlive() || target.level() != caster.level())
                continue;
            Vec3 away = target.position().subtract(caster.position()).multiply(1D, 0D, 1D);
            double give = AbilityTargets.give(target);
            Vec3 push = strength <= 0F || away.lengthSqr() < 1.0E-4D ? Vec3.ZERO : away.normalize().scale(strength * give).add(0D, strength * 0.25D * give, 0D);
            AbilityDamage.strike(target, caster, type, damage, push);
        }
    }
}
