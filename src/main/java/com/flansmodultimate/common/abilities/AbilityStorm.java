package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The storm a charge ends in: a column of lightning rises from the caster, spreads high above and strikes down at all enemies in the
 * open, twice. Vehicles it strikes lose their power for a while. Server side; the clients follow the same timing.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityStorm
{
    /** Ticks the column takes to rise and spread before the first strike. */
    public static final int RISE_TICKS = 16;
    /** Ticks over which the strikes are spread. */
    private static final int STRIKE_TICKS = 44;
    private static final int ROUNDS = 2;
    /** Height of the web above the caster in the open. */
    private static final double HEIGHT = 28D;
    private static final double LOWEST_HEIGHT = 2.5D;
    private static final int MAX_VEHICLES = 12;

    private static final List<Storm> storms = new ArrayList<>();

    private static final class Storm
    {
        private final LivingEntity caster;
        private final Level world;
        private final AbilityType type;
        private final int level;
        private final List<Entity> targets;
        private int age;
        private int next;

        private Storm(LivingEntity caster, AbilityType type, int level, List<Entity> targets)
        {
            this.caster = caster;
            world = caster.level();
            this.type = type;
            this.level = level;
            this.targets = targets;
        }

        /** @return whether it is over */
        private boolean tick()
        {
            age++;
            int strikes = strikeCount(targets.size());
            while (next < strikes && strikeTick(next, targets.size()) <= age)
            {
                strike(targets.get(next % targets.size()));
                next++;
            }
            return next >= strikes;
        }

        private void strike(Entity target)
        {
            if (!target.isAlive() || target.level() != world)
                return;
            if (target instanceof Driveable driveable)
                driveable.disableEngine(type.getDisableTicks());
            else if (target instanceof LivingEntity living && AbilityTargets.canHarm(living, caster))
                AbilityDamage.strike(living, caster, type, type.getDamage(level), Vec3.ZERO);
        }
    }

    /** @return how often lightning strikes in all */
    public static int strikeCount(int targets)
    {
        return targets * ROUNDS;
    }

    /** @return the tick after the storm broke loose in which this strike comes down */
    public static int strikeTick(int strike, int targets)
    {
        return RISE_TICKS + strike * STRIKE_TICKS / Math.max(1, strikeCount(targets));
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        String sound = type.getStormSound();
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(caster, type.getSoundRange() * 3F, sound, false);
        double height = height(caster);
        List<Entity> targets = findTargets(caster, type, level, caster.getY() + height);
        PacketHandler.sendToTracking(PacketAbilityCast.storm(caster, type, level, height, targets), caster);
        if (!targets.isEmpty())
            storms.add(new Storm(caster, type, level, targets));
    }

    /** How high above the caster the web spreads: below a ceiling, if there is one. */
    private static double height(LivingEntity caster)
    {
        Vec3 eyes = caster.getEyePosition();
        HitResult hit = caster.level().clip(new ClipContext(eyes, eyes.add(0D, HEIGHT, 0D), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        double room = hit.getType() == HitResult.Type.MISS ? HEIGHT : hit.getLocation().y - 0.3D - caster.getY();
        return Math.max(LOWEST_HEIGHT, room);
    }

    private static List<Entity> findTargets(LivingEntity caster, AbilityType type, int level, double top)
    {
        float range = type.getRange(level);
        AABB area = new AABB(caster.getX() - range, caster.getY() - range, caster.getZ() - range, caster.getX() + range, top + range, caster.getZ() + range);
        List<Entity> living = new ArrayList<>(caster.level().getEntitiesOfClass(LivingEntity.class, area, target -> isInReach(target, caster, range) && AbilityTargets.canHarm(target, caster) && isOpenAbove(target, top)));
        List<Entity> vehicles = new ArrayList<>(caster.level().getEntitiesOfClass(Driveable.class, area, target -> isInReach(target, caster, range) && isEnemyVehicle(target, caster) && isOpenAbove(target, top)));
        Comparator<Entity> closest = Comparator.comparingDouble(target -> target.distanceToSqr(caster));
        living.sort(closest);
        vehicles.sort(closest);
        List<Entity> targets = new ArrayList<>(living.subList(0, Math.min(living.size(), type.getTargets(level))));
        targets.addAll(vehicles.subList(0, Math.min(vehicles.size(), MAX_VEHICLES)));
        return targets;
    }

    private static boolean isInReach(Entity target, LivingEntity caster, float range)
    {
        double x = target.getX() - caster.getX();
        double z = target.getZ() - caster.getZ();
        return x * x + z * z <= range * range;
    }

    private static boolean isEnemyVehicle(Driveable vehicle, LivingEntity caster)
    {
        LivingEntity crew = vehicle.isAlive() ? vehicle.getCrewLeader() : null;
        return crew != null && !AbilityTargets.isSpared(crew, caster);
    }

    /** Whether nothing solid lies between the web and the target; one that is higher up than the web is struck from above itself. */
    private static boolean isOpenAbove(Entity target, double top)
    {
        double head = target.getBoundingBox().maxY + 0.1D;
        Vec3 from = new Vec3(target.getX(), Math.max(top, head + 6D), target.getZ());
        return target.level().clip(new ClipContext(from, new Vec3(target.getX(), head, target.getZ()), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.MISS;
    }

    static void tick()
    {
        // A strike can end a round, which can clear the storms.
        for (Storm storm : List.copyOf(storms))
            if (storm.tick())
                storms.remove(storm);
    }

    static void clear()
    {
        storms.clear();
    }
}
