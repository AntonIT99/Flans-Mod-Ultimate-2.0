package com.flansmodultimate.apocalyse.common.util;

import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.handler.ShootingHandler;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.nbt.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.DoubleSupplier;

/**
 * Gun handling for autonomous shooters: the Apocalypse's, ported from the 1.12.2
 * {@code EntityFlansModShooter} and {@code EntitySkullDrone}, and the content-pack bots of the
 * Labjac Edition, which descend from the former.
 *
 * <p>
 * Each call to {@link #tryFire} is one trigger pull. Automatic guns may fire several rounds
 * in that tick, carrying fractional cooldowns through {@link ShotCooldown}. When the gun runs dry it
 * reloads from the shooter's reserve magazines, waiting out the weapon's reload time before the next shot.
 * The legacy shooters differed in their timings, aim and ammunition use, which {@link Profile} captures.
 * </p>
 */
public final class ApocalypseGunCombat
{
    /** Shoot delays a {@link Profile#BOT} waits between two semi-automatic shots. */
    public static final float BOT_SEMI_AUTOMATIC_DELAY = 3F;
    private static final String NBT_RESERVE = "ApocalypseReserveAmmo";
    private static final String NBT_SHOOT_DELAY = "ApocalypseShootDelay";

    /** The per-shooter differences between the 1.12.2 survivor and drone gun code. */
    public enum Profile
    {
        /**
         * {@code EntityFlansModShooter}: fires from the eyes at the target's eyes with a small random
         * lean, waits twice the shoot delay between semi-automatic shots and three shoot delays
         * after every third burst round, and reloads in the gun's own reload time.
         */
        SURVIVOR,
        /**
         * {@code EntitySkullDrone}: fires from a block below its body at the target's feet with
         * five times the gun's spread plus ten, never faster than every five ticks on semi-auto,
         * and takes three times the gun's reload time to reload.
         */
        DRONE,
        /**
         * The Labjac Edition's {@code EntityFlansBot}: aims as {@link #SURVIVOR} does with a lean its owner
         * supplies, waits twice the shoot delay between automatic shots, three times between semi-automatic
         * ones and four times after every third burst round, and never uses up its reserve magazines.
         */
        BOT
    }

    private static final float SURVIVOR_AIM_LEAN = 0.5F;

    private final Mob owner;
    private final Profile profile;
    private final int reserveSlots;
    /** How far {@link Profile#BOT} shots lean away from the target, as a share of each aim component. */
    private final DoubleSupplier aimLean;
    private final List<ItemStack> reserve = new ArrayList<>();
    private float shootDelay;
    private int soundDelay;

    public ApocalypseGunCombat(Mob owner, Profile profile, int reserveSlots)
    {
        this(owner, profile, reserveSlots, () -> SURVIVOR_AIM_LEAN);
    }

    /**
     * @param aimLean
     *            the current aim lean of a {@link Profile#BOT} shooter; other profiles keep their legacy aim
     */
    public ApocalypseGunCombat(Mob owner, Profile profile, int reserveSlots, DoubleSupplier aimLean)
    {
        this.owner = owner;
        this.profile = profile;
        this.reserveSlots = reserveSlots;
        this.aimLean = aimLean;
    }

    /** Counts the weapon's delays down. Call once per server tick. */
    public void tick()
    {
        shootDelay = ShotCooldown.tick(shootDelay);
        if (soundDelay > 0)
            soundDelay--;
    }

    public boolean isReady()
    {
        return ShotCooldown.isReady(shootDelay);
    }

    /** Whether the next shot can be fired within that many ticks. */
    public boolean isReadyWithin(float ticks)
    {
        return shootDelay <= ticks;
    }

    /** Holds the next shot back by that many more ticks. */
    public void addDelay(float ticks)
    {
        if (ticks > 0F)
            shootDelay = Math.max(shootDelay, 0F) + ticks;
    }

    public boolean hasGun()
    {
        return owner.getMainHandItem().getItem() instanceof GunItem;
    }

    /** Stocks a spare magazine, as long as a reserve slot is free. */
    public void addReserve(ItemStack ammo)
    {
        if (!ammo.isEmpty() && reserve.size() < reserveSlots)
            reserve.add(ammo);
    }

    /** Gives the held gun {@code count} spare magazines of ammunition it accepts. */
    public void stockReserve(RandomSource random, int count)
    {
        if (!(owner.getMainHandItem().getItem() instanceof GunItem gunItem))
            return;
        for (int i = 0; i < count; i++)
        {
            ApocalypseGunHelper.spareAmmoFor(gunItem.getConfigType(), random, profile != Profile.DRONE).ifPresent(stack ->
            {
                stack.setCount(1);
                addReserve(stack);
            });
        }
    }

