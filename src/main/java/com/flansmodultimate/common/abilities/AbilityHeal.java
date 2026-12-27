package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Gives the caster health back and, from a level on, also the allies around them, the worst wounded first. Damage breaks it off. */
final class AbilityHeal implements AbilityStream
{
    private static final int HEAL_TICKS = 10;
    private static final float TICKS_PER_SECOND = 20F;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private List<AbilityLink> links = List.of();
    private float lastHealth;
    private boolean interrupted;

    AbilityHeal(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
        lastHealth = AbilityDamage.health(caster);
    }

    @Override
    public void tick(int age)
    {
        // Extra health that runs out by itself is no wound.
        if (caster.hurtTime > 0 && AbilityDamage.health(caster) < lastHealth - 0.01F)
        {
            interrupted = true;
            return;
        }
        if ((age - 1) % HEAL_TICKS == 0)
            aim();
        if (age % HEAL_TICKS == 0)
            heal();
        lastHealth = AbilityDamage.health(caster);
    }

    @Override
    public boolean isInterrupted()
    {
        return interrupted;
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return links;
    }

    private static boolean isWounded(LivingEntity entity)
    {
        return entity.getHealth() < entity.getMaxHealth();
    }

    private void aim()
    {
        float range = type.getAllyRange(level);
        int allies = type.getTargets(level) - 1;
        if (range <= 0F || allies <= 0)
            return;
        List<LivingEntity> found = new ArrayList<>(caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(caster.blockPosition()).inflate(range),
            target -> target.distanceTo(caster) <= range && isWounded(target) && AbilityTargets.isAlly(target, caster)));
        found.sort(Comparator.comparingDouble(target -> target.getHealth() / target.getMaxHealth()));
        links = found.stream().limit(allies).map(target -> new AbilityLink(caster.getId(), target.getId(), false)).toList();
    }

    private void heal()
    {
        float amount = type.getHeal(level) * HEAL_TICKS / TICKS_PER_SECOND;
        heal(caster, amount);
        for (AbilityLink link : links)
            if (caster.level().getEntity(link.to()) instanceof LivingEntity ally && ally.isAlive())
                heal(ally, amount);
    }

    private void heal(LivingEntity target, float amount)
    {
        float before = target.getHealth();
        target.heal(amount);
        AbilityPoints.earn(caster, target, type, target.getHealth() - before);
    }
}
