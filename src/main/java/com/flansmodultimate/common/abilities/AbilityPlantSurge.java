package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.abilities.AbilityBoosts.Change;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Lets roots grow out of the ground below the enemies the caster looks at. They slow them, later hold them by the feet, and at the
 * highest levels grow all around with thorns, and heal the allies among the plants. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityPlantSurge
{
    /** Blocks above the ground up to which roots reach somebody. */
    private static final double REACH = 2D;
    /** How much longer roots last where plants grow. */
    public static final float FERTILE = 1.25F;
    private static final int HEAL_TICKS = 20;

    private static final List<Garden> gardens = new ArrayList<>();

    /** The plants around the caster of a high level, among which allies heal. */
    private static final class Garden
    {
        private final LivingEntity caster;
        private final Level world;
        private final Patch patch;
        private final AbilityType type;
        private final int level;
        private int left;

        private Garden(LivingEntity caster, AbilityType type, int level)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            patch = new Patch(caster, type.getRange(level));
            left = type.getDurationTicks(level);
        }

        private boolean tick()
        {
            if (--left <= 0 || caster.isRemoved() || caster.level() != world)
                return true;
            if (left % HEAL_TICKS == 0)
                for (LivingEntity friend : patch.friends(caster))
                {
                    float before = friend.getHealth();
                    friend.heal(type.getHeal(level));
                    if (friend != caster)
                        AbilityPoints.earn(caster, friend, type, friend.getHealth() - before);
                }
            return false;
        }
    }

    /** The ground the plants cover. */
    private record Patch(Vec3 middle, float radius)
    {
        private Patch(LivingEntity caster, float radius)
        {
            this(caster.position(), radius);
        }

        private List<LivingEntity> friends(LivingEntity caster)
        {
            return caster.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, radius * 2D, radius, radius * 2D),
                entity -> entity.position().distanceTo(middle) <= radius && (entity == caster && entity.isAlive() || AbilityTargets.isAlly(entity, caster)));
        }
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        List<Entity> rooted = new ArrayList<>();
        List<Entity> slowed = new ArrayList<>();
        for (LivingEntity target : AbilityTargets.ahead(caster, type, level, AbilityPlantSurge::isNearGround))
        {
            int ticks = Math.round(type.getDurationTicks(level) * (isFertile(target) ? FERTILE : 1F));
            AbilityTargets.provoke(target, caster);
            AbilityPoints.earn(caster, target, type, AbilityPoints.THROW_POINTS);
            if (type.roots(level) && AbilityVictims.canHold(target) && !AbilityVictims.isHeld(target))
            {
                AbilityRoots.root(target, caster, type, level, ticks);
                rooted.add(target);
                continue;
            }
            // Whoever just got rid of roots is only slowed.
            if (!AbilityBoosts.isUnstoppable(target))
                AbilityBoosts.give(target, type, level, new Change(-type.getWeakness(level), 0F, 0F), ticks, false);
            slowed.add(target);
        }
        // The caster stands between those who are held and those who are slowed, which tells the clients who is who.
        rooted.add(caster);
        rooted.addAll(slowed);
        if (type.getHeal(level) > 0F)
            gardens.add(new Garden(caster, type, level));
        PacketHandler.sendToTracking(PacketAbilityCast.cast(caster, type, level, caster.position(), AbilityTargets.look(caster), rooted), caster);
    }

    private static boolean isNearGround(LivingEntity target)
    {
        return target.onGround() || !target.level().noCollision(target, target.getBoundingBox().expandTowards(0D, -REACH, 0D));
    }

    /** Whether plants grow well where the entity stands: on earth, grass, sand or wood. */
    public static boolean isFertile(LivingEntity target)
    {
        BlockPos below = BlockPos.containing(target.getX(), target.getY() - 0.2D, target.getZ());
        for (int i = 0; i <= REACH; i++)
        {
            BlockState state = target.level().getBlockState(below.below(i));
            if (!state.isAir())
                return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.LEAVES);
        }
        return false;
    }

    static void tick()
    {
        gardens.removeIf(Garden::tick);
    }

    static void clear()
    {
        gardens.clear();
    }
}
