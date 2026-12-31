package com.flansmodultimate.common.item;

import com.flansmodultimate.common.immersivevehicles.ImmersiveVehicles;
import com.flansmodultimate.common.abilities.AbilitySaberThrow;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.equipment.FlansMelee;
import com.flansmodultimate.common.*;
import com.flansmodultimate.common.entity.*;
import com.flansmodultimate.common.entity.geometry.EmplacementFrame;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.handler.PlayerShootingHandler;
import com.flansmodultimate.common.guns.handler.ShootingHandler;
import com.flansmodultimate.common.guns.reload.GunReloader;
import com.flansmodultimate.common.raytracing.*;
import com.flansmodultimate.common.raytracing.hits.*;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.teams.TeamsSpawnProtection;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.event.GunFiredEvent;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketFlak;
import com.flansmodultimate.network.client.effects.PacketLockMarker;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.network.client.gun.*;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.PlatformSounds;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.platform.fluid.FluidPlatform;
import com.flansmodultimate.util.JomlUtils;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.eras.EraEntities;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

import java.util.*;

public class GunItemHandler
{
    /** Angular deviation per unit of inaccuracy of vanilla {@code Projectile.shoot}, in radians */
    private static final float VANILLA_INACCURACY_RADIANS = 0.0075F;

    private final GunItem item;
    @Getter
    private final GunReloader gunReloader;

    public GunItemHandler(GunItem item)
    {
        this.item = item;
        gunReloader = new GunReloader(item);
    }

    /**
     * Used to determine if, for example, a player is holding a two-handed gun but the other hand (the one without a gun) is holding something else
     * For example a player is holding two miniguns, a gun requiring both hands, so this method returns true
     *
     * @param entity
     *            The LivingEntity who is handling the gun
     * @return if the player can handle the gun based on the contents of the main and off hand and the GunType
     */
    public boolean gunCanBeHandled(LivingEntity entity)
    {
        if (!EraEnforcement.permits(entity, item.configType) || AbilityVictims.isHeld(entity) || entity.getMainHandItem().getItem() == item && AbilitySaberThrow.isAway(entity))
            return false;
        return !needsFreeOffHand(entity);
    }

    /** Whether this is a two-handed gun and the entity has something else in one of its hands. */
    public boolean needsFreeOffHand(LivingEntity entity)
    {
        // We can always use a 1H gun
        if (item.configType.isOneHanded())
            return false;

        ItemStack main = entity.getMainHandItem();
        ItemStack off = entity.getOffhandItem();
        boolean dualWield = !main.isEmpty() && !off.isEmpty();

        if (dualWield)
        {
            // Gloves are special enchantable items that can be placed in the offhand while still letting you shoot 2H
            return !(off.getItem() instanceof GloveItem);
        }

        return false;
    }

    public boolean shouldBlockFireAtCrosshair()
    {
        HitResult hr = ClientHooks.GUN.getClientHitResult();
        if (!(hr instanceof EntityHitResult ehr))
            return false;

        // Do not shoot ammo bags, flags or dropped gun items
        Entity entity = ehr.getEntity();
        return (entity instanceof Flagpole || entity instanceof Flag || entity instanceof GunItemEntity || entity instanceof Grenade grenade && grenade.getConfigType().isDeployableBag());
    }

    public EnumFireDecision computeFireDecision(PlayerData data, ItemStack gunStack, InteractionHand hand, HolderLookup.Provider registries)
    {
        int fuseTicks = item.getConfigType().getFuseTicks(gunStack);
        // A lit fuse counts as a pulled trigger, so it must not outlast a switch to a mode without one
        if (fuseTicks <= 0)
            data.getGunFuse(hand).putOut();
        EnumFireDecision decision = computeTriggerDecision(data, gunStack, hand, registries);
        // The rounds of a burst after the first follow without a fuse of their own
        if (fuseTicks <= 0 || data.getBurstRoundsRemaining(hand) > 0)
            return decision;
        return data.getGunFuse(hand).tick(decision, fuseTicks);
    }

    private EnumFireDecision computeTriggerDecision(PlayerData data, ItemStack gunStack, InteractionHand hand, HolderLookup.Provider registries)
    {
        GunType type = item.getConfigType();
        EnumFireMode mode = type.getFireMode(gunStack);

        boolean emptyAmmo = hasEmptyAmmo(gunStack, registries);
        boolean shootPressed = data.isShootKeyPressed(hand);
        boolean shootEdgePressed = data.hasShootPress(hand);

        boolean actionRequested = data.getGunFuse(hand).isLit() || switch (mode)
        {
            case FULLAUTO, MINIGUN -> shootPressed;
            case BURST -> shootEdgePressed || data.getBurstRoundsRemaining(hand) > 0;
            case SEMIAUTO -> shootEdgePressed;
        };

        if (!actionRequested || type.isPoweredOff(gunStack))
            return EnumFireDecision.NO_ACTION;
        // Stops the player shooting immediately after picking a gun up from the ground
        if (data.getShootClickDelay() > 0)
            return EnumFireDecision.NO_ACTION;
        if (data.isReloading(hand) || data.isSecondaryModeSwitching(hand) || data.getPendingReload().isPresent())
            return EnumFireDecision.NO_ACTION;
        // An empty gun can start reloading while the previous shot is still cooling down.
        if (emptyAmmo)
            return ModCommonConfig.reloadOnEmptyFire() ? EnumFireDecision.RELOAD : EnumFireDecision.NO_ACTION;
        if (data.getShootTime(hand) > 0F)
            return EnumFireDecision.NO_ACTION;
        if (mode == EnumFireMode.MINIGUN)
            return (data.getMinigunSpeed() >= type.getMinigunStartSpeed()) ? EnumFireDecision.SHOOT : EnumFireDecision.NO_ACTION;
        return EnumFireDecision.SHOOT;
    }

    public boolean hasEmptyAmmo(ItemStack gunStack, HolderLookup.Provider registries)
    {
        for (ItemStack bulletStack : item.getBulletItemStackList(gunStack, registries))
        {
            if (ShootableItem.hasRoundsLeft(bulletStack))
                return false;
        }
        return true;
    }

