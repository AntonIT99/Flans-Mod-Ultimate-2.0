package com.flansmodultimate.common.abilities;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Where barriers stand. They stop what comes in from outside and let out what comes from inside. A client keeps those it draws, so that
 * a shot ends at them there too.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BarrierShells
{
    /** Blocks before the shell at which something that meets it stops, so that a blast there counts as outside. */
    private static final double GAP = 0.1D;

    private static final List<Shell> SERVER = new ArrayList<>();
    private static final List<Shell> CLIENT = new ArrayList<>();

    /** A part of a sphere around its caster, or all of it from 180 degrees on. */
    public static final class Shell
    {
        @Getter
        private final LivingEntity caster;
        private final double radius;
        private final float angle;
        /** What it belongs to on the server, null on a client */
        @Nullable
        private final BarrierKeeper keeper;

        private Shell(LivingEntity caster, double radius, float angle, @Nullable BarrierKeeper keeper)
        {
            this.caster = caster;
            this.radius = radius;
            this.angle = angle;
            this.keeper = keeper;
        }

        public Vec3 centre()
        {
            return centreOf(caster);
        }

        boolean contains(Vec3 point)
        {
            return point.distanceTo(centre()) < radius - GAP * 0.5D;
        }

        private boolean covers(Vec3 point)
        {
            return BarrierShells.covers(point, centre(), AbilityTargets.look(caster), angle);
        }

        /** Takes a hit of this weight at the point. Does nothing on a client. */
        public void take(Vec3 at, float weight, @Nullable Entity attacker)
        {
            if (keeper != null)
                keeper.take(at, weight, attacker);
        }

        void takeBlast(Vec3 at, float amount, @Nullable Entity attacker)
        {
            if (keeper != null)
                keeper.takeBlast(at, amount, attacker);
        }

        private boolean wards()
        {
            return keeper == null || keeper.wards();
        }

        private boolean stopsBlasts()
        {
            return keeper == null || keeper.stopsBlasts();
        }
    }

    /** Something met a barrier. */
    public record Meeting(Shell shell, Vec3 at)
    {}

    public static Vec3 centreOf(Entity caster)
    {
        return new Vec3(caster.getX(), caster.getY() + caster.getBbHeight() * 0.55D, caster.getZ());
    }

    static boolean covers(Vec3 point, Vec3 centre, Vec3 look, float angle)
    {
        return angle >= 180F || AbilityTargets.isInCone(point, centre, look, angle);
    }

    /** Raises a barrier on the side the caster is on. */
    public static Shell raise(LivingEntity caster, double radius, float angle, @Nullable BarrierKeeper keeper)
    {
        Shell shell = new Shell(caster, radius, angle, keeper);
        shells(caster.level()).add(shell);
        return shell;
    }

    public static void lower(Shell shell)
    {
        shells(shell.caster.level()).remove(shell);
    }

    private static List<Shell> shells(Level level)
    {
        return level.isClientSide ? CLIENT : SERVER;
    }

    /** @return the first barrier this way from outside to inside meets, or null. Either side. */
    @Nullable
    public static Meeting meet(Level level, Vec3 from, Vec3 motion)
    {
        return meet(level, from, motion, shell -> true);
    }

    @Nullable
    private static Meeting meet(Level level, Vec3 from, Vec3 motion, Predicate<Shell> which)
    {
        Meeting first = null;
        double nearest = Double.MAX_VALUE;
        for (Shell shell : shells(level))
        {
            boolean gone = shell.caster.level() != level || shell.caster.isRemoved();
            Vec3 at = gone || !which.test(shell) ? null : entry(from, motion, shell.centre(), shell.radius);
            if (at == null || !shell.covers(at) || at.distanceToSqr(from) >= nearest)
                continue;
            nearest = at.distanceToSqr(from);
            first = new Meeting(shell, at.subtract(motion.normalize().scale(Math.min(GAP, at.distanceTo(from)))));
        }
        return first;
    }

    /** @return where the way from here along the motion comes into the sphere from outside, or null */
    @Nullable
    static Vec3 entry(Vec3 from, Vec3 motion, Vec3 centre, double radius)
    {
        return from.distanceTo(centre) <= radius - GAP * 1.5D ? null : AbilityPush.meetingPoint(from, motion, centre, radius);
    }

    /** Whether a barrier that keeps abilities off stands between the point and the entity. */
    static boolean isShielded(LivingEntity target, Vec3 from)
    {
        return meet(target.level(), from, target.getBoundingBox().getCenter().subtract(from), Shell::wards) != null;
    }

    /** Whether something stops the lightning on its way from the point to the entity, which then takes it in. Server side. */
    static boolean stopsLightning(LivingEntity target, Vec3 from, LivingEntity attacker)
    {
        Meeting meeting = meet(target.level(), from, target.getBoundingBox().getCenter().subtract(from), Shell::stopsBlasts);
        if (meeting == null)
            return false;
        if (meeting.shell().keeper != null)
            meeting.shell().keeper.takeLightning(meeting.at(), attacker);
        return true;
    }

    /** @return the barrier that keeps a blast at the point from the entity, or null. Server side. */
    @Nullable
    static Shell against(LivingEntity target, Vec3 blast)
    {
        Vec3 body = target.getBoundingBox().getCenter();
        for (Shell shell : SERVER)
            if (shell.stopsBlasts() && shell.caster.level() == target.level() && shell.contains(body) && !shell.contains(blast) && shell.covers(blast))
                return shell;
        return null;
    }

    static void clear()
    {
        SERVER.clear();
    }

    public static void clearClient()
    {
        CLIENT.clear();
    }
}
