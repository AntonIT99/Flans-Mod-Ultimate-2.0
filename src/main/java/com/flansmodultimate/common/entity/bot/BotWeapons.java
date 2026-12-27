package com.flansmodultimate.common.entity.bot;

import com.flansmodultimate.api.equipment.EquippedWeaponProperties;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.equipment.WeaponKind;
import com.flansmodultimate.apocalyse.common.util.ApocalypseGunCombat;
import com.flansmodultimate.common.item.GrenadeItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ShootableItem;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.platform.item.ItemAttributes;
import com.flansmodultimate.platform.item.ItemStackData;
import lombok.Getter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * The weapons of a {@link FlanBot}: a gun, a blade, or both, of which one is in its hand and the other put away, and a shield
 * beside a one-handed one. Server side.
 */
public final class BotWeapons
{
    /** Spare magazines a soldier carries at most. */
    private static final int RESERVE_SLOTS = 5;
    /** Least melee damage, bare hands dealing 1, that makes a weapon worth striking with rather than shooting. */
    private static final double MIN_STRIKE_DAMAGE = 4D;
    private static final double FIST_DAMAGE = 1D;
    private static final double FIST_SPEED = 4D;
    private static final double FIST_REACH = 3D;
    /** Fewest ticks between two strikes; a hit just struck stays invulnerable for half a second. */
    private static final int MIN_STRIKE_DELAY = 12;
    private static final double TICKS_PER_SECOND = 20D;
    /** A gun that needs longer than this many ticks for its next shot, to cycle or reload, is no help against an enemy in reach. */
    private static final float SLOW_SHOT = 20F;
    private static final String NBT_HOLSTERED = "Holstered";

    private final Mob bot;
    @Getter
    private final ApocalypseGunCombat gun;
    /** The weapon put away: the blade while the gun is in hand, and the other way round. */
    private ItemStack holstered = ItemStack.EMPTY;

    public BotWeapons(Mob bot, DoubleSupplier aimLean)
    {
        this.bot = bot;
        gun = new ApocalypseGunCombat(bot, ApocalypseGunCombat.Profile.BOT, RESERVE_SLOTS, aimLean);
    }

    /** Whether the stack shoots, rather than being swung, thrown or held up as a shield. */
    static boolean isFirearm(ItemStack stack)
    {
        return FlansEquipment.getWeaponKind(stack).filter(kind -> kind.ranged() && !kind.throwable() && !kind.shield()).isPresent();
    }

    private static boolean isShield(ItemStack stack)
    {
        return FlansEquipment.getWeaponKind(stack).filter(WeaponKind::shield).isPresent();
    }

    /** Deployable guns are set up on the ground first, which soldiers do not do. */
    private static boolean isCarriedFirearm(ItemStack stack)
    {
        return isFirearm(stack) && !FlansEquipment.isDeployable(stack);
    }

    /** @return the damage of a strike with the stack in hand, as a player holding it deals */
    static double strikeDamage(ItemStack stack)
    {
        return ItemAttributes.mainHandValue(stack, Attributes.ATTACK_DAMAGE, FIST_DAMAGE);
    }

    static double strikeReach(ItemStack stack)
    {
        return ItemAttributes.mainHandValue(stack, ItemAttributes.meleeReachAttribute(), FIST_REACH);
    }

    static int strikeDelay(ItemStack stack)
    {
        double speed = ItemAttributes.mainHandValue(stack, Attributes.ATTACK_SPEED, FIST_SPEED);
        int delay = speed > 0D ? (int) Math.ceil(TICKS_PER_SECOND / speed) : (int) TICKS_PER_SECOND;
        int swing = FlansEquipment.getWeaponProperties(stack, ItemStack.EMPTY).map(EquippedWeaponProperties::meleeTime).orElse(0);
        return Math.max(MIN_STRIKE_DELAY, Math.max(delay, swing));
    }

    /** Whether a soldier given these items has something to fight with. */
    public static boolean canArm(List<ItemStack> items)
    {
        return items.stream().anyMatch(BotWeapons::isCarriedFirearm) || !pickBlade(items).isEmpty();
    }

    /** The hardest hitting of the items made to strike with; one made to be thrown only when there is no other, and never a grenade. */
    static ItemStack pickBlade(List<ItemStack> items)
    {
        return items.stream().filter(stack -> !isFirearm(stack) && !isShield(stack) && !(stack.getItem() instanceof GrenadeItem) && strikeDamage(stack) > FIST_DAMAGE + 1D)
            .max(Comparator.comparing((ItemStack stack) -> !isThrown(stack)).thenComparingDouble(BotWeapons::strikeDamage)).orElse(ItemStack.EMPTY);
    }

    private static boolean isThrown(ItemStack stack)
    {
        return FlansEquipment.getWeaponKind(stack).filter(WeaponKind::throwable).isPresent();
    }

    /** Arms the soldier with the first gun it can carry and the best blade among the items, and loads the gun with their ammunition. */
    void equip(List<ItemStack> items)
    {
        ItemStack firearm = items.stream().filter(BotWeapons::isCarriedFirearm).findFirst().map(ItemStack::copy).orElse(ItemStack.EMPTY);
        ItemStack blade = pickBlade(items).copyWithCount(1);
        ItemStack inHand = firearm.isEmpty() ? blade : firearm;
        bot.setItemSlot(EquipmentSlot.MAINHAND, inHand);
        holstered = !firearm.isEmpty() && strikeDamage(blade) >= MIN_STRIKE_DAMAGE ? blade : ItemStack.EMPTY;
        if (!firearm.isEmpty())
            load(firearm, items);
        if (inHand.isEmpty() || isOneHanded(inHand))
            items.stream().filter(BotWeapons::isShield).findFirst().ifPresent(shield -> bot.setItemSlot(EquipmentSlot.OFFHAND, shield.copyWithCount(1)));
    }

