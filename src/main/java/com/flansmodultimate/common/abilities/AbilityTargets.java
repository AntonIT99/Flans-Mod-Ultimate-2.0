package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.FriendlyFireRules;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.AbilityType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Who abilities may act on, and who stands where they reach. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityTargets
{
    /** Ticks for which two players who fought do not count as allies. */
    private static final int GRUDGE_TICKS = 300;

    /** Whether friendly fire rules or the protection after a spawn keep the target safe from the caster, or it is their pet. */
    public static boolean isSpared(LivingEntity target, LivingEntity caster)
    {
        return target == caster || target.isSpectator() || isPetOf(target, caster) || FriendlyFireRules.spares(target, caster) || isSpawnProtected(target);
    }

    private static boolean isPetOf(LivingEntity target, LivingEntity caster)
    {
        return target instanceof OwnableEntity pet && pet.getOwner() == caster;
    }

    private static boolean isSpawnProtected(LivingEntity target)
    {
        return target instanceof ServerPlayer player && TeamsManager.getInstance().isRoundRunning() && PlayerData.getInstance(player).getSpawnProtectionTicks() > 0;
    }

    /** Whether an ability of the caster can hurt the target. Whoever sits in a vehicle of this mod is safe behind its walls. */
    static boolean canHarm(LivingEntity target, LivingEntity caster)
    {
        return target.isAlive() && !(target instanceof ArmorStand) && !(target.getVehicle() instanceof Seat) && !(target instanceof Player player && player.getAbilities().invulnerable)
            && !isSpared(target, caster);
    }

    /** Whether the target is on the caster's side: by the rules, as their pet, or as a player outside a round they had no fight with. */
    static boolean isAlly(LivingEntity target, LivingEntity caster)
    {
        if (target == caster || !target.isAlive() || target.isSpectator() || target instanceof ArmorStand)
            return false;
        if (isPetOf(target, caster) || caster.isAlliedTo(target) || FriendlyFireRules.spares(target, caster))
            return true;
        return target instanceof Player && caster instanceof Player && !TeamsManager.getInstance().isRoundRunning() && !wasHurtBy(target, caster) && !wasHurtBy(caster, target);
    }

    private static boolean wasHurtBy(LivingEntity victim, LivingEntity attacker)
    {
        return victim.getLastHurtByMob() == attacker && victim.tickCount - victim.getLastHurtByMobTimestamp() < GRUDGE_TICKS;
    }

    /** Those an ability reaches at once: within its range and angle, in sight and accepted by the test, the nearest to the line of sight first. */
    static List<LivingEntity> ahead(LivingEntity caster, AbilityType type, int level, Predicate<LivingEntity> accepted)
    {
        Vec3 look = look(caster);
        Vec3 origin = caster.getEyePosition();
        float range = type.getRange(level);
        float angle = type.getAngle(level);
        return caster.level()
            .getEntitiesOfClass(LivingEntity.class, AABB.ofSize(origin, range * 2D, range * 2D, range * 2D),
                target -> nearestPoint(target.getBoundingBox(), origin).distanceTo(origin) <= range && canHarm(target, caster) && accepted.test(target) && reaches(target, origin, look, angle)
                    && isInSight(caster, origin, target))
            .stream().sorted(Comparator.comparingDouble(target -> target.distanceTo(caster) + (angle >= 180F ? 0D : offLine(target, origin, look)))).limit(type.getTargets(level)).toList();
    }

    /** How much of a push the entity takes, by its resistance to knockback; nothing moves somebody in a rage. */
    static double give(Entity entity)
    {
        if (!(entity instanceof LivingEntity living) || living.getAttribute(Attributes.KNOCKBACK_RESISTANCE) == null)
            return 1D;
        if (AbilityBoosts.isUnstoppable(living))
            return 0D;
        return Mth.clamp(1D - living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0D, 1D);
    }

    /** Where the caster looks. A mob turns its head to what it looks at, and its body only follows. */
    static Vec3 look(LivingEntity caster)
    {
        return caster instanceof Player ? caster.getLookAngle() : caster.getViewVector(1F);
    }

    static boolean isInSight(LivingEntity caster, Vec3 origin, Entity entity)
    {
        AABB box = entity.getBoundingBox();
        return isClear(caster, origin, box.getCenter()) || isClear(caster, origin, new Vec3(entity.getX(), box.maxY - 0.1D, entity.getZ()));
    }

    private static boolean isClear(LivingEntity caster, Vec3 from, Vec3 to)
    {
        return caster.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getType() == HitResult.Type.MISS;
    }

    /** Whether any of the entity lies within the angle from the line of sight. */
    static boolean reaches(Entity entity, Vec3 origin, Vec3 look, float angle)
    {
        AABB box = entity.getBoundingBox();
        // The point of the target nearest to the line of sight decides, so that a big one is not missed for its middle.
        double along = Math.max(0D, box.getCenter().subtract(origin).dot(look));
        return isInCone(nearestPoint(box, origin.add(look.scale(along))), origin, look, angle);
    }

    /** A measure of how far the entity is from the line of sight, to compare targets by. */
    static double offLine(Entity entity, Vec3 origin, Vec3 look)
    {
        Vec3 to = entity.getBoundingBox().getCenter().subtract(origin);
        return to.subtract(look.scale(to.dot(look))).length() * 3D;
    }

    static Vec3 nearestPoint(AABB box, Vec3 point)
    {
        return new Vec3(Mth.clamp(point.x, box.minX, box.maxX), Mth.clamp(point.y, box.minY, box.maxY), Mth.clamp(point.z, box.minZ, box.maxZ));
    }

    /** Whether the point lies within the angle in degrees from the line of sight. */
    static boolean isInCone(Vec3 point, Vec3 origin, Vec3 look, float angle)
    {
        Vec3 to = point.subtract(origin);
        double distance = to.length();
        return angle >= 180F || distance < 0.5D || to.dot(look) >= distance * Math.cos(Math.toRadians(angle));
    }

    /** Makes the target blame the caster, as a hit without damage does not by itself. */
    static void provoke(LivingEntity target, LivingEntity caster)
    {
        target.setLastHurtByMob(caster);
        if (caster instanceof Player player)
            target.setLastHurtByPlayer(player);
    }
}
