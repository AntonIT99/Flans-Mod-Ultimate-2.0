package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.entity.FriendlyFireRules;
import com.flansmodultimate.common.guns.FiredShot;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.OptionalDouble;

/**
 * Lets Flan's rounds meet the tanks, planes, lorries and guns of Tracks &amp; Rivets plate by plate: the target decides with its own armour whether
 * the round bounces, stops or goes through and what it wrecks inside.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TankHits
{
    /** How far a tank or plane reaches past its entity box, as the other mod's own search for the planes assumes. */
    static final double TANK_REACH = 8.5D;
    /** Contacts one round may have with one tank, such as a skirt, the hull side and the far side. */
    private static final int MAX_CONTACTS = 24;
    /** Farthest a round is followed from one contact to the next, longer than any of the tanks. */
    private static final double CONTACT_REACH = 16D;
    /** Steps past a contact so that the next trace does not find it again, as the other mod's own shells take. */
    private static final double PAST_NOTHING = 0.02D;
    private static final double PAST_PLATE = 5.0E-4D;
    /** Cosine of the largest turn after which a round is still on the line Flan traces it along; a bounce turns further. */
    private static final double SAME_LINE = 0.98D;

    /**
     * What became of a round.
     *
     * @param struck    whether it met the tank at all
     * @param pierced   whether it went through a plate
     * @param powerKept share of its penetrating power it flies on with, 0 when it stopped or bounced off
     */
    public record Outcome(boolean struck, boolean pierced, float powerKept)
    {
        private static final Outcome MISSED = new Outcome(false, false, 1F);
        private static final Outcome STOPPED = new Outcome(true, false, 0F);
    }

    /** @return whether the entity is a tank, a piece torn off one, or another vehicle or gun of that mod, which answers rounds itself */
    public static boolean isTank(@Nullable Entity entity)
    {
        return TracksRivetsHooks.isTarget(entity);
    }

    /**
     * Tanks are longer than their entity box, which the search around a slow round may not reach.
     *
     * @param searched box whose entities are known already
     * @return the tanks a round on this segment may meet outside that box
     */
    public static List<Entity> tanksBeyond(Level level, @Nullable Entity round, AABB segment, AABB searched)
    {
        AABB reach = segment.inflate(TANK_REACH);
        if (searched.minX <= reach.minX && searched.maxX >= reach.maxX || !TracksRivetsHooks.isInstalled())
            return List.of();
        return ModUtils.queryEntities(level, round, reach, entity -> isTank(entity) && !searched.intersects(entity.getBoundingBox()));
    }

    /** @return whether rounds reach the entity only through a vehicle: one of its boxes, or a crew member behind its armour */
    public static boolean isCovered(Entity entity)
    {
        if (TracksRivetsHooks.kind(entity) == TracksRivetsHooks.Kind.TANK_PART)
            return true;
        Entity vehicle = entity.getVehicle();
        if (TracksRivetsHooks.kind(vehicle) != TracksRivetsHooks.Kind.TANK)
            return false;
        try
        {
            return !TracksRivetsHooks.of(vehicle).standsOut(vehicle, entity);
        }
        catch (TracksRivetsHooks.HookException e)
        {
            TracksRivetsHooks.disable(e);
            return false;
        }
    }

    /** @return the share of the segment at which it meets the tank */
    public static OptionalDouble trace(Entity tank, Vec3 from, Vec3 to)
    {
        try
        {
            double share = TracksRivetsHooks.of(tank).trace(tank, from, to);
            return share >= 0D && share <= 1D ? OptionalDouble.of(share) : OptionalDouble.empty();
        }
        catch (TracksRivetsHooks.HookException e)
        {
            TracksRivetsHooks.disable(e);
            return OptionalDouble.empty();
        }
    }

    /** Strikes the tank with the round. The client only knows that it hit. */
    public static Outcome strike(Level level, FiredShot shot, Entity tank, Vec3 at, Vec3 motion)
    {
        if (!(level instanceof ServerLevel serverLevel))
            return Outcome.STOPPED;
        if (motion.lengthSqr() < 1.0E-12D)
            return Outcome.MISSED;
        LivingEntity attacker = shot.getAttacker().orElse(null);
        if (attacker != null && tank.getPassengers().stream().anyMatch(rider -> rider instanceof LivingEntity living && FriendlyFireRules.spares(living, attacker)))
            return Outcome.STOPPED;
        BulletType type = shot.getBulletType();
        boolean warhead = type.isHeat() || type.isHesh();
        TankRound round = TankRound.of(shot.getProjectileMass(), penetration(level, shot, tank, at), shot.getExplosiveMass(), warhead);
        double speed = Math.max(1D, shot.getImpactVelocity(level, at) * 20D);
        try
        {
            Outcome outcome = follow(serverLevel, round, tank, at, motion.normalize().scale(speed), attacker != null ? attacker : shot.getCausingEntity().orElse(null));
            return warhead && outcome.struck() ? new Outcome(true, outcome.pierced(), 0F) : outcome;
        }
        catch (TracksRivetsHooks.HookException e)
        {
            TracksRivetsHooks.disable(e);
            return Outcome.MISSED;
        }
    }

    /** Takes the round from plate to plate until it stops or leaves the tank, as the other mod does for its own shells. */
    private static Outcome follow(ServerLevel level, TankRound round, Entity tank, Vec3 at, Vec3 arriving, @Nullable Entity owner)
    {
        TracksRivetsHooks hooks = TracksRivetsHooks.of(tank);
        Entity shell = hooks.createShell(level, round, at, arriving, owner);
        Vec3 contact = at;
        Vec3 velocity = arriving;
        boolean struck = false;
        for (int i = 0; i < MAX_CONTACTS; i++)
        {
            Vec3 before = shell.position();
            Vec3 after = hooks.hit(tank, shell, contact, velocity);
            if (after == null)
                return new Outcome(true, hooks.isHoled(tank, level.getGameTime()), 0F);
            // The tank hands back the same vector when the round met nothing, and moves a round that left on the far side.
            boolean met = after != velocity;
            struck |= met;
            velocity = after;
            Vec3 start = (shell.position().equals(before) ? contact : shell.position()).add(velocity.normalize().scale(met ? PAST_PLATE : PAST_NOTHING));
            shell.setPos(start.x, start.y, start.z);
            Vec3 end = start.add(velocity.normalize().scale(CONTACT_REACH));
            double next = hooks.trace(tank, start, end);
            if (next < 0D)
                break;
            contact = start.lerp(end, next);
        }
        if (!struck)
            return Outcome.MISSED;
        boolean onLine = velocity.normalize().dot(arriving.normalize()) >= SAME_LINE;
        float kept = onLine ? (float) Math.min(1D, velocity.lengthSqr() / arriving.lengthSqr()) : 0F;
        // Only tanks keep holes that can be looked up; anything else was gone through when the round comes out on its line.
        boolean pierced = TracksRivetsHooks.kind(tank) == TracksRivetsHooks.Kind.VEHICLE ? kept > 0F : hooks.isHoled(tank, level.getGameTime());
        return new Outcome(true, pierced, kept);
    }

    /** Rated penetration, or for solid rounds without a rating the one other mods' weapons are credited with for their damage. */
    private static float penetration(Level level, FiredShot shot, Entity tank, Vec3 at)
    {
        float rated = shot.getPenetrationAt(level, at);
        if (rated > 0F || shot.getExplosiveMass() > 0F || shot.getBulletType().isExplodeOnImpact())
            return rated;
        return (float) (shot.getBulletType().getDamage().getDamageAgainstEntity(tank) * ModCommonConfig.foreignWeaponPenetrationPerDamage());
    }
}