    /** Uses the grip's authored short-lived secondary projectile without loading or consuming a magazine. */
    public void doBayonetAttack(Level level, ServerPlayer player, PlayerData data, ItemStack stack, InteractionHand hand)
    {
        GunType type = item.configType;
        if (!type.isBayonetMode(stack) || type.isDeployable() || !gunCanBeHandled(player) || type.isPoweredOff(stack)
            || data.getShootTime(hand) > 0F || data.getShootClickDelay() > 0 || data.isReloading(hand) || data.isSecondaryModeSwitching(hand) || data.getPendingReload().isPresent())
            return;
        if (!type.isUsableByPlayers() && (!player.getAbilities().instabuild || !ModCommonConfig.get().gunsAlwaysUsableByPlayersInCreativeMode()))
            return;
        ShootableType ammunition = type.getBayonetAmmo(stack).orElse(null);
        if (ammunition == null)
            return;
        TeamsSpawnProtection.end(player);
        ShootingHelper.fireGun(level, player, type, ammunition, stack, ItemStack.EMPTY,
            hand == InteractionHand.MAIN_HAND ? player.getOffhandItem() : player.getMainHandItem(), () -> {});
        data.setShootTime(hand, ShotCooldown.clampDelay(type.getShootDelay(stack)));
        playShootSound(level, player, stack, false);
        PacketHandler.sendToTracking(new PacketGunMeleeClient(player.getUUID(), hand, EnumMeleeDirection.FORWARD), player);
    }

    public void doCustomMelee(ServerPlayer player, PlayerData data, InteractionHand hand)
    {
        if (item.configType.isDeployable() || !gunCanBeHandled(player) || data.getMeleeLength() > 0 || MeleeBlocking.isBlocking(player))
            return;
        if (item.configType.isPoweredOff(player.getItemInHand(hand)))
            return;
        if ((!item.configType.isUsableByPlayers() && (!player.getAbilities().instabuild || !ModCommonConfig.get().gunsAlwaysUsableByPlayersInCreativeMode())))
            return;

        if (StringUtils.isNotBlank(item.configType.getMeleeSound()))
            PacketPlaySound.sendSoundPacket(player, item.configType.getMeleeSoundRange(), item.configType.getMeleeSound(), item.configType.isDistortSound());

        TeamsSpawnProtection.end(player);
        MeleeSwing swing = item.configType.getMeleeSwing(player.getItemInHand(hand), data.getRequestedMeleeDirection());
        data.doMelee(player, swing);
        PacketHandler.sendToTracking(new PacketGunMeleeClient(player.getUUID(), hand, swing.direction()), player);
    }

    /**
     * {@code ShootMelee} gun-sword attack: fires the default ammo as a short-lived projectile without loading or consuming a magazine,
     * and plays the selected melee swing on clients. The shoot delay is the cooldown between attacks.
     */
    public void doShootMeleeAttack(Level level, ServerPlayer player, PlayerData data, ItemStack stack, InteractionHand hand)
    {
        GunType type = item.configType;
        if (!type.isShootMelee() || type.isDeployable() || !gunCanBeHandled(player) || type.isPoweredOff(stack) || MeleeBlocking.isBlocking(player) || data.getShootTime(hand) > 0F
            || data.getShootClickDelay() > 0 || data.isReloading(hand) || data.isSecondaryModeSwitching(hand))
            return;
        if (!type.isUsableByPlayers() && (!player.getAbilities().instabuild || !ModCommonConfig.get().gunsAlwaysUsableByPlayersInCreativeMode()))
            return;
        if (FlansMod.teamsManager.isPacifism() || FlansMod.teamsManager.getRoundRuleRuntime().blocksCombat(player) || FlansMod.teamsManager.getRoundRuleRuntime().blocksItemUse(player, stack)
            || player.getVehicle() instanceof Seat)
            return;
        if (player.isSprinting() && !type.canHipFireWhileSprinting())
            return;
        ShootableType ammunition = type.getDefaultAmmo().orElse(null);
        if (ammunition == null)
            return;

        TeamsSpawnProtection.end(player);
        ShootingHelper.fireGun(level, player, type, ammunition, stack, ItemStack.EMPTY, hand == InteractionHand.MAIN_HAND ? player.getOffhandItem() : player.getMainHandItem(), () -> {});
        data.setShootTime(hand, ShotCooldown.clampDelay(type.getShootDelay(stack)));
        if (StringUtils.isNotBlank(type.getMeleeSound()))
            PacketPlaySound.sendSoundPacket(player, type.getMeleeSoundRange(), type.getMeleeSound(), type.isDistortSound());
        else
            playShootSound(level, player, stack, false);
        MeleeSwing swing = type.getMeleeSwing(stack, data.getRequestedMeleeDirection());
        PacketHandler.sendToTracking(new PacketGunMeleeClient(player.getUUID(), hand, swing.direction()), player);
    }

    /**
     * Follows the block key of a {@code CanBlock} weapon. A timed block lasts {@code BlockTime} ticks and a held key renews it once
     * fewer than {@link MeleeBlocking#RENEW_TICKS} remain, as in the Labjac Edition. With {@code HoldToBlock} the block lasts until the
     * key is released, at most {@code BlockTime} ticks, after which the key must be released before blocking again. A partial block
     * leaves the key to an off-hand item that needs it.
     */
    public void updateMeleeBlock(ServerPlayer player, PlayerData data, ItemStack stack, InteractionHand hand, boolean pressed)
    {
        GunType type = item.configType;
        if (!pressed)
        {
            MeleeBlocking.release(player);
            if (type.isHoldToBlock() && MeleeBlocking.isBlocking(player, hand))
                MeleeBlocking.lower(player);
            return;
        }
        if (MeleeGuard.yieldsToOffHand(player, type, hand))
        {
            if (MeleeBlocking.isBlocking(player, hand))
                MeleeBlocking.lower(player);
            return;
        }
        if (type.isDeployable() || !gunCanBeHandled(player) || type.isPoweredOff(stack) || data.getMeleeLength() > 0)
            return;
        // The weapon ticks before the player does, so a block that has just run out must end here, or the held key would raise it again
        MeleeBlocking.tick(player);
        if (type.isHoldToBlock() ? !MeleeBlocking.isBlocking(player) && !MeleeBlocking.isAwaitingRelease(player) : MeleeBlocking.remainingTicks(player) < MeleeBlocking.RENEW_TICKS)
            MeleeBlocking.raise(player, hand);
    }

