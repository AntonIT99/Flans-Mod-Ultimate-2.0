package com.flansmodultimate.common.entity;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModEntities;
import com.flansmodultimate.api.driveables.WeaponTriggerState;
import com.flansmodultimate.api.equipment.FlansEquipment;
import com.flansmodultimate.api.equipment.MechaMeleeProperties;
import com.flansmodultimate.common.FlanEntityPermissions;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.weapons.SparedAmmunition;
import com.flansmodultimate.common.driveables.physics.MechaMorale;
import com.flansmodultimate.common.driveables.physics.MechaPhysics;
import com.flansmodultimate.common.driveables.visual.MechaVisual;
import com.flansmodultimate.common.driveables.weapons.MechaHandAim;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.inventory.MechaInventoryMenu;
import com.flansmodultimate.common.item.*;
import com.flansmodultimate.common.physics.ModPhysics;
import com.flansmodultimate.common.raytracing.Raytracer;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.event.GunFiredEvent;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.platform.PlatformEvents;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.platform.entity.SynchedDataDefinition;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.platform.menu.MenuPlatform;
import com.flansmodultimate.util.ModUtils;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

import java.util.*;

/** Mecha runtime with server-owned locomotion, addon effects and hand tools. */
@EqualsAndHashCode(callSuper = true, onlyExplicitlyIncluded = true)
public class Mecha extends Driveable implements MechaVisual
{
    private static final int JUMP_COOLDOWN = 20;
    private static final String NBT_LEG_YAW = "LegsYaw";
    private static final EntityDataAccessor<Float> DATA_LEG_YAW = SynchedEntityData.defineId(Mecha.class, EntityDataSerializers.FLOAT);
    /** The mount's morale, or negative while it panics, for its rider's HUD. */
    private static final EntityDataAccessor<Integer> DATA_MORALE = SynchedEntityData.defineId(Mecha.class, EntityDataSerializers.INT);
    /** Ticks between the random swerves of a panicking mount. */
    private static final int PANIC_SWERVE_TICKS = 10;

    @Getter
    protected float legSwing;
    @Getter
    protected float prevLegSwing;
    @Getter
    protected float legYaw;
    @Getter
    protected float prevLegYaw;
    @Getter
    protected float shieldEnergy;
    private int jumpDelay;
    private int stompDelay;
    private int shieldRechargeDelay;
    private int lastShieldCapacity = -1;
    private boolean hipsStateInitialized;
    private boolean lastHipsIntact;
    private boolean legYawInitialized;
    /** Morale of a mount that can panic. Server side and transient, like the fork's. */
    private final MechaMorale morale = new MechaMorale();
    private float panicSwerve;
    private final int[] toolCooldown = new int[2];
    private final float[] handGunCooldown = new float[2];
    private final int[] handGunHeldTicks = new int[2];
    private final int[] handGunBurstRemaining = new int[2];
    /** Default rounds left in the magazine of an empty hand gun whose driver needs none loaded, and the gun they are for. */
    private final int[] issuedHandRounds = new int[2];
    private final GunType[] issuedHandGun = new GunType[2];
    @Nullable
    private BlockPos breakingBlock;
    private float breakingProgress;
    /** Block the held mining arms reached this tick, consumed by {@link #tickMining()}. */
    @Nullable
    private BlockPos miningAim;
    private int miningHand;
    @Nullable
    private MechaItemType miningSoundTool;

    public Mecha(EntityType<?> entityType, Level level)
    {
        super(entityType, level);
    }

    public Mecha(Level level, MechaType type, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack)
    {
        this(FlansModEntities.mechaEntity.get(), level, type, x, y, z, yaw, placer, sourceStack);
    }

    /** Placement constructor for subclasses registered under their own entity type. */
    protected Mecha(EntityType<?> entityType, Level level, MechaType type, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack)
    {
        super(entityType, level, type, x, y, z, yaw, placer, sourceStack);
    }

    @Override
    protected void defineEntityData(SynchedDataDefinition data)
    {
        super.defineEntityData(data);
        data.define(DATA_LEG_YAW, 0F);
        data.define(DATA_MORALE, 0);
    }

