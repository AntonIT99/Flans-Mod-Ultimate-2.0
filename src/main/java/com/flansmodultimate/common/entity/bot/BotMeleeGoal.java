package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.api.equipment.EquippedBlockProperties;
import com.flansmodultimate.api.equipment.FlansEquipment;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;

import java.util.EnumSet;

/**
 * Fighting hand to hand. A soldier without a gun charges its target; one with a gun strikes an enemy that got within reach when
 * that serves it better than shooting, and goes back to the gun once the enemy is out of reach. A weapon that can block is raised
 * against shots it stops or deflects, and between blows.
 */
final class BotMeleeGoal extends Goal
{
    private static final double CHARGE_SPEED = 1.2D;
    /** Blocks within which a soldier with a gun turns to striking, and beyond which it shoots again. */
    private static final double SCUFFLE_START = 3D;
    private static final double SCUFFLE_STOP = 6D;
    /** Fewest ticks a soldier keeps its blade out, so that it does not juggle its bot.getWeapons(). */
    private static final int MIN_SCUFFLE_TICKS = 40;
    /** How far a soldier told to hold its ground still goes for an enemy. */
    private static final double HOLDING_REACH = 12D;
    /** How much closer than its weapon reaches the soldier steps in. */
    private static final double REACH_MARGIN = 0.4D;
    /** Blocks beyond its reach at which an enemy closing in makes the soldier raise its guard. */
    private static final double GUARD_MARGIN = 2D;
    private static final int PATH_INTERVAL = 8;
    /** Ticks within which the soldier strikes once the enemy comes into reach; two duellists would otherwise always strike together. */
    private static final int HESITATION = 5;
    private static final int GUARDED_WAIT = 4;
    /** The intelligence at which a soldier always covers itself between blows, and the limits of that chance. */
    private static final float PERFECT_GUARD = 300F;
    private static final float MIN_GUARD_CHANCE = 0.15F;
    private static final float MAX_GUARD_CHANCE = 0.8F;

    private final FlanBot bot;
    private int ticks;
    private int pathTimer;
    private int strikeTimer;
    private boolean wasInReach;
    private boolean guarding;

    BotMeleeGoal(FlanBot bot)
    {
        this.bot = bot;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse()
    {
        LivingEntity target = bot.getTarget();
        if (target == null || !target.isAlive() || bot.isPassenger() || !bot.getWeapons().isArmed())
            return false;
        if (bot.getWeapons().isMeleeOnly())
            return mayCharge(target);
        return bot.distanceToSqr(target) <= SCUFFLE_START * SCUFFLE_START && bot.getSensing().hasLineOfSight(target) && bot.getWeapons().prefersStriking();
    }

    @Override
    public boolean canContinueToUse()
    {
        LivingEntity target = bot.getTarget();
        if (target == null || !target.isAlive() || bot.isPassenger())
            return false;
        if (bot.getWeapons().isMeleeOnly())
            return mayCharge(target);
        return bot.distanceToSqr(target) <= SCUFFLE_STOP * SCUFFLE_STOP && (ticks < MIN_SCUFFLE_TICKS || bot.getWeapons().prefersStriking());
    }

    private boolean mayCharge(LivingEntity target)
    {
        return !bot.isHoldingGround() || bot.distanceToSqr(target) <= HOLDING_REACH * HOLDING_REACH;
    }

    @Override
    public void start()
    {
        ticks = 0;
        pathTimer = 0;
        strikeTimer = 0;
        wasInReach = false;
        guarding = false;
        bot.getWeapons().drawBlade();
        bot.setAggressive(true);
    }

    @Override
    public void stop()
    {
        FlansEquipment.lowerMeleeBlock(bot);
        bot.getWeapons().drawGun();
        bot.setAggressive(false);
        bot.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick()
    {
        return true;
    }

    @Override
    public void tick()
    {
        LivingEntity target = bot.getTarget();
        if (target == null)
            return;
        ticks++;
        bot.getLookControl().setLookAt(target, 30F, 30F);
        double distance = bot.distanceTo(target) - target.getBbWidth() / 2D;
        double reach = BotWeapons.strikeReach(bot.getMainHandItem()) - REACH_MARGIN;
        boolean inReach = distance <= reach;
        if (inReach)
            bot.getNavigation().stop();
        else if (--pathTimer <= 0)
        {
            pathTimer = PATH_INTERVAL;
            bot.getNavigation().moveTo(target, CHARGE_SPEED);
        }
        if (inReach && !wasInReach)
            strikeTimer = Math.max(strikeTimer, (FlansEquipment.isMeleeBlocking(bot) ? GUARDED_WAIT : 0) + bot.getRandom().nextInt(HESITATION));
        wasInReach = inReach;
        if (strikeTimer > 0)
            strikeTimer--;
        boolean canSee = bot.getSensing().hasLineOfSight(target);
        boolean strikes = inReach && canSee && strikeTimer <= 0;
        updateGuard(target, canSee && !strikes, distance <= reach + GUARD_MARGIN);
        if (strikes)
        {
            strikeTimer = bot.getWeapons().strike(target);
            guarding = bot.getRandom().nextFloat() < Mth.clamp(bot.getIntelligence() / PERFECT_GUARD, MIN_GUARD_CHANCE, MAX_GUARD_CHANCE);
        }
    }

    /** A guard that runs out is raised again on the next tick that calls for it. */
    private void updateGuard(LivingEntity target, boolean free, boolean near)
    {
        EquippedBlockProperties block = FlansEquipment.getBlockProperties(bot.getMainHandItem()).orElse(null);
        if (block != null && free && helps(block, target, near))
            FlansEquipment.raiseMeleeBlock(bot, InteractionHand.MAIN_HAND);
        else if (FlansEquipment.isMeleeBlocking(bot))
            FlansEquipment.lowerMeleeBlock(bot);
    }

    private boolean helps(EquippedBlockProperties block, LivingEntity target, boolean near)
    {
        ItemStack held = target.getMainHandItem();
        if (held.getItem() instanceof ProjectileWeaponItem || BotWeapons.isFirearm(held))
            return block.stopsProjectiles() || block.deflectChance() > 0D;
        return near && guarding;
    }
}
