package com.flansmodultimate.hooks.client;

import com.flansmod.client.model.*;
import com.flansmodultimate.client.DroneMunitionClient;
import com.flansmodultimate.client.ModClient;
import com.flansmodultimate.client.debug.DebugHelper;
import com.flansmodultimate.client.eras.EraClientState;
import com.flansmodultimate.client.input.EnumAimType;
import com.flansmodultimate.client.input.GunInputState;
import com.flansmodultimate.client.input.HeldGunTracker;
import com.flansmodultimate.client.model.ModelCache;
import com.flansmodultimate.client.render.effects.GunScreenShake;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.AAGun;
import com.flansmodultimate.common.entity.DeployedGun;
import com.flansmodultimate.common.entity.geometry.AAGunBarrelGeometry;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.eras.EraVerdicts;
import com.flansmodultimate.common.guns.EnumFunction;
import com.flansmodultimate.common.guns.EnumMeleeDirection;
import com.flansmodultimate.common.guns.GunArmPoses;
import com.flansmodultimate.common.guns.MeleeSwing;
import com.flansmodultimate.common.guns.ShootingHelper;
import com.flansmodultimate.common.guns.ShotRefusal;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.GunItemHandler;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.hooks.IClientGunHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.server.gun.PacketDeployedGunInput;
import com.flansmodultimate.network.server.gun.PacketGunInput;
import com.flansmodultimate.util.ModUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class ClientGunHooksImpl implements IClientGunHooks
{
    /** The local player's guns, used to detect weapon switches client side */
    private static final HeldGunTracker<GunItem> heldGuns = new HeldGunTracker<>();

    /** Forgets the gun of every hand that holds none now, which gun ticks alone never see. Once per client tick. */
    public static void releaseEmptyHands(@Nullable Player player)
    {
        for (InteractionHand hand : InteractionHand.values())
        {
            if (player == null || !(player.getItemInHand(hand).getItem() instanceof GunItem))
                heldGuns.release(hand);
        }
    }

    @Override
    public void secondaryModeSwitch(Player player, InteractionHand hand, int ticks)
    {
        ModClient.getGunAnimations(player, hand).beginSecondaryModeSwitch(ticks);
    }

    @Override
    public void meleeGunItem(GunItem gunItem, Player player, InteractionHand hand, EnumMeleeDirection direction)
    {
        PlayerData data = PlayerData.getInstance(player);
        GunType type = gunItem.getConfigType();
        ItemStack stack = player.getItemInHand(hand);
        MeleeSwing swing = type.getMeleeSwing(stack, direction);
        // Bayonets and gun-swords strike with a projectile: their swing is animation only
        if (!type.isBayonetMode(stack) && !type.isShootMelee())
            data.doMelee(player, swing);
        ModClient.getGunAnimations(player, hand).doMelee(swing.time(), swing.direction());
    }

    @Override
    public void animateLocalShot(Player player, InteractionHand hand)
    {
        ItemStack gunStack = player.getItemInHand(hand);
        if (!(gunStack.getItem() instanceof GunItem gunItem))
            return;

        doShoot(gunItem.getConfigType(), ModClient.getGunAnimations(player, hand));
        addScreenShake(gunItem.getConfigType());
        ShootingHelper.pushShooter(player, gunItem.getConfigType());

        if (gunItem.getConfigType().isUseFancyRecoil())
            ModClient.getPlayerRecoil().addRecoil(gunItem.getConfigType().getRecoil(gunStack));
        else
        {
            ModClient.setPlayerRecoilPitch(ModClient.getPlayerRecoilPitch() + gunItem.getConfigType().getRecoilPitch(gunStack, ModUtils.getEnumMovement(player)));
            ModClient.setPlayerRecoilYaw(ModClient.getPlayerRecoilYaw() + gunItem.getConfigType().getRecoilYaw(gunStack, ModUtils.getEnumMovement(player)));
        }

        DebugHelper.spawnDebugDot(player.getEyePosition(0.0F), 1000, 1F, 1F, 1F);
    }

    @Override
    public void animateRemoteShot(LivingEntity shooter, InteractionHand hand)
    {
        if (shooter.getItemInHand(hand).getItem() instanceof GunItem gunItem)
            doShoot(gunItem.getConfigType(), ModClient.getGunAnimations(shooter, hand));
    }

    @Override
    public void animateRemoteReload(LivingEntity holder, InteractionHand hand, float reloadTicks)
    {
        if (!(holder.getItemInHand(hand).getItem() instanceof GunItem gunItem))
            return;
        int pumpDelay = 0;
        int pumpTime = 1;
        int chargeDelay = 0;
        int chargeTime = 1;
        if (ModelCache.getOrLoadTypeModel(gunItem.getConfigType()) instanceof ModelGun modelGun)
        {
            pumpDelay = modelGun.getPumpDelayAfterReload();
            pumpTime = modelGun.getPumpTime();
            chargeDelay = modelGun.getChargeDelayAfterReload();
            chargeTime = modelGun.getChargeTime();
        }
        GunArmPoses.recordReload(holder, hand, reloadTicks);
        ModClient.getGunAnimations(holder, hand).doReload(reloadTicks, pumpDelay, pumpTime, chargeDelay, chargeTime, 1, false);
    }

    @Override
    public void animateMeleeBlock(LivingEntity holder, InteractionHand hand, int ticks)
    {
        ModClient.getGunAnimations(holder, hand).setMeleeBlockTicks(ticks);
    }

    @Override
    public void animateRemoteMelee(LivingEntity holder, InteractionHand hand)
    {
        if (holder.getItemInHand(hand).getItem() instanceof GunItem gunItem)
            ModClient.getGunAnimations(holder, hand).doMelee(gunItem.getConfigType().getMeleeTime(holder.getItemInHand(hand)), EnumMeleeDirection.FORWARD);
    }

    /** Starts one shot of the gun's model animation: pump, hammer, casing and muzzle flash. */
    private static void doShoot(GunType type, GunAnimations animations)
    {
        if (ModelCache.getOrLoadTypeModel(type) instanceof ModelGun modelGun)
        {
            animations.doShoot(modelGun.getPumpDelay(), modelGun.getPumpTime(), modelGun.getHammerDelay(), modelGun.getHammerAngle(), modelGun.getAlthammerAngle(), modelGun.getCasingDelay());
            if (type.getKeyframes().isEnabled())
                animations.startKeyframeRecoil(modelGun.getRecoilTime());
        }
        else
            animations.doShoot(0, 1, 0, 0F, 0F, 0);
    }

    /** Adds the Labjac Edition firing impact of a gun that opts into {@code HasScreenShake}. */
    private static void addScreenShake(GunType type)
    {
        if (!type.isHasScreenShake() || !ModCommonConfig.get().gunScreenShake())
            return;
        float cameraKick = type.isScreenShakeCameraKick() ? type.getCameraRecoil() * type.getScreenShakeIntensity() : 0F;
        GunScreenShake.addShot(type.isScreenShakeUsesSustainedRecoil(), type.getScreenShakeIntensity(), cameraKick);
    }

    @Override
    public void reloadGunItem(GunItem gunItem, Player player, InteractionHand hand, float reloadTime, int reloadCount, boolean hasMultipleAmmo, boolean tactical, int loopRounds)
    {
        PlayerData data = PlayerData.getInstance(player);
        GunAnimations animations = ModClient.getGunAnimations(player, hand);

        data.doGunReload(hand, reloadTime);
        GunArmPoses.recordReload(player, hand, reloadTime);

        int pumpDelay = 0;
        int pumpTime = 1;
        int chargeDelay = 0;
        int chargeTime = 1;

        if (ModelCache.getOrLoadTypeModel(gunItem.getConfigType()) instanceof ModelGun modelGun)
        {
            pumpDelay = modelGun.getPumpDelayAfterReload();
            pumpTime = modelGun.getPumpTime();
            chargeDelay = modelGun.getChargeDelayAfterReload();
            chargeTime = modelGun.getChargeTime();
        }

        animations.doReload(reloadTime, pumpDelay, pumpTime, chargeDelay, chargeTime, reloadCount, hasMultipleAmmo, tactical, loopRounds);
    }

    @Override
    public void cancelReloadGunItem(Player player, InteractionHand hand)
    {
        PlayerData data = PlayerData.getInstance(player);
        data.setShootTimeRight(0);
        data.setShootTimeLeft(0);
        data.setReloading(hand, false);
        GunArmPoses.clearReload(player, hand);
        ModClient.getGunAnimations(player, hand).cancelReload();
    }

    @Override
    public void tickGunItem(GunItem gunItem, Level level, Player player, PlayerData data, ItemStack gunStack, InteractionHand hand, boolean dualWield)
    {
        if (player != Minecraft.getInstance().player)
            return;
        boolean usable = gunItem.getConfigType().isUsableByPlayers() || player.getAbilities().instabuild && ModCommonConfig.get().gunsAlwaysUsableByPlayersInCreativeMode();
        if (gunItem.getConfigType().isDeployable() || !gunItem.getGunItemHandler().gunCanBeHandled(player) || !usable)
        {
            explainUnusable(gunItem, player, gunStack, hand, usable);
            return;
        }

        GunType configType = gunItem.getConfigType();
        GunItemHandler gunItemHandler = gunItem.getGunItemHandler();

        // Force release actions when entering a GUI
        if (Minecraft.getInstance().screen != null && (data.isShooting(hand) || data.isSecondaryFunctionKeyPressed()))
        {
            data.setShootKeyPressed(hand, false);
            data.setSecondaryFunctionKeyPressed(false);
            PacketHandler.sendToServer(new PacketGunInput(false, false, hand));
        }

        GunInputState.ButtonState primaryFunctionState = GunInputState.getPrimaryFunctionState(hand);
        GunInputState.ButtonState secondaryFunctionState = GunInputState.getSecondaryFunctionState(hand, player.getMainHandItem().isEmpty());

        // Scope handling
        handleScope(gunItem, gunStack, hand, primaryFunctionState, secondaryFunctionState, dualWield);

        GunAnimations animations = ModClient.getGunAnimations(player, hand);

        // Switch Delay
        handleGunSwitchDelay(gunItem, data, animations, hand);

        if (ModClient.getSwitchTime() <= 0)
        {
            // Don’t shoot certain entities under crosshair
            if (configType.getPrimaryFunction() == EnumFunction.SHOOT && gunItemHandler.shouldBlockFireAtCrosshair())
                primaryFunctionState = new GunInputState.ButtonState(false, primaryFunctionState.isPrevPressed());

            data.setShootKeyPressed(hand, primaryFunctionState.isPressed());
            data.setPrevShootKeyPressed(hand, primaryFunctionState.isPrevPressed());
            data.setSecondaryFunctionKeyPressed(secondaryFunctionState.isPressed());

            // Directional melee swings follow the movement keys, so their changes are sent too
            boolean meleeDirectionChanged = updateMeleeDirection(configType, data);
            EnumMeleeDirection meleeDirection = data.getRequestedMeleeDirection();

            // Send update to server when keys are pressed or released
            if (primaryFunctionState.isPressed() != primaryFunctionState.isPrevPressed() || secondaryFunctionState.isPressed() != secondaryFunctionState.isPrevPressed() || meleeDirectionChanged)
                PacketHandler.sendToServer(new PacketGunInput(primaryFunctionState.isPressed(), secondaryFunctionState.isPressed(), hand, meleeDirection));
        }
    }

    /** The server never hears of the trigger of a gun that cannot be used at all, so the player is told here. */
    private static void explainUnusable(GunItem gunItem, Player player, ItemStack gunStack, InteractionHand hand, boolean usable)
    {
        GunInputState.ButtonState trigger = GunInputState.getPrimaryFunctionState(hand);
        GunType type = gunItem.getConfigType();
        // The button that fires the off hand is needed for whatever the main hand holds.
        if (hand != InteractionHand.MAIN_HAND || !trigger.isPressed() || trigger.isPrevPressed() || type.getPrimaryFunction() != EnumFunction.SHOOT || player.isPassenger())
            return;
        EraVerdicts.Verdict era = EraClientState.check(type);
        if (!era.allowed())
            player.displayClientMessage(EraEnforcement.blockedMessage(type, era, EraClientState.verdicts().getEras()), true);
        else if (!usable)
            ShotRefusal.NOT_FOR_PLAYERS.tell(player, type, gunStack);
        else if (type.isDeployable())
            ShotRefusal.NOT_SET_UP.tell(player, type, gunStack);
        else if (gunItem.getGunItemHandler().needsFreeOffHand(player))
            ShotRefusal.BOTH_HANDS.tell(player, type, gunStack);
    }

    /** @return whether the movement keys changed the requested direction of a directional melee swing */
    private static boolean updateMeleeDirection(GunType configType, PlayerData data)
    {
        if (!configType.hasDirectionalMelee())
            return false;
        EnumMeleeDirection held = getHeldMeleeDirection();
        boolean changed = held != data.getRequestedMeleeDirection();
        data.setRequestedMeleeDirection(held);
        return changed;
    }

    /** @return the directional melee swing selected by the movement keys held */
    private static EnumMeleeDirection getHeldMeleeDirection()
    {
        Options options = Minecraft.getInstance().options;
        return EnumMeleeDirection.fromMovement(options.keyLeft.isDown(), options.keyRight.isDown(), options.keyUp.isDown());
    }

    private static void handleScope(GunItem gunItem, ItemStack gunStack, InteractionHand hand, GunInputState.ButtonState primaryFunctionState, GunInputState.ButtonState secondaryFunctionState,
        boolean dualWield)
    {
        GunType gunType = gunItem.getConfigType();
        // The secondary key of a gun-sword or a blocking weapon attacks or blocks instead of aiming
        if (gunType.isShootMelee() || gunType.isCanBlock())
            return;
        boolean canZoom = gunType.getSecondaryFunction().isZoom() || gunType.getPrimaryFunction().isZoom() || gunType.getZoomFactor() > 1F || gunType.getFovFactor() > 1F;

        if (dualWield || !canZoom)
            return;

        IScope scope = null;
        EnumAimType aimType = ModClientConfig.get().aimType;

        if (gunType.getSecondaryFunction().isZoom())
        {
            if (aimType == EnumAimType.HOLD)
            {
                scope = secondaryFunctionState.isPressed() ? gunType.getCurrentScope(gunStack) : null;
            }
            else if (aimType == EnumAimType.TOGGLE)
            {
                scope = ModClient.getCurrentScope();
                if (secondaryFunctionState.isPressed() && !secondaryFunctionState.isPrevPressed())
                    scope = (scope == null) ? gunType.getCurrentScope(gunStack) : null;
            }
        }
        else if (gunType.getPrimaryFunction().isZoom())
        {
            if (aimType == EnumAimType.HOLD)
            {
                scope = primaryFunctionState.isPressed() ? gunType.getCurrentScope(gunStack) : null;
            }
            else if (aimType == EnumAimType.TOGGLE)
            {
                scope = ModClient.getCurrentScope();
                if (primaryFunctionState.isPressed() && !primaryFunctionState.isPrevPressed())
                    scope = (scope == null) ? gunType.getCurrentScope(gunStack) : null;
            }
        }
        else if (gunType.getZoomFactor() > 1F || gunType.getFovFactor() > 1F)
        {
            if (aimType == EnumAimType.HOLD)
            {
                scope = secondaryFunctionState.isPressed() ? gunType.getCurrentScope(gunStack) : null;
            }
            else if (aimType == EnumAimType.TOGGLE)
            {
                scope = ModClient.getCurrentScope();
                if (secondaryFunctionState.isPressed() && !secondaryFunctionState.isPrevPressed())
                    scope = (scope == null) ? gunType.getCurrentScope(gunStack) : null;
            }
        }

        ModClient.updateScope(scope, gunStack, gunItem, hand);
    }

    private static void handleGunSwitchDelay(GunItem gunItem, @NotNull PlayerData data, @NotNull GunAnimations animations, InteractionHand hand)
    {
        if (!hasSwitchedGun(gunItem, hand))
            return;

        float animationLength = gunItem.getConfigType().getSwitchDelay();
        if (animationLength == 0)
        {
            animations.setSwitchAnimationLength(0F);
            animations.setSwitchAnimationProgress(0F);
        }
        else
        {
            animations.setSwitchAnimationProgress(1);
            animations.setSwitchAnimationLength(animationLength);
            ModClient.setSwitchTime(Math.max(ModClient.getSwitchTime(), animationLength));

            data.setShootTime(hand, Math.max(data.getShootTime(hand), animationLength));
        }
    }

    /**
     * @return whether the gun held in the given hand changed since the last check, which is what starts the switch delay
     */
    private static boolean hasSwitchedGun(GunItem gunItem, InteractionHand hand)
    {
        Player player = Minecraft.getInstance().player;
        return heldGuns.hold(hand, gunItem, player == null ? -1 : player.getInventory().selected);
    }

    public void accelerateMinigun(Player player, InteractionHand hand, float rotationSpeed)
    {
        ModClient.getGunAnimations(player, hand).addMinigunBarrelRotationSpeed(rotationSpeed);
    }

    @Override
    public void tickDeployedGun(DeployedGun deployedGun)
    {
        if (deployedGun.getFirstPassenger() != Minecraft.getInstance().player)
            return;

        // Force release key when entering a GUI
        if (Minecraft.getInstance().screen != null)
        {
            if (deployedGun.isShootKeyPressed())
            {
                deployedGun.setShootKeyPressed(false);
                PacketHandler.sendToServer(new PacketDeployedGunInput(deployedGun, false));
            }
        }
        else
        {
            GunInputState.ButtonState primaryFunctionState = GunInputState.getPrimaryFunctionState(InteractionHand.MAIN_HAND);
            deployedGun.setShootKeyPressed(primaryFunctionState.isPressed());
            deployedGun.setPrevShootKeyPressed(primaryFunctionState.isPrevPressed());

            // Send update to server when key is pressed or released
            if (deployedGun.isShootKeyPressed() != deployedGun.isPrevShootKeyPressed())
                PacketHandler.sendToServer(new PacketDeployedGunInput(deployedGun, deployedGun.isShootKeyPressed()));
        }
    }

    @Override
    public void tickAAGun(AAGun aaGun)
    {
        ModelAAGun.BarrelOriginData barrelOriginData = getAAGunModelBarrelOrigins(aaGun);
        spawnAAGunDebugMarkers(aaGun, barrelOriginData);

        if (aaGun.getFirstPassenger() != Minecraft.getInstance().player)
            return;

        if (Minecraft.getInstance().screen != null)
        {
            if (aaGun.isShootKeyPressed())
            {
                aaGun.setShootKeyPressed(false);
                PacketHandler.sendToServer(new PacketDeployedGunInput(aaGun, false));
            }
        }
        else
        {
            GunInputState.ButtonState primaryFunctionState = GunInputState.getPrimaryFunctionState(InteractionHand.MAIN_HAND);
            aaGun.setShootKeyPressed(primaryFunctionState.isPressed());
            aaGun.setPrevShootKeyPressed(primaryFunctionState.isPrevPressed());

            if (aaGun.isShootKeyPressed() != aaGun.isPrevShootKeyPressed())
                PacketHandler.sendToServer(new PacketDeployedGunInput(aaGun, aaGun.isShootKeyPressed()));
        }
    }

    @Nullable
    private static ModelAAGun.BarrelOriginData getAAGunModelBarrelOrigins(AAGun aaGun)
    {
        AAGunType type = aaGun.getConfigType();
        if (type == null || !(ModelCache.getOrLoadTypeModel(type) instanceof ModelAAGun model))
            return null;

        return model.getModelBarrelOriginData(type);
    }

    private static void spawnAAGunDebugMarkers(AAGun aaGun, @Nullable ModelAAGun.BarrelOriginData barrelOriginData)
    {
        AAGunType type = aaGun.getConfigType();
        if (type == null)
            return;

        int currentBarrel = aaGun.getCurrentBarrelIndex();
        boolean sentry = type.isSentry();
        Vec3 gunnerSeat = aaGun.getGunnerSeatPosition();

        for (int barrel = 0; barrel < type.getNumBarrels(); barrel++)
        {
            Vec3 barrelOrigin = getAAGunDebugBarrelOrigin(aaGun, barrel, sentry, barrelOriginData);
            Vec3 shootingVector = aaGun.getShootingDirection().scale(1.5D);
            if (barrel == currentBarrel)
            {
                DebugHelper.spawnDebugDot(barrelOrigin, 2, 1F, 0F, 0F);
                DebugHelper.spawnDebugVector(barrelOrigin, shootingVector, 2, 1F, 0.2F, 0F);
            }
            else
            {
                DebugHelper.spawnDebugDot(barrelOrigin, 2, 1F, 1F, 0F);
                DebugHelper.spawnDebugVector(barrelOrigin, shootingVector, 2, 1F, 1F, 0F);
            }
            // Compare the authored fallback with the locally measured model muzzle.
            if (hasModelBarrel(barrelOriginData, barrel))
            {
                Vec3 authored = aaGun.getAuthoredBarrelOrigin(barrel, sentry, barrelOriginData.pivots()[barrel]);
                DebugHelper.spawnDebugDot(authored, 2, 1F, 0F, 1F);
                DebugHelper.spawnDebugVector(authored, shootingVector, 2, 1F, 0F, 1F);
            }
        }

        if (!sentry)
        {
            DebugHelper.spawnDebugDot(gunnerSeat, 2, 0F, 0.45F, 1F);
            DebugHelper.spawnDebugVector(gunnerSeat, new Vec3(0D, 2D, 0D), 2, 0F, 0.45F, 1F);
        }
    }

    private static boolean hasModelBarrel(@Nullable ModelAAGun.BarrelOriginData barrelOriginData, int barrel)
    {
        return barrelOriginData != null && barrel < barrelOriginData.pivots().length && barrel < barrelOriginData.muzzles().length;
    }

    private static Vec3 getAAGunDebugBarrelOrigin(AAGun aaGun, int barrel, boolean sentryShot, @Nullable ModelAAGun.BarrelOriginData barrelOriginData)
    {
        if (hasModelBarrel(barrelOriginData, barrel))
            return aaGun.mountFrame().worldPosition(aaGun.position().add(AAGunBarrelGeometry.modelBarrelOffset(barrelOriginData.pivots()[barrel], barrelOriginData.muzzles()[barrel], aaGun.getGunYaw(), aaGun.getGunPitch())));

        return aaGun.getBarrelOrigin(barrel, sentryShot);
    }

    @Override
    @Nullable
    public HitResult getClientHitResult()
    {
        return Minecraft.getInstance().hitResult;
    }

    @Override
    public void flyingDroneMunition(@Nullable Entity owner)
    {
        DroneMunitionClient.flying(owner);
    }
}
