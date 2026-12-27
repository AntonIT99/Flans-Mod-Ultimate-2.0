package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.common.eras.EraRestrictions;
import com.flansmodultimate.common.teams.ClassLimits;
import com.flansmodultimate.common.teams.TeamsEraScope;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.Team;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.*;
import java.util.stream.IntStream;

/** Places the soldiers a {@link BotOrder} asks for. Server side. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BotRecruiter
{
    /** Blocks between two soldiers of a squad, and how many places it takes in each direction. */
    private static final double SPACING = 1.6D;
    private static final int PLACES = 4;
    /** How far above and below the marked spot a soldier may stand. */
    private static final int CLIMB = 2;
    private static final double CHEST_HEIGHT = 1.2D;

    /**
     * Picks the classes of a squad: as many different ones as there are, in random order, then the same again, each no more often
     * than its class limit allows on a team of the squad's size.
     *
     * @return the picked classes, fewer than asked for when the limits leave no more
     */
    public static List<PlayerClass> compose(Collection<PlayerClass> classes, int size, RandomSource random)
    {
        ObjectArrayList<PlayerClass> order = new ObjectArrayList<>(classes);
        Util.shuffle(order, random);
        List<PlayerClass> squad = new ArrayList<>();
        Map<PlayerClass, Integer> used = new IdentityHashMap<>();
        boolean placed = true;
        while (squad.size() < size && placed)
        {
            placed = false;
            for (PlayerClass playerClass : order)
            {
                int capacity = ClassLimits.capacity(playerClass.getClassLimit(), playerClass.getClassLimitPercent(), size);
                if (squad.size() >= size || !ClassLimits.hasSlot(capacity, used.getOrDefault(playerClass, 0)))
                    continue;
                squad.add(playerClass);
                used.merge(playerClass, 1, Integer::sum);
                placed = true;
            }
        }
        return squad;
    }

    /** The classes of the team that make soldiers for the player: those the era allows, without the unarmed ones if there are others. */
    public static List<PlayerClass> candidates(Team team, ServerPlayer placer)
    {
        List<PlayerClass> allowed = team.getClasses().stream().filter(playerClass -> TeamsEraScope.blockedTypes(placer, playerClass).isEmpty()).toList();
        List<PlayerClass> armed = allowed.stream().filter(playerClass -> BotWeapons.canArm(playerClass.createStartingItemPreviews())).toList();
        return armed.isEmpty() ? allowed : armed;
    }

    /**
     * Places the soldiers around a spot.
     *
     * @param limit
     *            most soldiers placed
     * @return how many found a place to stand
     */
    public static int recruit(ServerLevel level, Vec3 spot, BotOrder order, ServerPlayer placer, int limit)
    {
        RandomSource random = level.getRandom();
        Team team = order.resolveTeam();
        if (order.isSquad() && team != null)
            team = inOneUniform(team, random);
        List<PlayerClass> classes = classes(order, team, placer, limit, random);
        int placed = 0;
        Iterator<Vec3> places = places(level, spot, placer, order.isSquad()).iterator();
        for (PlayerClass playerClass : classes)
        {
            boolean stands = false;
            while (!stands && places.hasNext())
                stands = FlanBot.place(level, profile(playerClass, team, order, placer, random), places.next(), placer) != null;
            if (stands)
                placed++;
        }
        return placed;
    }

    /** A squad ordered in any uniform still wears one and the same. */
    private static Team inOneUniform(Team team, RandomSource random)
    {
        List<String> uniforms = team.getUniforms();
        if (!team.getUniform().isEmpty() || uniforms.isEmpty())
            return team;
        return Objects.requireNonNullElse(team.inUniform(uniforms.get(random.nextInt(uniforms.size()))), team);
    }

    private static List<PlayerClass> classes(BotOrder order, @Nullable Team team, ServerPlayer placer, int limit, RandomSource random)
    {
        if (order.isSquad())
            return team == null ? List.of() : compose(candidates(team, placer), Math.min(order.squadSize(), limit), random);
        PlayerClass playerClass = order.resolveClass();
        return playerClass == null || limit <= 0 ? List.of() : List.of(playerClass);
    }

    /** @return the team as the running round names it, in whichever uniforms it plays, or null when it does not play */
    @Nullable
    static Team playingTeam(TeamsManager manager, Team team)
    {
        String base = team.getBase().getShortName();
        return manager.getCurrentRound().stream().flatMap(round -> round.getTeamIds().stream()).map(Team::getTeam)
            .filter(playing -> playing != null && playing.getBase().getShortName().equals(base)).findFirst().orElse(null);
    }

    private static BotProfile profile(PlayerClass playerClass, @Nullable Team team, BotOrder order, ServerPlayer placer, RandomSource random)
    {
        String uniform = playerClass.chooseUniform(order.uniform(), team == null ? "" : team.getUniform(), type -> EraRestrictions.isAllowed(placer, type), random);
        return new BotProfile.OfClass(playerClass, team, uniform, order.skill(), BotProfile.OfClass.rollSkin(playerClass, random), order.independent());
    }

    /** Where soldiers can stand: the spot itself, then, for a squad, the ground around it that it can see, nearest first. */
    private static List<Vec3> places(ServerLevel level, Vec3 spot, ServerPlayer placer, boolean squad)
    {
        if (!squad)
            return List.of(spot);
        List<Vec3> places = new ArrayList<>();
        IntStream.rangeClosed(-PLACES, PLACES).boxed().flatMap(x -> IntStream.rangeClosed(-PLACES, PLACES).mapToObj(z -> new Vec3(x * SPACING, 0D, z * SPACING)))
            .sorted(Comparator.comparingDouble(Vec3::lengthSqr)).forEach(offset -> standAt(level, spot, spot.add(offset), placer).ifPresent(places::add));
        return places;
    }

    private static Optional<Vec3> standAt(ServerLevel level, Vec3 spot, Vec3 place, ServerPlayer placer)
    {
        BlockPos top = BlockPos.containing(place).above(CLIMB);
        for (int drop = 0; drop <= 2 * CLIMB + 1; drop++)
        {
            BlockPos ground = top.below(drop);
            VoxelShape shape = level.getBlockState(ground).getCollisionShape(level, ground);
            if (shape.isEmpty())
                continue;
            Vec3 feet = new Vec3(place.x, ground.getY() + shape.max(Direction.Axis.Y), place.z);
            if (level.noCollision(FlansModEntities.botEntity.get().getDimensions().makeBoundingBox(feet)) && sees(level, spot, feet, placer))
                return Optional.of(feet);
        }
        return Optional.empty();
    }

    /** Keeps a squad on its own side of a wall. */
    private static boolean sees(ServerLevel level, Vec3 spot, Vec3 feet, ServerPlayer placer)
    {
        return level.clip(new ClipContext(spot.add(0D, CHEST_HEIGHT, 0D), feet.add(0D, CHEST_HEIGHT, 0D), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, placer)).getType() == HitResult.Type.MISS;
    }
}
