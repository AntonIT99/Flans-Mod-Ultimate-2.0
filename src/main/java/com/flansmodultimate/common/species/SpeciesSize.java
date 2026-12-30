package com.flansmodultimate.common.species;

import com.flansmodultimate.platform.entity.EntityPlatform;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/** Gives living entities the size of their species. Both sides work it out for themselves, from the armor and the choice they know of. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpeciesSize
{
    /** Touching a wall is not standing in it. */
    private static final double TOUCHING = 1.0E-7D;

    /**
     * Brings the entity's box in line with its species. A smaller body is taken on at once, a larger one only where there is
     * room for it; until then the box stays as it is.
     */
    public static void tick(LivingEntity entity)
    {
        ISpeciesHolder holder = (ISpeciesHolder) entity;
        SpeciesBody wanted = Species.of(entity).body();
        SpeciesBody current = holder.flansmodultimateCollisionBody();
        if (wanted == current || current == null && wanted.isStandard() || wanted.equals(current))
            return;
        if (wanted.collisionScale() > scaleOf(current) && !fits(entity, wanted))
            return;
        holder.flansmodultimateSetCollisionBody(wanted.isStandard() ? null : wanted);
        entity.refreshDimensions();
    }

    /** Gives a figure that only a screen shows the size of its species. No world ticks it, and where it stands in one means nothing. */
    public static void fitFigure(LivingEntity figure)
    {
        figure.noPhysics = true;
        tick(figure);
    }

    /** The size the entity has with the body it has taken on. */
    public static EntityDimensions scale(LivingEntity entity, EntityDimensions dimensions)
    {
        SpeciesBody body = ((ISpeciesHolder) entity).flansmodultimateCollisionBody();
        return body == null ? dimensions : EntityPlatform.scaleHeight(dimensions, body.collisionScale(), body.eyeScale());
    }

    /** Whether the entity could have the body where it stands. */
    public static boolean fits(LivingEntity entity, SpeciesBody body)
    {
        if (entity.noPhysics || entity.isPassenger())
            return true;
        EntityDimensions now = entity.getDimensions(entity.getPose());
        AABB box = entity.getBoundingBox();
        double height = EntityPlatform.height(now) * body.collisionScale() / scaleOf(((ISpeciesHolder) entity).flansmodultimateCollisionBody());
        // Only the room above the present box matters: whoever already stands in something is not held back by it.
        if (EntityPlatform.isFixed(now) || height <= box.getYsize())
            return true;
        AABB above = new AABB(box.minX, box.maxY, box.minZ, box.maxX, box.minY + height, box.maxZ);
        return entity.level().noCollision(entity, above.deflate(TOUCHING));
    }

    private static float scaleOf(@Nullable SpeciesBody body)
    {
        return body == null ? 1F : body.collisionScale();
    }
}