    /**
     * Throws the weapon itself, as {@code SecondaryFunction Throw} does on releasing a charged throw.
     * The gun's velocity and dispersion carry the throw; its fire rate becomes the cooldown before
     * another weapon of this type can be thrown.
     */
    public void doPlayerThrow(Level level, Player player, ItemStack gunStack)
    {
        GunType type = item.configType;
        if (EraEnforcement.refuses(player, type) || !gunCanBeHandled(player))
            return;
        if (!type.isUsableByPlayers() && (!player.getAbilities().instabuild || !ModCommonConfig.get().gunsAlwaysUsableByPlayersInCreativeMode()))
            return;
        if (player.getVehicle() instanceof Seat)
            return;

        float dispersionDegrees = Mth.RAD_TO_DEG * ShootingHelper.ANGULAR_SPREAD_FACTOR * type.getSpread(gunStack, ModUtils.getEnumMovement(player), !player.onGround());

        ThrownGun thrown = new ThrownGun(level, player, gunStack, type.getThrowDamage(gunStack));
        thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0F, type.getBulletSpeed(gunStack), dispersionDegrees * Mth.DEG_TO_RAD / VANILLA_INACCURACY_RADIANS);
        if (player.getAbilities().instabuild)
            thrown.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        level.addFreshEntity(thrown);
        TeamsSpawnProtection.end(player);

        if (StringUtils.isNotBlank(type.getShootSound()))
            PacketPlaySound.sendSoundPacket(player, type.getGunSoundRange(), type.getShootSound(), type.isDistortSound(), type.isSilencedSound(gunStack));
        else
            level.playSound(null, thrown, PlatformSounds.tridentThrow(), SoundSource.PLAYERS, 1F, 1F);

