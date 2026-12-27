package com.wolffsmod.npcs.mounts;

import com.wolffsmod.npcs.teams.TeamsBots;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * How an NPC controls the horse under it. Vanilla hands the rider's path to the horse and lets it walk there; this chooses
 * the gait, turns a standing horse to the enemy, keeps a swimming one afloat and tells where a horse cannot go on.
 *
 * <p>
 * A mob gains speed by the square of its speed value, but a horse under a player by the value itself. The gallop is
 * therefore reached by a speed modifier, and the horse's own speed stays what its class sets for whoever rides it next.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NpcRiding
{
    /** Share of the speed value of a gallop a horse trots at: about half as fast. */
    private static final double TROT = 0.7D;
    /** Blocks left on its way from which a horse is hurried without a fight. */
    private static final double HURRY_DISTANCE = 10D;
    /** Blocks a path search of a ridden horse reaches; a loose horse searches no farther than 16. */
    private static final double SEARCH_RANGE = 48D;
    private static final float SEARCH_EFFORT = 4F;
    private static final float TURN_STEP = 12F;
    private static final int PROGRESS_INTERVAL = 20;
    private static final int STALLED_LOOKS = 4;

    /** @return whether the rider should get off, since the horse cannot take it any closer to where it wants to be */
    static boolean tick(EntityNPCInterface npc, AbstractHorse horse, NpcMountState state)
    {
        AttributeInstance range = horse.getAttribute(Attributes.FOLLOW_RANGE);
        if (range != null && range.getBaseValue() < SEARCH_RANGE)
        {
            range.setBaseValue(SEARCH_RANGE);
            horse.getNavigation().setMaxVisitedNodesMultiplier(SEARCH_EFFORT);
        }
        // The goal that keeps a loose horse afloat rests while a mob rides it.
        if (horse.isInWater() && horse.getFluidHeight(FluidTags.WATER) > horse.getFluidJumpThreshold())
            horse.getJumpControl().jump();
        PathNavigation navigation = horse.getNavigation();
        LivingEntity target = npc.getTarget();
        if (navigation.isDone())
        {
            if (target != null)
                face(horse, target);
        }
        else
            pace(npc, horse, navigation, target != null, state.getPace());
        return stalled(horse, navigation, state);
    }

    private static void pace(EntityNPCInterface npc, AbstractHorse horse, PathNavigation navigation, boolean fighting, double pace)
    {
        BlockPos goal = navigation.getTargetPos();
        boolean far = goal != null && goal.distToCenterSqr(horse.position()) > HURRY_DISTANCE * HURRY_DISTANCE;
        double gallop = gallop(horse.getAttributeValue(Attributes.MOVEMENT_SPEED));
        if (fighting)
            navigation.setSpeedModifier(gallop * pace);
        else if (far)
            navigation.setSpeedModifier(TeamsBots.underOrders(npc) ? gallop : gallop * TROT);
    }

    /** @return the speed modifier at which a horse led by a mob runs as fast as under a player */
    static double gallop(double speedAttribute)
    {
        return 1D / Math.sqrt(Math.max(0.01D, speedAttribute));
    }

    private static void face(AbstractHorse horse, LivingEntity target)
    {
        float wanted = (float) (Mth.atan2(target.getZ() - horse.getZ(), target.getX() - horse.getX()) * Mth.RAD_TO_DEG) - 90F;
        float yaw = Mth.approachDegrees(horse.getYRot(), wanted, TURN_STEP);
        horse.setYRot(yaw);
        horse.setYBodyRot(yaw);
        horse.setYHeadRot(yaw);
    }

    private static boolean stalled(AbstractHorse horse, PathNavigation navigation, NpcMountState state)
    {
        if (horse.tickCount % PROGRESS_INTERVAL != 0)
            return false;
        Vec3 last = state.getLastPosition();
        Path path = navigation.getPath();
        boolean stuck = path != null && !path.canReach() && last != null && last.distanceToSqr(horse.position()) < 1D;
        state.setLastPosition(horse.position());
        state.setStalled(stuck ? state.getStalled() + 1 : 0);
        if (state.getStalled() < STALLED_LOOKS)
            return false;
        state.setStalled(0);
        return true;
    }
}
