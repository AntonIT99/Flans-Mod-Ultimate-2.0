package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.abilities.AbilityBoosts.Change;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Carries allies in a flat arc to the caster and sets them down unhurt. At higher levels it puts out fire, frees them from what holds
 * them, brings several at once and shields them. Server side, apart from the path, which the client of a rescued player follows too.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityRescue
{
    /** Share of its health below which an ally is in need, and blocks from the caster from which it is worth to bring it. */
    private static final float NEED = 0.5F;
    private static final double NEED_DISTANCE = 6D;
    /** Blocks from the caster at which the first ally is set down, and how much farther out a whole group stands. */
    private static final double BESIDE = 1.6D;
    private static final double GROUP_BESIDE = 2.4D;
    /** Ticks a flight takes at least, and for each block of the way. */
    private static final double BASE_TICKS = 9D;
    private static final double TICKS_PER_BLOCK = 0.6D;
    /** Ticks at the end in which whoever was carried comes to rest. */
    private static final int SETTLE_TICKS = 3;
    /** Ticks after the flight for which a fall still does no harm. */
    private static final int SOFT_TICKS = 60;
    /** Blocks around the ally within which mobs lose track of them. */
    private static final double FORGET_RANGE = 32D;

    private static final List<Flight> flights = new ArrayList<>();

    private static final class Flight
    {
        private final LivingEntity ally;
        private final Level world;
        private final Path path;
        private int age;

        private Flight(LivingEntity ally, Path path)
        {
            this.ally = ally;
            world = ally.level();
            this.path = path;
        }

        /** @return whether nothing is left to do for the ally */
        private boolean tick()
        {
            age++;
            if (!ally.isAlive() || ally.isRemoved() || ally.level() != world)
                return true;
            ally.resetFallDistance();
            if (age <= path.ticks() + SETTLE_TICKS)
            {
                AbilityVictims.bring(ally, path.at(age));
                return false;
            }
            if (age == path.ticks() + SETTLE_TICKS + 1)
                AbilityVictims.release(ally);
            return age > path.ticks() + SOFT_TICKS || ally.onGround();
        }
    }

    /** The way an ally flies. */
    public record Path(Vec3 from, Vec3 to, int ticks)
    {
        /** @param place which of the allies it is, from 0, and how many there are */
        public static Path of(Vec3 from, Vec3 caster, Vec3 look, int place, int count)
        {
            Vec3 flat = look.multiply(1D, 0D, 1D);
            double ahead = flat.lengthSqr() < 1.0E-4D ? 0D : Math.atan2(flat.z, flat.x);
            double angle = ahead + (count <= 1 ? 0D : (double) place / count * Mth.TWO_PI);
            double out = count <= 3 ? BESIDE : GROUP_BESIDE;
            Vec3 to = caster.add(Math.cos(angle) * out, 0.1D, Math.sin(angle) * out);
            return new Path(from, to, Mth.ceil(BASE_TICKS + from.distanceTo(to) * TICKS_PER_BLOCK));
        }

        /** Where the ally is after this many ticks: in a bow that begins and ends softly. */
        public Vec3 at(double age)
        {
            double time = Mth.clamp(age / ticks, 0D, 1D);
            double run = time * time * (3D - 2D * time);
            return from.lerp(to, run).add(0D, 4D * run * (1D - run) * (1D + from.distanceTo(to) * 0.1D), 0D);
        }
    }

    /** @return the ally most in need of a rescue, with less than half of its health, wherever the caster looks */
    static Optional<LivingEntity> inNeed(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 eyes = caster.getEyePosition();
        float range = type.getRange(level);
        return caster.level()
            .getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                ally -> ally.getHealth() < ally.getMaxHealth() * NEED && ally.distanceTo(caster) <= range && ally.distanceTo(caster) >= NEED_DISTANCE && AbilityTargets.isAlly(ally, caster)
                    && canBring(ally, type, level) && AbilityTargets.isInSight(caster, eyes, ally))
            .stream().min(Comparator.comparingDouble(ally -> ally.getHealth() / ally.getMaxHealth()));
    }

    /** Those a rescue would bring now, the nearest to the line of sight first. Whoever sneaks wants to stay. */
    static List<LivingEntity> allies(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 origin = caster.getEyePosition();
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        return caster.level()
            .getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
                ally -> ally.distanceTo(caster) <= range && AbilityTargets.isAlly(ally, caster) && canBring(ally, type, level) && AbilityTargets.reaches(ally, origin, look, angle)
                    && AbilityTargets.isInSight(caster, origin, ally))
            .stream().sorted(Comparator.comparingDouble(ally -> ally.distanceTo(caster) + (angle >= 180F ? 0D : AbilityTargets.offLine(ally, origin, look)))).limit(type.getTargets(level)).toList();
    }

    private static boolean canBring(LivingEntity ally, AbilityType type, int level)
    {
        if (ally instanceof Player && ally.isShiftKeyDown() || ally.isPassenger() || ally.isVehicle() || AbilityCloak.isFlagCarrier(ally) || AbilityTargets.give(ally) <= 0D)
            return false;
        return type.frees(level) || !AbilityVictims.isHeld(ally) && !AbilityRoots.isRooted(ally);
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        List<LivingEntity> allies = allies(caster, type, level);
        Vec3 look = AbilityTargets.look(caster);
        for (int i = 0; i < allies.size(); i++)
        {
            LivingEntity ally = allies.get(i);
            AbilityVictims.free(ally);
            AbilityRoots.release(ally);
            if (type.quenches(level))
                ally.clearFire();
            float guard = type.getResistance(level);
            if (guard > 0F)
                AbilityBoosts.give(ally, type, level, new Change(0F, 0F, guard), type.getDurationTicks(level), false);
            for (Mob mob : ally.level().getEntitiesOfClass(Mob.class, ally.getBoundingBox().inflate(FORGET_RANGE), mob -> mob.getTarget() == ally))
                AbilityMindTrick.calm(mob, foe -> foe == ally);
            flights.removeIf(flight -> flight.ally == ally);
            flights.add(new Flight(ally, Path.of(ally.position(), caster.position(), look, i, allies.size())));
        }
        AbilityPoints.earnInFight(caster, type);
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, caster.position(), look, new ArrayList<Entity>(allies)), caster);
    }

    static void tick()
    {
        flights.removeIf(Flight::tick);
    }

    static void clear()
    {
        flights.clear();
    }
}