    /** Stocks one copy of whatever the held gun is loaded with, as the 1.12.2 boss armed its drones. */
    public void stockCopyOfLoadedAmmo()
    {
        ItemStack gunStack = owner.getMainHandItem();
        if (gunStack.getItem() instanceof GunItem gunItem)
        {
            ItemStack loaded = gunItem.getAmmoItemStack(gunStack, 0, owner.level().registryAccess());
            if (loaded.getItem() instanceof ShootableItem shootable)
            {
                ItemStack spare = loaded.copyWithCount(1);
                if (!ShootableItem.hasRoundsLeft(spare))
                    ShootableItem.setRoundsRemaining(spare, Math.max(1, shootable.getConfigType().getRoundsPerItem()));
                addReserve(spare);
            }
        }
    }

    public void dropReserve()
    {
        for (ItemStack stack : reserve)
            Containers.dropItemStack(owner.level(), owner.getX(), owner.getY(), owner.getZ(), stack);
        reserve.clear();
    }

    /**
     * Pulls the trigger at {@code target}.
     *
     * @return {@code true} if at least one round left the barrel, even if a later round needed a reload
     */
    public boolean tryFire(Entity target)
    {
        if (owner.level().isClientSide || !isReady())
            return false;
        ItemStack gunStack = owner.getMainHandItem();
        if (!(gunStack.getItem() instanceof GunItem gunItem))
            return false;
        boolean automaticFire = gunItem.getConfigType().getFireMode(gunStack).isAutomaticFire();
        boolean fired = false;
        while (isReady() && target.isAlive() && !target.isRemoved())
        {
            if (!tryFireRound(gunItem, gunStack, target))
                return fired;
            fired = true;
            if (!automaticFire)
                break;
        }
        return fired;
    }

    private boolean tryFireRound(GunItem gunItem, ItemStack gunStack, Entity target)
    {
        GunType gunType = gunItem.getConfigType();

        int slot = findLoadedSlot(gunItem, gunStack);
        if (slot < 0)
        {
            if (reload(gunItem, gunStack) || profile == Profile.DRONE)
            {
                // The legacy drone tried to reload, sound and delay included, whether or not
                // it had anything left to load.
                float reloadTime = gunType.getReloadTime(gunStack);
                shootDelay = profile == Profile.DRONE ? reloadTime * 3F : reloadTime;
                playSound(gunType.getReloadSound(gunStack), gunType.getReloadSoundRange(), gunType.isDistortSound(), false);
            }
            return false;
        }

        ItemStack ammoStack = gunItem.getAmmoItemStack(gunStack, slot, owner.level().registryAccess());
        if (!(ammoStack.getItem() instanceof ShootableItem shootableItem))
            return false;
        ShootableType shootableType = shootableItem.getConfigType();
        boolean lastBullet = ShootableItem.getRoundsRemaining(ammoStack) == 1;

        if (!fire(gunType, gunStack, shootableType, ammoStack, target, () ->
        {
            ShootableItem.consumeRound(ammoStack);
            gunItem.setBulletItemStack(gunStack, ammoStack, slot, owner.level().registryAccess());
        }))
            return false;

        if (profile != Profile.DRONE)
        {
            ModUtils.dropItem(owner.level(), owner, shootableType.getDropItemOnShoot(), shootableType.getContentPack());
            ModUtils.dropItem(owner.level(), owner, gunType.getDropItemOnShoot(), gunType.getContentPack());
        }
        GunArmPoses.onShotFired(owner, InteractionHand.MAIN_HAND);

        if (soundDelay <= 0 && playSound(gunType.getShootSound(gunStack, lastBullet), gunType.getGunSoundRange(), gunType.isDistortSound(), gunType.isSilencedSound(gunStack)))
            soundDelay = gunType.getShootSoundLength();

        shootDelay = ShotCooldown.charge(shootDelay, nextShotDelay(gunType, gunStack, ShootableItem.getRoundsFired(ammoStack)));
        return true;
    }

    private boolean fire(GunType gunType, ItemStack gunStack, ShootableType shootableType, ItemStack ammoStack, Entity target, ShootingHandler consume)
    {
        Vec3 origin;
        Vec3 direction;
        FireableGun fireableGun;
        RandomSource random = owner.getRandom();
        if (profile == Profile.DRONE)
        {
            origin = owner.position().subtract(0D, 1D, 0D);
            direction = target.position().subtract(origin);
            FireableGun base = new FireableGun(gunType, gunStack, owner, null, EnumMovement.NONE, true);
            fireableGun = new FireableGun(gunType, base.getDamage(), base.getSpread() * 5F + 10F, base.getBulletSpeed(), base.getBulletSpeedMultiplier(), EnumSpreadPattern.CIRCLE);
        }
        else
        {
            origin = owner.getEyePosition();
            direction = target.getEyePosition().subtract(origin).normalize();
            float lean = profile == Profile.BOT ? (float) Math.max(0D, aimLean.getAsDouble()) : SURVIVOR_AIM_LEAN;
            direction = direction.add(random.nextFloat() * direction.x * lean, random.nextFloat() * direction.y * lean, random.nextFloat() * direction.z * lean);
            fireableGun = new FireableGun(gunType, gunStack, owner, null, EnumMovement.NONE, !owner.onGround());
            fireableGun.fireFromHand(owner, gunStack);
        }
        if (direction.lengthSqr() < 1.0E-6D)
            return false;

        ShootingHelper.fireWeapon(owner.level(), fireableGun, shootableType, gunType.getNumBullets(gunStack, shootableType), origin, direction.normalize(), owner, owner,
            ShootableItem.getRoundsFired(ammoStack), consume);
        return true;
    }

