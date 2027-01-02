package com.flansmodultimate.common.tracksrivets;

import com.flansmodultimate.common.driveables.collision.DriveableSearch;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.guns.ShootingHelper;
import com.flansmodultimate.common.raytracing.hits.DriveableHit;
import com.flansmodultimate.config.ForeignMappings;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Lets the shells and bullets of Tracks &amp; Rivets meet Flan's driveables. They look for blocks, living entities and
 * tanks only, so without this they fly through a driveable.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TankShellHits
{
    private static final Vec3 GRAVITY = new Vec3(0D, -9.81D, 0D);
    /** Calibre in metres below which the other mod deals bullet damage. */
    private static final double BULLET_CALIBRE = 0.015D;
    /** Ticks a shell spares the tank or person that fired it. */
    private static final int CLEAR_OF_OWNER_TICKS = 3;
    /** How far in front of the hull a high-explosive shell goes off, so that the hull does not shade itself. */
    private static final double BURST_STANDOFF = 0.05D;

    /** Calibres of its shaped charge a jet reaches, as the other mod ends it. */
    private static final double JET_CALIBRES = 30D;
    private static final double SPENT_JET = 0.01D;

    private record Contact(DriveableHit hit, double distance)
    {}

    /**
     * Checks the stretch the shell is about to fly and resolves a driveable that is the first thing on it.
     *
     * @param seconds length of the step
     * @return whether the shell struck one and is gone
     */
    public static boolean strike(Entity shell, ServerLevel level, double seconds)
    {
        if (TracksRivetsHooks.kind(shell) != TracksRivetsHooks.Kind.SHELL)
            return false;
        try
        {
            return strike(TracksRivetsHooks.of(shell), shell, level, seconds);
        }
        catch (TracksRivetsHooks.HookException e)
        {
            TracksRivetsHooks.disable(e);
            return false;
        }
    }

    private static boolean strike(TracksRivetsHooks hooks, Entity shell, ServerLevel level, double seconds)
    {
        Vec3 velocity = hooks.velocity(shell);
        double speed = velocity.length();
        Vec3 from = shell.position();
        double jetLeft = jetLeft(hooks, shell, from);
        if (speed < 1.0E-6D || jetLeft < SPENT_JET)
            return false;
        // The other mod flies a jet to its end within one step.
        boolean jet = Double.isFinite(jetLeft);
        double duration = jet ? jetLeft / speed : seconds;
        Vec3 ahead = from.add(velocity.scale(duration));
        var driveables = DriveableSearch.reaching(level, shell, new AABB(from, ahead));
        driveables.removeIf(driveable -> driveable.getConfigType() == null);
        if (driveables.isEmpty())
            return false;

        TracksRivetsHooks.Round round = hooks.round(shell);
        Vec3 to = jet ? ahead : stepEnd(from, velocity, round.drag(), seconds);
        Entity shooter = hooks.shooter(shell, level);
        Contact contact = firstContact(driveables, shooter, from, to);
        if (contact == null || isStoppedBefore(hooks, shell, level, from, to, contact.distance(), round.explosive()))
            return false;

        Vec3 at = contact.hit().getHitPosition();
        if (jet)
        {
            hooks.thinJet(shell, JET_CALIBRES * round.jet() - jetLeft + contact.distance());
            speed = hooks.velocity(shell).length();
        }
        float massGrams = (float) (round.mass() * 1000D);
        var weapon = weapon(hooks, shell, round, massGrams, speed);
        contact.hit().getDriveable().hurtByForeignRound(contact.hit(), damageSource(level, round.calibre() < BULLET_CALIBRE ? "bullet" : "shell", shell, shooter), weapon,
            ShootingHelper.getKineticDamage(massGrams, speed / 20D));
        if (round.explosive())
            hooks.burst(level, at.subtract(velocity.scale(BURST_STANDOFF / speed)), shell, shooter, round.burst());
        shell.discard();
        return true;
    }

    /** @return how far the jet of a shaped charge still reaches, without limit for any other shell */
    private static double jetLeft(TracksRivetsHooks hooks, Entity shell, Vec3 from)
    {
        Vec3 origin = hooks.jetOrigin(shell);
        return origin == null ? Double.POSITIVE_INFINITY : JET_CALIBRES * hooks.round(shell).jet() - from.distanceTo(origin);
    }

    @Nullable
    private static Contact firstContact(List<Driveable> driveables, @Nullable Entity shooter, Vec3 from, Vec3 to)
    {
        Contact first = null;
        for (Driveable driveable : driveables)
        {
            if (shooter != null && driveable.isAboard(shooter))
                continue;
            Contact found = contact(driveable, from, to);
            if (found != null && (first == null || found.distance() < first.distance()))
                first = found;
        }
        return first;
    }

    /** A shaped charge defeats what its jet does, whatever the speed of the shell. */
    private static ForeignMappings.WeaponProfile weapon(TracksRivetsHooks hooks, Entity shell, TracksRivetsHooks.Round round, float massGrams, double speed)
    {
        boolean warhead = round.isShapedCharge() && !round.isJet();
        double penetration = warhead ? round.jet() : hooks.penetration(shell, speed);
        return new ForeignMappings.WeaponProfile(massGrams, (float) speed, (float) penetration, warhead ? TankShellBlast.chargeKg(round.burst()) : 0F, round.isShapedCharge());
    }

    /** Where the other mod's shells are after one step under gravity and drag. */
    static Vec3 stepEnd(Vec3 from, Vec3 velocity, double drag, double seconds)
    {
        Vec3 acceleration = GRAVITY.subtract(velocity.scale(drag * velocity.length()));
        return from.add(velocity.scale(seconds)).add(acceleration.scale(0.5D * seconds * seconds));
    }

    @Nullable
    private static Contact contact(Driveable driveable, Vec3 from, Vec3 to)
    {
        return driveable.attackFromBullet(from, to.subtract(from)).stream().filter(DriveableHit.class::isInstance).map(DriveableHit.class::cast).findFirst()
            .map(hit -> new Contact(hit, hit.getHitPosition().distanceTo(from))).orElse(null);
    }

    /** Whether the shell meets something of its own mod's concern first, which its own step then resolves. */
    // Every argument is one fact of the flight; a holder would only be built to be taken apart again.
    @SuppressWarnings("java:S107")
    private static boolean isStoppedBefore(TracksRivetsHooks hooks, Entity shell, ServerLevel level, Vec3 from, Vec3 to, double distance, boolean explosive)
    {
        // High explosive goes off on water it comes down on.
        boolean meetsWater = explosive && level.getFluidState(BlockPos.containing(from)).isEmpty();
        HitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, meetsWater ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, shell));
        if (block.getType() != HitResult.Type.MISS && block.getLocation().distanceTo(from) < distance)
            return true;

        Entity owner = shell.tickCount < CLEAR_OF_OWNER_TICKS ? hooks.owner(shell, level) : null;
        for (Entity entity : level.getEntities(shell, new AABB(from, to).inflate(TankHits.TANK_REACH), entity -> entity != owner && entity.isAlive() && !entity.isSpectator()))
        {
            if (isStoppedBy(entity, hooks, shell, level, from, to, distance))
                return true;
        }
        return false;
    }

    private static boolean isStoppedBy(Entity entity, TracksRivetsHooks hooks, Entity shell, ServerLevel level, Vec3 from, Vec3 to, double distance)
    {
        if (!TankHits.isTank(entity))
            return entity instanceof LivingEntity && !TankHits.isCovered(entity)
                && entity.getBoundingBox().inflate(0.1D).clip(from, to).filter(point -> point.distanceTo(from) < distance).isPresent();
        // Its own gun or gunner fires out of a vehicle.
        if (TracksRivetsHooks.kind(entity) == TracksRivetsHooks.Kind.VEHICLE && hooks.isFiredFrom(entity, hooks.owner(shell, level), shell.tickCount))
            return false;
        double share = hooks.trace(entity, from, to);
        return share >= 0D && share * to.distanceTo(from) < distance;
    }

    /** Damage of one of the other mod's own types. */
    static DamageSource damageSource(ServerLevel level, String name, @Nullable Entity direct, @Nullable Entity shooter)
    {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(TracksRivetsHooks.MOD_ID, name);
        return level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, id)).map(type -> new DamageSource(type, direct, shooter))
            .orElseGet(() -> level.damageSources().thrown(direct, shooter));
    }
}
