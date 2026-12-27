package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lifts those in front of the caster by their throats and crushes them, and at high levels hurls them away in the end. A wound of the
 * caster sets them free, and so does getting out of their sight.
 */
final class AbilityChoke implements AbilityStream
{
    private static final int AIM_TICKS = 3;
    private static final int SIGHT_TICKS = 5;
    private static final int STRIKE_TICKS = 10;
    private static final float TICKS_PER_SECOND = 20F;
    /** How much farther than it reaches out the grip holds on. */
    private static final double HOLD_ON = 1.4D;
    /** Least share of a push somebody has to take to be lifted. */
    private static final double LEAST_GIVE = 0.05D;

    private final LivingEntity caster;
    private final AbilityType type;
    private final int level;
    private final AbilityFocus focus;
    private final List<LivingEntity> victims = new ArrayList<>();
    private List<AbilityLink> links = List.of();
    /** Whether it had somebody, after which it ends with the last of them */
    private boolean seized;

    AbilityChoke(LivingEntity caster, AbilityType type, int level)
    {
        this.caster = caster;
        this.type = type;
        this.level = level;
        focus = new AbilityFocus(caster);
    }

    @Override
    public void tick(int age)
    {
        if (focus.isLost())
            return;
        if (!seized && (age - 1) % AIM_TICKS == 0)
            seize();
        victims.removeIf(victim ->
        {
            if (holdsOn(victim, age))
                return false;
            AbilityVictims.release(victim);
            return true;
        });
        for (LivingEntity victim : victims)
            AbilityVictims.hold(victim, type.getLiftHeight(level));
        links = victims.stream().map(victim -> new AbilityLink(caster.getId(), victim.getId(), false)).toList();
        if (age % STRIKE_TICKS == 0)
            for (LivingEntity victim : List.copyOf(victims))
                AbilityDamage.strike(victim, caster, type, type.getDamage(level) * STRIKE_TICKS / TICKS_PER_SECOND, Vec3.ZERO);
    }

    @Override
    public boolean isInterrupted()
    {
        return focus.isBroken() || seized && victims.isEmpty();
    }

    @Override
    public List<AbilityLink> getLinks()
    {
        return links;
    }

    private void seize()
    {
        Vec3 origin = caster.getEyePosition();
        Vec3 look = AbilityTargets.look(caster);
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        List<LivingEntity> found = new ArrayList<>(caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
            target -> AbilityTargets.nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && canSeize(target) && AbilityTargets.reaches(target, origin, look, angle)
                && AbilityTargets.isInSight(caster, origin, target)));
        found.sort(Comparator.comparingDouble(target -> target.distanceTo(caster) * 0.5D + AbilityTargets.offLine(target, origin, look)));
        victims.addAll(found.subList(0, Math.min(type.getTargets(level), found.size())));
        seized = !victims.isEmpty();
        for (LivingEntity victim : victims)
        {
            victim.setLastHurtByMob(caster);
            if (caster instanceof Player player)
                victim.setLastHurtByPlayer(player);
        }
    }

    private boolean canSeize(LivingEntity target)
    {
        return AbilityTargets.canHarm(target, caster) && AbilityVictims.canHold(target) && !AbilityVictims.isHeld(target) && AbilityTargets.give(target) >= LEAST_GIVE
            && !BarrierShells.isShielded(target, caster.getEyePosition());
    }

    private boolean holdsOn(LivingEntity victim, int age)
    {
        if (!victim.isAlive() || victim.level() != caster.level() || !AbilityTargets.canHarm(victim, caster) || victim.distanceTo(caster) > type.getRange(level) * HOLD_ON)
            return false;
        return age % SIGHT_TICKS != 0 || AbilityTargets.isInSight(caster, caster.getEyePosition(), victim);
    }

    @Override
    public void end()
    {
        boolean hurls = type.throwsAtEnd(level) && !focus.isBroken() && AbilitySupport.canUse(caster) && !AbilityVictims.isHeld(caster);
        Vec3 look = AbilityTargets.look(caster);
        if (hurls && !victims.isEmpty())
            AbilitySupport.play(caster, type, type.getThrowSound(level));
        for (LivingEntity victim : victims)
        {
            AbilityVictims.release(victim);
            if (!hurls || !victim.isAlive())
                continue;
            Vec3 velocity = look.scale(type.getStrength(level) * AbilityTargets.give(victim)).add(0D, 0.2D, 0D);
            victim.setDeltaMovement(velocity);
            victim.hasImpulse = true;
            victim.hurtMarked = true;
            AbilityImpacts.watch(victim, caster, type, level, velocity);
        }
        victims.clear();
    }
}