    private float nextShotDelay(GunType gunType, ItemStack gunStack, int roundsFired)
    {
        float delay = gunType.getShootDelay(gunStack);
        EnumFireMode mode = gunType.getFireMode(gunStack);
        if (profile == Profile.DRONE)
            return mode == EnumFireMode.SEMIAUTO ? Math.max(delay, 5F) : delay;
        if (profile == Profile.BOT)
            return switch (mode)
            {
                case SEMIAUTO -> BOT_SEMI_AUTOMATIC_DELAY * delay;
                case BURST -> roundsFired % 3 == 0 ? 4F * delay : 2F * delay;
                default -> 2F * delay;
            };
        return switch (mode)
        {
            case SEMIAUTO -> 2F * delay;
            case BURST -> roundsFired % 3 == 0 ? 3F * delay : delay;
            default -> delay;
        };
    }

    /** Fills every empty magazine slot of the gun from the fullest compatible reserve magazine. */
    private boolean reload(GunItem gunItem, ItemStack gunStack)
    {
        GunType gunType = gunItem.getConfigType();
        if (gunType.isDeployable())
            return false;
        boolean reloaded = false;
        int slots = gunType.getNumAmmoItemsInGun(gunStack);
        for (int slot = 0; slot < slots; slot++)
        {
            if (ShootableItem.hasRoundsLeft(gunItem.getAmmoItemStack(gunStack, slot, owner.level().registryAccess())))
                continue;
            int best = bestReserveIndex(gunType);
            if (best >= 0)
            {
                replaceMagazine(gunItem, gunStack, slot, best);
                reloaded = true;
            }
        }
        return reloaded;
    }

    private int bestReserveIndex(GunType gunType)
    {
        int best = -1;
        int bestRounds = 0;
        for (int i = 0; i < reserve.size(); i++)
        {
            ItemStack candidate = reserve.get(i);
            if (!(candidate.getItem() instanceof ShootableItem shootable) || !gunType.getAmmoTypes().contains(shootable.getConfigType()))
                continue;
            int rounds = ShootableItem.getRoundsRemaining(candidate);
            if (rounds > bestRounds)
            {
                best = i;
                bestRounds = rounds;
            }
        }
        return best;
    }

    private void replaceMagazine(GunItem gunItem, ItemStack gunStack, int slot, int best)
    {
        ItemStack spent = gunItem.getAmmoItemStack(gunStack, slot, owner.level().registryAccess());
        if (profile != Profile.DRONE && spent.getItem() instanceof ShootableItem shootable)
            ModUtils.dropItem(owner.level(), owner, shootable.getConfigType().getDropItemOnReload(), shootable.getConfigType().getContentPack());
        ItemStack magazine = reserve.get(best);
        gunItem.setBulletItemStack(gunStack, magazine.copyWithCount(1), slot, owner.level().registryAccess());
        // Legacy drones reloaded in creative mode and bots never run dry; their reserve stacks are reusable.
        if (profile == Profile.SURVIVOR)
        {
            magazine.shrink(1);
            if (magazine.isEmpty())
                reserve.remove(best);
        }
    }

    private int findLoadedSlot(GunItem gunItem, ItemStack gunStack)
    {
        int slots = gunItem.getConfigType().getNumAmmoItemsInGun(gunStack);
        for (int slot = 0; slot < slots; slot++)
        {
            ItemStack ammo = gunItem.getAmmoItemStack(gunStack, slot, owner.level().registryAccess());
            if (ammo.getItem() instanceof ShootableItem && ShootableItem.hasRoundsLeft(ammo))
                return slot;
        }
        return -1;
    }

    private boolean playSound(String sound, float range, boolean distort, boolean silenced)
    {
        if (StringUtils.isBlank(sound))
            return false;
        PacketPlaySound.sendSoundPacket(owner, range, sound, distort, silenced);
        return true;
    }

    public void save(CompoundTag tag)
    {
        ListTag list = new ListTag();
        for (ItemStack stack : reserve)
            list.add(ItemStackData.save(stack, owner.level().registryAccess()));
        tag.put(NBT_RESERVE, list);
        tag.putFloat(NBT_SHOOT_DELAY, shootDelay);
    }

    public void load(CompoundTag tag)
    {
        reserve.clear();
        for (Tag entry : tag.getList(NBT_RESERVE, Tag.TAG_COMPOUND))
            Optional.of(ItemStackData.parse(owner.level().registryAccess(), (CompoundTag) entry)).filter(stack -> !stack.isEmpty()).ifPresent(this::addReserve);
        // Old saves may contain a drone whose only reserve was consumed. Its magazine
        // still identifies the reusable ammo it should have carried.
        if (profile == Profile.DRONE && reserve.isEmpty())
            stockCopyOfLoadedAmmo();
        shootDelay = tag.getFloat(NBT_SHOOT_DELAY);
    }
}