    /** Arms the soldier with the gun its bot type rolled, and random spare magazines. */
    void equipRolled(ItemStack stack, RandomSource random)
    {
        bot.setItemSlot(EquipmentSlot.MAINHAND, stack);
        gun.stockReserve(random, random.nextInt(4) + 2);
    }

    private static boolean isOneHanded(ItemStack stack)
    {
        return !(stack.getItem() instanceof GunItem item) || item.getConfigType().isOneHanded();
    }

    private void load(ItemStack firearm, List<ItemStack> items)
    {
        if (!(firearm.getItem() instanceof GunItem gunItem))
            return;
        List<ItemStack> ammunition = new ArrayList<>(items.stream().filter(stack -> FlansEquipment.acceptsAmmunition(firearm, stack)).toList());
        if (ammunition.isEmpty())
            FlansEquipment.createDefaultAmmunition(firearm).ifPresent(ammunition::add);
        if (ammunition.isEmpty())
            return;
        GunType type = gunItem.getConfigType();
        for (int slot = 0; slot < Math.max(1, type.getNumAmmoItemsInGun(firearm)); slot++)
        {
            if (!ShootableItem.hasRoundsLeft(gunItem.getAmmoItemStack(firearm, slot, bot.level().registryAccess())))
                gunItem.setBulletItemStack(firearm, ammunition.get(0).copyWithCount(1), slot, bot.level().registryAccess());
        }
        // The spare magazines are never used up, so one of each kind is enough.
        ammunition.forEach(stack -> gun.addReserve(stack.copyWithCount(1)));
    }

    /** Whether the gun is in hand. */
    public boolean hasFirearmInHand()
    {
        return isFirearm(bot.getMainHandItem());
    }

    /** Whether the soldier has no gun and has to close in. */
    public boolean isMeleeOnly()
    {
        return !hasFirearmInHand() && !isFirearm(holstered);
    }

    /** Whether the soldier can hurt anyone. */
    public boolean isArmed()
    {
        return hasFirearmInHand() || isFirearm(holstered) || strikeDamage(bot.getMainHandItem()) > FIST_DAMAGE;
    }

    /**
     * Whether a soldier with a gun does better striking an enemy within reach: with a blade that hurts more than the gun does in the
     * same time, or while the gun is cycling slowly or reloading. Without a blade it strikes with a gun that is made for it, such as
     * one with a bayonet.
     */
    public boolean prefersStriking()
    {
        boolean gunInHand = hasFirearmInHand();
        ItemStack firearm = gunInHand ? bot.getMainHandItem() : holstered;
        ItemStack striking = gunInHand && !holstered.isEmpty() ? holstered : bot.getMainHandItem();
        double damage = strikeDamage(striking);
        if (damage < MIN_STRIKE_DAMAGE)
            return false;
        return !gun.isReadyWithin(SLOW_SHOT) || damage / strikeDelay(striking) > shotDamageRate(firearm);
    }

    private static double shotDamageRate(ItemStack firearm)
    {
        return FlansEquipment.getWeaponProperties(firearm, FlansEquipment.getLoadedAmmunition(firearm).orElse(ItemStack.EMPTY))
            .map(properties -> properties.damage() * Math.max(1, properties.projectiles()) / Math.max(1D, ApocalypseGunCombat.BOT_SEMI_AUTOMATIC_DELAY * properties.shotDelay())).orElse(0D);
    }

    /** Takes the blade in hand, if the soldier carries one beside its gun. */
    void drawBlade()
    {
        if (hasFirearmInHand() && !holstered.isEmpty())
            swap();
    }

    /** Takes the gun back in hand, if it was put away. */
    void drawGun()
    {
        if (isFirearm(holstered))
            swap();
    }

    private void swap()
    {
        ItemStack inHand = bot.getMainHandItem();
        bot.setItemSlot(EquipmentSlot.MAINHAND, holstered);
        holstered = inHand;
    }

    /**
     * Strikes the target with the weapon in hand.
     *
     * @return ticks until the next strike
     */
    int strike(LivingEntity target)
    {
        int delay = strikeDelay(bot.getMainHandItem());
        // The swing itself plays a Flan weapon's melee sound.
        bot.swing(InteractionHand.MAIN_HAND);
        FlansEquipment.animateMelee(bot, InteractionHand.MAIN_HAND);
        bot.doHurtTarget(target);
        return delay;
    }

    /** Drops what the soldier's hands do not hold. */
    void dropCarried()
    {
        gun.dropReserve();
        if (!holstered.isEmpty())
            Containers.dropItemStack(bot.level(), bot.getX(), bot.getY(), bot.getZ(), holstered);
        holstered = ItemStack.EMPTY;
    }

    void save(CompoundTag tag)
    {
        gun.save(tag);
        if (!holstered.isEmpty())
            tag.put(NBT_HOLSTERED, ItemStackData.save(holstered, bot.level().registryAccess()));
    }

    void load(CompoundTag tag)
    {
        gun.load(tag);
        holstered = tag.contains(NBT_HOLSTERED) ? ItemStackData.parse(bot.level().registryAccess(), tag.getCompound(NBT_HOLSTERED)) : ItemStack.EMPTY;
        // Saved in the middle of a scuffle, it starts over with the gun in hand.
        drawGun();
    }
}
