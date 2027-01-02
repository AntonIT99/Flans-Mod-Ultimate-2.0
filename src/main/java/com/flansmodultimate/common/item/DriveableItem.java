package com.flansmodultimate.common.item;

import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.entity.Driveable;
import com.flansmodultimate.common.item.tooltip.*;
import com.flansmodultimate.common.teams.TeamsCombatants;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.common.types.Team;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.item.FlanItem;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.common.eras.EraEnforcement;
import com.flansmodultimate.common.eras.EraEntities;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Common, server-authoritative placement item for every driveable family. */
public abstract class DriveableItem<T extends DriveableType, D extends Driveable> extends FlanItem implements IPaintableItem<T>, ICustomRendereredItem<T>
{
    private static final double PLACEMENT_REACH = 5D;
    /** How far below the world Minecraft removes an entity, in blocks. */
    private static final int VOID_DEPTH = 64;

    @Getter
    protected final T configType;

    protected DriveableItem(T configType)
    {
        super(new Properties().stacksTo(1));
        this.configType = configType;
    }

    @Override
    public DriveableType getPaintableType()
    {
        return configType;
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player, @NotNull InteractionHand hand)
    {
        ItemStack heldStack = player.getItemInHand(hand);
        if (!canPlayerPlace(player) || EraEnforcement.refuses(player, configType))
            return InteractionResultHolder.fail(heldStack);

        BlockHitResult hit = raytracePlacement(level, player);
        boolean inAir = hit.getType() != HitResult.Type.BLOCK;
        Placement placement = inAir ? resolveAirPlacement(level, hit.getLocation()) : resolvePlacement(level, hit);
        if (placement == null)
            return InteractionResultHolder.pass(heldStack);

        if (!level.isClientSide)
        {
            // Driveable yaw keeps the legacy model basis; convert so the model's
            // front ends up facing where the placing player looks.
            float yaw = LegacyDriveableCoordinates.driveableYawFromRenderedForward(player.getYRot(), configType instanceof PlaneType);
            Team roundTeam = TeamsCombatants.getPlayingTeam(TeamsManager.getInstance(), player);
            D driveable = spawnPrepared(level, placement.x(), placement.y() + configType.getYOffset(), placement.z(), yaw, player, heldStack, roundTeam, placed -> !inAir || holdInAir(placed));
            if (driveable == null)
                return InteractionResultHolder.fail(heldStack);
            if (!player.getAbilities().instabuild)
                heldStack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(heldStack, level.isClientSide);
    }

    /** An attachment goes onto the vehicle, or comes off it, with a click in the inventory; see {@link VehicleAttachments}. */
    @Override
    public boolean overrideOtherStackedOnMe(@NotNull ItemStack stack, @NotNull ItemStack carried, @NotNull Slot slot, @NotNull ClickAction action, @NotNull Player player,
        @NotNull SlotAccess carriedAccess)
    {
        return VehicleAttachments.click(stack, configType, carried, slot, action, player, carriedAccess);
    }

    @Nullable
    public D spawnDriveable(Level level, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack)
    {
        return spawnDriveable(level, x, y, z, yaw, placer, sourceStack, placer == null ? null : TeamsCombatants.getPlayingTeam(TeamsManager.getInstance(), placer));
    }

    @Nullable
    public D spawnDriveable(Level level, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack, @Nullable Team roundTeam)
    {
        return spawnDriveable(level, x, y, z, yaw, placer, sourceStack, roundTeam, driveable ->
        {});
    }

    /** @param preparation gets the driveable right before it joins the world, for marks that have to be on it by then */
    @SuppressWarnings("java:S107") // The overload without the preparation, and what has to be done before the driveable joins
    @Nullable
    public D spawnDriveable(Level level, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack, @Nullable Team roundTeam,
        Consumer<? super D> preparation)
    {
        return spawnPrepared(level, x, y, z, yaw, placer, sourceStack, roundTeam, driveable ->
        {
            preparation.accept(driveable);
            return true;
        });
    }

    /** @param preparation gets the driveable right before it joins the world, and says whether it may */
    @SuppressWarnings("java:S107") // What spawnDriveable takes, which hands all of it on
    @Nullable
    private D spawnPrepared(Level level, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack, @Nullable Team roundTeam,
        Predicate<? super D> preparation)
    {
        if (level.isClientSide)
            return null;
        ItemStack entityStack = sourceStack == null || sourceStack.isEmpty() ? new ItemStack(this) : sourceStack.copyWithCount(1);
        D driveable = createDriveable(level, x, y, z, yaw, placer, entityStack);
        if (driveable == null)
            return null;
        driveable.setPos(x, y, z);
        driveable.setOrientation(yaw, driveable.getInitialPlacementPitch(), 0F);
        if (!level.noCollision(driveable, driveable.getBoundingBox()))
        {
            driveable.discard();
            return null;
        }
        var limits = TeamsManager.getInstance().getRoundRuleRuntime().getVehicles();
        if (!limits.prepare(driveable, roundTeam))
        {
            driveable.discard();
            return null;
        }
        if (placer != null)
            EraEntities.tagIfBypassing(driveable, placer);
        if (preparation.test(driveable) && level.addFreshEntity(driveable))
            return driveable;
        limits.placementFailed(driveable);
        driveable.discard();
        return null;
    }

    /** A ship's aircraft spots and weight limit, or that an aircraft can park on them, and a transport's troop hold. */
    private void appendTowing(List<Component> tooltip)
    {
        if (configType.getTowHook() != null)
            tooltip.add((configType.getTowCapacityKg() > 0F ? Component.translatable(TooltipKeys.TOWS_UP_TO, IFlanItem.formatFloat(configType.getTowCapacityKg())) : Component.translatable(TooltipKeys.TOWS))
                .withStyle(ChatFormatting.DARK_BLUE));
        if (configType.getTowEye() != null)
            tooltip.add(Component.translatable(TooltipKeys.TOWABLE).withStyle(ChatFormatting.DARK_BLUE));
    }

    private void appendCarrierLines(List<Component> tooltip)
    {
        if (configType.getTroopCapacity() > 0)
            tooltip.add(Component.translatable(TooltipKeys.TROOP_CAPACITY, configType.getTroopCapacity()).withStyle(ChatFormatting.DARK_GREEN));
        int aircraftSpots = configType.countAircraftSpots();
        if (aircraftSpots > 0)
            tooltip.add(Component.translatable(TooltipKeys.AIRCRAFT_SPOTS, aircraftSpots, configType.getWeightLimit()).withStyle(ChatFormatting.GOLD));
        int vehicleSpots = configType.countVehicleSpots();
        if (vehicleSpots > 0)
            tooltip.add(Component.translatable(TooltipKeys.VEHICLE_SPOTS, vehicleSpots, configType.getVehicleWeightLimit()).withStyle(ChatFormatting.GOLD));
        if (configType instanceof PlaneType planeType && planeType.getDockingTraits().dockable())
            tooltip.add(Component.translatable(planeType.isCarrierLandable() ? TooltipKeys.CARRIER_AIRCRAFT : TooltipKeys.DECK_AIRCRAFT).withStyle(ChatFormatting.GOLD));
        if (configType instanceof PlaneType planeType && planeType.isCanReachOrbit())
            tooltip.add(Component.translatable(planeType.isCanClimbToOrbit() ? TooltipKeys.REACHES_ORBIT : TooltipKeys.DIVES_FROM_ORBIT).withStyle(ChatFormatting.AQUA));
    }

    /** @return whether it can be placed where there is nothing to stand on, as it then holds itself in the air */
    protected boolean isPlaceableInAir()
    {
        return false;
    }

    /** Has a driveable that is placed in the air stay there. @return whether it does; one that would fall is not placed */
    protected boolean holdInAir(D driveable)
    {
        return false;
    }

    protected abstract D createDriveable(Level level, double x, double y, double z, float yaw, @Nullable Player placer, ItemStack sourceStack);

    @Override
    public boolean useCustomRendererInHand()
    {
        return true;
    }

    @Override
    public boolean useCustomRendererOnGround()
    {
        return true;
    }

    @Override
    public boolean useCustomRendererInFrame()
    {
        return true;
    }

    @Override
    public boolean useCustomRendererInGui()
    {
        return false;
    }

    private void appendFuel(DriveableData data, List<Component> tooltip)
    {
        if (configType.getFuelTankSize() > 0)
            tooltip.add(Component.translatable(TooltipKeys.FUEL, IFlanItem.formatFloat(data.getFuelInTank()), data.getFuelCapacity()).withStyle(ChatFormatting.DARK_BLUE));
        if (configType.getHyperdriveTankSize() > 0)
            tooltip.add(Component.translatable(TooltipKeys.HYPERDRIVE_FUEL, IFlanItem.formatFloat(data.getHyperdriveFuel()), configType.getHyperdriveTankSize()).withStyle(ChatFormatting.DARK_BLUE));
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltip, @NotNull TooltipFlag advanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltip);
        if (!IFlanItem.showDetailedDescriptions())
            return;
        DriveableData data = DriveableData.fromStack(configType, stack, registries);

        if (!ClientHooks.TOOLTIPS.isShiftDown())
        {
            appendFuel(data, tooltip);
            if (data.getEngine() != null)
                tooltip.add(Component.translatable(TooltipKeys.ENGINE, ModUtils.getDisplayName(data.getEngine())).withStyle(ChatFormatting.DARK_BLUE));
            appendCarrierLines(tooltip);
            if (configType.getRepairRange() > 0F)
                tooltip.add(Component.translatable(TooltipKeys.REPAIRS_NEARBY, IFlanItem.formatFloat(configType.getRepairRange())).withStyle(ChatFormatting.DARK_BLUE));
            if (configType.getSupplyRange() > 0F)
                tooltip.add(Component.translatable(TooltipKeys.SUPPLIES_NEARBY, IFlanItem.formatFloat(configType.getSupplyRange())).withStyle(ChatFormatting.DARK_BLUE));
            appendTowing(tooltip);
            VehicleAttachments.appendHoverText(data, tooltip);

            float totalHealth = 0F;
            float totalMaxHealth = 0F;
            for (DriveablePart part : data.getParts().values())
            {
                totalHealth += part.getHealth();
                totalMaxHealth += part.getMaxHealth();
            }
            if (totalMaxHealth > 0F)
                tooltip.add(IFlanItem.healthLine(TooltipKeys.HEALTH, totalHealth, totalMaxHealth));

            long damagedParts = data.getParts().values().stream().filter(part -> part.getMaxHealth() > 0F && part.getHealth() < part.getMaxHealth()).count();
            if (damagedParts > 0)
                tooltip.add(Component.translatable(TooltipKeys.DAMAGED_PARTS, damagedParts).withStyle(ChatFormatting.RED));

            tooltip.add(Component.empty());

            Component keyName = ClientHooks.TOOLTIPS.getShiftKeyName().copy().withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC);
            tooltip.add(Component.translatable(TooltipKeys.HOLD_FOR_DETAILS, keyName).withStyle(ChatFormatting.GRAY));
        }
        else
        {
            tooltip.add(Component.empty());
            DriveablePhysicsTooltip.append(configType, data.getMountedAttachments(), tooltip);
            DriveableWeaponTooltip.append(configType, data.getMountedAttachments(), tooltip);
        }
    }

    private boolean canPlayerPlace(Player player)
    {
        TeamsManager teams = TeamsManager.getInstance();
        return player.getAbilities().instabuild || teams == null || teams.isSurvivalCanPlaceVehicles();
    }

    private BlockHitResult raytracePlacement(Level level, Player player)
    {
        Vec3 eye = player.getEyePosition(1F);
        Vec3 end = eye.add(player.getLookAngle().scale(PLACEMENT_REACH));
        ClipContext.Fluid fluidMode = configType.isPlaceableOnWater() ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE;
        return level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, fluidMode, player));
    }

    @Nullable
    private Placement resolvePlacement(Level level, BlockHitResult hit)
    {
        BlockPos hitPos = hit.getBlockPos();
        BlockState state = level.getBlockState(hitPos);
        FluidState fluid = level.getFluidState(hitPos);
        boolean water = fluid.is(Fluids.WATER) || fluid.is(Fluids.FLOWING_WATER);

        if (water && configType.isPlaceableOnWater())
        {
            Vec3 location = hit.getLocation();
            return new Placement(location.x, hitPos.getY() + 1D + configType.getFloatOffset(), location.z);
        }
        if (isSpecialPlacementBlock(configType, state))
            return new Placement(hitPos.getX() + 0.5D, hitPos.getY() + 1D, hitPos.getZ() + 0.5D);
        if (!configType.isPlaceableOnLand() || !state.isFaceSturdy(level, hitPos, Direction.UP))
            return null;
        return new Placement(hitPos.getX() + 0.5D, hitPos.getY() + 1D, hitPos.getZ() + 0.5D);
    }

    /** Nothing is in reach, so it goes to the end of the reach. */
    @Nullable
    private Placement resolveAirPlacement(Level level, Vec3 end)
    {
        return isPlaceableInAir() && isOpenAir(level, end, configType.getYOffset()) ? new Placement(end.x, end.y, end.z) : null;
    }

    /** Whether a driveable stays at a place without ground: not in a fluid, nor so deep in the void that it would be lost at once. */
    static boolean isOpenAir(BlockGetter level, Vec3 place, double yOffset)
    {
        return place.y + yOffset >= level.getMinBuildHeight() - VOID_DEPTH && level.getFluidState(BlockPos.containing(place)).isEmpty();
    }

    /** Whether the type names this block as one it can stand on, even when it cannot be placed on land. */
    static boolean isSpecialPlacementBlock(DriveableType type, BlockState state)
    {
        if (type.isPlaceableOnSponge() && (state.is(Blocks.SPONGE) || state.is(Blocks.WET_SPONGE)))
            return true;
        return type.isPlaceableOnPumpkin() && (state.is(Blocks.PUMPKIN) || state.is(Blocks.CARVED_PUMPKIN) || state.is(Blocks.JACK_O_LANTERN));
    }

    private record Placement(double x, double y, double z)
    {}
}
