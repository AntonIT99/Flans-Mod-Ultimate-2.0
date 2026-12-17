package com.flansmodultimate.common.entity;

import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.common.item.GunItem;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Uses the pillager's vanilla targets and patrol and raid goals with a held Flan gun. */
public final class PillagerGunAttackGoal extends Goal
{
    private static final int RANGE_SQUARED = 16 * 16;
    private static final int AIM_TICKS = 10;

    private final Pillager pillager;
    private LivingEntity aimedTarget;
    private int aimTicks;
    private int pathDelay;
    private long nextActionTick;
    private ItemStack reloadWeapon = ItemStack.EMPTY;
    private ItemStack reloadMagazine = ItemStack.EMPTY;

    public PillagerGunAttackGoal(Pillager pillager)
    {
        this.pillager = pillager;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse()
    {
        LivingEntity target = pillager.getTarget();
        return target != null && target.isAlive() && PillagerGuns.isHoldingGun(pillager);
    }

    @Override
    public void start()
    {
        pillager.setAggressive(true);
    }

    @Override
    public void stop()
    {
        pillager.setAggressive(false);
        pillager.getNavigation().stop();
        aimedTarget = null;
        aimTicks = 0;
        pathDelay = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick()
    {
        return true;
    }

    @Override
    public void tick()
    {
        LivingEntity target = pillager.getTarget();
        ItemStack weapon = pillager.getMainHandItem();
        if (target == null || !target.isAlive() || !(weapon.getItem() instanceof GunItem gun) || !PillagerGuns.isSupported(gun.getConfigType()))
            return;
        pillager.getLookControl().setLookAt(target, 30F, 30F);
        if (target != aimedTarget)
        {
            aimedTarget = target;
            aimTicks = 0;
        }
        if (pillager.distanceToSqr(target) > RANGE_SQUARED || !pillager.getSensing().hasLineOfSight(target))
        {
            aimTicks = 0;
            if (--pathDelay <= 0)
            {
                pillager.getNavigation().moveTo(target, 1D);
                pathDelay = 10;
            }
            return;
        }

        pillager.getNavigation().stop();
        pathDelay = 0;
        aimTicks = Math.min(AIM_TICKS, aimTicks + 1);
        long now = pillager.level().getGameTime();
        if (aimTicks == AIM_TICKS && now >= nextActionTick)
            attack(target, weapon, gun, now);
    }

    private void attack(LivingEntity target, ItemStack weapon, GunItem gun, long now)
    {
        if (!reloadMagazine.isEmpty())
        {
            if (reloadWeapon == weapon && !FlansEquipment.hasLoadedRound(weapon))
                FlansEquipment.loadMagazine(pillager, weapon, reloadMagazine);
            reloadMagazine = ItemStack.EMPTY;
            reloadWeapon = ItemStack.EMPTY;
        }
        if (!FlansEquipment.hasLoadedRound(weapon))
        {
            reloadMagazine = PillagerGuns.magazineFor(pillager, weapon);
            nextActionTick = now + 20;
            if (!reloadMagazine.isEmpty())
            {
                reloadWeapon = weapon;
                int reloadTicks = Math.max(1, Mth.ceil(gun.getActualReloadTime(weapon, pillager.level().registryAccess(), pillager.getOffhandItem(), pillager)));
                nextActionTick = now + reloadTicks;
                FlansEquipment.playReloadSound(pillager, weapon);
                FlansEquipment.animateReload(pillager, InteractionHand.MAIN_HAND, reloadTicks);
            }
            return;
        }

        Vec3 origin = pillager.getEyePosition();
        Vec3 direction = target.getBoundingBox().getCenter().subtract(origin);
        if (FlansEquipment.fire(pillager, InteractionHand.MAIN_HAND, origin, direction, true, true))
            nextActionTick = now + Math.max(10, Mth.ceil(gun.getConfigType().getShootDelay(weapon)));
        else
            nextActionTick = now + 10;
    }
}
