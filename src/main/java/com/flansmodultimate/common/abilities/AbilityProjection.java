package com.flansmodultimate.common.abilities;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.entity.ProjectedImage;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Images of the caster that stand in a line beside them and draw the fire of their enemies. From a level on they walk along with the
 * caster, and at high levels they fight. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityProjection
{
    /** Blocks between two places of the line, and how far each one stands farther back than the one before. */
    private static final double SPACING = 1.9D;
    private static final double BACK = 0.55D;
    /** Blocks from its place at which an image sets off for it, and at which it is put there at once. */
    private static final double STRAY = 0.9D;
    private static final double LOST = 24D;
    private static final double WALK = 1D;
    private static final double RUN = 1.18D;
    /** Ticks between two looks for enemies to draw and to fight, and between two steps after the caster. */
    private static final int LOOK_TICKS = 10;
    private static final int STEP_TICKS = 3;
    private static final double[] STEPS = {0D, 1D, -1D, 2D, -2D, -3D};

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        imagesOf(caster).forEach(ProjectedImage::vanish);
        List<Entity> images = new ArrayList<>();
        for (int i = 0; i < type.getTargets(level); i++)
        {
            ProjectedImage image = new ProjectedImage(FlansModEntities.projectedImageEntity.get(), caster.level());
            image.show(caster, type, level, i);
            stand(image, caster);
            if (caster.level().addFreshEntity(image))
                images.add(image);
        }
        AbilityPoints.earnInFight(caster, type);
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, caster.position(), AbilityTargets.look(caster), images), caster);
    }

    private static List<ProjectedImage> imagesOf(LivingEntity caster)
    {
        return caster.level().getEntitiesOfClass(ProjectedImage.class, caster.getBoundingBox().inflate(LOST * 2D), image -> image.getCaster() == caster);
    }

    /** Where a place in the line lies from the caster, who looks at this angle: right and left in turns, each pair farther out. */
    static Vec3 beside(int place, float yaw)
    {
        double side = place % 2 == 0 ? 1D : -1D;
        int row = place / 2 + 1;
        double angle = Math.toRadians(yaw);
        Vec3 ahead = new Vec3(-Math.sin(angle), 0D, Math.cos(angle));
        Vec3 right = new Vec3(-Math.cos(angle), 0D, -Math.sin(angle));
        return right.scale(side * row * SPACING).subtract(ahead.scale(row * BACK));
    }

    /** Puts the image at its place, or as near to the caster as there is room. */
    private static void stand(ProjectedImage image, LivingEntity caster)
    {
        Vec3 aside = beside(image.getPlace(), caster.getYRot());
        for (double share = 1D; share > 0.2D; share -= 0.25D)
            for (double step : STEPS)
            {
                Vec3 at = caster.position().add(aside.scale(share)).add(0D, step, 0D);
                image.moveTo(at.x, at.y, at.z, caster.getYRot(), caster.getXRot());
                if (image.level().noCollision(image) && !image.level().noCollision(image, image.getBoundingBox().move(0D, -1.2D, 0D)))
                {
                    face(image, caster);
                    return;
                }
            }
        image.moveTo(caster.getX(), caster.getY(), caster.getZ(), caster.getYRot(), caster.getXRot());
        face(image, caster);
    }

    private static void face(ProjectedImage image, LivingEntity caster)
    {
        image.setYRot(caster.getYRot());
        image.setYHeadRot(caster.getYHeadRot());
        image.setYBodyRot(caster.yBodyRot);
        image.setXRot(caster.getXRot());
    }

    /** What an image does, each tick. */
    public static void guide(ProjectedImage image, LivingEntity caster, AbilityType type, int level)
    {
        if ((image.tickCount + image.getPlace()) % LOOK_TICKS == 0)
        {
            draw(image, caster, type.getRange(level));
            if (type.imagesFight(level))
                pickFoe(image, caster, type.getRange(level));
        }
        if (image.getTarget() != null)
            return;
        if (!type.worksInMotion(level))
        {
            image.setYHeadRot(caster.getYHeadRot());
            image.setXRot(caster.getXRot());
            return;
        }
        Vec3 goal = caster.position().add(beside(image.getPlace(), caster.getYRot()));
        double away = goal.distanceTo(image.position());
        if (away > LOST)
            stand(image, caster);
        else if (away < STRAY)
        {
            image.getNavigation().stop();
            face(image, caster);
        }
        else if (image.tickCount % STEP_TICKS == 0)
            image.getNavigation().moveTo(goal.x, goal.y, goal.z, caster.isSprinting() || away > 4D ? RUN : WALK);
    }

    /** Every other one of those who are after the caster takes the image for them. */
    private static void draw(ProjectedImage image, LivingEntity caster, float range)
    {
        for (Mob mob : caster.level().getEntitiesOfClass(Mob.class, AABB.ofSize(image.position(), range * 2D, range * 2D, range * 2D), mob -> mob.getTarget() == caster && mob != image))
            if (mob.hasLineOfSight(image) && mob.getRandom().nextFloat() < fooled(mob.distanceTo(image), mob.distanceTo(caster)))
                AbilityMindTrick.setFoe(mob, image);
    }

    /** The chance that somebody takes an image for the caster, which is higher the nearer the image is to them. */
    static float fooled(double toImage, double toCaster)
    {
        return Mth.clamp((float) (0.45D * (toCaster + 2D) / (toImage + 2D)), 0.15F, 0.9F);
    }

    private static void pickFoe(ProjectedImage image, LivingEntity caster, float range)
    {
        LivingEntity target = image.getTarget();
        if (target != null && target.isAlive() && target.distanceTo(caster) <= range && AbilityTargets.canHarm(target, caster))
            return;
        // A crowd is shared among the images rather than all of them going for the nearest.
        image.setTarget(caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(caster.position(), range * 2D, range * 2D, range * 2D),
            foe -> foe != image && foe.distanceTo(caster) <= range && isFoe(foe, caster) && image.hasLineOfSight(foe)).stream()
            .min(Comparator.comparingDouble(foe -> foe.distanceTo(image) + (foe.getId() * 31 + image.getPlace() * 17) % 5)).orElse(null));
    }

    private static boolean isFoe(LivingEntity entity, LivingEntity caster)
    {
        return AbilityMindTrick.isFoe(entity, caster) || caster.getLastHurtMob() == entity && AbilityTargets.canHarm(entity, caster) && !AbilityTargets.isAlly(entity, caster)
            || entity instanceof Mob mob && mob.getTarget() instanceof ProjectedImage other && other.getCaster() == caster && AbilityTargets.canHarm(entity, caster);
    }

    /** An image strikes in the name of the caster. */
    public static boolean strike(ProjectedImage image, LivingEntity target, LivingEntity caster, AbilityType type, int level)
    {
        if (!AbilityTargets.canHarm(target, caster))
            return false;
        Vec3 away = target.position().subtract(image.position()).multiply(1D, 0D, 1D).normalize();
        float taken = AbilityDamage.strike(target, caster, type, type.getDamage(level), away.scale(0.25D * AbilityTargets.give(target)));
        PacketHandler.sendToTracking(PacketAbilityCast.impact(target, type, level, away.scale(0.4D)), target);
        AbilitySupport.play(image, type, type.getStrikeSound(image.getRandom().nextInt(Integer.MAX_VALUE)));
        // Whoever was struck by the image goes after the image.
        if (target instanceof Mob mob && mob.isAlive())
            AbilityMindTrick.setFoe(mob, image);
        return taken > 0F;
    }

    /** An image was hit from a place and has this share of its strength left. */
    public static void struck(ProjectedImage image, AbilityType type, int level, Vec3 from, float left)
    {
        Vec3 centre = image.getBoundingBox().getCenter();
        Vec3 way = from.subtract(centre);
        Vec3 at = way.lengthSqr() < 1.0E-4D ? centre : centre.add(way.normalize().scale(image.getBbWidth() * 0.6D));
        PacketHandler.sendToTracking(PacketAbilityCast.absorbed(image, type, level, at, left), image);
    }

    /** The last glimmer of an image. */
    public static void fade(ProjectedImage image)
    {
        AbilityType type = image.getAbility();
        if (type == null)
            return;
        int level = image.getAbilityLevel();
        PacketHandler.sendToTracking(PacketAbilityCast.freed(image, type, level, image.position(), Vec3.ZERO), image);
        AbilitySupport.play(image, type, type.getEndSound(level));
    }
}
