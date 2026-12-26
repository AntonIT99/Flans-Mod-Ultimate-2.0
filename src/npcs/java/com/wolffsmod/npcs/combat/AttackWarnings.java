package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.projectiles.FlansProjectiles;
import com.flansmodultimate.api.projectiles.ProjectileShot;
import com.wolffsmod.npcs.diag.NpcServerSettings;
import com.wolffsmod.npcs.drivers.WeaponAim;
import com.wolffsmod.npcs.network.AttackWarningPacket;
import com.wolffsmod.npcs.network.NpcNetwork;
import com.wolffsmod.npcs.sim.NpcSight;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * Warns players where an explosive round an NPC launched comes down: a marking on the ground as wide as the blast, which
 * fills in as the round closes in, like an attack telegraph. The server works out where the round lands from the
 * projectile itself, and each player within range of that point is told; which rounds are announced is the server's
 * Attack warnings setting.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AttackWarnings
{
    /** Which rounds are announced: the server's Attack warnings setting. */
    public enum Mode
    {
        /** None. */
        OFF,
        /** Thrown grenades only. */
        GRENADES,
        /** Grenades, shells, rockets and bombs alike. */
        ALL
    }

    /** Blocks of blast below which a round is not worth a marking. */
    static final double MIN_REACH = 1.5D;
    /** Ticks of flight below which a marking would come too late to step out of it. */
    static final int MIN_TICKS = 10;
    /** Blocks from where a round lands within which players are warned. */
    static final double RANGE = 96D;
    /** Rounds of one trigger pull that each get their own marking. */
    private static final int MAX_ROUNDS = 4;

    /** @return whether a mode announces a round, thrown grenade or not */
    static boolean announces(Mode mode, boolean grenade)
    {
        return mode == Mode.ALL || mode == Mode.GRENADES && grenade;
    }

    /** @return whether a round with this blast that lands after this flight is worth a marking */
    static boolean worthWarning(double reach, WeaponAim.Fall fall)
    {
        return reach >= MIN_REACH && fall.landed() && fall.ticks() >= MIN_TICKS;
    }

    /**
     * Announces the rounds an NPC just launched, as the server's setting asks.
     *
     * @param shooter
     *            the NPC, or the crew member, that fired
     * @param round
     *            the ammunition or grenade fired, whose blast decides how wide the marking is
     * @param shot
     *            the prepared shot, whose gravity and drag the rounds fly by
     * @param launched
     *            the projectiles the shot put into the level
     */
    public static void launched(Entity shooter, ItemStack round, ProjectileShot shot, List<Entity> launched)
    {
        if (launched.isEmpty() || !(shooter.level() instanceof ServerLevel level))
            return;
        NpcServerSettings settings = NpcServerSettings.of(shooter);
        if (settings == null || !announces(settings.attackWarnings(), FlansProjectiles.isGrenade(round)))
            return;
        double reach = NpcBlastSafety.reach(round);
        if (reach < MIN_REACH)
            return;
        for (Entity projectile : launched.subList(0, Math.min(MAX_ROUNDS, launched.size())))
            announce(level, projectile, (float) reach, shot);
    }

    private static void announce(ServerLevel level, Entity projectile, float reach, ProjectileShot shot)
    {
        Vec3 origin = projectile.position();
        // No one near enough to see where it lands, no trace. A flat shot or one that misses can still leave the loaded
        // world, where the trace ends: looking on would load, or even generate, every chunk under its path.
        double heard = RANGE + 512D;
        if (level.players().stream().noneMatch(player -> player.distanceToSqr(origin) < heard * heard))
            return;
        WeaponAim.Fall fall = WeaponAim.fall(origin, projectile.getDeltaMovement(), shot.gravity(), shot.drag(), level.getMinBuildHeight(),
            (from, to) -> NpcSight.loaded(level, from, to), (from, to) -> collision(level, projectile, from, to));
        if (!worthWarning(reach, fall))
            return;
        AttackWarningPacket packet = new AttackWarningPacket(projectile.getId(), fall.impact(), reach, (int) Math.ceil(fall.ticks()));
        for (ServerPlayer player : level.players())
        {
            if (player.distanceToSqr(fall.impact()) < RANGE * RANGE)
                NpcNetwork.sendTo(player, packet);
        }
    }

    private static Optional<Vec3> collision(ServerLevel level, Entity projectile, Vec3 from, Vec3 to)
    {
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, projectile));
        return hit.getType() == HitResult.Type.MISS ? Optional.empty() : Optional.of(hit.getLocation());
    }
}
