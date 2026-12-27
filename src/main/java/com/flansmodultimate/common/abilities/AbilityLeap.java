package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A leap along the line of sight. Whoever leaps lands unhurt, however far below that is, and at high levels strikes the ground with a
 * blow that throws back everyone around. Runs on the server; {@link #hasFooting} on either side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityLeap
{
    /** Longest time a leap is followed, which covers a fall from the top of the world. */
    private static final int MAX_TICKS = 400;
    /** Ticks after which someone on the ground has landed rather than not yet taken off. */
    private static final int TAKE_OFF_TICKS = 4;
    /** Ticks a leap lasts at least to end in a blow. */
    private static final int BLOW_TICKS = 8;
    /** Blocks above the ground from which one can still leap, so that it also works right after a jump. */
    private static final double FOOTING = 1.3D;
    /** Share of the strength of the leap that the blow throws with. */
    private static final double BLOW_SHARE = 0.55D;
    /** How much of the blow is left at its edge. */
    private static final double EDGE_SHARE = 0.35D;

    /** How an entity moves through the air, each tick. */
    private static final double GRAVITY = 0.08D;
    private static final double FALL_DRAG = 0.98D;
    private static final double AIR_DRAG = 0.91D;
    /** Share of its strength a leap keeps along the ground at least, however steeply one looks down. */
    static final double SHORTEST = 0.35D;

    private static final List<Flight> flights = new ArrayList<>();

    private static final class Flight
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        private final int level;
        private int age;

        private Flight(LivingEntity caster, AbilityType type, int level)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
        }

        /** @return whether it is over */
        private boolean tick()
        {
            if (++age > MAX_TICKS || !caster.isAlive() || caster.isRemoved() || caster.level() != world || caster.isPassenger() || caster.isFallFlying()
                || caster instanceof Player player && player.getAbilities().flying)
                return true;
            // Counted from tick to tick like this, no fall ever gets long enough to hurt.
            caster.resetFallDistance();
            if (age <= TAKE_OFF_TICKS)
                return false;
            if (caster.isInWater() || caster.isInLava() || caster.onClimbable())
                return true;
            if (!caster.onGround())
                return false;
            if (age >= BLOW_TICKS && type.hasLanding(level))
                land(caster, type, level);
            return true;
        }
    }

    /** Whether the entity has something to push off from: ground close below, water or a ladder. */
    public static boolean hasFooting(LivingEntity caster)
    {
        if (caster.onGround() || caster.isInWater() || caster.onClimbable())
            return true;
        Vec3 feet = caster.position();
        return caster.level().clip(new ClipContext(feet, feet.subtract(0D, FOOTING, 0D), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getType() != HitResult.Type.MISS;
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Vec3 look = AbilityTargets.look(caster);
        Vec3 from = caster.position();
        caster.stopRiding();
        caster.setDeltaMovement(velocity(look, type.getStrength(level)));
        caster.hasImpulse = true;
        // Also tells the client of a player, which moves them.
        caster.hurtMarked = true;
        caster.setOnGround(false);
        flights.removeIf(flight -> flight.caster == caster);
        flights.add(new Flight(caster, type, level));
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, from, look, List.of()), caster);
        AbilityPoints.earnInFight(caster, type);
    }

    /** The speed in blocks per tick a leap of this strength starts with: always upwards, and the more so the higher one looks. */
    static Vec3 velocity(Vec3 look, double strength)
    {
        Vec3 flat = new Vec3(look.x, 0D, look.z);
        double up = 0.4D + strength * 0.26D + Math.max(0D, look.y) * strength * 0.5D;
        // Looking at the ground shortens the leap but does not turn it into a hop on the spot.
        double along = strength * Math.max(look.y < 0D ? SHORTEST : 0D, flat.length());
        return flat.lengthSqr() < 1.0E-6D ? new Vec3(0D, up, 0D) : flat.normalize().scale(along).add(0D, up, 0D);
    }

    /** Blocks a leap of this strength carries someone who looks straight ahead, over level ground. */
    public static double reach(double strength)
    {
        Vec3 velocity = velocity(new Vec3(0D, 0D, 1D), strength);
        double height = 0D;
        double along = 0D;
        while (height >= 0D)
        {
            height += velocity.y;
            along += velocity.z;
            velocity = new Vec3(0D, (velocity.y - GRAVITY) * FALL_DRAG, velocity.z * AIR_DRAG);
        }
        return along;
    }

    private static void land(LivingEntity caster, AbilityType type, int level)
    {
        float range = type.getRange(level);
        Vec3 centre = caster.getBoundingBox().getCenter();
        String sound = type.getEndSound(level);
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(caster, type.getSoundRange(), sound, false);
        PacketHandler.sendToTracking(PacketAbilityCast.landed(caster, type, level, centre), caster);
        for (LivingEntity target : caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range), target -> AbilityTargets.canHarm(target, caster)))
        {
            Vec3 away = target.position().subtract(caster.position());
            double distance = away.length();
            if (distance > range || !AbilityTargets.isInSight(caster, centre, target))
                continue;
            double share = 1D - (1D - EDGE_SHARE) * distance / range;
            double strength = type.getStrength(level) * BLOW_SHARE * share * AbilityTargets.give(target);
            Vec3 flat = new Vec3(away.x, 0D, away.z);
            Vec3 push = (flat.lengthSqr() < 1.0E-4D ? Vec3.ZERO : flat.normalize().scale(strength)).add(0D, 0.2D * AbilityTargets.give(target) + strength * 0.25D, 0D);
            AbilityDamage.strike(target, caster, type, type.getDamage(level) * (float) share, push);
        }
    }

    static void tick()
    {
        // A blow can kill, and what dies can start other things while this runs.
        for (Flight flight : List.copyOf(flights))
            if (flight.tick())
                flights.remove(flight);
    }

    static void clear()
    {
        flights.clear();
    }
}
