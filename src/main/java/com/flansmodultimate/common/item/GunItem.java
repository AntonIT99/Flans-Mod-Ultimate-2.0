package com.flansmodultimate.common.item;

import com.flansmodultimate.common.EnchantmentModule;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.PlacedFlag;
import com.flansmodultimate.common.entity.Plane;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.guns.parts.FittedPart;
import com.flansmodultimate.common.guns.parts.PartSlot;
import com.flansmodultimate.common.guns.parts.WeaponAssembly;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.item.tooltip.HeatDamageTooltip;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.effects.PacketPlaySound;
import com.flansmodultimate.network.client.gun.PacketGunShootClient;
import com.flansmodultimate.platform.item.FlanItem;
import com.flansmodultimate.platform.item.ItemAttributes;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.*;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import java.util.stream.IntStream;

public class GunItem extends FlanItem implements IPaintableItem<GunType>, ICustomRendereredItem<GunType>
{
    public static final String NBT_AMMO = "ammo";
    public static final String NBT_SECONDARY_AMMO = "secondary_ammo";
    public static final String NBT_PREFERRED_AMMO = "preferred_ammo";
    public static final String NBT_LEGENDARY_CRAFTER = "legendary_crafter";
    public static final String NBT_ENTITY_LOCK_ON = "lock_on";
    public static final String NBT_ATTACHMENTS = "attachments";
    public static final String NBT_GENERIC = "generic_";
    public static final String NBT_BARREL = "barrel";
    public static final String NBT_SCOPE = "scope";
    public static final String NBT_STOCK = "stock";
    public static final String NBT_GRIP = "grip";
    public static final String NBT_GADGET = "gadget";
    public static final String NBT_SLIDE = "slide";
    public static final String NBT_PUMP = "pump";
    public static final String NBT_ACCESSORY = "accessory";
    public static final String NBT_SECONDARY_FIRE = "secondary_fire";
    public static final String NBT_GUN_MODE = "gun_mode";
    public static final String NBT_TOGGLED_OFF = "toggled_off";
    public static final String NBT_CURRENT_ZOOM = "current_zoom";
    public static final String NBT_KNOCKBACK_RESISTANCE_UUID = "knockback_resistance_uuid";
    public static final String NBT_MOVEMENT_SPEED_UUID = "movement_speed_uuid";
    public static final String NBT_MELEE_RANGE_UUID = "melee_range_uuid";

    @Getter
    protected final GunType configType;
    protected final String shortname;
    @Getter
    protected final GunItemHandler gunItemHandler;
    protected String originGunbox;
    protected int soundDelay;
    @Getter
    protected int lockOnSoundDelay;
    @Getter
    protected int impactX;
    @Getter
    protected int impactY;
    @Getter
    protected int impactZ;

    public GunItem(GunType configType)
    {
        super(new Properties().stacksTo(1));
        this.configType = configType;
        shortname = configType.getShortName();
        gunItemHandler = new GunItemHandler(this);
    }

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

    @Override
    protected int useDuration(@NotNull ItemStack stack, @Nullable LivingEntity user)
    {
        // A throw is charged and a bow drawn for as long as the key is held, like a trident
        return configType.isThrowable() || configType.isDrawn() ? 72000 : 100;
    }

    @Override
    @NotNull
    public UseAnim getUseAnimation(@NotNull ItemStack stack)
    {
        if (configType.isThrowable())
            return UseAnim.SPEAR;
        // The arms and the weapon's own model show the draw, see BowDraw
        return configType.isDrawn() ? UseAnim.NONE : configType.getItemUseAction();
    }

    /**
     * Whether the holder is charging a throw of this stack, during which the throwing arm is drawn back
     * over the shoulder (see {@code GunArmPoses}).
     */
    public boolean isChargingThrow(LivingEntity holder, ItemStack stack)
    {
        if (!getConfigType().isThrowable())
            return false;
        InteractionHand hand = GunArmPoses.chargingThrowHand(holder);
        return hand != null && holder.getItemInHand(hand) == stack;
    }

    @Override
    public void onUseTick(@NotNull Level level, @NotNull LivingEntity entity, @NotNull ItemStack stack, int timeLeft)
    {
        // The first tick of a draw, by a player or a mob
        if (!level.isClientSide && configType.isDrawn() && StringUtils.isNotBlank(configType.getDrawSound()) && timeLeft == useDuration(stack, entity))
            PacketPlaySound.sendSoundPacket(entity, configType.getReloadSoundRange(), configType.getDrawSound(), false);
    }

    /** Lets the string go: the shot is as fast as the weapon was drawn far. */
    private void releaseDraw(ItemStack stack, Level level, Player player, int timeLeft)
    {
        float power = BowDraw.power((float) useDuration(stack, player) - timeLeft, configType.getDrawTime());
        if (power < BowDraw.MIN_POWER)
            return;
        InteractionHand hand = player.getUsedItemHand();
        if (player instanceof ServerPlayer serverPlayer)
            gunItemHandler.doPlayerDraw(level, serverPlayer, stack, hand, power);
        else
            GunArmPoses.recordShot(player, hand);
        player.awardStat(Stats.ITEM_USED.get(this));
    }

    @Override
    public void releaseUsing(@NotNull ItemStack stack, @NotNull Level level, @NotNull LivingEntity entity, int timeLeft)
    {
        if (configType.isDrawn() && entity instanceof Player player)
        {
            releaseDraw(stack, level, player, timeLeft);
            return;
        }
        if (!configType.isThrowable() || !(entity instanceof Player player))
            return;
        if (useDuration(stack, entity) - timeLeft < configType.getThrowChargeTime())
            return;

        if (!level.isClientSide)
            gunItemHandler.doPlayerThrow(level, player, stack);
        player.awardStat(Stats.ITEM_USED.get(this));
    }

