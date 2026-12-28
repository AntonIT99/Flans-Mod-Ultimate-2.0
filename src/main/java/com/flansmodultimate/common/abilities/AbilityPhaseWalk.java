package com.flansmodultimate.common.abilities;

import com.flansmodultimate.common.abilities.AbilityBoosts.Change;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.abilities.PacketAbilityCast;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A mark the caster leaves with the first use and returns to with the next one, out of any fight. The mark stays for a while only and
 * everybody sees it. Server side.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AbilityPhaseWalk
{
    /** Ticks between two times those around are told of a mark, for whoever has just come by. */
    private static final int REMIND_TICKS = 40;
    /** Ticks between two marks of the same caster. */
    private static final int AGAIN_TICKS = 10;
    /** Blocks from which a mark and a return can be seen. */
    private static final double SEEN = 96D;
    /** Blocks around the mark within which another place is taken when something stands there now. */
    private static final int SEARCH = 2;
    private static final double LIFT = 0.25D;
    /** How much of the blow of an arrival is left at its edge. */
    private static final double EDGE_SHARE = 0.35D;

    /** The places around a mark to try, the nearest first. */
    private static final List<Vec3> ASIDE = aside();
    private static final Map<LivingEntity, Mark> marks = new HashMap<>();

    private static final class Mark
    {
        private final AbilityType type;
        private final int level;
        private final Level world;
        private final Vec3 place;
        /** A mark belongs to the round it was set in, or to the time between rounds. */
        private final boolean inRound = TeamsManager.getInstance().isRoundRunning();
        private int age;

        private Mark(LivingEntity caster, AbilityType type, int level)
        {
            this.type = type;
            this.level = level;
            world = caster.level();
            place = caster.position();
        }

        private boolean isOver(LivingEntity caster)
        {
            return age > type.getMarkTicks(level) || !caster.isAlive() || caster.isRemoved() || caster.level() != world || TeamsManager.getInstance().isRoundRunning() != inRound;
        }

        private void show(LivingEntity caster)
        {
            PacketHandler.sendToAllAround(PacketAbilityCast.marked(caster, type, level, place, type.getMarkTicks(level) - age), place, SEEN, world.dimension());
            // Whoever set it always knows how long it stays.
            if (caster instanceof ServerPlayer player && player.position().distanceTo(place) >= SEEN)
                PacketHandler.sendTo(PacketAbilityCast.marked(caster, type, level, place, type.getMarkTicks(level) - age), player);
        }
    }

    private static List<Vec3> aside()
    {
        List<Vec3> places = new ArrayList<>();
        for (int x = -SEARCH; x <= SEARCH; x++)
            for (int y = -SEARCH; y <= SEARCH; y++)
                for (int z = -SEARCH; z <= SEARCH; z++)
                    places.add(new Vec3(x, y, z));
        places.sort(Comparator.comparingDouble(Vec3::lengthSqr));
        return List.copyOf(places);
    }

    /** Whether the next use sets a mark rather than going back to one: there is none, or the player sneaks to move it. */
    static boolean isMarking(LivingEntity caster, AbilityType type)
    {
        return !isMarked(caster, type) || caster instanceof Player && caster.isShiftKeyDown();
    }

    /** Whether the caster has a mark to return to. */
    public static boolean isMarked(LivingEntity caster, AbilityType type)
    {
        Mark mark = marks.get(caster);
        return mark != null && mark.type == type && !mark.isOver(caster);
    }

    static void mark(LivingEntity caster, AbilityType type, int level)
    {
        Mark old = marks.get(caster);
        if (old != null && old.age < AGAIN_TICKS)
            return;
        if (old != null)
            remove(caster);
        Mark mark = new Mark(caster, type, level);
        marks.put(caster, mark);
        mark.show(caster);
        AbilitySupport.play(caster, type, type.getMarkSound(level));
    }

    private static void remove(LivingEntity caster)
    {
        Mark mark = marks.remove(caster);
        if (mark != null)
            PacketHandler.sendToDimension(mark.world.dimension(), PacketAbilityCast.unmarked(caster, mark.type, mark.level, mark.place));
    }

    /** @return the name of the reason why the caster cannot return now, or null when they can */
    @Nullable
    static String refusal(LivingEntity caster, AbilityType type, int level)
    {
        Mark mark = marks.get(caster);
        if (mark == null || mark.isOver(caster))
            return "mark_gone";
        if (mark.place.distanceTo(caster.position()) > type.getRange(level) || !mark.world.hasChunkAt(BlockPos.containing(mark.place)))
            return "mark_too_far";
        return freePlace(caster, mark.place) == null ? "mark_blocked" : null;
    }

    /** @return the place nearest to the wanted one where the entity fits in, or null */
    @Nullable
    private static Vec3 freePlace(LivingEntity caster, Vec3 wanted)
    {
        for (Vec3 aside : ASIDE)
        {
            Vec3 place = wanted.add(aside);
            AABB body = caster.getBoundingBox().move(place.subtract(caster.position())).deflate(1.0E-3D);
            if (!caster.level().hasChunkAt(BlockPos.containing(place)) || !caster.level().getWorldBorder().isWithinBounds(body) || !caster.level().noCollision(caster, body)
                || caster.level().getBlockStatesIfLoaded(body).anyMatch(state -> state.getFluidState().is(FluidTags.LAVA)))
                continue;
            // The mark itself may have been set in the air, any other place needs something to stand on.
            if (aside.lengthSqr() < 0.5D || !caster.level().noCollision(caster, body.expandTowards(0D, -1D, 0D)))
                return place;
        }
        return null;
    }

    static void cast(LivingEntity caster, AbilityType type, int level)
    {
        Mark mark = marks.get(caster);
        Vec3 place = mark == null ? null : freePlace(caster, mark.place);
        if (place == null)
            return;
        Vec3 from = caster.position();
        AbilityPoints.earnInFight(caster, type);
        // Both ends are to be seen, by whoever is near one of them.
        double reach = from.distanceTo(place) * 0.5D + SEEN;
        PacketHandler.sendToAllAround(PacketAbilityCast.cast(caster, type, level, from, place, List.of()), from.lerp(place, 0.5D), reach, caster.level().dimension());
        remove(caster);
        AbilityRoots.release(caster);
        caster.teleportTo(place.x, place.y, place.z);
        caster.setDeltaMovement(Vec3.ZERO);
        caster.hurtMarked = true;
        caster.resetFallDistance();
        AbilitySupport.play(caster, type, type.getThrowSound(level));
        float guard = type.getResistance(level);
        if (guard > 0F)
            AbilityBoosts.give(caster, type, level, new Change(0F, 0F, guard), type.getDurationTicks(level), false);
        if (type.hasLanding(level))
            arrive(caster, type, level);
    }

    /** Throws back the enemies around the place the caster appears at. */
    private static void arrive(LivingEntity caster, AbilityType type, int level)
    {
        double radius = type.getRadius(level);
        for (LivingEntity target : caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(radius), target -> AbilityTargets.canHarm(target, caster) && !AbilityTargets.isAlly(target, caster)))
        {
            double distance = target.distanceTo(caster);
            if (distance > radius)
                continue;
            double share = 1D - (1D - EDGE_SHARE) * distance / radius;
            double strength = type.getStrength(level) * share * AbilityTargets.give(target);
            Vec3 away = target.position().subtract(caster.position()).multiply(1D, 0D, 1D);
            Vec3 push = (away.lengthSqr() < 1.0E-4D ? caster.getLookAngle().multiply(1D, 0D, 1D) : away).normalize().scale(strength).add(0D, strength * LIFT, 0D);
            AbilityDamage.strike(target, caster, type, (float) (type.getDamage(level) * share), push);
        }
    }

    static void tick()
    {
        for (Map.Entry<LivingEntity, Mark> entry : List.copyOf(marks.entrySet()))
        {
            LivingEntity caster = entry.getKey();
            Mark mark = entry.getValue();
            mark.age++;
            if (mark.isOver(caster))
            {
                remove(caster);
                AbilitySupport.play(caster, mark.type, mark.type.getEndSound(mark.level));
            }
            else if (mark.age % REMIND_TICKS == 0)
                mark.show(caster);
        }
    }

    static void clear()
    {
        marks.clear();
    }
}
