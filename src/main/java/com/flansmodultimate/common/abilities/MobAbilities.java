package com.flansmodultimate.common.abilities;

import com.flansmodultimate.api.equipment.AbilityProperties;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.AbilityType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Abilities of living entities other than players. They have the energy and the cooldowns of a player, but no levels of their own:
 * whoever controls them says which level they use. Server thread.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MobAbilities
{
    /** Most ticks that are caught up with, in which the energy fills up and the cooldowns run out. */
    private static final int LONGEST_REST = 24000;

    /** Blocks above the one who leaps from which its goal counts as higher. */
    private static final double CLIMB = 2D;

    private static final Map<LivingEntity, Reserve> RESERVES = new WeakHashMap<>();

    /** The energy of a mob, which is brought up to date whenever it is asked for. */
    private static final class Reserve
    {
        private final AbilityEnergy energy = new AbilityEnergy();
        /** The abilities it can use, with their levels */
        private final Map<AbilityType, Integer> known = new HashMap<>();
        private int tick;

        private Reserve(int tick)
        {
            this.tick = tick;
        }

        private AbilityEnergy at(int now)
        {
            int passed = Mth.clamp(now - tick, 0, LONGEST_REST);
            float refill = passed == 0 ? 0F : AbilityRules.refillScale();
            for (int i = 0; i < passed; i++)
                energy.tick(refill);
            tick = now;
            return energy;
        }
    }

    public static AbilityProperties describe(AbilityType type, int level)
    {
        AbilityBehaviour behaviour = type.getBehaviour();
        double range = behaviour == AbilityBehaviour.LEAP ? type.getLeapReach(level) : type.getRange(level);
        return new AbilityProperties(AbilityProperties.Kind.valueOf(behaviour.name()), level, behaviour.isHeld(), range, type.getAngle(level), type.getTargets(level),
            AbilityRules.cost(type, level, AbilityAlignment.NONE), AbilityRules.cooldownTicks(type.getCooldownTicks(level)));
    }

    /** @return what is about to hit the mob and would be turned back by the ability, or null */
    @Nullable
    public static Entity findThreat(LivingEntity mob, AbilityType type, int level)
    {
        return AbilityPush.findThreat(mob, type, level);
    }

    /** @return the ally that a rescue would help most */
    public static Optional<LivingEntity> findInNeed(LivingEntity mob, AbilityType type, int level)
    {
        return AbilityRescue.inNeed(mob, type, level);
    }

    public static AbilityEnergy getEnergy(LivingEntity mob)
    {
        return RESERVES.computeIfAbsent(mob, entity -> new Reserve(entity.tickCount)).at(mob.tickCount);
    }

    /** @return whether the mob ever had a use for an ability */
    static boolean isUser(LivingEntity mob)
    {
        return RESERVES.containsKey(mob);
    }

    /** @return the sides of the abilities the mob has been seen to have */
    static AbilityAlignment getAlignment(LivingEntity mob)
    {
        AbilityAlignment alignment = AbilityAlignment.NONE;
        Reserve reserve = RESERVES.get(mob);
        if (reserve != null)
            for (Map.Entry<AbilityType, Integer> ability : reserve.known.entrySet())
                alignment = alignment.with(ability.getKey().getSide(), ability.getValue());
        return alignment;
    }

    /** @return whether the mob could begin to use the ability now */
    public static boolean isReady(LivingEntity mob, AbilityType type, int level)
    {
        if (mob.level().isClientSide || mob instanceof Player || level < 1 || level > type.getMaxLevel() || !AbilitySupport.canUse(mob) || !AbilitySupport.canStart(mob, type))
            return false;
        TeamsManager teams = TeamsManager.getInstance();
        if (teams.isPacifism() || type.getBehaviour() == AbilityBehaviour.LEAP && teams.isFlagFlightRestricted(mob)
            || AbilitySupport.isBarredByFlag(mob, type) || EraEnforcement.refuses(mob, type))
            return false;
        AbilityEnergy energy = getEnergy(mob);
        RESERVES.get(mob).known.put(type, level);
        boolean lacking = type.getBehaviour().isHeld() ? energy.isExhausted() : energy.getEnergy() < AbilityRules.cost(type, level, AbilityAlignment.NONE);
        return !lacking && energy.getLock() <= 0 && AbilityRules.waitTicks(energy, type) <= 0;
    }

    /** @return whether a stream of the mob would end in a storm, if it went on for long enough */
    public static boolean isStormReady(LivingEntity mob, AbilityType type, int level)
    {
        return AbilityHolds.isStormReady(type, level, getEnergy(mob), AbilityRules.cost(type, level, AbilityAlignment.NONE), AbilityRules.stormCost(type, AbilityAlignment.NONE));
    }

    /**
     * Makes the mob use the ability as a player would, if it can.
     *
     * @param aim
     *            the point it turns to first, or null for where it looks
     * @param ticks
     *            how long it holds an ability that is held, 0 for as long as its energy lasts
     * @return whether it uses it
     */
    public static boolean use(LivingEntity mob, AbilityType type, int level, @Nullable Vec3 aim, int ticks)
    {
        if (!isReady(mob, type, level))
            return false;
        if (aim != null)
            face(mob, type.getBehaviour() == AbilityBehaviour.LEAP ? leapLook(mob.position(), aim, type.getStrength(level)) : aim.subtract(mob.getEyePosition()));
        if (type.getBehaviour().isHeld())
        {
            boolean charging = (ticks <= 0 || ticks > AbilityHolds.CHARGE_TICKS) && isStormReady(mob, type, level);
            AbilityHolds.start(mob, type, level, 0, Math.max(0, ticks), charging);
            return true;
        }
        if (type.getBehaviour() == AbilityBehaviour.PHASE_WALK && AbilityPhaseWalk.isMarking(mob, type))
        {
            AbilityPhaseWalk.mark(mob, type, level);
            return true;
        }
        if (!AbilitySupport.hasGoal(mob, type, level))
            return false;
        AbilitySupport.cast(mob, type, level);
        AbilityEnergy energy = getEnergy(mob);
        energy.spend(AbilityRules.cost(type, level, AbilityAlignment.NONE));
        energy.startCooldown(type.getShortName(), AbilityRules.cooldownTicks(type.getCooldownTicks(level)));
        energy.lock();
        return true;
    }

    /** The line of sight that makes a leap come down near the goal: looking down shortens it, looking up carries it higher. */
    static Vec3 leapLook(Vec3 from, Vec3 goal, double strength)
    {
        Vec3 way = goal.subtract(from);
        Vec3 flat = new Vec3(way.x, 0D, way.z);
        if (flat.lengthSqr() < 1.0E-4D)
            return new Vec3(0D, 1D, 0D);
        double share = Mth.clamp(flat.length() / AbilityLeap.reach(strength), AbilityLeap.SHORTEST, 1D);
        Vec3 ahead = flat.normalize();
        // Up to something higher, the leap has to rise more than it does by itself.
        if (way.y > CLIMB)
            return ahead.add(0D, Mth.clamp(way.y / flat.length(), 0.2D, 1D), 0D).normalize();
        return ahead.scale(share).add(0D, -Math.sqrt(1D - share * share), 0D);
    }

    private static void face(LivingEntity mob, Vec3 look)
    {
        if (look.lengthSqr() < 1.0E-6D)
            return;
        float yaw = Mth.wrapDegrees((float) Math.toDegrees(Mth.atan2(look.z, look.x)) - 90F);
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setXRot((float) -Math.toDegrees(Mth.atan2(look.y, look.horizontalDistance())));
    }

    static void clear()
    {
        RESERVES.clear();
    }
}