    @Override
    public @NotNull Component getName(@NotNull ItemStack stack)
    {
        return configType.getWeaponParts().getName(stack, super.getName(stack));
    }

    /** What the weapon is put together from. An empty slot is only worth a line when something should be there. */
    private void appendParts(ItemStack stack, List<Component> tooltipComponents)
    {
        if (!configType.getWeaponParts().isModular())
            return;
        tooltipComponents.add(Component.translatable(TooltipKeys.PARTS).withStyle(ChatFormatting.YELLOW));
        WeaponAssembly assembly = configType.getWeaponParts().of(stack);
        for (PartSlot slot : configType.getWeaponParts().getSlots())
        {
            FittedPart part = assembly.getPart(slot);
            if (part != null)
                tooltipComponents.add(IFlanItem.statLine(slot.getDisplayName(), part.stack().getHoverName().copy().withStyle(ChatFormatting.AQUA)));
            else if (!slot.optional())
                tooltipComponents.add(IFlanItem.statLine(slot.getDisplayName(), Component.translatable(TooltipKeys.PART_NONE).withStyle(slot.required() ? ChatFormatting.RED : ChatFormatting.DARK_GRAY)));
        }
    }

    @Override
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);

        // Legendary crafter tag
        CompoundTag customTag = ItemStackData.copy(stack);
        if (customTag.contains(NBT_LEGENDARY_CRAFTER, Tag.TAG_STRING))
        {
            String crafter = customTag.getString(NBT_LEGENDARY_CRAFTER);
            tooltipComponents.add(Component.translatable(TooltipKeys.LEGENDARY_SKIN_CRAFTER, crafter).withStyle(ChatFormatting.GOLD));
        }

        if (configType.isDeployable())
            tooltipComponents.add(Component.translatable(TooltipKeys.DEPLOYABLE).withStyle(ChatFormatting.YELLOW));
        if (configType.isPlaceable())
            tooltipComponents.add(Component.translatable(TooltipKeys.PLACEABLE).withStyle(ChatFormatting.YELLOW));

        if (configType.canToggle(stack))
        {
            boolean on = configType.isToggledOn(stack);
            tooltipComponents.add(Component.translatable(on ? TooltipKeys.TOGGLED_ON : TooltipKeys.TOGGLED_OFF).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        }

        if (!IFlanItem.showDetailedDescriptions())
            return;

        if (!ClientHooks.TOOLTIPS.isShiftDown())
        {
            appendParts(stack, tooltipComponents);

            // Attachments
            if (configType.isShowAttachments())
            {
                List<ItemStack> attachmentItems = configType.getCurrentAttachmentItems(stack).stream().filter(item -> !(item.getItem() instanceof AttachmentItem part && part.getConfigType().isPart())).toList();

                if (!attachmentItems.isEmpty())
                    tooltipComponents.add(Component.translatable(TooltipKeys.ATTACHMENTS).withStyle(ChatFormatting.YELLOW));

                for (ItemStack attachmentItem : attachmentItems)
                    tooltipComponents.add(Component.literal(attachmentItem.getDisplayName().getString()).withStyle(ChatFormatting.AQUA));
            }

            // Ammo info
            for (ItemStack bulletStack : getBulletItemStackList(stack, registries))
            {
                if (bulletStack != null && !bulletStack.isEmpty() && bulletStack.getItem() instanceof BulletItem bulletItem)
                {
                    int remaining = ShootableItem.getRoundsRemaining(bulletStack);
                    int max = bulletItem.getConfigType().getRoundsPerItem();
                    String line;
                    if (max > 1)
                    {
                        int stackCount = bulletStack.getCount();
                        if (stackCount > 1)
                        {
                            int totalRounds = ShootableItem.getTotalRounds(bulletStack);
                            line = bulletStack.getDisplayName().getString() + " " + remaining + "/" + max + " (x" + stackCount + " = " + totalRounds + ")";
                        }
                        else
                        {
                            line = bulletStack.getDisplayName().getString() + " " + remaining + "/" + max;
                        }
                    }
                    else
                    {
                        line = bulletStack.getDisplayName().getString() + " x" + bulletStack.getCount();
                    }
                    tooltipComponents.add(Component.literal(line).withStyle(ChatFormatting.DARK_BLUE));
                }
            }

            tooltipComponents.add(Component.empty());

            Component keyName = ClientHooks.TOOLTIPS.getShiftKeyName().copy().withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC);
            tooltipComponents.add(Component.translatable(TooltipKeys.HOLD_FOR_DETAILS, keyName).withStyle(ChatFormatting.GRAY));
        }
        else
        {
            tooltipComponents.add(Component.empty());

            AttachmentType barrel = configType.getBarrel(stack);
            if (barrel != null && barrel.isSilencer())
                tooltipComponents.add(Component.translatable(TooltipKeys.SUPPRESSED).withStyle(ChatFormatting.YELLOW));

            if (configType.getSecondaryFire(stack))
                tooltipComponents.add(Component.translatable(TooltipKeys.UNDERBARREL).withStyle(ChatFormatting.YELLOW));

            if (StringUtils.isNotBlank(originGunbox))
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.BOX), originGunbox));

            List<ShootableType> ammoTypes = new ArrayList<>(configType.getAmmoTypes());
            getBulletItemStackList(stack, registries).stream().map(ItemStack::getItem).filter(ShootableItem.class::isInstance).map(ShootableItem.class::cast).map(ShootableItem::getConfigType)
                .findFirst().ifPresent(loadedAmmoType ->
                {
                    for (int i = 0; i < ammoTypes.size(); i++)
                    {
                        ShootableType ammoType = ammoTypes.get(i);
                        if (ammoType.getShortName().equals(loadedAmmoType.getShortName()))
                        {
                            ammoTypes.remove(i);
                            ammoTypes.add(0, ammoType);
                            break;
                        }
                    }
                });
            if (configType.isShowDamage() && !ammoTypes.isEmpty())
            {
                tooltipComponents.add(Component.translatable(TooltipKeys.DAMAGE).append(": ").withStyle(ChatFormatting.BLUE));

                Map<ShootableType, DamageTooltipValues> damageValuesByType = new LinkedHashMap<>();
                for (ShootableType shootableType : ammoTypes)
                    damageValuesByType.put(shootableType, getDamageTooltipValues(shootableType, stack));

                boolean anyLiving = damageValuesByType.values().stream().anyMatch(DamageTooltipValues::showLiving);
                boolean anyPlayer = damageValuesByType.values().stream().anyMatch(DamageTooltipValues::showPlayer);
                boolean anyVehicle = damageValuesByType.values().stream().anyMatch(DamageTooltipValues::showVehicle);
                boolean anyPlane = damageValuesByType.values().stream().anyMatch(DamageTooltipValues::showPlane);

                if (anyLiving || anyPlayer || anyVehicle || anyPlane)
                {
                    MutableComponent header = Component.literal("  ");
                    boolean first = true;
                    if (anyLiving)
                    {
                        header.append(Component.translatable(TooltipKeys.VS_LIVING).withStyle(ChatFormatting.GREEN));
                        first = false;
                    }
                    if (anyPlayer)
                    {
                        if (!first)
                            header.append(" ");
                        header.append(Component.translatable(TooltipKeys.VS_PLAYER).withStyle(ChatFormatting.RED));
                        first = false;
                    }
                    if (anyVehicle)
                    {
                        if (!first)
                            header.append(" ");
                        header.append(Component.translatable(TooltipKeys.VS_VEHICLE).withStyle(ChatFormatting.AQUA));
                        first = false;
                    }
                    if (anyPlane)
                    {
                        if (!first)
                            header.append(" ");
                        header.append(Component.translatable(TooltipKeys.VS_PLANE).withStyle(ChatFormatting.LIGHT_PURPLE));
                    }
                    tooltipComponents.add(header);
                }

                if (ammoTypes.size() > 10)
                {
                    Map<DamageTooltipValues, List<String>> groupedDamageLines = new LinkedHashMap<>();
                    for (Map.Entry<ShootableType, DamageTooltipValues> entry : damageValuesByType.entrySet())
                        groupedDamageLines.computeIfAbsent(entry.getValue(), ignored -> new ArrayList<>()).add(ModUtils.getItemLocalizedName(entry.getKey().getShortName()));

                    groupedDamageLines.forEach((damageValues, ammoNames) -> tooltipComponents.add(createDamageComponent(String.join(", ", ammoNames), damageValues)));
                }
                else
                {
                    for (Map.Entry<ShootableType, DamageTooltipValues> entry : damageValuesByType.entrySet())
                        tooltipComponents.add(createDamageComponent(ModUtils.getItemLocalizedName(entry.getKey().getShortName()), entry.getValue()));
                }
            }

            if (configType.isShowDamage() && ammoTypes.stream().anyMatch(ammo -> ammo instanceof BulletType bullet && bullet.isHeat()))
                tooltipComponents.add(Component.translatable(HeatDamageTooltip.NOTE).withStyle(ChatFormatting.GRAY));

            if (configType.getPrimaryFunction().isMelee() || configType.getSecondaryFunction().isMelee())
            {
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.MELEE_DAMAGE), IFlanItem.formatFloat(configType.getMeleeDamage(stack, false))));
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(ItemAttributes.meleeReachDescriptionId()), IFlanItem.formatFloat(configType.getMeleeRange())));
            }

            if (configType.isThrowable())
            {
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.THROW_DAMAGE), IFlanItem.formatFloat(configType.getThrowDamage(stack))));
                if (configType.getThrowMass() > 0F)
                    tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.MASS), IFlanItem.formatFloat(configType.getThrowMass()) + " g"));
            }

            if (configType.isShowRecoil())
            {
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.VERTICAL_RECOIL), IFlanItem.formatFloat(configType.getDisplayVerticalRecoil(stack))));
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.HORIZONTAL_RECOIL), IFlanItem.formatFloat(configType.getDisplayHorizontalRecoil(stack))));

                float sprintingControlValue = configType.getRecoilControl(stack, true, false);
                float sneakingControlValue = configType.getRecoilControl(stack, false, true);
                float normalControlValue = configType.getRecoilControl(stack, false, false);
                float proneControlValue = configType.getRecoilControl(stack, false, false, true);

                final float EPS = 0.0001F;
                boolean isDefault = Math.abs(sprintingControlValue - GunType.DEFAULT_RECOIL_CONTROL_SPRINTING) < EPS && Math.abs(sneakingControlValue - GunType.DEFAULT_RECOIL_CONTROL_SNEAKING) < EPS
                    && Math.abs(normalControlValue - GunType.DEFAULT_RECOIL_CONTROL) < EPS && Math.abs(proneControlValue - GunType.DEFAULT_RECOIL_CONTROL_PRONE) < EPS;

                if (!isDefault)
                {
                    String sprintingControl = IFlanItem.formatFloat(1F - sprintingControlValue);
                    String sneakingControl = IFlanItem.formatFloat(1F - sneakingControlValue);
                    String normalControl = IFlanItem.formatFloat(1F - normalControlValue);
                    String proneControl = IFlanItem.formatFloat(1F - proneControlValue);

                    tooltipComponents.add(Component.translatable(TooltipKeys.RECOIL_CONTROL).append(": ").withStyle(ChatFormatting.BLUE));
                    tooltipComponents.add(Component.literal("  ").append(Component.translatable(TooltipKeys.SPRINTING).withStyle(ChatFormatting.RED)).append(" ")
                        .append(Component.translatable(TooltipKeys.CROUCHING).withStyle(ChatFormatting.GREEN)).append(" ")
                        .append(Component.translatable(TooltipKeys.PRONE).withStyle(ChatFormatting.DARK_GREEN)));
                    tooltipComponents.add(Component.literal("  " + sprintingControl).withStyle(ChatFormatting.RED).append(Component.literal(" " + normalControl).withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(" " + sneakingControl).withStyle(ChatFormatting.GREEN)).append(Component.literal(" " + proneControl).withStyle(ChatFormatting.DARK_GREEN)));
                }
            }

            if (configType.isShowSpread())
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.DISPERSION), IFlanItem.formatFloat(configType.getDispersionForDisplay(stack)) + "°"));

            if (configType.getSwitchDelay() > 0F)
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.SWITCH_DELAY), IFlanItem.formatFloat(configType.getSwitchDelay())));

            if (configType.isDrawn())
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.DRAW_TIME), IFlanItem.formatFloat(configType.getDrawTime() / 20F) + " s"));
            else if (configType.isShowReloadTime())
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.RELOAD_TIME), IFlanItem.formatFloat(configType.getReloadTime(stack) / 20F) + " s"));

            if (configType.isThrowable() || configType.isShowBulletSpeed())
            {
                float bulletSpeed = configType.getBulletSpeed(stack);
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(configType.isThrowable() ? TooltipKeys.THROW_SPEED : TooltipKeys.MUZZLE_VELOCITY),
                    (bulletSpeed != 0F) ? (IFlanItem.formatFloat(bulletSpeed * 20F) + " m/s") : "∞"));
            }

            if (configType.isShowShootDelay())
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.FIRE_RATE), IFlanItem.formatFloat(1200F / configType.getShootDelay(stack)) + " rpm"));

            if (configType.isShowMode() && !configType.isDrawn())
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.MODE),
                    Component.translatable("tooltip.flansmodultimate.fire_mode." + configType.getFireMode(stack).name().toLowerCase(Locale.ROOT))));

            if (configType.getShooterKnockback() > 0F)
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.SHOOTER_KNOCKBACK), IFlanItem.formatFloat(configType.getShooterKnockback())));

            float scopeZoom = hasVariableZoom(stack) ? getCurrentVariableZoom(stack) : configType.getCurrentScope(stack).getZoomFactor();
            float zoomFactor = Math.max(scopeZoom, configType.getCurrentScope(stack).getFovFactor());
            if (zoomFactor != 1F)
                tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.ZOOM_FACTOR), "x" + IFlanItem.formatFloat(zoomFactor)));
        }
    }

    private DamageTooltipValues getDamageTooltipValues(ShootableType shootableType, ItemStack stack)
    {
        if (shootableType instanceof BulletType bullet && bullet.isHeat())
        {
            FireableGun weapon = new FireableGun(configType, stack, null, null, EnumMovement.NONE, false);
            weapon.applyAmmunition(bullet);
            String heat = HeatDamageTooltip.range(bullet, new FiredShot(weapon, bullet, null, null, 0));
            return new DamageTooltipValues(false, IFlanItem.formatFloat(configType.getDamageForDisplay(shootableType, stack), 1), false, "", false, "", true, heat, true, heat);
        }
        if (shootableType.useKineticDamageSystem())
            return new DamageTooltipValues(true, IFlanItem.formatFloat(configType.getDamageForDisplay(shootableType, stack), 1), false, "", false, "", false, "", false, "");

        float damage = configType.getDamageForDisplay(shootableType, stack);
        float damageVsLiving = configType.getDamageForDisplay(shootableType, stack, LivingEntity.class);
        float damageVsPlayer = configType.getDamageForDisplay(shootableType, stack, Player.class);
        float damageVsVehicle = configType.getDamageForDisplay(shootableType, stack, Vehicle.class);
        float damageVsPlane = configType.getDamageForDisplay(shootableType, stack, Plane.class);
        final float EPS = 0.0001F;

        boolean showLiving = shootableType.getDamage().isReadDamageVsLiving() && Math.abs(damage - damageVsLiving) > EPS;
        boolean showPlayer = shootableType.getDamage().isReadDamageVsPlayer() && Math.abs(damageVsPlayer - damageVsLiving) > EPS;
        boolean showVehicle = shootableType.getDamage().isReadDamageVsVehicles() && Math.abs(damageVsVehicle - damage) > EPS;
        boolean showPlane = shootableType.getDamage().isReadDamageVsPlanes() && Math.abs(damageVsPlane - damageVsVehicle) > EPS;

        return new DamageTooltipValues(false, IFlanItem.formatFloat(damage, 1), showLiving, showLiving ? IFlanItem.formatFloat(damageVsLiving, 1) : "", showPlayer,
            showPlayer ? IFlanItem.formatFloat(damageVsPlayer, 1) : "", showVehicle, showVehicle ? IFlanItem.formatFloat(damageVsVehicle, 1) : "", showPlane,
            showPlane ? IFlanItem.formatFloat(damageVsPlane, 1) : "");
    }

    private static MutableComponent createDamageComponent(String label, DamageTooltipValues damageValues)
    {
        MutableComponent damageComponent = IFlanItem.indentedStatLine(label, damageValues.damage());

        if (damageValues.showLiving())
            damageComponent.append(Component.literal(" " + damageValues.damageVsLiving()).withStyle(ChatFormatting.GREEN));
        if (damageValues.showPlayer())
            damageComponent.append(Component.literal(" " + damageValues.damageVsPlayer()).withStyle(ChatFormatting.RED));
        if (damageValues.showVehicle())
            damageComponent.append(Component.literal(" " + damageValues.damageVsVehicle()).withStyle(ChatFormatting.AQUA));
        if (damageValues.showPlane())
            damageComponent.append(Component.literal(" " + damageValues.damageVsPlane()).withStyle(ChatFormatting.LIGHT_PURPLE));

        return damageComponent;
    }

    private record DamageTooltipValues(boolean kinetic, String damage, boolean showLiving, String damageVsLiving, boolean showPlayer, String damageVsPlayer, boolean showVehicle,
        String damageVsVehicle, boolean showPlane, String damageVsPlane)
    {}

    @Override
    public PaintableType getPaintableType()
    {
        return configType;
    }

    /**
     * Called when the player attacks an entity with this item.
     * Return true to cancel the hit (no damage), false to allow normal attack.
     */
    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity target)
    {
        return configType.getPrimaryFunction() != EnumFunction.MELEE && configType.getSecondaryFunction() != EnumFunction.MELEE;
    }

    /**
     * Called when the player starts breaking a block with this item.
     * Return true to cancel further processing (and client-side breaking animation).
     * We bounce a block update on the server to ensure proper visuals in creative.
     */
    @Override
    protected boolean startBreakingBlock(ItemStack stack, BlockPos pos, Player player)
    {
        Level level = player.level();
        if (!level.isClientSide)
        {
            BlockState state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, 3);
        }
        return true;
    }

    /**
     * Whether this item is an appropriate tool for drops from the given block.
     * (Replacement for 1.12's canHarvestBlock.)
     */
    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state)
    {
        return false;
    }

    /**
     * Controls whether equipping a new stack in the same slot should play the re-equip animation.
     */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged)
    {
        return slotChanged;
    }

    /**
     * Forbid attacking blocks with this item.
     */
    @Override
    public boolean canAttackBlock(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player)
    {
        // Return false to prevent left-click block breaking with this item (even in survival).
        return false;
    }

    /**
     * Deployable guns only
     */
    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(@NotNull Level level, Player player, @NotNull InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);

        if (configType.isDeployable() && gunItemHandler.tryPlaceDeployable(level, player, stack))
            return InteractionResultHolder.sidedSuccess(stack, false);

        if (configType.isThrowable())
        {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        if (configType.isDrawn())
        {
            if (!gunItemHandler.canDraw(player, stack))
                return InteractionResultHolder.fail(stack);
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        boolean dualWield = player.getItemInHand(InteractionHand.MAIN_HAND).getItem() instanceof GunItem && player.getItemInHand(InteractionHand.OFF_HAND).getItem() instanceof GunItem;

        if (!dualWield)
        {
            boolean canZoom = configType.getSecondaryFunction().isZoom() || configType.getPrimaryFunction().isZoom() || configType.getZoomFactor() > 1F || configType.getFovFactor() > 1F;

            // The block key of a CanBlock weapon raises a guard instead of swinging it
            if (!canZoom && !configType.isCanBlock())
                ClientHooks.PLAYER.swingIfLocalPlayer(player, hand);
        }

        return InteractionResultHolder.pass(stack);
    }

    @NotNull
    @Override
    public InteractionResult useOn(@NotNull UseOnContext context)
    {
        return configType.isPlaceable() ? PlacedFlag.place(context, configType) : super.useOn(context);
    }

    @Override
    protected void addMainHandModifiers(ItemStack stack, ItemAttributes.Modifiers modifiers)
    {
        modifiers.add(Attributes.KNOCKBACK_RESISTANCE, "knockback_resistance", () -> IFlanItem.getOrCreateStackUUID(stack, NBT_KNOCKBACK_RESISTANCE_UUID), "Knockback resistance",
            configType.getKnockbackModifier(), ItemAttributes.Operation.ADD_VALUE);
        modifiers.add(Attributes.MOVEMENT_SPEED, "movement_speed", () -> IFlanItem.getOrCreateStackUUID(stack, NBT_MOVEMENT_SPEED_UUID), "Movement speed", configType.getMovementSpeed(stack) - 1F,
            ItemAttributes.Operation.ADD_MULTIPLIED_TOTAL);
        addBaseAttack(modifiers, configType.getMeleeDamage(stack, false), configType.getMeleeSpeed() - 4D);
        if (configType.getMeleeRange() != 3F && (configType.getPrimaryFunction() == EnumFunction.MELEE || configType.getSecondaryFunction() == EnumFunction.MELEE))
            modifiers.add(ItemAttributes.meleeReachAttribute(), "melee_range", () -> IFlanItem.getOrCreateStackUUID(stack, NBT_MELEE_RANGE_UUID), "Melee range", configType.getMeleeRange() - 3D,
                ItemAttributes.Operation.ADD_VALUE);
    }

    @Override
    protected boolean onSwing(ItemStack stack, LivingEntity entity)
    {
        // The swing hook also runs on clients; only the server may broadcast its sound.
        if (!entity.level().isClientSide && StringUtils.isNotBlank(configType.getMeleeSound()) && !configType.isPoweredOff(stack))
            PacketPlaySound.sendSoundPacket(entity, configType.getMeleeSoundRange(), configType.getMeleeSound(), configType.isDistortSound());
        return false;
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player)
    {
        if (level instanceof Level lvl)
        {
            BlockState state = lvl.getBlockState(pos);
            return state.getMenuProvider(lvl, pos) != null;
        }
        return false;
    }

    /**
     * Generic update method. If we have an offhand weapon, it will also make calls for that.
     */
    @Override
    public void inventoryTick(@NotNull ItemStack stack, @NotNull Level level, @NotNull Entity entity, int slotId, boolean isSelected)
    {
        if (!(entity instanceof Player player))
            return;

        // Only tick item if in hand
        InteractionHand hand;
        if (player.getMainHandItem() == stack)
            hand = InteractionHand.MAIN_HAND;
        else if (player.getOffhandItem() == stack)
            hand = InteractionHand.OFF_HAND;
        else
            return;

        boolean dualWield = !player.getMainHandItem().isEmpty() && !player.getOffhandItem().isEmpty();
        PlayerData data = PlayerData.getInstance(player);

        if (level.isClientSide)
            ClientHooks.GUN.tickGunItem(this, level, player, data, stack, hand, dualWield);
        else
            serverTick(level, (ServerPlayer) player, data, stack, hand);

        gunItemHandler.handleMinigunEffects(level, player, data, hand);
        gunItemHandler.checkForLockOn(level, player, data, hand);
        gunItemHandler.checkForMelee(level, player, data, stack);
    }

    protected void serverTick(Level level, @NotNull ServerPlayer player, @NotNull PlayerData data, ItemStack gunStack, InteractionHand hand)
    {
        data.updateHeldGuns(player);
        ensureGunTags(gunStack);

        // CanBlock turns the secondary function key into a melee block, and blocking stops this weapon's attacks
        if (configType.isCanBlock())
            gunItemHandler.updateMeleeBlock(player, data, gunStack, hand, data.isSecondaryFunctionKeyPressed());

        if (MeleeBlocking.isBlocking(player, hand))
            stopShooting(player, data, hand);
        else if (configType.isBayonetMode(gunStack))
            handleBayonetMode(level, player, data, gunStack, hand);
        else if (configType.isShootMelee())
            handleShootMelee(level, player, data, gunStack, hand);
        else if (configType.getPrimaryFunction() == EnumFunction.SHOOT)
            handleShooting(level, player, data, gunStack, hand);
        else if (configType.getPrimaryFunction() == EnumFunction.CUSTOM_MELEE && data.isShootKeyPressed(hand))
            gunItemHandler.doCustomMelee(player, data, hand);

        if (!configType.isCanBlock() && !configType.isShootMelee() && configType.getSecondaryFunction() == EnumFunction.CUSTOM_MELEE && data.isSecondaryFunctionKeyPressed())
            gunItemHandler.doCustomMelee(player, data, hand);

        if (soundDelay > 0)
            soundDelay--;
    }

    private void handleShooting(Level level, ServerPlayer player, PlayerData data, ItemStack gunStack, InteractionHand hand)
    {
        // Asked first, as the shot or reload below changes what the answer would be. Holding the trigger is not told again,
        // and in a seat the trigger is the vehicle's.
        boolean pressed = data.hasShootPress(hand) && !configType.isDrawn() && !(player.getVehicle() instanceof Seat);
        ShotRefusal refusal = pressed ? gunItemHandler.findRefusal(player, data, gunStack, hand) : null;
        EnumFireDecision decision = gunItemHandler.computeFireDecision(data, gunStack, hand, level.registryAccess());
        if (decision == EnumFireDecision.RELOAD)
        {
            boolean reloading = gunItemHandler.doPlayerReload(level, player, data, gunStack, hand, false);
            if (!reloading)
            {
                gunItemHandler.playEmptyClick(player, data, gunStack, hand);
                if (pressed && refusal == null && configType.hasAmmoTypes())
                    refusal = ShotRefusal.NO_AMMO;
            }
        }
        else if (decision == EnumFireDecision.SHOOT)
            gunItemHandler.doPlayerShoot(level, player, data, gunStack, hand);
        if (refusal != null)
            refusal.tell(player, configType, gunStack);

        // Stop shooting
        if (data.isShooting(hand) && decision != EnumFireDecision.SHOOT)
        {
            data.setShooting(hand, false);
            PacketHandler.sendToTracking(new PacketGunShootClient(player.getUUID(), hand, false), player);
        }
    }

    private static void stopShooting(ServerPlayer player, PlayerData data, InteractionHand hand)
    {
        if (data.isShooting(hand))
        {
            data.setShooting(hand, false);
            PacketHandler.sendToTracking(new PacketGunShootClient(player.getUUID(), hand, false), player);
        }
    }

    private void handleBayonetMode(Level level, ServerPlayer player, PlayerData data, ItemStack gunStack, InteractionHand hand)
    {
        stopShooting(player, data, hand);
        if (data.isShootKeyPressed(hand) && !data.isReloading(hand) && !data.isSecondaryModeSwitching(hand))
            gunItemHandler.doBayonetAttack(level, player, data, gunStack, hand);
    }

    /** A {@code ShootMelee} gun-sword attacks with the primary key, and with the secondary key too when it cannot block */
    private void handleShootMelee(Level level, ServerPlayer player, PlayerData data, ItemStack gunStack, InteractionHand hand)
    {
        stopShooting(player, data, hand);
        if (data.isShootKeyPressed(hand) || (!configType.isCanBlock() && data.isSecondaryFunctionKeyPressed()))
            gunItemHandler.doShootMeleeAttack(level, player, data, gunStack, hand);
    }

    private void ensureGunTags(ItemStack stack)
    {
        CompoundTag tag = ItemStackData.copy(stack);
        boolean dirty = false;

        if (!tag.contains(NBT_AMMO, Tag.TAG_LIST))
        {
            ListTag ammoList = new ListTag();
            for (int j = 0; j < configType.getNumAmmoItemsInGun(stack); j++)
                ammoList.add(new CompoundTag());

            tag.put(NBT_AMMO, ammoList);
            dirty = true;
        }

        if (!tag.contains(IPaintableItem.NBT_PAINTJOB_ID, Tag.TAG_INT))
        {
            tag.putInt(NBT_PAINTJOB_ID, configType.getDefaultPaintjob().getId());
            dirty = true;
        }

        if (dirty)
            ItemStackData.set(stack, tag);

        configType.checkForTags(stack);
    }

    /**
     * Get the ammo item stack stored in the gun's NBT data (the loaded magazine / bullets).
     *
     * @param id:
     *            some guns use multiple bullet items instead of one magazine, id is here the index to identify which one.
     */
    public ItemStack getAmmoItemStack(ItemStack gun, int id, HolderLookup.Provider registries)
    {
        if (gun.isEmpty())
            return ItemStack.EMPTY;

        // Only read: the stack parsed from it carries a tag of its own.
        CompoundTag tag = ItemStackData.view(gun);

        String nbt = configType.getSecondaryFire(gun) ? NBT_SECONDARY_AMMO : NBT_AMMO;

        if (!tag.contains(nbt, Tag.TAG_LIST))
            return ItemStack.EMPTY;

        ListTag list = tag.getList(nbt, Tag.TAG_COMPOUND);
        if (id < 0 || id >= list.size())
            return ItemStack.EMPTY;

        CompoundTag slotTag = list.getCompound(id);
        return ItemStackData.parse(registries, slotTag);
    }

    /**
     * Set the bullet item stack stored in the gun's NBT data (the loaded magazine / bullets).
     *
     * @param id:
     *            some guns use multiple bullet items instead of one magazine, id is here the index to identify which one.
     */
    public void setBulletItemStack(ItemStack gun, ItemStack bullet, int id, HolderLookup.Provider registries)
    {
        if (gun.isEmpty() || id < 0)
            return;

        ListTag list;
        CompoundTag tag = ItemStackData.copy(gun);
        String nbt = configType.getSecondaryFire(gun) ? NBT_SECONDARY_AMMO : NBT_AMMO;

        if (tag.contains(nbt, Tag.TAG_LIST))
        {
            list = tag.getList(nbt, Tag.TAG_COMPOUND);
        }
        else
        {
            list = new ListTag();
            for (int i = 0; i < configType.getNumAmmoItemsInGun(gun); i++)
                list.add(new CompoundTag());
            tag.put(nbt, list);
        }

        while (id >= list.size())
            list.add(new CompoundTag());

        CompoundTag slotTag = (bullet == null || bullet.isEmpty()) ? new CompoundTag() : ItemStackData.save(bullet, registries);

        list.set(id, slotTag);
        tag.put(nbt, list);
        ItemStackData.set(gun, tag);
    }

    /** Empties the magazine slots of the gun's current mode and returns the stacks that still held rounds. */
    public List<ItemStack> unloadLiveRounds(ItemStack gun, HolderLookup.Provider registries)
    {
        List<ItemStack> unloaded = new ArrayList<>();
        for (int i = 0; i < configType.getNumAmmoItemsInGun(gun); i++)
        {
            ItemStack loaded = getAmmoItemStack(gun, i, registries);
            if (loaded.isEmpty())
                continue;
            if (ShootableItem.hasRoundsLeft(loaded))
                unloaded.add(loaded);
            setBulletItemStack(gun, ItemStack.EMPTY, i, registries);
        }
        return unloaded;
    }

    @Unmodifiable
    public List<ItemStack> getBulletItemStackList(ItemStack gun, HolderLookup.Provider registries)
    {
        return IntStream.range(0, configType.getNumAmmoItemsInGun(gun)).mapToObj(i -> getAmmoItemStack(gun, i, registries))
            .filter(s -> s != null && s.getItem() instanceof ShootableItem && ShootableItem.hasRoundsLeft(s)).toList();
    }

    public int getReloadCount(ItemStack gunStack, HolderLookup.Provider registries)
    {
        int maxAmmo = configType.getNumAmmoItemsInGun(gunStack);
        if (maxAmmo <= 1)
            return 1;
        int emptySlots = 0;
        for (int i = 0; i < maxAmmo; i++)
        {
            ItemStack bulletStack = getAmmoItemStack(gunStack, i, registries);
            if (bulletStack == null || bulletStack.isEmpty() || !ShootableItem.hasRoundsLeft(bulletStack))
                emptySlots++;
        }
        return emptySlots;
    }

    /** Whether the gun still holds live rounds, which makes its next reload a tactical one. */
    public boolean hasLiveRounds(ItemStack gunStack, HolderLookup.Provider registries)
    {
        return !getBulletItemStackList(gunStack, registries).isEmpty();
    }

    /**
     * Rounds a round-by-round reload loads (Tyrants and Plebeians {@code UseLoopReloadAnimation}): a single-magazine gun
     * that still holds rounds only tops up the missing ones. Zero when the next reload is an ordinary one.
     */
    public int getLoopReloadRounds(ItemStack gunStack, HolderLookup.Provider registries)
    {
        if (!configType.getKeyframes().isLoopReloadAnimation() || configType.getNumAmmoItemsInGun(gunStack) != 1 || configType.getSecondaryFire(gunStack))
            return 0;
        ItemStack loaded = getAmmoItemStack(gunStack, 0, registries);
        if (loaded == null || !(loaded.getItem() instanceof ShootableItem) || !ShootableItem.hasRoundsLeft(loaded))
            return 0;
        return Math.max(0, ShootableItem.getMaxRounds(loaded) - ShootableItem.getRoundsRemaining(loaded));
    }

    public float getActualReloadTime(ItemStack gunStack, HolderLookup.Provider registries, @Nullable ItemStack otherHand)
    {
        return getActualReloadTime(gunStack, registries, otherHand, null);
    }

    /** Worn pouch modifiers are applied before the single-round reload/cadence rule. */
    public float getActualReloadTime(ItemStack gunStack, HolderLookup.Provider registries, @Nullable ItemStack otherHand, @Nullable LivingEntity holder)
    {
        int maxAmmo = configType.getNumAmmoItemsInGun(gunStack);
        boolean tactical = getBulletItemStackList(gunStack, registries).stream()
            .anyMatch(ammo -> GunHandlingTiming.tacticalReload(true, maxAmmo, ShootableItem.getMaxRounds(ammo), configType.getTacticalReloadTime()));
        float baseTime = configType.getReloadTime(gunStack, tactical);
        int loopRounds = getLoopReloadRounds(gunStack, registries);
        if (loopRounds > 0)
        {
            ItemStack loaded = getAmmoItemStack(gunStack, 0, registries);
            baseTime = configType.getStagedReloadTime(gunStack) / Math.max(1, ShootableItem.getMaxRounds(loaded)) * loopRounds;
        }
        float reloadTime = (maxAmmo <= 1) ? baseTime : (baseTime / maxAmmo) * getReloadCount(gunStack, registries);
        reloadTime = EnchantmentModule.getModifiedReloadTime(reloadTime, otherHand);
        if (holder != null)
            reloadTime *= com.flansmodultimate.common.guns.ReloadPouchSupport.multiplier(holder, gunStack);
        // A gun holding a single round reloads after every shot, so the shorter of its
        // reload and its cadence sets the gap between shots (see GunHandlingTiming.reloadWait).
        if (reloadTime > 0F && maxAmmo <= 1 && !configType.getAmmoTypes(gunStack).isEmpty() && configType.getAmmoTypes(gunStack).stream().allMatch(ammo -> ammo.getRoundsPerItem() <= 1))
            return GunHandlingTiming.reloadWait(reloadTime, configType.getShootDelay(gunStack), 1);
        return reloadTime;
    }

    public void setPreferredAmmo(ItemStack gun, String ammoName)
    {
        ItemStackData.update(gun, tag -> tag.putString(NBT_PREFERRED_AMMO, ammoName));
    }

    public String getPreferredAmmo(ItemStack gun)
    {
        CompoundTag tag = ItemStackData.copy(gun);
        if (!tag.contains(NBT_PREFERRED_AMMO))
        {
            List<ShootableType> ammoTypes = configType.getAmmoTypes();
            if (!ammoTypes.isEmpty())
            {
                String preferred = ammoTypes.get(0).getOriginalShortName();
                setPreferredAmmo(gun, preferred);
                return preferred;
            }
        }

        return tag.getString(NBT_PREFERRED_AMMO);
    }

    public boolean hasVariableZoom(ItemStack gun)
    {
        return configType.getCurrentScope(gun).hasVariableZoom();
    }

    public float getCurrentVariableZoom(ItemStack gun)
    {
        IScope scope = configType.getCurrentScope(gun);
        if (!scope.hasVariableZoom())
            return scope.getZoomFactor();

        CompoundTag tag = ItemStackData.view(gun);
        float current = tag.contains(NBT_CURRENT_ZOOM, Tag.TAG_FLOAT) ? tag.getFloat(NBT_CURRENT_ZOOM) : ScopeZoom.maximum(scope);
        return ScopeZoom.clamp(current, scope);
    }

    public float changeVariableZoom(ItemStack gun, boolean increase)
    {
        IScope scope = configType.getCurrentScope(gun);
        if (!scope.hasVariableZoom())
            return scope.getZoomFactor();

        float current = getCurrentVariableZoom(gun);
        float next = ScopeZoom.next(current, scope, increase);
        CompoundTag tag = ItemStackData.copy(gun);
        tag.putFloat(NBT_CURRENT_ZOOM, next);
        ItemStackData.set(gun, tag);
        return next;
    }

    public void setCurrentVariableZoom(ItemStack gun, float zoom)
    {
        IScope scope = configType.getCurrentScope(gun);
        if (!scope.hasVariableZoom() || !Float.isFinite(zoom))
            return;
        CompoundTag tag = ItemStackData.copy(gun);
        tag.putFloat(NBT_CURRENT_ZOOM, ScopeZoom.clamp(zoom, scope));
        ItemStackData.set(gun, tag);
    }
}
