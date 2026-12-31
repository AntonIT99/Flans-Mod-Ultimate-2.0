package com.wolffsmod.npcs.combat;

import com.flansmodultimate.api.entity.SoundRange;
import com.flansmodultimate.api.equipment.FlansAbilities;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.equipment.FlansMelee;
import com.flansmodultimate.api.projectiles.FlansProjectiles;
import com.flansmodultimate.api.projectiles.ProjectileParameters;
import com.wolffsmod.npcs.combat.NpcWeaponOptions.Feature;
import com.wolffsmod.npcs.crew.NpcCrew;
import com.wolffsmod.npcs.platform.NpcPlatform;
import com.wolffsmod.npcs.properties.NpcSounds;
import com.wolffsmod.npcs.sim.NpcServerRules;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import noppes.npcs.EventHooks;
import noppes.npcs.api.constants.PotionEffectType;
import noppes.npcs.api.event.NpcEvent;
import noppes.npcs.api.wrapper.ItemStackWrapper;
import noppes.npcs.entity.EntityNPCInterface;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Executes equipped items rather than copying NPC projectile/effect settings into synthetic projectiles. The statistics the
 * NPC keeps its own value for, chosen in Main hand and Off hand properties, replace the item's while it attacks.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NpcItemAttacks
{
    // Vanilla's crossbow launch velocity, independent of pi.
    @SuppressWarnings("java:S9133")
    public static final float CROSSBOW_VELOCITY = 3.15F;

    /**
     * Strikes with the selected hand, alternating only when melee dual wield is enabled. Each custom melee statistic comes from the NPC instead:
     * damage, knockback, and its effect in place of the item's enchantment and hit effects.
     */
    public static boolean melee(EntityNPCInterface npc, Entity target)
    {
        if (npc.level().isClientSide || !target.isAlive())
            return false;
        InteractionHand hand = NpcEquipment.meleeHand(npc);
        ItemStack weapon = hand == InteractionHand.OFF_HAND ? npc.getOffhandItem() : npc.getMainHandItem();
        NpcMeleeState state = NpcEquipment.enabled(npc, Feature.MELEE_DUAL_WIELD) ? ((NpcMeleeState.Holder) npc).wolffsmodnpcsMeleeState() : null;
        if (state != null)
            state.begin(hand);
        try
        {
            return melee(npc, target, weapon, hand);
        }
        finally
        {
            if (state != null)
                state.finish(hand);
        }
    }

    private static boolean melee(EntityNPCInterface npc, Entity target, ItemStack weapon, InteractionHand hand)
    {
        boolean itemDamage = NpcEquipment.inherits(npc, EquipmentProperty.MELEE_DAMAGE);
        float damage = itemDamage ? (float) NpcEquipment.meleeDamage(weapon) : npc.stats.melee.getStrength();
        if (target instanceof LivingEntity living)
        {
            if (itemDamage)
                damage = NpcPlatform.meleeDamage(npc, weapon, living, damage);
            NpcEvent.MeleeAttackEvent event = new NpcEvent.MeleeAttackEvent(npc.wrappedNPC, living, damage);
            if (EventHooks.onNPCAttacksMelee(npc, event))
                return false;
            damage = event.damage;
        }
        if (!hurtMelee(npc, target, weapon, damage))
            return false;
        applyMeleeEffects(npc, target, weapon, hand);
        return true;
    }

    /** Matches Custom NPCs' rapid melee policy using the cadence the attack AI actually chose. */
    private static boolean hurtMelee(EntityNPCInterface npc, Entity target, ItemStack weapon, float damage)
    {
        int delay = NpcEquipment.itemMelee(npc, EquipmentProperty.MELEE_DELAY) ? NpcEquipment.meleeDelay(weapon) : npc.stats.melee.getDelay();
        NpcMeleeState state = NpcEquipment.enabled(npc, Feature.MELEE_DUAL_WIELD) ? ((NpcMeleeState.Holder) npc).wolffsmodnpcsMeleeState() : null;
        long tick = npc.level().getGameTime();
        // The previous hand's recovery controls when this strike arrives, even if this weapon itself is slower.
        boolean rapid = delay < 10 || state != null && state.followsRapidHit(target.getId(), tick);
        int previousImmunity = target.invulnerableTime;
        if (rapid)
            target.invulnerableTime = 0;
        boolean accepted = false;
        try
        {
            accepted = target.hurt(FlansMelee.source(npc.damageSources().mobAttack(npc), weapon), damage);
            if (accepted && state != null)
                state.hit(target.getId(), tick, delay);
            return accepted;
        }
        finally
        {
            // A shield, damage hook or other rejection must not expose the victim to another attacker.
            if (rapid && !accepted)
                target.invulnerableTime = previousImmunity;
        }
    }

    private static void applyMeleeEffects(EntityNPCInterface npc, Entity target, ItemStack weapon, InteractionHand hand)
    {
        boolean itemEffect = NpcEquipment.inherits(npc, EquipmentProperty.MELEE_EFFECT);
        int fire = NpcEquipment.fireSeconds(weapon, npc);
        if (itemEffect && fire > 0)
            NpcPlatform.ignite(target, fire);
        if (target instanceof LivingEntity living)
        {
            if (NpcEquipment.inherits(npc, EquipmentProperty.MELEE_KNOCKBACK))
            {
                double knockback = NpcPlatform.meleeKnockback(npc, weapon, living,
                    EquipmentAttributes.value(weapon, EquipmentSlot.MAINHAND, net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_KNOCKBACK, 0D));
                if (knockback > 0D)
                    living.knockback(knockback * 0.5D, Math.sin(Math.toRadians(npc.getYRot())), -Math.cos(Math.toRadians(npc.getYRot())));
            }
            else
                npcKnockback(npc, living);
            if (itemEffect)
                NpcPlatform.meleePostAttackEffects(npc, living, weapon, NpcEquipment.enabled(npc, Feature.MELEE_DUAL_WIELD));
            else
                npcEffect(npc, living);
            NpcPlatform.hurtEnemy(wearing(npc, weapon), living, npc);
            npc.setItemSlot(hand == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND, weapon);
        }
        npc.setLastHurtMob(target);
    }

    /** The stack that takes a hit's wear: the weapon, or an unworn copy where the server spares NPC melee weapons, so the item's own hit behaviour still runs. */
    private static ItemStack wearing(EntityNPCInterface npc, ItemStack weapon)
    {
        if (NpcServerRules.meleeDurability(npc))
            return weapon;
        ItemStack copy = weapon.copy();
        copy.setDamageValue(0);
        return copy;
    }

    /** The push Custom NPCs gives a target with the NPC's own melee knockback. */
    private static void npcKnockback(EntityNPCInterface npc, LivingEntity target)
    {
        float knockback = npc.stats.melee.getKnockback() * FlansEquipment.getKnockbackShare(target);
        if (knockback == 0F)
            return;
        double yaw = Math.toRadians(npc.getYRot());
        target.push(-Math.sin(yaw) * knockback * 0.5D, 0.1D + knockback * 0.04D, Math.cos(yaw) * knockback * 0.5D);
        npc.setDeltaMovement(npc.getDeltaMovement().multiply(0.6D, 1D, 0.6D));
    }

    /** The effect Custom NPCs applies with the NPC's own melee stats: a potion effect, or fire. */
    private static void npcEffect(EntityNPCInterface npc, LivingEntity target)
    {
        int type = npc.stats.melee.getEffectType();
        int seconds = npc.stats.melee.getEffectTime();
        if (type == 0)
            return;
        if (type == NpcEquipmentImport.FIRE_EFFECT)
        {
            NpcPlatform.ignite(target, seconds);
            return;
        }
        MobEffect effect = PotionEffectType.getMCType(type);
        if (effect != null)
            target.addEffect(NpcPlatform.effectInstance(effect, seconds * 20, npc.stats.melee.getEffectStrength()));
    }

    public static boolean ranged(EntityNPCInterface npc, LivingEntity target)
    {
        if (npc.level().isClientSide || NpcCrew.holdsFire(npc) || target == null || !target.isAlive() || target.level() != npc.level())
            return false;
        ItemStack weapon = NpcEquipment.rangedWeapon(npc);
        if (com.wolffsmod.npcs.tactics.NpcInfantryAirDefense.holdsFire(npc, target, weapon))
            return false;
        boolean fired = ranged(npc, target, weapon);
        if (fired)
        {
            FlansAbilities.reveal(npc);
            NpcAmmunition.refillEmptySlots(npc);
        }
        return fired;
    }

    private static boolean ranged(EntityNPCInterface npc, LivingEntity target, ItemStack weapon)
    {
        if (weapon == npc.getOffhandItem() && weapon != npc.getMainHandItem())
            return fireFlan(npc, target, InteractionHand.OFF_HAND);
        // Thrown from the projectile slot or the inventory, which loses the stack once it is used up.
        if (weapon != npc.getMainHandItem())
            return FlansProjectiles.isGrenade(weapon) ? grenade(npc, target, weapon) : throwFlan(npc, target, weapon);
        if (FlansEquipment.getWeaponKind(weapon).isPresent())
            return fireFlan(npc, target, InteractionHand.MAIN_HAND);
        if (FlansProjectiles.isGrenade(weapon))
            return grenade(npc, target, weapon);
        if (weapon.getItem() instanceof NpcWeaponAdapter adapter)
            return adapter.fireNpcWeapon(npc, target, weapon);
        if (weapon.getItem() instanceof BowItem bow)
            return bow(npc, target, weapon, bow);
        if (weapon.getItem() instanceof CrossbowItem crossbow)
            return crossbow(npc, target, weapon, crossbow);
        return throwable(npc, target, weapon);
    }

    /** Fires the Flan weapon held in either hand with its own ammunition, attachments and sounds. */
    public static boolean fireFlan(EntityNPCInterface npc, LivingEntity target, InteractionHand hand)
    {
        if (npc.level().isClientSide || NpcCrew.holdsFire(npc) || target == null || !target.isAlive() || target.level() != npc.level())
            return false;
        ItemStack weapon = npc.getItemInHand(hand);
        if (com.wolffsmod.npcs.tactics.NpcInfantryAirDefense.holdsFire(npc, target, weapon))
            return false;
        var flanWeapon = FlansEquipment.getWeaponProperties(weapon, ItemStack.EMPTY);
        if (flanWeapon.isEmpty())
            return false;
        if (flanWeapon.get().throwable())
        {
            boolean thrown = throwFlan(npc, target, weapon);
            if (thrown)
                npc.setItemInHand(hand, weapon.isEmpty() ? ItemStack.EMPTY : weapon);
            return thrown;
        }
        ItemStack ammunition = FlansEquipment.getLoadedAmmunition(weapon).orElse(ItemStack.EMPTY);
        double blast = NpcBlastSafety.reach(ammunition);
        if (!NpcVehicleCombat.mayFire(npc, target, npc.getEyePosition(), FlansProjectiles.getArmorPerformance(ammunition, FlansEquipment.getLoadedRoundIndex(weapon)), blast > 0D))
            return false;
        if (NpcBlastSafety.tooClose(npc, target, blast))
            return false;
        Vec3 aim = target.getEyePosition().subtract(npc.getEyePosition());
        boolean itemSound = NpcEquipment.inherits(npc, EquipmentProperty.FIRING_SOUND.inHand(hand));
        Vec3 direction = NpcSkill.aimError(npc, target).apply(flanDirection(npc, target, hand, weapon, aim));
        boolean fired = FlansEquipment.fire(npc, hand, npc.getEyePosition(), direction, itemSound && NpcEquipment.enabled(npc, Feature.FIRE_SOUNDS), NpcEquipment.enabled(npc, Feature.SHOOT_PARTICLES),
            NpcEquipment.rangedOverrides(npc, hand));
        if (!fired)
            return false;
        FlansAbilities.reveal(npc);
        if (!itemSound)
            playOwnFiringSound(npc);
        return true;
    }

    /** The NPC's own firing sound, played in place of the item's when the NPC keeps its own, carrying as far as a gun's. */
    private static void playOwnFiringSound(EntityNPCInterface npc)
    {
        NpcSounds.play(npc, npc.stats.ranged.getSound(0), SoundRange.GUN_FIRE);
    }

    private static boolean throwFlan(EntityNPCInterface npc, LivingEntity target, ItemStack weapon)
    {
        var prepared = FlansEquipment.prepareThrow(npc, weapon);
        if (prepared.isEmpty())
            return false;
        var shot = prepared.get();
        Vec3 direction = ProjectileAim.direction(target.getEyePosition().subtract(npc.getEyePosition()),
            NpcEquipment.enabled(npc, Feature.LEAD_TARGET) ? target.getDeltaMovement().scale(NpcSkill.leadShare(npc)) : Vec3.ZERO, shot.speed(),
            NpcEquipment.enabled(npc, Feature.BALLISTIC_AIM) ? shot.gravity() : 0D, shot.drag(), false);
        var launched = shot.launch(npc.getEyePosition(), NpcSkill.aimError(npc, target).apply(direction), NpcEquipment.enabled(npc, Feature.THROW_SOUNDS));
        if (launched.isEmpty())
            return false;
        AttackWarnings.launched(npc, weapon, shot, launched);
        finishThrow(npc, weapon, launched);
        return true;
    }

    /**
     * Throws a grenade, throwable Flan gun or native throwable the NPC carries in its projectile slot or inventory at the
     * target, as a throw beside its other attacks, without drawing it into a hand. It is used up as Use up ammunition says.
     * Server thread.
     *
     * @return whether it was thrown
     */
    public static boolean throwCarried(EntityNPCInterface npc, LivingEntity target, ItemStack stack)
    {
        if (npc.level().isClientSide || NpcCrew.holdsFire(npc) || target == null || !target.isAlive() || target.level() != npc.level())
            return false;
        NpcThrowing.Kind kind = NpcThrowing.kind(stack);
        if (kind == null)
            return false;
        boolean thrown = switch (kind)
        {
            case GRENADE -> grenade(npc, target, stack);
            case THROWN_WEAPON -> throwFlan(npc, target, stack);
            case NATIVE -> NpcThrowables.throwCarried(npc, target, stack);
        };
        if (thrown)
            FlansAbilities.reveal(npc);
        return thrown;
    }

    private static void finishThrow(EntityNPCInterface npc, ItemStack weapon, List<Entity> launched)
    {
        if (NpcEquipment.enabled(npc, Feature.CONSUME_AMMO))
            NpcAmmunition.consume(npc, weapon);
        else
            for (Entity entity : launched)
                if (entity instanceof AbstractArrow arrow)
                    arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        npc.updateClient = true;
        NpcThrowPresentation.clear(npc);
    }

    /** A held Flan gun swung in melee plays its melee animation and sound; other items have nothing to add. */
    public static void meleeFeedback(EntityNPCInterface npc)
    {
        if (npc.level().isClientSide)
            return;
        InteractionHand hand = NpcEquipment.meleeHand(npc);
        ItemStack weapon = hand == InteractionHand.OFF_HAND ? npc.getOffhandItem() : npc.getMainHandItem();
        if (FlansEquipment.getWeaponKind(weapon).isEmpty())
            return;
        if (NpcEquipment.enabled(npc, Feature.GUN_MELEE_ANIMATION))
            FlansEquipment.animateMelee(npc, hand);
        if (NpcEquipment.enabled(npc, Feature.MELEE_SOUNDS))
            FlansEquipment.playMeleeSound(npc, hand);
    }

    public static void launched(EntityNPCInterface npc, LivingEntity target, InteractionHand hand)
    {
        npc.updateClient = true;
        float damage = NpcEquipment.inherits(npc, EquipmentProperty.RANGED_DAMAGE.inHand(hand))
            ? NpcEquipment.flan(npc, hand).map(properties -> (float) properties.damage()).orElse(0F)
            : npc.stats.ranged.getStrength();
        EventHooks.onNPCRangedLaunched(npc, new NpcEvent.RangedLaunchedEvent(npc.wrappedNPC, target, damage));
    }

    private static Vec3 flanDirection(EntityNPCInterface npc, LivingEntity target, InteractionHand hand, ItemStack weapon, Vec3 direct)
    {
        boolean ownSpeed = !NpcEquipment.inherits(npc, EquipmentProperty.RANGED_SPEED.inHand(hand));
        if (NpcEquipment.flan(npc, hand).map(properties -> !ownSpeed && properties.speed() <= 0D || properties.throwable()).orElse(true))
            return direct;
        // The NPC's own speed stands in for the gun's; ammunition that declares a velocity still wins, as when it fires.
        ProjectileParameters parameters = new ProjectileParameters(FlansEquipment.getLoadedRoundIndex(weapon), !ownSpeed, 0F, 0F,
            ownSpeed ? (float) NpcEquipment.speed(npc.stats.ranged.getSpeed()) : 1F);
        var shot = FlansEquipment.getLoadedAmmunition(weapon).flatMap(ammo -> FlansProjectiles.prepare(npc, ammo, weapon, null, null, false, parameters));
        return shot.map(value -> ProjectileAim.direction(direct, NpcEquipment.enabled(npc, Feature.LEAD_TARGET) ? target.getDeltaMovement().scale(NpcSkill.leadShare(npc)) : Vec3.ZERO, value.speed(),
            NpcEquipment.enabled(npc, Feature.BALLISTIC_AIM) ? value.gravity() : 0D, value.drag(direct.length()), false)).orElse(direct);
    }

    private static boolean grenade(EntityNPCInterface npc, LivingEntity target, ItemStack weapon)
    {
        // A target within the grenade's reach is left to the NPC's other attacks rather than taking the thrower with it.
        if (!NpcEquipment.enabled(npc, Feature.GRENADES) || NpcThrowing.shouldWithholdGrenade(npc, target, weapon))
            return false;
        var prepared = FlansProjectiles.prepare(npc, weapon, ItemStack.EMPTY, null, null, false, new ProjectileParameters(0, true, 0F, 0F, 1F));
        if (prepared.isEmpty())
            return false;
        var shot = prepared.get();
        Vec3 direction = ProjectileAim.direction(target.getEyePosition().subtract(npc.getEyePosition()),
            NpcEquipment.enabled(npc, Feature.LEAD_TARGET) ? target.getDeltaMovement().scale(NpcSkill.leadShare(npc)) : Vec3.ZERO, shot.speed(),
            NpcEquipment.enabled(npc, Feature.BALLISTIC_AIM) ? shot.gravity() : 0D, shot.drag(), false);
        var launched = shot.launch(npc.getEyePosition(), NpcSkill.aimError(npc, target).apply(direction), NpcEquipment.enabled(npc, Feature.THROW_SOUNDS));
        if (launched.isEmpty())
            return false;
        AttackWarnings.launched(npc, weapon, shot, launched);
        finishThrow(npc, weapon, launched);
        if (weapon == npc.getMainHandItem())
            npc.setItemSlot(EquipmentSlot.MAINHAND, weapon.isEmpty() ? ItemStack.EMPTY : weapon);
        return true;
    }

    public static boolean loadFlanGun(EntityNPCInterface npc, InteractionHand hand)
    {
        if (NpcEquipment.enabled(npc, Feature.CONSUME_AMMO))
            return NpcAmmunition.load(npc, hand);
        // NPC ammunition is infinite: load from a detached copy large enough to fill every gun slot, never from the projectile slot itself.
        ItemStack weapon = npc.getItemInHand(hand);
        return NpcAmmunition.infiniteTemplate(npc, weapon).map(template -> FlansEquipment.loadMagazine(npc, weapon, template.copyWithCount(Integer.MAX_VALUE), NpcAmmunition.heldSlotChoice(npc)))
            .orElse(false);
    }

    private static boolean bow(EntityNPCInterface npc, LivingEntity target, ItemStack weapon, BowItem bow)
    {
        ItemStack ammo = ItemStackWrapper.MCItem(npc.inventory.getProjectile());
        if (!(ammo.getItem() instanceof ArrowItem arrowItem) || !bow.getAllSupportedProjectiles().test(ammo))
            return false;
        NpcPlatform.BowShot shot = NpcPlatform.bowArrow(npc, weapon, bow, arrowItem, ammo);
        if (shot == null)
            return false;
        AbstractArrow arrow = shot.arrow();
        // Use up ammunition governs the NPC's arrows as it governs its rounds; without it the projectile slot keeps its stack.
        int used = NpcEquipment.enabled(npc, Feature.CONSUME_AMMO) ? shot.usedAmmo() : 0;
        arrow.setCritArrow(true);
        float speed = speed(npc, 3F);
        // An arrow deals its base damage times its speed, so the NPC's own damage is spread over the speed it leaves at.
        if (!NpcEquipment.inherits(npc, EquipmentProperty.RANGED_DAMAGE))
            arrow.setBaseDamage(npc.stats.ranged.getStrength() / speed);
        shoot(arrow, npc, target, speed, inaccuracy(npc), 0.05D);
        arrow.pickup = used == 0 ? AbstractArrow.Pickup.CREATIVE_ONLY : AbstractArrow.Pickup.ALLOWED;
        if (!npc.level().addFreshEntity(arrow))
            return false;
        ammo.shrink(used);
        NpcPlatform.hurtAndBreak(weapon, 1, npc, EquipmentSlot.MAINHAND);
        npc.playSound(SoundEvents.ARROW_SHOOT, 1F, 1F);
        return true;
    }

    private static boolean crossbow(EntityNPCInterface npc, LivingEntity target, ItemStack weapon, CrossbowItem crossbow)
    {
        if (!CrossbowItem.isCharged(weapon) && !chargeCrossbow(npc, weapon, crossbow))
            return false;
        // Vanilla crossbows accept living shooters and preserve charged ammunition, piercing and multishot.
        boolean rocket = NpcPlatform.crossbowHasRocket(weapon);
        float speed = speed(npc, rocket ? 1.6F : CROSSBOW_VELOCITY);
        Vec3 direction = ProjectileAim.direction(target.getEyePosition().subtract(npc.getEyePosition()),
            NpcEquipment.enabled(npc, Feature.LEAD_TARGET) ? target.getDeltaMovement().scale(NpcSkill.leadShare(npc)) : Vec3.ZERO, speed,
            !rocket && NpcEquipment.enabled(npc, Feature.BALLISTIC_AIM) ? 0.05D : 0D, rocket ? 1D : 0.99D, false);
        direction = NpcSkill.aimError(npc, target).apply(direction);
        npc.setXRot((float) -Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
        npc.setYRot((float) Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        NpcPlatform.shootCrossbow(npc, weapon, crossbow, speed, inaccuracy(npc));
        return true;
    }

    private static boolean chargeCrossbow(EntityNPCInterface npc, ItemStack weapon, CrossbowItem crossbow)
    {
        ItemStack ammo = ItemStackWrapper.MCItem(npc.inventory.getProjectile());
        if (ammo.isEmpty() || !crossbow.getAllSupportedProjectiles().test(ammo))
            return false;
        // Use up ammunition governs the NPC's bolts as it governs its rounds; without it the projectile slot keeps its stack.
        return NpcPlatform.chargeCrossbow(npc, weapon, ammo, NpcEquipment.enabled(npc, Feature.CONSUME_AMMO));
    }

    private static boolean throwable(EntityNPCInterface npc, LivingEntity target, ItemStack weapon)
    {
        boolean trident = weapon.getItem() instanceof TridentItem;
        if (trident && NpcPlatform.hasRiptide(weapon, npc))
            return false;
        if (trident)
            NpcPlatform.hurtAndBreak(weapon, 1, npc, EquipmentSlot.MAINHAND);
        Projectile projectile = projectile(npc, weapon);
        if (projectile == null)
            return false;
        float velocity = speed(npc, throwableVelocity(weapon));
        shoot(projectile, npc, target, velocity, inaccuracy(npc), trident || weapon.getItem() instanceof ThrowablePotionItem ? 0.05D : 0.03D);
        if (!npc.level().addFreshEntity(projectile))
            return false;
        weapon.shrink(1);
        npc.setItemSlot(EquipmentSlot.MAINHAND, weapon.isEmpty() ? ItemStack.EMPTY : weapon);
        npc.playSound(trident ? NpcPlatform.tridentThrow() : SoundEvents.SNOWBALL_THROW, 1F, 1F);
        return true;
    }

    /** The item's launch speed in blocks per tick, or the NPC's own speed when it keeps that. */
    private static float speed(EntityNPCInterface npc, float item)
    {
        return NpcEquipment.inherits(npc, EquipmentProperty.RANGED_SPEED) ? item : (float) NpcEquipment.speed(npc.stats.ranged.getSpeed());
    }

    /** Vanilla inaccuracy 1, which items shoot with, or the NPC's own accuracy expressed the same way. */
    private static float inaccuracy(EntityNPCInterface npc)
    {
        if (NpcEquipment.inherits(npc, EquipmentProperty.RANGED_ACCURACY))
            return 1F;
        return (float) (NpcEquipment.spread(npc.stats.ranged.getAccuracy()) / NpcEquipmentStats.VANILLA_INACCURACY_SPREAD);
    }

    private static float throwableVelocity(ItemStack weapon)
    {
        if (weapon.getItem() instanceof TridentItem)
            return 2.5F;
        return weapon.getItem() instanceof ThrowablePotionItem ? 0.5F : 1.5F;
    }

    @org.jetbrains.annotations.Nullable
    private static Projectile projectile(EntityNPCInterface npc, ItemStack weapon)
    {
        if (weapon.getItem() instanceof TridentItem)
        {
            ThrownTrident trident = new ThrownTrident(npc.level(), npc, weapon.copyWithCount(1));
            trident.pickup = AbstractArrow.Pickup.ALLOWED;
            return trident;
        }
        if (weapon.getItem() instanceof ThrowablePotionItem)
        {
            ThrownPotion potion = new ThrownPotion(npc.level(), npc);
            potion.setItem(weapon.copyWithCount(1));
            return potion;
        }
        if (weapon.is(Items.SNOWBALL))
            return new Snowball(npc.level(), npc);
        if (weapon.is(Items.EGG))
            return new ThrownEgg(npc.level(), npc);
        return weapon.is(Items.ENDER_PEARL) ? new ThrownEnderpearl(npc.level(), npc) : null;
    }

    private static void shoot(Projectile projectile, EntityNPCInterface npc, LivingEntity target, float speed, float spread, double gravity)
    {
        Vec3 direction = ProjectileAim.direction(target.getEyePosition().subtract(npc.getEyePosition()),
            NpcEquipment.enabled(npc, Feature.LEAD_TARGET) ? target.getDeltaMovement().scale(NpcSkill.leadShare(npc)) : Vec3.ZERO, speed,
            NpcEquipment.enabled(npc, Feature.BALLISTIC_AIM) ? gravity : 0D, 0.99D, false);
        Vec3 aimed = NpcSkill.aimError(npc, target).apply(direction);
        projectile.shoot(aimed.x, aimed.y, aimed.z, speed, spread);
    }
}