    @Override
    protected void readAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.readAdditionalSaveData(tag);
        if (tag.contains(NBT_LEG_YAW, Tag.TAG_ANY_NUMERIC))
        {
            legYaw = prevLegYaw = Mth.wrapDegrees(tag.getFloat(NBT_LEG_YAW));
            entityData.set(DATA_LEG_YAW, legYaw);
            legYawInitialized = true;
        }
    }

    @Override
    protected void addAdditionalSaveData(@NotNull CompoundTag tag)
    {
        super.addAdditionalSaveData(tag);
        tag.putFloat(NBT_LEG_YAW, legYawInitialized ? legYaw : getYaw());
    }

    @Nullable
    public MechaType getMechaType()
    {
        return getConfigType() instanceof MechaType type ? type : null;
    }

    // Forge's getStepHeight() reads this, and vanilla and other mods still call it directly.
    @Override
    @SuppressWarnings("deprecation")
    public float maxUpStep()
    {
        MechaType type = getMechaType();
        return type == null ? super.maxUpStep() : Mth.clamp(type.getStepHeight(), 0F, 8F);
    }

    @Override
    protected void tickDriveable()
    {
        MechaType type = getMechaType();
        if (type == null)
            return;
        boolean hipsIntact = isPartIntact(EnumDriveablePart.HIPS);
        if (!hipsStateInitialized || hipsIntact != lastHipsIntact)
        {
            hipsStateInitialized = true;
            lastHipsIntact = hipsIntact;
            refreshDimensions();
        }
        if (jumpDelay > 0)
            --jumpDelay;
        if (stompDelay > 0)
            --stompDelay;
        for (int index = 0; index < toolCooldown.length; index++)
        {
            if (toolCooldown[index] > 0)
                --toolCooldown[index];
            handGunCooldown[index] = ShotCooldown.tick(handGunCooldown[index]);
        }

        updateAddonSystems();
        updateMorale(type);
        boolean panicking = morale.isPanicking();
        int input = getInputMask();
        // A panicking mount bolts ahead and swerves at random, whatever its rider does.
        float forwardInput = panicking ? 1F : axis(input, DriveableInput.FORWARD, DriveableInput.BACKWARD);
        float sideInput = panicking ? panicSwerve : axis(input, DriveableInput.RIGHT, DriveableInput.LEFT);
        // It runs the way its legs face, not where its rider looks.
        float heading = panicking && legYawInitialized ? legYaw : getYaw() + getTurretYaw();
        Vec3 intent = MechaPhysics.movementIntent(MechaPhysics.driverMovementYaw(heading), forwardInput, sideInput);
        boolean walking = intent.lengthSqr() > 0.01D;
        boolean canMove = (isUnderCommand() || panicking) && isEngineActive() && hasFuelForMovement() && isPartIntact(EnumDriveablePart.HIPS);
        double moveSpeed = MechaPhysics.movementSpeed(type.getMoveSpeed(), type.getRealWorldSpec().maxSpeedKmh(), getEngineSpeed(), speedMultiplier());
        Vec3 current = getDeltaMovement();
        float rocketPower = Mth.clamp(jetPackPower(), 0.1F, 8F);
        MechaItemType rocket = rocketPack();
        Vec3 velocity = new Vec3(0D, current.y, 0D);

        boolean rocketThrust = false;
        if (canMove && DriveableInput.isDown(input, DriveableInput.ASCEND))
        {
            if (onGround() && jumpDelay <= 0)
            {
                velocity = velocity.add(0D, type.getJumpVelocity(), 0D);
                jumpDelay = JUMP_COOLDOWN;
                consumeFuel(20F);
            }
            else if (!onGround() && rocket != null && hasFuelForAddon(10F * rocketPower))
            {
                rocketThrust = true;
                velocity = velocity.multiply(1D, ModPhysics.dragRetention(0.95D, level()), 1D).add(0D, 0.07D * rocketPower, 0D);
                fallDistance = 0F;
                consumeAddonFuel(10F * rocketPower);
                if (toolCooldown[0] <= 0 && StringUtils.isNotBlank(rocket.getSoundEffect()))
                {
                    PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().vehicleUtilitySoundRange(), rocket.getSoundEffect(), false);
                    toolCooldown[0] = Math.max(1, Mth.ceil(rocket.getSoundTime()));
                }
            }
        }

        boolean boostedAirMovement = canMove && walking && !onGround() && rocket != null && hasFuelForAddon(10F * rocketPower + engineFuelPerTick());
        if (boostedAirMovement)
            moveSpeed *= rocketPower;
        Vec3 desired = canMove ? intent.scale(moveSpeed) : Vec3.ZERO;
        // 1.7.10 rebuilt horizontal motion from the current input every tick.
        velocity = new Vec3(desired.x, velocity.y, desired.z);

        if (!rocketThrust && isInWater() && shouldFloat())
            velocity = velocity.scale(ModPhysics.dragRetention(0.89D, level())).add(0D, 0.06D, 0D);
        else
            velocity = applyGravityAndBuoyancy(velocity, ModPhysics.gravity(0.04D, level()));
        double descent = velocity.y;
        moveWithCollisions(velocity);
        if (verticalCollision && descent < -0.55D)
            handleLanding(type, descent);
        fallDistance = descent < 0D ? fallDistance + (float) -descent : 0F;

        setThrottle(walking && canMove ? MechaPhysics.throttle(forwardInput, sideInput) : 0F);
        updateLegFacing(type, intent, walking && canMove);
        updateLegAnimation(type, walking && canMove);
        useHandTool(EnumMechaSlotType.LEFT_TOOL, true, DriveableInput.isDown(input, DriveableInput.PRIMARY_FIRE));
        useHandTool(EnumMechaSlotType.RIGHT_TOOL, false, DriveableInput.isDown(input, DriveableInput.SECONDARY_FIRE));
        tickMining();
        if (walking && canMove)
        {
            consumeFuel(20F);
            if (boostedAirMovement)
                consumeAddonFuel(10F * rocketPower);
        }
    }

    /** Steps a panicking mount's morale once a second and plays its panic sounds. Server side. */
    private void updateMorale(MechaType type)
    {
        if (!type.isCanPanic() || driveableData == null || driveableData.getPart(EnumDriveablePart.CORE) == null)
            return;
        if (morale.isPanicking() && tickCount % PANIC_SWERVE_TICKS == 0)
            panicSwerve = level().random.nextInt(3) - 1F;
        if (tickCount % 20 != 0)
            return;
        MechaMorale.Step step = morale.step(type.getMorale(), type.getPanicTime(), driveableData.getPart(EnumDriveablePart.CORE).getHealth());
        String sound = switch (step)
        {
            case PANIC_STARTED -> type.getPanicSound();
            // The fork roars every five seconds while the mount runs amok.
            case PANICKING -> tickCount % 100 == 0 ? type.getRunAmokSound() : null;
            case NONE -> null;
        };
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(this, 50D, sound, false);
        entityData.set(DATA_MORALE, morale.isPanicking() ? -1 : morale.getMorale());
    }

    /** @return the mount's morale for its rider's HUD, or negative while it panics; on either side */
    public int getMoraleDisplay()
    {
        return entityData.get(DATA_MORALE);
    }

    @Override
    protected void tickClientDriveable()
    {
        MechaType type = getMechaType();
        if (type != null)
        {
            float forwardInput = axis(getInputMask(), DriveableInput.FORWARD, DriveableInput.BACKWARD);
            float sideInput = axis(getInputMask(), DriveableInput.RIGHT, DriveableInput.LEFT);
            Vec3 intent = MechaPhysics.movementIntent(MechaPhysics.driverMovementYaw(getYaw() + getTurretYaw()), forwardInput, sideInput);
            boolean walking = Math.abs(getThrottle()) > 0.01F && intent.lengthSqr() > 0.01D;
            updateLegFacing(type, intent, walking);
            updateLegAnimation(type, walking);
        }
    }

    private void updateLegFacing(MechaType type, Vec3 intent, boolean walking)
    {
        prevLegYaw = legYaw;
        if (level().isClientSide)
        {
            float syncedYaw = entityData.get(DATA_LEG_YAW);
            if (!legYawInitialized)
                prevLegYaw = syncedYaw;
            legYaw = syncedYaw;
            legYawInitialized = true;
            return;
        }
        if (!legYawInitialized)
        {
            legYaw = Mth.wrapDegrees(getYaw());
            prevLegYaw = legYaw;
            legYawInitialized = true;
        }
        if (walking)
        {
            float target = MechaPhysics.movementYaw(intent, legYaw);
            legYaw = MechaPhysics.approachYaw(legYaw, target, type.getRotateSpeed());
        }
        entityData.set(DATA_LEG_YAW, legYaw);
    }

    @Override
    public void acceptInput(@NotNull ServerPlayer player, int mask, float aimYaw, float aimPitch, float flightPitch, float flightRoll, boolean mouseControl, int sequence)
    {
        float relativeAimYaw = MechaPhysics.relativeAimYaw(getYaw(), aimYaw);
        super.acceptInput(player, mask, relativeAimYaw, aimPitch, flightPitch, flightRoll, mouseControl, sequence);
        Seat seat = getSeat(player);
        if (seat != null && seat.isDriverSeat())
            turnTorsoToDriverAim(seat);
    }

    @Override
    protected void applyAutomatedDriverAim(@NotNull Seat seat)
    {
        super.applyAutomatedDriverAim(seat);
        turnTorsoToDriverAim(seat);
    }

    /** Where the torso faces, which the driver's aim turns, is where the mecha walks. */
    @Override
    public Vec3 getDriveDirection()
    {
        return MechaPhysics.movementIntent(MechaPhysics.driverMovementYaw(getYaw() + getTurretYaw()), 1F, 0F);
    }

    /** The primary trigger fires the gun in the left hand and the secondary one the gun in the right. */
    @Override
    @Nullable
    public Vec3 getDriverWeaponOrigin(boolean secondary)
    {
        MechaType type = getMechaType();
        return type != null && handHasToolOrGun(secondary) ? (handHoldsGun(!secondary) ? handGunOrigin(type, !secondary) : meleeOrigin()) : null;
    }

    @Override
    @Nullable
    public Vec3 getDriverWeaponDirection(boolean secondary)
    {
        return getMechaType() != null && handHasToolOrGun(secondary) ? aimDirection() : null;
    }

    /** A mecha points its hand guns with its arms, so its driver's triggers never fire along the hull alone. */
    @Override
    public boolean isDriverWeaponHullFixed(boolean secondary)
    {
        return false;
    }

    private Vec3 meleeOrigin()
    {
        return getControllingEntity() instanceof LivingEntity living ? living.getEyePosition() : getEyePosition();
    }

    private boolean handHasToolOrGun(boolean secondary)
    {
        if (driveableData == null || !isPartIntact(secondary ? EnumDriveablePart.RIGHT_ARM : EnumDriveablePart.LEFT_ARM))
            return false;
        ItemStack stack = driveableData.getMechaAddon(secondary ? EnumMechaSlotType.RIGHT_TOOL : EnumMechaSlotType.LEFT_TOOL);
        return stack.getItem() instanceof GunItem || stack.getItem() instanceof MechaAddonItem addon && addon.getConfigType().getMechaItemType() == EnumMechaItemType.TOOL;
    }

    public Optional<MechaMeleeProperties> getDriverMeleeProperties(boolean secondary)
    {
        if (!handHasToolOrGun(secondary) || getMechaType() == null)
            return Optional.empty();
        ItemStack stack = driveableData.getMechaAddon(secondary ? EnumMechaSlotType.RIGHT_TOOL : EnumMechaSlotType.LEFT_TOOL);
        return FlansEquipment.getMechaMeleeProperties(getMechaType(), stack);
    }

    public OptionalDouble getDriverMiningReach(boolean secondary)
    {
        if (!handHasToolOrGun(secondary) || getMechaType() == null)
            return OptionalDouble.empty();
        ItemStack stack = driveableData.getMechaAddon(secondary ? EnumMechaSlotType.RIGHT_TOOL : EnumMechaSlotType.LEFT_TOOL);
        if (!(stack.getItem() instanceof MechaAddonItem addon) || addon.getConfigType().getFunction() == EnumMechaToolType.SWORD)
            return OptionalDouble.empty();
        return OptionalDouble.of(Mth.clamp(addon.getConfigType().getReach() * getMechaType().getReach(), 1F, 32F));
    }

    @Override
    public WeaponTriggerState getDriverTriggerState(boolean secondary)
    {
        if (driveableData == null)
            return new WeaponTriggerState(WeaponTriggerState.Mode.HELD, false);
        ItemStack stack = driveableData.getMechaAddon(secondary ? EnumMechaSlotType.RIGHT_TOOL : EnumMechaSlotType.LEFT_TOOL);
        if (!(stack.getItem() instanceof GunItem gun))
            return new WeaponTriggerState(WeaponTriggerState.Mode.HELD, false);
        var mode = switch (gun.getConfigType().getFireMode(stack))
        {
            case SEMIAUTO -> WeaponTriggerState.Mode.SEMIAUTOMATIC;
            case BURST -> WeaponTriggerState.Mode.BURST;
            default -> WeaponTriggerState.Mode.HELD;
        };
        return new WeaponTriggerState(mode, hasActiveHandGunBurst(!secondary));
    }

    public boolean canDriverMineBlock(boolean secondary, BlockPos position)
    {
        if (getDriverMiningReach(secondary).isEmpty() || !mayMine(position))
            return false;
        BlockState state = level().getBlockState(position);
        MechaItemType tool = ((MechaAddonItem) driveableData.getMechaAddon(secondary ? EnumMechaSlotType.RIGHT_TOOL : EnumMechaSlotType.LEFT_TOOL).getItem()).getConfigType();
        float hardness = state.getDestroySpeed(level(), position);
        return !state.isAir() && hardness >= 0F && level().getBlockEntity(position) == null && effectiveAgainst(tool.getFunction(), state) && tool.getToolHardness() + 0.001F >= hardness;
    }

    public double getMiningProgress(BlockPos position)
    {
        return position.equals(breakingBlock) ? Mth.clamp(breakingProgress, 0D, 1D) : 0D;
    }

    private boolean mayMine(BlockPos position)
    {
        if (!(level() instanceof ServerLevel server) || !server.hasChunkAt(position) || !FlansMod.teamsManager.isDriveablesBreakBlocks())
            return false;
        Entity driver = getControllingEntity();
        if (driver instanceof Player player)
            return server.mayInteract(player, position);
        return driver instanceof LivingEntity && server.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    private boolean handHoldsGun(boolean left)
    {
        return driveableData != null && driveableData.getMechaAddon(left ? EnumMechaSlotType.LEFT_TOOL : EnumMechaSlotType.RIGHT_TOOL).getItem() instanceof GunItem;
    }

    /** Turns the torso to the driver's aim, which then stays relative to the torso. */
    private void turnTorsoToDriverAim(Seat seat)
    {
        MechaType type = getMechaType();
        if (type == null)
            return;
        float oldBodyYaw = getYaw();
        // 1.7.10 consumed driver look yaw into the mecha's torso axes. Keeping it
        // as turret-relative yaw leaves the complete chassis fixed in world space.
        float relativeYaw = getTurretYaw();
        float bodyYaw = Mth.wrapDegrees(oldBodyYaw + relativeYaw);
        if (type.isLimitHeadTurn())
        {
            float limit = Mth.clamp(Math.abs(type.getLimitHeadTurnValue()), 0F, 180F);
            bodyYaw = Mth.wrapDegrees(legYaw + Mth.clamp(Mth.wrapDegrees(bodyYaw - legYaw), -limit, limit));
        }
        float consumedYaw = Mth.wrapDegrees(bodyYaw - oldBodyYaw);
        float pitch = getTurretPitch();
        setOrientation(bodyYaw, 0F, 0F);
        seat.consumeAimYaw(consumedYaw);
        setTurretAim(Mth.wrapDegrees(relativeYaw - consumedYaw), pitch);
    }

    private void updateLegAnimation(MechaType type, boolean walking)
    {
        prevLegSwing = legSwing;
        if (!walking)
        {
            legSwing *= 0.75F;
            return;
        }
        float previousPhase = legSwing;
        float increment = type.getLegAnimSpeed() > 0F ? type.getLegAnimSpeed() : 0.12F;
        legSwing += increment * Math.max(0.25F, speedMultiplier());
        if (legSwing > 1F)
            legSwing -= Mth.floor(legSwing);
        if (stompDelay <= 0 && crossedRange(previousPhase, legSwing, type.getStompRangeLower(), type.getStompRangeUpper()) && StringUtils.isNotBlank(type.getStompSound()))
        {
            if (!level().isClientSide)
                PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().vehicleSoundRange(), type.getStompSound(), false);
            stompDelay = Math.max(1, type.getStompSoundLength());
        }
    }

    private static boolean crossedRange(float previous, float current, float lower, float upper)
    {
        if (previous <= current)
            return previous < upper && current >= lower;
        return previous < upper || current >= lower;
    }

    private void handleLanding(MechaType type, double descent)
    {
        float force = (float) Math.max(0D, -descent - 0.45D);
        if (type.isTakeFallDamage() && !stopFallDamage())
            damagePart(EnumDriveablePart.HIPS, force * 18F * type.getFallDamageMultiplier() * Math.max(0F, type.getFallDamageFactor()), level().damageSources().fall());
        if (!(getControllingEntity() instanceof Player))
            MechaEquipmentSupport.landing(this, type, breakBlocksUponFalling(), descent);
        else if ((type.isDamageBlocksFromFalling() || breakBlocksUponFalling()) && force * type.getBlockDamageFromFalling() > 0.8F)
            breakLandingBlocks(Math.min(3, 1 + Mth.floor(force * type.getBlockDamageFromFalling())));
    }

    private void breakLandingBlocks(int radius)
    {
        if (!(level() instanceof ServerLevel serverLevel) || !(getControllingEntity() instanceof Player player) || !FlansMod.teamsManager.isDriveablesBreakBlocks())
            return;
        BlockPos centre = BlockPos.containing(getX(), getBoundingBox().minY - 0.1D, getZ());
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-radius, -1, -radius), centre.offset(radius, 0, radius)))
        {
            if (pos.distSqr(centre) > radius * radius || !serverLevel.mayInteract(player, pos))
                continue;
            BlockState state = serverLevel.getBlockState(pos);
            if (!state.isAir() && state.getDestroySpeed(serverLevel, pos) >= 0F && serverLevel.getBlockEntity(pos) == null)
                ModUtils.destroyBlock(serverLevel, pos, player, true);
        }
    }

    private void updateAddonSystems()
    {
        int capacity = energyShieldCapacity();
        if (lastShieldCapacity < 0)
            shieldEnergy = capacity;
        else if (capacity > lastShieldCapacity)
            shieldEnergy += capacity - lastShieldCapacity;
        shieldEnergy = Mth.clamp(shieldEnergy, 0F, capacity);
        lastShieldCapacity = capacity;
        if (shieldRechargeDelay > 0)
            --shieldRechargeDelay;
        else if (shieldEnergy < capacity)
            shieldEnergy = Math.min(capacity, shieldEnergy + Math.max(0.1F, capacity / 200F));

        if (tickCount % 20 == 0 && autoRepair() > 0F && driveableData != null)
        {
            for (DriveablePart part : driveableData.getParts().values())
            {
                if (part.getHealth() <= 0F || !canRepairPart(part.getType()) || !hasFuelForAddon(10F))
                    continue;
                if (repairPart(part.getType(), autoRepair()))
                    consumeAddonFuel(10F);
            }
        }
        if (tickCount % 10 == 0 && vacuumItems())
            vacuumNearbyItems();
        if (tickCount % 100 == 0 && diamondDetect() != null)
            scanForDiamonds(diamondDetect());
    }

    @Override
    protected boolean damagePartAfterMelee(@Nullable EnumDriveablePart partType, float amount, @Nullable net.minecraft.world.damagesource.DamageSource source)
    {
        if (source != null && source.getEntity() instanceof Player player && !FlanEntityPermissions.allows(player, FlanEntityPermissions.DRIVEABLE_ATTACK))
            return false;
        if (!level().isClientSide && amount > 0F && shieldEnergy > 0F)
        {
            float absorbed = Math.min(shieldEnergy, amount);
            shieldEnergy -= absorbed;
            amount -= absorbed;
            shieldRechargeDelay = 100;
            if (amount <= 0F)
                return true;
        }
        return super.damagePartAfterMelee(partType, amount * vulnerability(), source);
    }

    private void useHandTool(EnumMechaSlotType slot, boolean left, boolean held)
    {
        int index = left ? 0 : 1;
        if (driveableData == null || !isUnderCommand() || !isPartIntact(left ? EnumDriveablePart.LEFT_ARM : EnumDriveablePart.RIGHT_ARM))
        {
            handGunHeldTicks[index] = 0;
            handGunBurstRemaining[index] = 0;
            return;
        }
        ItemStack stack = driveableData.getMechaAddon(slot);
        if (stack.getItem() instanceof GunItem gunItem)
        {
            useHandGun(slot, left, held, gunItem, stack);
            return;
        }
        handGunHeldTicks[index] = 0;
        handGunBurstRemaining[index] = 0;
        if (!held || !(stack.getItem() instanceof MechaAddonItem addon))
            return;
        MechaItemType tool = addon.getConfigType();
        if (tool.getFunction() == EnumMechaToolType.SWORD)
            useMeleeTool(tool, index);
        else
            aimMiningTool(tool, index);
    }

    /** Autonomous controllers must finish a burst before pressing its trigger again. */
    protected boolean hasActiveHandGunBurst(boolean left)
    {
        return handGunBurstRemaining[left ? 0 : 1] > 0;
    }

    private void useHandGun(EnumMechaSlotType slot, boolean left, boolean held, GunItem gunItem, ItemStack gunStack)
    {
        int index = left ? 0 : 1;
        GunType gunType = gunItem.getConfigType();
        int input = left ? DriveableInput.PRIMARY_FIRE : DriveableInput.SECONDARY_FIRE;
        boolean rising = held && !DriveableInput.isDown(previousInputMask, input);
        handGunHeldTicks[index] = held ? handGunHeldTicks[index] + 1 : 0;

        // A mecha hand always operates the gun's primary action, matching 1.7.10.
        if (gunType.getSecondaryFire(gunStack))
        {
            gunType.setSecondaryFire(gunStack, false);
            initializedData().setMechaAddon(slot, gunStack);
            acknowledgeInternalWeaponInventoryChange();
        }
        EnumFireMode mode = gunType.getFireMode(gunStack);
        if (mode == EnumFireMode.BURST && rising)
            handGunBurstRemaining[index] = Math.max(1, gunType.getNumBurstRounds());
        // Sub-tick fire rates get all of their shots away in this tick, exactly as
        // the same gun would in a player's hands. Every path that does not fire a
        // shot returns outright, so the loop only repeats on a shot that landed.
        while (ShotCooldown.isReady(handGunCooldown[index]) && shouldFireHandGun(mode, held, rising, handGunHeldTicks[index], handGunBurstRemaining[index]))
        {
            if (!fireHandGun(slot, left, rising, mode, gunItem, gunType, gunStack, index))
                return;
            if (mode == EnumFireMode.SEMIAUTO)
                return;
        }
    }

    /**
     * One shot from a mecha hand gun, or the reload it needs first. Returns false
     * once the hand has stopped putting rounds out this tick.
     */
    private boolean fireHandGun(EnumMechaSlotType slot, boolean left, boolean rising, EnumFireMode mode, GunItem gunItem, GunType gunType, ItemStack gunStack, int index)
    {
        LoadedHandAmmo loaded = findLoadedHandAmmo(gunItem, gunType, gunStack);
        // A gun-sword summons its strike instead of loading ammo, which a mecha hand cannot do, as in the Labjac Edition
        if (loaded == null && gunType.isShootMelee())
            return false;
        boolean issued = loaded == null;
        LoadedHandAmmo round = issued ? reloadOrIssue(slot, left, rising, gunItem, gunType, gunStack) : loaded;
        if (round == null)
            return false;
        if (!weaponEnabled(EnumWeaponType.GUN) || PlatformEvents.postCancellable(new GunFiredEvent(this)))
            return false;

        LivingEntity attacker = getControllingEntity() instanceof LivingEntity living ? living : null;
        ItemStack otherHand = oppositeHandStack(left);
        FireableGun fireable = new FireableGun(gunType, gunStack, attacker, otherHand, attacker == null ? EnumMovement.NONE : ModUtils.getEnumMovement(attacker), !onGround());
        fireable.applyAmmunition(round.bulletType());
        FiredShot shot = new FiredShot(fireable, round.bulletType(), this, attacker, ShootableItem.getRoundsFired(round.stack()));
        boolean creative = SparedAmmunition.spares(attacker);
        boolean consumeAmmo = !issued && !creative && !infiniteAmmo();
        boolean lastBullet = (issued ? issuedHandRounds[index] : countLoadedHandRounds(gunItem, gunType, gunStack)) <= 1;
        MechaType mechaType = getMechaType();
        if (mechaType == null)
            return false;
        Vec3 origin = handGunOrigin(mechaType, left);
        Vec3 direction = handGunDirection(origin);
        ShootingHelper.fireGun(level(), shot, Math.max(1, gunType.getNumBullets(gunStack, round.bulletType())), origin, direction, () ->
        {
            if (consumeAmmo)
            {
                ShootableItem.consumeRound(round.stack());
                gunItem.setBulletItemStack(gunStack, round.stack(), round.slot(), level().registryAccess());
                if (StringUtils.isNotBlank(round.bulletType().getDropItemOnShoot()))
                    ModUtils.dropItem(level(), this, round.bulletType().getDropItemOnShoot(), round.bulletType().getContentPack());
                initializedData().setMechaAddon(slot, gunStack);
                acknowledgeInternalWeaponInventoryChange();
            }
        });

        if (issued)
            --issuedHandRounds[index];

        String shootSound = gunType.getShootSound(gunStack, lastBullet);
        if (StringUtils.isNotBlank(shootSound))
            PacketPlaySound.sendSoundPacket(this, gunType.getGunSoundRange(), shootSound, true);
        float delay = gunType.getShootDelay(gunStack);
        if (mode == EnumFireMode.SEMIAUTO)
            delay = Math.max(delay, 5F);
        handGunCooldown[index] = ShotCooldown.charge(handGunCooldown[index], delay);
        if (mode == EnumFireMode.BURST && handGunBurstRemaining[index] > 0)
            --handGunBurstRemaining[index];
        return true;
    }

    @Nullable
    private LoadedHandAmmo findLoadedHandAmmo(GunItem gunItem, GunType gunType, ItemStack gunStack)
    {
        for (int slot = 0; slot < gunType.getNumAmmoItemsInGun(gunStack); slot++)
        {
            ItemStack stack = gunItem.getAmmoItemStack(gunStack, slot, level().registryAccess());
            if (stack.getItem() instanceof ShootableItem shootableItem && shootableItem.getConfigType() instanceof BulletType bulletType && gunType.getAmmoTypes().contains(bulletType)
                && ShootableItem.hasRoundsLeft(stack))
                return new LoadedHandAmmo(slot, stack, bulletType);
        }
        return null;
    }

    /**
     * Reloads an empty hand gun from the cargo, or fills its magazine with default rounds for a driver who needs none loaded.
     *
     * @return the default round to fire now, or null while the gun reloads or has nothing to fire
     */
    @Nullable
    private LoadedHandAmmo reloadOrIssue(EnumMechaSlotType slot, boolean left, boolean rising, GunItem gunItem, GunType gunType, ItemStack gunStack)
    {
        int index = left ? 0 : 1;
        float reloadTime = gunItem.getActualReloadTime(gunStack, level().registryAccess(), oppositeHandStack(left));
        boolean reloaded = reloadHandGun(slot, gunItem, gunType, gunStack);
        LoadedHandAmmo issued = reloaded ? null : issuedHandAmmo(gunType);
        if (issued != null)
        {
            if (issuedHandGun[index] == gunType && issuedHandRounds[index] > 0)
                return issued;
            issuedHandGun[index] = gunType;
            issuedHandRounds[index] = Math.max(1, gunType.getNumAmmoItemsInGun(gunStack)) * Math.max(1, ShootableItem.getMaxRounds(issued.stack()));
            reloaded = true;
        }
        String sound = reloaded ? gunType.getReloadSound(gunStack) : gunType.getClickSoundOnEmpty(!rising);
        if (StringUtils.isNotBlank(sound))
            PacketPlaySound.sendSoundPacket(this, gunType.getReloadSoundRange(), sound, !reloaded);
        handGunCooldown[index] = reloaded ? Math.max(1F, reloadTime) : Math.max(4F, gunType.getShootDelay(gunStack));
        return null;
    }

    /** The default round of a hand gun, for a driver who needs no ammunition; null for any other and for a gun without one a mecha fires. */
    @Nullable
    private LoadedHandAmmo issuedHandAmmo(GunType gunType)
    {
        if (!issuesAmmunitionTo(getOperator()))
            return null;
        ItemStack round = issuedAmmunition.forGun(initializedType(), gunType);
        return validGunAmmo(round, gunType) && round.getItem() instanceof ShootableItem item && item.getConfigType() instanceof BulletType bulletType ? new LoadedHandAmmo(0, round, bulletType)
            : null;
    }

    /** A mecha with something in its hands fights with that; a gun is out once neither it nor the cargo holds a round for it. */
    @Override
    public boolean isOutOfAmmunition(Seat seat)
    {
        if (driveableData == null || isWreck() || !isMovementController(seat) || !handHasToolOrGun(false) && !handHasToolOrGun(true))
            return super.isOutOfAmmunition(seat);
        boolean armed = false;
        for (boolean secondary : new boolean[]{false, true})
        {
            if (getDriverMeleeProperties(secondary).isPresent())
                return false;
            ItemStack gunStack = driveableData.getMechaAddon(secondary ? EnumMechaSlotType.RIGHT_TOOL : EnumMechaSlotType.LEFT_TOOL);
            if (!handHasToolOrGun(secondary) || !(gunStack.getItem() instanceof GunItem gunItem))
                continue;
            GunType gunType = gunItem.getConfigType();
            if (findLoadedHandAmmo(gunItem, gunType, gunStack) != null || findBestReloadSource(gunType, "") >= 0 || issuedHandAmmo(gunType) != null)
                return false;
            armed = true;
        }
        return armed;
    }

    private boolean reloadHandGun(EnumMechaSlotType handSlot, GunItem gunItem, GunType gunType, ItemStack gunStack)
    {
        if (gunType.getAmmoTypes().isEmpty())
            return false;
        String preferred = ItemStackData.copy(gunStack).getString(GunItem.NBT_PREFERRED_AMMO);
        boolean creative = SparedAmmunition.spares(getControllingEntity());
        boolean preserveSource = creative || infiniteAmmo();
        boolean reloaded = false;

        for (int internalSlot = 0; internalSlot < gunType.getNumAmmoItemsInGun(gunStack); internalSlot++)
        {
            ItemStack current = gunItem.getAmmoItemStack(gunStack, internalSlot, level().registryAccess());
            if (ShootableItem.hasRoundsLeft(current))
                continue;
            int sourceSlot = findBestReloadSource(gunType, preferred);
            if (sourceSlot < 0)
                break;
            ItemStack source = initializedData().getItem(sourceSlot);
            ItemStack loaded = source.copy();
            loaded.setCount(1);
            gunItem.setBulletItemStack(gunStack, loaded, internalSlot, level().registryAccess());
            if (!preserveSource)
            {
                source.shrink(1);
                initializedData().setItem(sourceSlot, source.isEmpty() ? ItemStack.EMPTY : source);
            }
            reloaded = true;
        }
        if (reloaded)
        {
            initializedData().setMechaAddon(handSlot, gunStack);
            acknowledgeInternalWeaponInventoryChange();
        }
        return reloaded;
    }

    private int findBestReloadSource(GunType gunType, String preferred)
    {
        int bestSlot = -1;
        int bestRounds = 0;
        boolean bestPreferred = false;
        List<ShootableType> allowed = gunType.getAmmoTypes();
        DriveableData data = initializedData();
        for (int slot = 0; slot < data.getContainerSize(); slot++)
        {
            ItemStack candidate = data.getItem(slot);
            if (!(candidate.getItem() instanceof ShootableItem shootableItem) || !allowed.contains(shootableItem.getConfigType()) || !ShootableItem.hasRoundsLeft(candidate))
                continue;
            int rounds = ShootableItem.getRoundsRemaining(candidate);
            boolean candidatePreferred = StringUtils.isNotBlank(preferred) && preferred.equalsIgnoreCase(shootableItem.getConfigType().getShortName());
            if ((candidatePreferred && !bestPreferred) || candidatePreferred == bestPreferred && rounds > bestRounds)
            {
                bestSlot = slot;
                bestRounds = rounds;
                bestPreferred = candidatePreferred;
            }
        }
        return bestSlot;
    }

    private int countLoadedHandRounds(GunItem gunItem, GunType gunType, ItemStack gunStack)
    {
        int rounds = 0;
        for (int slot = 0; slot < gunType.getNumAmmoItemsInGun(gunStack); slot++)
            rounds += ShootableItem.getTotalRounds(gunItem.getAmmoItemStack(gunStack, slot, level().registryAccess()));
        return rounds;
    }

    private ItemStack oppositeHandStack(boolean left)
    {
        if (driveableData == null)
        {
            return ItemStack.EMPTY;
        }
        else
        {
            if (left)
                return driveableData.getMechaAddon(EnumMechaSlotType.RIGHT_TOOL);
            return driveableData.getMechaAddon(EnumMechaSlotType.LEFT_TOOL);
        }
    }

    protected Vec3 handGunOrigin(MechaType type, boolean left)
    {
        com.flansmod.common.vector.Vector3f arm = left ? type.getLeftArmOrigin() : type.getRightArmOrigin();
        // Attachment points take the lateral mirror here, which puts the muzzle in front of the arm the model draws.
        Vec3 localArm = attachmentModelLocal(arm);
        Vec3 legacyExtension = MechaHandAim.muzzleExtension(type.getArmLength(), type.getHeldItemScale(), type.getModelScale());
        float armPitch = MechaHandAim.armPitch(getTurretPitch(), type.getUpperArmLimit(), type.getLowerArmLimit());
        Vec3 extension = rotateTurretLocalDirection(LegacyDriveableCoordinates.toLocal(legacyExtension), getTurretYaw(), armPitch);
        return modelLocalToWorld(localArm.add(extension));
    }

    /** A player aims with the view, so the hand gun fires at what it rests on. Automated drivers aim from the hand itself. */
    private Vec3 handGunDirection(Vec3 muzzle)
    {
        Vec3 look = aimDirection();
        if (!(getControllingEntity() instanceof Player player))
            return look;
        Vec3 eye = player.getEyePosition();
        Vec3 sightPoint = Raytracer.getDriverSightPoint(this, eye, eye.add(look.scale(MechaHandAim.SIGHT_RANGE)));
        return sightPoint == null ? look : MechaHandAim.converge(muzzle, sightPoint, look);
    }

    private static boolean shouldFireHandGun(EnumFireMode mode, boolean held, boolean rising, int heldTicks, int burstRemaining)
    {
        return switch (mode)
        {
            case SEMIAUTO -> rising;
            case BURST -> burstRemaining > 0;
            case MINIGUN -> held && heldTicks >= 10;
            case FULLAUTO -> held;
        };
    }

    private record LoadedHandAmmo(int slot, ItemStack stack, BulletType bulletType)
    {}

    private void useMeleeTool(MechaItemType tool, int index)
    {
        if (toolCooldown[index] > 0 || !(getControllingEntity() instanceof LivingEntity attacker))
            return;
        MechaType mechaType = getMechaType();
        if (mechaType == null)
            return;
        var melee = MechaMeleeProperties.of(tool.getSpeed(), tool.getReach(), mechaType.getReach());
        double reach = melee.reach();
        Vec3 origin = attacker.getEyePosition();
        Vec3 direction = aimDirection();
        AABB sweep = new AABB(origin, origin.add(direction.scale(reach))).inflate(1.25D);
        Entity target = level()
            .getEntities(this, sweep,
                entity -> entity instanceof LivingEntity living && entity.isAlive() && entity != attacker && !isPartOfThis(entity)
                    && (attacker instanceof Player || (!FriendlyFireRules.spares(living, attacker) && (!(attacker instanceof Mob mob) || mob.getTarget() == living)
                        && level().clip(new ClipContext(origin, living.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker)).getType() == HitResult.Type.MISS)))
            .stream().min(java.util.Comparator.comparingDouble(entity -> entity.distanceToSqr(origin))).orElse(null);
        if (target != null)
        {
            target.hurt(level().damageSources().mobAttack(attacker), melee.damage());
            if (tool.isFlameBurst())
                EntityPlatform.igniteForSeconds(target, 4);
        }
        playToolSound(tool);
        toolCooldown[index] = melee.delay();
    }

    /** Points a held mining arm at the block it reaches. The right arm wins when both do, as in 1.7.10. */
    private void aimMiningTool(MechaItemType tool, int index)
    {
        if (!(getControllingEntity() instanceof LivingEntity operator))
            return;
        MechaType mechaType = getMechaType();
        if (mechaType == null)
            return;
        double reach = Mth.clamp(tool.getReach() * mechaType.getReach(), 1F, 32F);
        Vec3 origin = operator.getEyePosition();
        BlockHitResult hit = level().clip(new ClipContext(origin, origin.add(aimDirection().scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, operator));
        if (hit.getType() != HitResult.Type.BLOCK || !mayMine(hit.getBlockPos()) || operator instanceof Player player && !player.mayUseItemAt(hit.getBlockPos(), hit.getDirection(), ItemStack.EMPTY))
            return;
        miningAim = hit.getBlockPos().immutable();
        miningHand = index;
        miningSoundTool = tool;
    }

    /**
     * Digs the block the arms aimed at this tick. As in 1.7.10 the mecha digs one
     * block with one combined rate: every effective tool in an intact arm multiplies
     * it, so two tools working together dig far faster than either alone.
     */
    private void tickMining()
    {
        BlockPos target = miningAim;
        int hand = miningHand;
        MechaItemType soundTool = miningSoundTool;
        miningAim = null;
        miningSoundTool = null;
        if (target == null || !(level() instanceof ServerLevel serverLevel) || !(getControllingEntity() instanceof LivingEntity operator) || driveableData == null || !mayMine(target))
        {
            breakingBlock = null;
            breakingProgress = 0F;
            return;
        }
        BlockState state = serverLevel.getBlockState(target);
        float hardness = state.getDestroySpeed(serverLevel, target);
        if (state.isAir() || hardness < 0F || serverLevel.getBlockEntity(target) != null)
            return;
        if (!target.equals(breakingBlock))
        {
            breakingBlock = target;
            breakingProgress = 0F;
        }
        List<Float> effectiveSpeeds = new ArrayList<>(2);
        addEffectiveToolSpeed(EnumMechaSlotType.LEFT_TOOL, EnumDriveablePart.LEFT_ARM, state, hardness, effectiveSpeeds);
        addEffectiveToolSpeed(EnumMechaSlotType.RIGHT_TOOL, EnumDriveablePart.RIGHT_ARM, state, hardness, effectiveSpeeds);
        breakingProgress += MechaPhysics.miningProgressPerTick(hardness, effectiveSpeeds);
        if (breakingProgress < 1F)
            return;

        harvestMinedBlock(serverLevel, operator, target, state, !effectiveSpeeds.isEmpty());
        breakingBlock = null;
        breakingProgress = 0F;
        toolCooldown[hand] = 2;
        if (soundTool != null)
            playToolSound(soundTool);
    }

    private void addEffectiveToolSpeed(EnumMechaSlotType slot, EnumDriveablePart arm, BlockState state, float hardness, List<Float> speeds)
    {
        if (isPartIntact(arm) && initializedData().getMechaAddon(slot).getItem() instanceof MechaAddonItem addon)
        {
            MechaItemType tool = addon.getConfigType();
            if (effectiveAgainst(tool.getFunction(), state) && tool.getToolHardness() + 0.001F >= hardness)
                speeds.add(tool.getSpeed());
        }
    }

    private void harvestMinedBlock(ServerLevel level, LivingEntity player, BlockPos pos, BlockState state, boolean effective)
    {
        if (!vacuumItems())
        {
            ModUtils.destroyBlock(level, pos, player, effective);
            return;
        }
        List<ItemStack> drops = new ArrayList<>(Block.getDrops(state, level, pos, null, player, ItemStack.EMPTY));
        if (!ModUtils.destroyBlock(level, pos, player, false))
            return;
        for (ItemStack stack : drops)
        {
            ItemStack transformed = transformMinedDrop(stack);
            if (transformed.isEmpty())
                continue;
            ItemStack remainder = insertIntoCargo(transformed);
            if (!remainder.isEmpty())
                Block.popResource(level, pos, remainder);
        }
    }

    private ItemStack transformMinedDrop(ItemStack stack)
    {
        if (stack.isEmpty())
            return stack;
        if (refineIron() && stack.is(Blocks.IRON_ORE.asItem()) && hasFuelForAddon(5F))
        {
            stack = new ItemStack(Items.IRON_INGOT, stack.getCount());
            consumeAddonFuel(5F);
        }
        if (wasteCompact() && (stack.is(Items.COBBLESTONE) || stack.is(Items.DIRT) || stack.is(Items.SAND)))
            return ItemStack.EMPTY;
        float multiplier;
        if (stack.is(Items.DIAMOND))
        {
            multiplier = diamondMultiplier();
        }
        else if (stack.is(Items.REDSTONE))
        {
            multiplier = redstoneMultiplier();
        }
        else if (stack.is(Items.COAL))
        {

            multiplier = coalMultiplier();
        }
        else if (stack.is(Items.EMERALD))
        {

            multiplier = emeraldMultiplier();

        }
        else if (stack.is(Items.IRON_INGOT))
        {
            multiplier = ironMultiplier();
        }
        else
        {
            multiplier = 1F;
        }

        if (multiplier > 1F)
        {
            int whole = Mth.floor(multiplier);
            int multiplied = stack.getCount() * (whole + (random.nextFloat() < multiplier - whole ? 1 : 0));
            stack.setCount(Math.min(multiplied, stack.getMaxStackSize() * 16));
        }
        if (autoCoal() && stack.is(Items.COAL) && getConfigType() != null && getFuel() < getConfigType().getFuelTankSize())
        {
            setFuel(Math.min(getConfigType().getFuelTankSize(), getFuel() + stack.getCount() * 1000F));
            return ItemStack.EMPTY;
        }
        return stack;
    }

    private void vacuumNearbyItems()
    {
        for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(6D), Entity::isAlive))
        {
            ItemStack remainder = insertIntoCargo(item.getItem().copy());
            if (remainder.isEmpty())
                item.discard();
            else
                item.setItem(remainder);
        }
    }

    private void scanForDiamonds(@Nullable MechaItemType detector)
    {
        if (detector == null || !(level() instanceof ServerLevel) || StringUtils.isBlank(detector.getDetectSound()) || getControllingEntity() == null)
            return;
        BlockPos centre = blockPosition();
        int radius = 12;
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-radius, -radius, -radius), centre.offset(radius, radius, radius)))
        {
            if (pos.distSqr(centre) <= radius * radius && level().getBlockState(pos).is(Blocks.DIAMOND_ORE))
            {
                PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().vehicleUtilitySoundRange(), detector.getDetectSound(), false);
                return;
            }
        }
    }

    private void playToolSound(MechaItemType tool)
    {
        if (StringUtils.isNotBlank(tool.getSoundEffect()))
            PacketPlaySound.sendSoundPacket(this, ModCommonConfig.get().vehicleUtilitySoundRange(), tool.getSoundEffect(), false);
    }

    private Vec3 aimDirection()
    {
        return aimedDirection(getTurretYaw(), getTurretPitch());
    }

    private static boolean effectiveAgainst(EnumMechaToolType function, BlockState state)
    {
        return switch (function)
        {
            case PICKAXE -> state.is(BlockTags.MINEABLE_WITH_PICKAXE);
            case AXE -> state.is(BlockTags.MINEABLE_WITH_AXE);
            case SHOVEL -> state.is(BlockTags.MINEABLE_WITH_SHOVEL);
            case SHEARS -> state.is(BlockTags.LEAVES) || state.is(BlockTags.WOOL);
            case SWORD -> false;
        };
    }

    @Override
    protected boolean canFireWeaponBank(boolean secondary)
    {
        if (driveableData != null)
        {
            EnumMechaSlotType slot = secondary ? EnumMechaSlotType.RIGHT_TOOL : EnumMechaSlotType.LEFT_TOOL;
            ItemStack stack = driveableData.getMechaAddon(slot);
            if (stack.getItem() instanceof MechaAddonItem || stack.getItem() instanceof GunItem)
                return false;
        }
        return super.canFireWeaponBank(secondary);
    }

    @Override
    protected void consumeAmmo(AmmoSelection selection)
    {
        if (!infiniteAmmo())
            super.consumeAmmo(selection);
    }

    @Override
    protected boolean shouldSquashEntities()
    {
        MechaType type = getMechaType();
        return type != null && type.isSquashMobs();
    }

    @Override
    @NotNull
    public EntityDimensions getDimensions(@NotNull Pose pose)
    {
        MechaType type = getMechaType();
        if (type == null)
            return super.getDimensions(pose);
        float height = type.getHeight();
        if (driveableData != null && !isPartIntact(EnumDriveablePart.HIPS))
            height -= type.getChassisHeight();
        return EntityDimensions.scalable(Mth.clamp(type.getWidth(), 0.5F, 4F), Mth.clamp(height, 0.5F, 8F));
    }

    public List<MechaItemType> getUpgradeTypes()
    {
        if (driveableData == null)
            return Collections.emptyList();
        List<MechaItemType> types = new ArrayList<>();
        for (EnumMechaSlotType slot : EnumMechaSlotType.values())
        {
            ItemStack stack = driveableData.getMechaAddon(slot);
            if (stack.getItem() instanceof MechaAddonItem addon)
                types.add(addon.getConfigType());
        }
        return types;
    }

    public boolean stopFallDamage()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isStopMechaFallDamage);
    }

    public boolean breakBlocksUponFalling()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isForceBlockFallDamage);
    }

    public boolean vacuumItems()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isVacuumItems);
    }

    public boolean refineIron()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isRefineIron);
    }

    public boolean wasteCompact()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isWasteCompact);
    }

    public boolean autoCoal()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isAutoCoal);
    }

    public boolean infiniteAmmo()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isInfiniteAmmo);
    }

    public boolean shouldFloat()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isFloater);
    }

    @Nullable
    public MechaItemType diamondDetect()
    {
        return getUpgradeTypes().stream().filter(MechaItemType::isDiamondDetect).findFirst().orElse(null);
    }

    @Nullable
    public MechaItemType rocketPack()
    {
        return getUpgradeTypes().stream().filter(MechaItemType::isRocketPack).findFirst().orElse(null);
    }

    public boolean shouldFly()
    {
        return rocketPack() != null;
    }

    public float autoRepair()
    {
        return getUpgradeTypes().stream().filter(MechaItemType::isAutoRepair).map(MechaItemType::getAutoRepairAmount).max(Float::compare).orElse(0F);
    }

    public float speedMultiplier()
    {
        return product(MechaItemType::getSpeedMultiplier);
    }

    public float diamondMultiplier()
    {
        return product(MechaItemType::getFortuneDiamond);
    }

    public float redstoneMultiplier()
    {
        return product(MechaItemType::getFortuneRedstone);
    }

    public float coalMultiplier()
    {
        return product(MechaItemType::getFortuneCoal);
    }

    public float emeraldMultiplier()
    {
        return product(MechaItemType::getFortuneEmerald);
    }

    public float ironMultiplier()
    {
        return product(MechaItemType::getFortuneIron);
    }

    public float jetPackPower()
    {
        return product(MechaItemType::getRocketPower);
    }

    public float vulnerability()
    {
        float result = 1F;
        for (MechaItemType type : getUpgradeTypes())
            result *= Mth.clamp(1F - type.getDamageResistance(), 0.05F, 1F);
        return Mth.clamp(result, 0.05F, 1F);
    }

    private float product(java.util.function.ToDoubleFunction<MechaItemType> getter)
    {
        double result = 1D;
        for (MechaItemType type : getUpgradeTypes())
            result *= Math.max(0D, getter.applyAsDouble(type));
        return (float) Mth.clamp(result, 0D, 32D);
    }

    public int lightLevel()
    {
        return getUpgradeTypes().stream().mapToInt(MechaItemType::getLightLevel).max().orElse(0);
    }

    public boolean forceDark()
    {
        return getUpgradeTypes().stream().anyMatch(MechaItemType::isForceDark);
    }

    private int energyShieldCapacity()
    {
        return getUpgradeTypes().stream().mapToInt(MechaItemType::getEnergyShield).sum();
    }

    private boolean hasFuelForAddon(float amount)
    {
        return !usesFuel() || getControllingEntity() instanceof Player player && player.getAbilities().instabuild || getFuel() >= amount;
    }

    private boolean hasFuelForMovement()
    {
        return hasFuelForAddon(engineFuelPerTick());
    }

    private float engineFuelPerTick()
    {
        PartType engine = driveableData == null ? null : driveableData.getEngine();
        return engine == null ? 1F : Math.max(0F, engine.getFuelConsumption());
    }

    private void consumeAddonFuel(float amount)
    {
        if (usesFuel() && (!(getControllingEntity() instanceof Player player) || !player.getAbilities().instabuild))
            setFuel(Math.max(0F, getFuel() - Math.max(0F, amount)));
    }

    private boolean usesFuel()
    {
        return getConfigType() != null && getConfigType().getFuelTankSize() >= 0F && FlansMod.teamsManager.isVehiclesNeedFuel();
    }

    /** Mechas get their own window instead of the paged driveable one. */
    @Override
    public boolean openDriveableMenu(@NotNull ServerPlayer player)
    {
        if (!canPlayerAccessInventory(player) || getDriveableData() == null || getConfigType() == null)
            return false;
        MenuPlatform.open(player, new SimpleMenuProvider((containerId, inventory, ignored) -> new MechaInventoryMenu(containerId, inventory, this), ModUtils.getDisplayName(getConfigType())),
            buffer -> buffer.writeVarInt(getId()));
        return true;
    }

    private static float axis(int mask, int positive, int negative)
    {
        return (DriveableInput.isDown(mask, positive) ? 1F : 0F) - (DriveableInput.isDown(mask, negative) ? 1F : 0F);
    }
}