        if (!player.getAbilities().instabuild)
            player.getInventory().removeItem(gunStack);
        player.getCooldowns().addCooldown(item, Math.round(type.getShootDelay(gunStack)));
    }

    /** @return whether the player may start to draw this weapon: a round is loaded, carried or free; either side */
    public boolean canDraw(Player player, ItemStack gunStack)
    {
        return player.getAbilities().instabuild || ModCommonConfig.gunDevMode() || ModCommonConfig.get().enableDigitalAmmoSystem()
            || findLoadedAmmoInGun(item, gunStack, item.configType, player.level().registryAccess()).isPresent() || canReload(gunStack, player.getInventory());
    }

    /**
     * Shoots a weapon with {@code SecondaryFunction Draw} on letting the string go. The round is taken straight from the
     * inventory, as with a vanilla bow, and the fire rate becomes the cooldown before the next draw.
     *
     * @param power
     *            the share of its full velocity the shot leaves with
     */
    public void doPlayerDraw(Level level, ServerPlayer player, ItemStack gunStack, InteractionHand hand, float power)
    {
        GunType type = item.configType;
        if (refusesShot(player, gunStack) || type.isPoweredOff(gunStack))
            return;
        GunFiredEvent gunFireEvent = new GunFiredEvent(player);
        PlatformEvents.post(gunFireEvent);
        if (gunFireEvent.isCanceled())
            return;
        AmmoSlot nocked = nock(level, player, gunStack, hand).orElse(null);
        if (nocked == null)
            return;

        ItemStack round = nocked.stack();
        boolean lastBullet = isLastBullet(gunStack, level.registryAccess());
        TeamsSpawnProtection.end(player);
        ShootingHelper.fireGun(level, player, type, ((ShootableItem) round.getItem()).getConfigType(), gunStack, round,
            hand == InteractionHand.MAIN_HAND ? player.getOffhandItem() : player.getMainHandItem(), power, new PlayerShootingHandler(level, player, hand, gunStack, round, nocked.index()));

        GunArmPoses.onShotFired(player, hand);
        playShootSound(level, player, gunStack, lastBullet);
        PacketHandler.sendToTracking(new PacketGunShotPose(player.getId(), hand), player);
        player.getCooldowns().addCooldown(item, Math.round(type.getShootDelay(gunStack)));
    }

    /** The round already on the string, or else one put there now by the rules of a reload, without its duration. */
    private Optional<AmmoSlot> nock(Level level, ServerPlayer player, ItemStack gunStack, InteractionHand hand)
    {
        Optional<AmmoSlot> nocked = findLoadedAmmoInGun(item, gunStack, item.configType, level.registryAccess());
        if (nocked.isPresent())
            return nocked;
        PlayerData data = PlayerData.getInstance(player);
        boolean creative = player.getAbilities().instabuild;
        if (gunReloader.reload(level, player, data, gunStack, hand, false, creative, data.shouldCombineAmmoOnReload(), data.shouldPutAmmoToUpperInventoryOnReload(), 0F, UUID.randomUUID()))
            GunReloader.handlePendingReload(level, player, data);
        else if (creative)
            gunReloader.loadDefaultAmmo(level, gunStack);
        return findLoadedAmmoInGun(item, gunStack, item.configType, level.registryAccess());
    }

    /** What keeps a player from firing who has just pulled the trigger, or null if nothing does that needs explaining. */
    @Nullable
    public ShotRefusal findRefusal(ServerPlayer player, PlayerData data, ItemStack gunStack, InteractionHand hand)
    {
        GunType type = item.configType;
        if (type.isPoweredOff(gunStack))
            return ShotRefusal.SWITCHED_OFF;
        if (FlansMod.teamsManager.isPacifism())
            return ShotRefusal.NO_FIGHTING;
        if (FlansMod.teamsManager.getRoundRuleRuntime().blocksCombat(player))
            return ShotRefusal.ROUND_NOT_STARTED;
        if (FlansMod.teamsManager.getRoundRuleRuntime().blocksItemUse(player, gunStack))
            return ShotRefusal.CARRYING_FLAG;
        if (!type.canShootUnderwater() && FluidPlatform.isEyeInWater(player))
            return ShotRefusal.UNDER_WATER;
        if (player.isSprinting() && !data.isScoped() && !type.canHipFireWhileSprinting())
            return ShotRefusal.SPRINTING;
        if (data.isReloading(hand) || data.getPendingReload().isPresent())
            return ShotRefusal.RELOADING;
        return !ModCommonConfig.reloadOnEmptyFire() && hasEmptyAmmo(gunStack, player.level().registryAccess()) ? ShotRefusal.EMPTY : null;
    }

    /** Whether the rules or the player's situation keep them from shooting this weapon at all. */
    private boolean refusesShot(ServerPlayer player, ItemStack gunStack)
    {
        GunType type = item.configType;
        if (EraEnforcement.refuses(player, type) || type.isDeployable() || !gunCanBeHandled(player))
            return true;
        if (FlansMod.teamsManager.isPacifism() || FlansMod.teamsManager.getRoundRuleRuntime().blocksCombat(player) || FlansMod.teamsManager.getRoundRuleRuntime().blocksItemUse(player, gunStack))
            return true;
        if (!type.isUsableByPlayers() && (!player.getAbilities().instabuild || !ModCommonConfig.get().gunsAlwaysUsableByPlayersInCreativeMode()))
            return true;
        return player.getVehicle() instanceof Seat || !type.canShootUnderwater() && FluidPlatform.isEyeInWater(player);
    }

    public void doPlayerShoot(Level level, ServerPlayer player, PlayerData data, ItemStack gunStack, InteractionHand hand)
    {
        if (refusesShot(player, gunStack))
            return;
        if (player.isSprinting() && !data.isScoped() && !item.configType.canHipFireWhileSprinting())
            return;
        if (item.configType.isUseCustomMeleeWhenShoot())
            doCustomMelee(player, data, hand);

        GunFiredEvent gunFireEvent = new GunFiredEvent(player);
        PlatformEvents.post(gunFireEvent);
        if (gunFireEvent.isCanceled())
        {
            data.setShooting(hand, false);
            PacketHandler.sendToTracking(new PacketGunShootClient(player.getUUID(), hand, false), player);
            return;
        }

        data.setShooting(hand, true);
        GunArmPoses.onShotFired(player, hand);
        PacketHandler.sendToTracking(new PacketGunShootClient(player.getUUID(), hand, true), player);

        EnumFireMode fireMode = item.configType.getFireMode(gunStack);
        boolean automaticFire = fireMode.isAutomaticFire();
        float shootTime = data.getShootTime(hand);
        float shootDelay = ShotCooldown.clampDelay(item.configType.getShootDelay(gunStack));

        while (ShotCooldown.isReady(shootTime))
        {
            AmmoSlot ammoSlot = findLoadedAmmoInGun(item, gunStack, item.configType, level.registryAccess()).orElse(null);
            if (ammoSlot == null)
                return;

            ItemStack shootableStack = ammoSlot.stack();
            ShootableItem shootableItem = (ShootableItem) ammoSlot.stack().getItem();
            ShootableType shootableType = shootableItem.getConfigType();
            ShootingHandler handler = new PlayerShootingHandler(level, player, hand, gunStack, ammoSlot.stack(), ammoSlot.index());
            boolean lastBullet = isLastBullet(gunStack, level.registryAccess());

            TeamsSpawnProtection.end(player);
            ShootingHelper.fireGun(level, player, item.configType, shootableType, gunStack, shootableStack, (hand == InteractionHand.MAIN_HAND) ? player.getOffhandItem() : player.getMainHandItem(),
                handler);

            data.getGunSoundPermissions().shot(hand, gunStack, level.getGameTime());
            playShootSound(level, player, gunStack, lastBullet);
            spawnMuzzleFlashParticles(level, player, gunStack, hand);
            spawnMuzzlePuff(level, player, gunStack);
            // Lets the players who see the shooter play this shot's animation and muzzle flash model.
            PacketHandler.sendToTracking(new PacketGunShotPose(player.getId(), hand), player);

            shootTime += shootDelay;

            if (!automaticFire)
                break;
        }
        data.setShootTime(hand, shootTime);
    }

    private void playShootSound(Level level, ServerPlayer player, ItemStack gunStack, boolean lastBullet)
    {
        if (item.soundDelay > 0)
            return;

        String soundToPlay = item.configType.getShootSound(gunStack, lastBullet);
        if (StringUtils.isNotBlank(soundToPlay))
        {
            boolean silenced = item.configType.isSilencedSound(gunStack) && !item.configType.getSecondaryFire(gunStack);
            PacketPlaySound.sendSoundPacket(player, item.configType.getGunSoundRange(), soundToPlay, item.configType.isDistortSound(), silenced);
            item.soundDelay = item.configType.getShootSoundLength();
        }

        if (StringUtils.isNotBlank(item.configType.getDistantShootSound()))
            PacketHandler.sendToDonut(level.dimension(), player.position(), item.configType.getGunSoundRange(), item.configType.getDistantSoundRange(),
                new PacketPlaySound(player.position(), item.configType.getDistantSoundRange(), item.configType.getDistantShootSound(), false, false, null));
    }

    private boolean isLastBullet(ItemStack gunStack, HolderLookup.Provider registries)
    {
        int slots = item.configType.getNumAmmoItemsInGun(gunStack);
        for (int i = 0; i < slots; i++)
        {
            ItemStack ammoStack = item.getAmmoItemStack(gunStack, i, registries);
            if (!ammoStack.isEmpty() && ammoStack.getItem() instanceof ShootableItem && ShootableItem.getRoundsRemaining(ammoStack) == 1)
                return true;
        }
        return false;
    }

    /** Labjac {@code muzzleParticleHave}: a puff of particles in front of the shooter with every primary shot. */
    private void spawnMuzzlePuff(Level level, ServerPlayer player, ItemStack gunStack)
    {
        GunType type = item.configType;
        if (!type.isMuzzleParticleHave() || type.getMuzzleParticleCount() <= 0 || StringUtils.isBlank(type.getMuzzleParticle()) || type.getSecondaryFire(gunStack))
            return;
        Vec3 puff = player.getEyePosition().add(player.getLookAngle().scale(type.getMuzzleOffset()));
        PacketHandler.sendToAllAround(new PacketFlak(puff, type.getMuzzleParticleCount(), type.getMuzzleParticle()), puff, 128D, level.dimension());
    }

    private void spawnMuzzleFlashParticles(Level level, ServerPlayer player, ItemStack gunStack, InteractionHand hand)
    {
        AttachmentType barrel = item.configType.getBarrel(gunStack);
        if (barrel != null && barrel.isDisableMuzzleFlash())
            return;
        if (!item.configType.shouldShowMuzzleFlashParticles() || StringUtils.isBlank(item.configType.getMuzzleFlashParticle()))
            return;

        PacketHandler.sendToAllAround(new PacketGunMuzzleFlash(player.getUUID(), hand, item.configType.getMuzzleFlashParticle(), item.configType.getMuzzleFlashParticleSize(),
            item.configType.shouldShowMuzzleFlashParticleToShooter()), player.position(), 128D, level.dimension());
    }

    public void playEmptyClick(ServerPlayer player, PlayerData data, ItemStack gunStack, InteractionHand hand)
    {
        boolean repeated = data.isPrevShootKeyPressed(hand);
        String clickSound = item.configType.getClickSoundOnEmpty(repeated);
        if (StringUtils.isBlank(clickSound))
            return;

        PacketPlaySound.sendSoundPacket(player, item.configType.getReloadSoundRange(), clickSound, true);
        data.setShootTime(hand, Math.max(data.getShootTime(hand), item.configType.getShootDelay(gunStack)));
    }

    public boolean doPlayerReload(Level level, ServerPlayer player, PlayerData data, ItemStack gunStack, InteractionHand hand, boolean isForced)
    {
        // A gun-sword strikes without a magazine, and a bow takes its arrow when it is let go
        if (data.isSecondaryModeSwitching(hand) || item.configType.isShootMelee() || item.configType.isDrawn())
            return false;
        UUID reloadSoundUUID = UUID.randomUUID();
        ItemStack otherHand = hand == InteractionHand.MAIN_HAND ? player.getOffhandItem() : player.getMainHandItem();
        float reloadTime = item.getActualReloadTime(gunStack, level.registryAccess(), otherHand, player);
        // Read before the reload replaces the ammunition: they pick the reload animation clients play
        boolean tactical = item.hasLiveRounds(gunStack, level.registryAccess());
        int loopRounds = item.getLoopReloadRounds(gunStack, level.registryAccess());

        // The first reload after respawning into a running teams round is instant, so players are not defenceless on spawn
        boolean instantRespawnReload = !data.isReloadedAfterRespawn() && TeamsManager.getInstance().isRoundRunning();
        if (instantRespawnReload)
            reloadTime = 0F;

        boolean reloaded = gunReloader.reload(level, player, data, gunStack, hand, isForced, player.getAbilities().instabuild, data.shouldCombineAmmoOnReload(),
            data.shouldPutAmmoToUpperInventoryOnReload(), reloadTime, reloadSoundUUID);
        if (reloaded)
        {
            if (instantRespawnReload)
                data.setReloadedAfterRespawn(true);

            EnchantmentModule.damageReloadModifier(player, otherHand);

            int maxAmmo = item.configType.getNumAmmoItemsInGun(gunStack);
            boolean hasMultipleAmmo = (maxAmmo > 1);
            int reloadCount = item.getReloadCount(gunStack, level.registryAccess());

            data.getGunSoundPermissions().reload(hand, gunStack, level.getGameTime(), reloadTime, reloadCount);
            data.doGunReload(hand, reloadTime);
            PacketHandler.sendToTracking(new PacketGunReloadClient(player.getUUID(), hand, reloadTime, reloadCount, hasMultipleAmmo, tactical, loopRounds), player);

            String reloadSound = item.configType.getReloadSound(gunStack);
            // Play reload sound
            if (StringUtils.isNotBlank(reloadSound))
                PacketPlaySound.sendSoundPacket(player, item.configType.getReloadSoundRange(), reloadSound, false, false, true, reloadSoundUUID);
        }

        return reloaded;
    }

    public boolean canReload(ItemStack gunStack, Container inventory)
    {
        List<ShootableType> allowedAmmoTypes = item.configType.getAmmoTypes(gunStack);

        for (int i = 0; i < inventory.getContainerSize(); i++)
        {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty())
                continue;
            if (stack.getItem() instanceof ShootableItem shootableItem && allowedAmmoTypes.contains(shootableItem.getConfigType()))
                return true;
        }
        return false;
    }

    public record AmmoSlot(int index, ItemStack stack)
    {}

    public static Optional<AmmoSlot> findLoadedAmmoInGun(GunItem item, ItemStack gunStack, GunType configType, HolderLookup.Provider registries)
    {
        int slots = configType.getNumAmmoItemsInGun(gunStack);
        for (int i = 0; i < slots; i++)
        {
            ItemStack s = item.getAmmoItemStack(gunStack, i, registries);
            if (s != null && !s.isEmpty() && ShootableItem.hasRoundsLeft(s))
            {
                return Optional.of(new AmmoSlot(i, s));
            }
        }
        return Optional.empty();
    }

    public void handleMinigunEffects(Level level, Player player, PlayerData data, InteractionHand hand)
    {
        accelerateMinigun(player, data, hand);
        handleMinigunLoopingSounds(level, player, data, hand);
    }

    private void accelerateMinigun(Player player, PlayerData data, InteractionHand hand)
    {
        if (data.isShootKeyPressed(hand) && data.getMinigunSpeed() < item.configType.getMinigunMaxSpeed())
        {
            data.setMinigunSpeed(data.getMinigunSpeed() + 2.0F);
            ClientHooks.GUN.accelerateMinigun(player, hand, 2.0F);
        }
    }

    private void handleMinigunLoopingSounds(Level level, Player player, PlayerData data, InteractionHand hand)
    {
        GunType type = item.configType;
        if (level.isClientSide || !type.isUseLoopingSounds())
            return;
        data.updateMinigunSounds(player, hand, new MinigunSounds.Sounds(type.getWarmupSound(), type.getWarmupSoundLength(), type.getLoopedSound(), type.getCooldownSound()));
    }

    public void checkForLockOn(Level level, Player player, PlayerData data, InteractionHand hand)
    {
        if (!item.configType.isCanSetPosition())
            item.impactX = item.impactY = item.impactZ = 0;

        if (item.lockOnSoundDelay > 0)
            item.lockOnSoundDelay--;

        if (!(item.configType.isLockOnToLivings() || item.configType.isLockOnToMechas() || item.configType.isLockOnToPlanes() || item.configType.isLockOnToPlayers()
            || item.configType.isLockOnToVehicles()))
            return;

        Entity closest = findLockOnTarget(level, player, data, hand);
        if (!level.isClientSide && player instanceof ServerPlayer operator && level.getGameTime() % 4 == 0)
            PacketHandler.sendTo(new PacketLockMarker(closest == null ? -1 : closest.getId(), hand), operator);

        if (closest != null)
            closest.getPersistentData().putBoolean(GunItem.NBT_ENTITY_LOCK_ON, true);

        if (shouldPlayLockOnSound(level, player, closest))
        {
            playLockOnSounds((ServerPlayer) player, closest);
            item.lockOnSoundDelay = item.configType.getLockOnSoundTime();
        }
    }

    private Entity findLockOnTarget(Level level, Player player, PlayerData data, InteractionHand hand)
    {
        if (data.isReloading(hand))
            return null;

        // Range query instead of scanning loadedEntityList
        double range = item.configType.getMaxRangeLockOn();
        AABB box = player.getBoundingBox().inflate(range);

        // Look direction (1.20.1)
        Vec3 look = player.getLookAngle().normalize();
        Vec3 origin = player.position(); // matches your old posX/posY/posZ-ish basis

        // Cone threshold: angle < canLockOnAngle <=> dot > cos(angle)
        double cosThreshold = Math.cos(Math.toRadians(item.configType.getCanLockOnAngle()));

        Entity best = null;
        double bestDistSqr = Double.MAX_VALUE;

        // A wreck is no target worth a lock.
        List<Entity> candidates = level.getEntities(player, box, e -> e.isAlive() && e != player && !(e instanceof Driveable driveable && driveable.isWreck()));

        for (Entity e : candidates)
        {
            if (!isValidLockOnType(e) || ImmersiveVehicles.isAboard(player, e))
                continue;

            Vec3 to = ImmersiveVehicles.targetPoint(e, e.position()).subtract(origin);
            double distSqr = to.lengthSqr();
            if (distSqr > range * range)
                continue;

            Vec3 dir = to.normalize();
            double dot = look.dot(dir);

            if (dot <= cosThreshold)
                continue;

            // Optional: choose closest in distance
            if (distSqr < bestDistSqr)
            {
                bestDistSqr = distSqr;
                best = e;
            }
        }

        return best;
    }

    private boolean isValidLockOnType(Entity entity)
    {
        return ((item.configType.isLockOnToMechas() && entity instanceof Mecha) || (item.configType.isLockOnToVehicles() && ModUtils.isVehicleLike(entity))
            || (item.configType.isLockOnToPlanes() && ModUtils.isPlaneLike(entity)) || (item.configType.isLockOnToPlayers() && entity instanceof Player)
            || (item.configType.isLockOnToLivings() && entity instanceof LivingEntity));
    }

    private boolean shouldPlayLockOnSound(Level level, Player player, Entity target)
    {
        if (target == null || item.lockOnSoundDelay > 0 || level.isClientSide)
            return false;
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty())
            return false;

        return held.getItem() instanceof GunItem && player instanceof ServerPlayer;
    }

    private void playLockOnSounds(ServerPlayer player, Entity closestEntity)
    {
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof GunItem itemGun))
            return;

        PacketPlaySound.sendSoundPacket(player, ModCommonConfig.get().gunLockOnSoundRange(), itemGun.configType.getLockOnSound(), false);

        if (closestEntity instanceof Driveable driveable && driveable.getConfigType().isHasFlare())
        {
            String lockingOnSound = driveable.getConfigType().lockingOnSound;
            if (StringUtils.isNotBlank(lockingOnSound))
                PacketPlaySound.sendSoundPacket(closestEntity, driveable.getConfigType().getLockedOnSoundRange(), lockingOnSound, false);
        }
    }

    public void checkForMelee(Level level, Player player, PlayerData data, ItemStack itemstack)
    {
        if (data.getMeleeLength() <= 0 || player.getInventory().getSelected() != itemstack)
            return;

        MeleeSwing swing = data.getCurrentMeleeSwing();
        // A swing without a path deals no damage, but still lasts its time before the next one
        if (swing != null && swing.hasPath())
        {
            for (int pointIdx = 0; pointIdx < swing.damagePoints().size() && pointIdx < data.getLastMeleePositions().length && data.getMeleeLength() > 0; pointIdx++)
                processDamagePoint(level, player, data, itemstack, swing, pointIdx);
        }

        advanceAndResetIfDone(data);
    }

    private void processDamagePoint(Level level, Player player, PlayerData data, ItemStack itemstack, MeleeSwing swing, int pointIdx)
    {
        Vector3f nextWorldPosF = computeNextDamagePointWorldPos(player, data, swing, pointIdx);
        Vector3f lastWorldPosF = data.getLastMeleePositions()[pointIdx];

        Vec3 end = new Vec3(nextWorldPosF.x, nextWorldPosF.y, nextWorldPosF.z);
        Vec3 start = (lastWorldPosF == null) ? end : new Vec3(lastWorldPosF.x, lastWorldPosF.y, lastWorldPosF.z);
        MeleeSegment segment = new MeleeSegment(start, end);

        if (segment.isDegenerate())
        {
            data.getLastMeleePositions()[pointIdx] = nextWorldPosF;
            return;
        }

        Vector3f nextPosInWorldCoords = JomlUtils.fromVec3(segment.end);
        Vector3f dPos = (data.getLastMeleePositions()[pointIdx] == null) ? new Vector3f() : new Vector3f(nextPosInWorldCoords).sub(data.getLastMeleePositions()[pointIdx]);

        if (level.isClientSide)
            ClientHooks.RENDER.spawnDebugVector(JomlUtils.toVec3(data.getLastMeleePositions()[pointIdx]), JomlUtils.toVec3(dPos), 200, 1F, 0F, 0F);

        List<BulletHit> hits = collectHits(level, player, data, segment, pointIdx, dPos);

        if (!hits.isEmpty())
        {
            Collections.sort(hits);
            applyHits(level, player, data, itemstack, segment, hits, pointIdx, dPos);
        }

        data.getLastMeleePositions()[pointIdx] = nextWorldPosF;
    }

    private static Vector3f computeNextDamagePointWorldPos(Player player, PlayerData data, MeleeSwing swing, int pointIdx)
    {
        Vector3f meleeDamagePoint = JomlUtils.fromFlansVector(swing.damagePoints().get(pointIdx));

        int nextNode = (data.getMeleeProgress() + 1) % swing.path().size();
        Vector3f nextPos = JomlUtils.fromFlansVector(swing.path().get(nextNode));
        Vector3f nextAngles = JomlUtils.fromFlansVector(swing.pathAngles().get(nextNode));

        RotatedAxes nextAxes = new RotatedAxes().rotateGlobalRoll(-nextAngles.x).rotateGlobalPitch(-nextAngles.z).rotateGlobalYaw(-nextAngles.y);

        Vector3f nextPosInGunCoords = nextAxes.findLocalVectorGlobally(meleeDamagePoint);
        nextPosInGunCoords.add(nextPos);

        Vector3f nextPosInPlayerCoords = new RotatedAxes(player.getYRot() + 90F, player.getXRot(), 0F).findLocalVectorGlobally(nextPosInGunCoords);

        return new Vector3f((float) (player.getX() + nextPosInPlayerCoords.x), (float) (player.getEyeY() + nextPosInPlayerCoords.y), (float) (player.getZ() + nextPosInPlayerCoords.z));
    }

    private List<BulletHit> collectHits(Level level, Player attacker, PlayerData attackerData, MeleeSegment segment, int pointIdx, Vector3f dPos)
    {
        List<BulletHit> hits = new ArrayList<>();

        AABB broadPhase = segment.asAabb().inflate(1.0);
        for (Entity candidate : ModUtils.queryEntities(level, attacker, broadPhase))
        {
            // A rider's swing passes over the horse underneath.
            if (candidate instanceof LivingEntity && attacker.getVehicle() == candidate)
                continue;
            collectHitsForEntity(attacker, attackerData, segment, pointIdx, candidate, hits, dPos);
        }

        return hits;
    }

    private void collectHitsForEntity(Player attacker, PlayerData attackerData, MeleeSegment segment, int pointIdx, Entity candidate, List<BulletHit> outHits, Vector3f dPos)
    {
        if (candidate instanceof Player otherPlayer)
        {
            collectHitsForPlayer(attacker, attackerData, segment, pointIdx, otherPlayer, outHits, dPos);
        }
        else if (shouldConsiderNonPlayer(candidate, attackerData, pointIdx))
        {
            Optional<Vec3> clip = candidate instanceof AAGun gun
                ? Optional.ofNullable(gun.clipCollisionBox(segment.start, segment.end, 0D))
                : candidate.getBoundingBox().clip(segment.start, segment.end);
            clip.ifPresent(hit -> outHits.add(new EntityHit(candidate, (float) segment.lambdaAt(hit), hit)));
        }
    }

    private boolean shouldConsiderNonPlayer(Entity e, PlayerData attackerData, int pointIdx)
    {
        if (!(e instanceof LivingEntity || e instanceof AAGun))
            return false;

        return attackerData.getLastMeleePositions() != null && attackerData.getLastMeleePositions()[pointIdx] != null;
    }

    private void collectHitsForPlayer(Player attacker, PlayerData attackerData, MeleeSegment segment, int pointIdx, Player otherPlayer, List<BulletHit> outHits, Vector3f dPos)
    {
        PlayerData otherData = PlayerData.getInstance(otherPlayer);

        if (!otherPlayer.isAlive() || Team.SPECTATORS.equals(otherData.getTeam()))
            return;

        PlayerSnapshot snapshot = selectSnapshot(attacker, otherData);
        if (snapshot != null)
        {
            List<BulletHit> playerHits = snapshot.raytrace(attackerData.getLastMeleePositions()[pointIdx] == null ? JomlUtils.fromVec3(segment.end) : attackerData.getLastMeleePositions()[pointIdx],
                dPos);
            outHits.addAll(playerHits);
            return;
        }

        Optional<Vec3> clip = otherPlayer.getBoundingBox().clip(segment.start, segment.end);
        clip.ifPresent(
            hit -> outHits.add(new PlayerBulletHit(new PlayerHitbox(otherPlayer, new Matrix4f(), new Vector3f(), new Vector3f(), new Vector3f(), EnumHitboxType.BODY), (float) segment.lambdaAt(hit))));
    }

    private PlayerSnapshot selectSnapshot(Player attacker, PlayerData otherData)
    {
        int snapshotToTry = 0;
        if (attacker instanceof ServerPlayer sp)
            snapshotToTry = EntityPlatform.latency(sp) / 50;

        if (snapshotToTry >= otherData.getSnapshots().length)
            snapshotToTry = otherData.getSnapshots().length - 1;

        PlayerSnapshot snapshot = otherData.getSnapshots()[snapshotToTry];
        if (snapshot == null)
            snapshot = otherData.getSnapshots()[0];
        return snapshot;
    }

    private void applyHits(Level level, Player attacker, PlayerData attackerData, ItemStack itemstack, MeleeSegment segment, List<BulletHit> hits, int pointIdx, Vector3f dPos)
    {
        double swingDistance = segment.length();

        for (BulletHit hit : hits)
        {
            if (doesHitBlock(segment.end, attacker))
                continue;

            // A held shield is met before anything behind it: the swing stops there, as in the Ganesha fork.
            // Armour resisting more than the swing's MeleeArmorPenetration deflects it the same way, as in the Labjac Edition.
            if (isShieldHit(hit) || isDeflectedByArmor(hit))
            {
                if (!level.isClientSide && StringUtils.isNotBlank(item.configType.getShieldHitSound()))
                    PacketPlaySound.sendSoundPacket(attacker, item.configType.getMeleeSoundRange(), item.configType.getShieldHitSound(), true);
                attackerData.setMeleeProgress(0);
                attackerData.setMeleeLength(0);
                return;
            }

            if (hit instanceof PlayerBulletHit ph)
                applyPlayerHit(attacker, attackerData, itemstack, swingDistance, ph, pointIdx, dPos);
            else if (hit instanceof EntityHit eh)
                applyEntityHit(attacker, attackerData, itemstack, swingDistance, eh, pointIdx, dPos);
        }
    }

    private static boolean isShieldHit(BulletHit hit)
    {
        return hit instanceof PlayerBulletHit ph && (ph.getHitbox().type == EnumHitboxType.LEFTITEM || ph.getHitbox().type == EnumHitboxType.RIGHTITEM);
    }

    private boolean isDeflectedByArmor(BulletHit hit)
    {
        float penetration = item.configType.getMeleeArmorPenetration();
        if (penetration < 0F)
            return false;
        if (hit instanceof PlayerBulletHit ph)
            return PlayerHitbox.getArmorPenetrationResistance(ph.getHitbox().entity, ph.getHitbox().type) > penetration;
        if (hit instanceof EntityHit eh && eh.getEntity() instanceof LivingEntity living)
            return PlayerHitbox.getArmorPenetrationResistance(living, EnumHitboxType.BODY) > penetration;
        return false;
    }

    public boolean doesHitBlock(Vec3 endPos, Entity player)
    {
        Level level = player.level();
        Vec3 eyePos = player.getEyePosition(1.0F);

        ClipContext ctx = new ClipContext(eyePos, endPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);

        BlockHitResult bhr = level.clip(ctx);
        if (bhr.getType() != HitResult.Type.BLOCK)
            return false;

        BlockPos pos = bhr.getBlockPos();
        BlockState state = level.getBlockState(pos);
        float destroySpeed = state.getDestroySpeed(level, pos);

        return destroySpeed < 0.0F || destroySpeed > 0.2F;
    }

    private void applyPlayerHit(Player attacker, PlayerData attackerData, ItemStack itemstack, double swingDistance, PlayerBulletHit hit, int pointIdx, Vector3f dPos)
    {
        LivingEntity attackedPlayer = hit.getHitbox().entity;
        float damage = (float) (swingDistance * item.configType.getMeleeDamage(itemstack, false));

        boolean didHurt = attackedPlayer.hurt(FlansMelee.source(attacker, itemstack), damage);
        if (didHurt)
            attackedPlayer.invulnerableTime = attackedPlayer.hurtDuration / 2;

        ClientHooks.RENDER.spawnDebugDot(new Vec3(attackerData.getLastMeleePositions()[pointIdx].x + dPos.x * hit.getIntersectTime(),
            attackerData.getLastMeleePositions()[pointIdx].y + dPos.y * hit.getIntersectTime(), attackerData.getLastMeleePositions()[pointIdx].z + dPos.z * hit.getIntersectTime()), 1000, 1F, 0F, 0F);
    }

    private void applyEntityHit(Player attacker, PlayerData attackerData, ItemStack itemstack, double swingDistance, EntityHit hit, int pointIdx, Vector3f dPos)
    {
        Entity target = hit.getEntity();
        float damage = (float) (swingDistance * item.configType.getMeleeDamage(itemstack, false));

        boolean didHurt = target.hurt(FlansMelee.source(attacker, itemstack), damage);
        if (didHurt && target instanceof LivingEntity living)
            living.invulnerableTime = living.hurtDuration / 2;

        ClientHooks.RENDER.spawnDebugDot(new Vec3(attackerData.getLastMeleePositions()[pointIdx].x + dPos.x * hit.getIntersectTime(),
            attackerData.getLastMeleePositions()[pointIdx].y + dPos.y * hit.getIntersectTime(), attackerData.getLastMeleePositions()[pointIdx].z + dPos.z * hit.getIntersectTime()), 1000, 1F, 0F, 0F);
    }

    private void advanceAndResetIfDone(PlayerData data)
    {
        data.setMeleeProgress(data.getMeleeProgress() + 1);
        if (data.getMeleeProgress() >= data.getMeleeLength())
        {
            data.setMeleeProgress(0);
            data.setMeleeLength(0);
        }
    }

    /**
     * Simple value object for the ray segment
     */
    private record MeleeSegment(Vec3 start, Vec3 end)
    {
        boolean isDegenerate()
        {
            return start.equals(end);
        }

        double length()
        {
            return end.subtract(start).length();
        }

        AABB asAabb()
        {
            return new AABB(start, end);
        }

        double lambdaAt(Vec3 hit)
        {
            Vec3 d = end.subtract(start);

            double ax = Math.abs(d.x);
            double ay = Math.abs(d.y);
            double az = Math.abs(d.z);
            if (ax >= ay && ax >= az && d.x != 0)
                return Math.abs((hit.x - start.x) / d.x);
            if (ay >= ax && ay >= az && d.y != 0)
                return Math.abs((hit.y - start.y) / d.y);
            if (az != 0)
                return Math.abs((hit.z - start.z) / d.z);
            return 0.0;
        }
    }

    public boolean tryPlaceDeployable(Level level, Player player, ItemStack stack)
    {
        if (EraEnforcement.refuses(player, item.configType))
            return false;
        double length = 5.0D;
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookDir = player.getLookAngle();
        Vec3 end = eyePos.add(lookDir.scale(length));

        BlockHitResult hit = level.clip(new ClipContext(eyePos, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

        if (DeployedGunPlacement.isOnTop(level, hit, eyePos, end))
        {
            BlockPos support = hit.getBlockPos();
            EmplacementFrame frame = EmplacementFrame.at(level, support);
            Direction direction = frame == EmplacementFrame.TERRAIN ? player.getDirection() : Direction.fromYRot(ModUtils.getYawFromDirection(frame.localDirection(lookDir)));

            Optional<DeployedGunPlacement> placement = level.isClientSide ? Optional.empty() : DeployedGunPlacement.find(level, support, direction);
            if (placement.isPresent())
            {
                DeployedGun mg = placement.get().createGun(level, item.configType);
                EraEntities.tagIfBypassing(mg, player);
                if (!level.addFreshEntity(mg))
                    return false;

                if (!player.getAbilities().instabuild)
                    stack.shrink(1);

                return true;
            }
        }

        return false;
    }
}
