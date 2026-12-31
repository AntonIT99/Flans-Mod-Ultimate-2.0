package com.flansmodultimate.common.item;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.AbilityVictims;
import com.flansmodultimate.common.entity.Grenade;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.teams.TeamsSpawnProtection;
import com.flansmodultimate.common.types.GrenadeType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintableType;
import com.flansmodultimate.config.ModClientConfig;
import com.flansmodultimate.hooks.ClientHooks;
import com.flansmodultimate.platform.item.ItemAttributes;
import com.flansmodultimate.common.eras.EraEnforcement;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

public class GrenadeItem extends ShootableItem implements IPaintableItem<GrenadeType>, ICustomRendereredItem<GrenadeType>
{
    /** The same for every grenade: an id of its own, kept in the stack, would stop held grenades from stacking with others. */
    private static final UUID ATTACK_DAMAGE_UUID = UUID.fromString("6f0c1d52-3b7e-4c1f-9a55-2d8e4b7a9c31");

    @Getter
    protected final GrenadeType configType;

    public GrenadeItem(GrenadeType configType)
    {
        super(configType);
        this.configType = configType;
    }

    @Override
    public PaintableType getPaintableType()
    {
        return configType;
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
    protected void appendTooltip(@NotNull ItemStack stack, @NotNull HolderLookup.Provider registries, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);
        if (!IFlanItem.showDetailedDescriptions())
            return;
        tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.THROW_SPEED), IFlanItem.formatFloat(configType.getThrowSpeed() * 10F) + " m/s"));
        if (configType.isHoldToThrow())
        {
            ModClientConfig clientConfig = ModClientConfig.get();
            boolean inverted = clientConfig != null && clientConfig.invertGrenadeThrowButtons;
            tooltipComponents.add(Component.translatable(inverted ? TooltipKeys.HOLD_TO_THROW_INVERTED : TooltipKeys.HOLD_TO_THROW).withStyle(ChatFormatting.YELLOW));
        }
        tooltipComponents.add(Component.empty());

        if (!ClientHooks.TOOLTIPS.isShiftDown())
        {
            Component keyName = ClientHooks.TOOLTIPS.getShiftKeyName().copy().copy().withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC);
            tooltipComponents.add(Component.translatable(TooltipKeys.HOLD_FOR_DETAILS, keyName).withStyle(ChatFormatting.GRAY));
        }
        else
        {
            super.appendTooltip(stack, registries, tooltipComponents, isAdvanced);
        }
    }

    @Override
    protected void addMainHandModifiers(ItemStack stack, ItemAttributes.Modifiers modifiers)
    {
        modifiers.add(Attributes.ATTACK_DAMAGE, "grenade_attack_damage", () -> ATTACK_DAMAGE_UUID, "Weapon modifier", configType.getMeleeDamage(),
            ItemAttributes.Operation.ADD_VALUE);
    }

    @Override
    protected boolean onSwing(ItemStack stack, LivingEntity entity)
    {
        return configType.isHoldToThrow() || configType.getMeleeDamage() == 0;
    }

    @Override
    @NotNull
    public InteractionResultHolder<ItemStack> use(Level level, Player player, @NotNull InteractionHand hand)
    {
        ItemStack stack = player.getItemInHand(hand);

        // A hold-to-throw grenade leaves the hand only when its button is released (see PacketGrenadeThrow)
        if (!configType.isHoldToThrow() && throwGrenade(level, player, stack, false, false, 1F))
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);

        // Nothing special happened, fall back
        return InteractionResultHolder.pass(stack);
    }

    /**
     * Throws a hold-to-throw grenade whose button the player has just released.
     *
     * @param underhand
     *            true for an underhand toss (use button), false for an overhand throw (attack button)
     * @param charge
     *            how much of its full speed the grenade is thrown with, from 0 to 1
     * @return whether a grenade was thrown
     */
    public boolean throwByHand(Player player, ItemStack stack, boolean underhand, float charge)
    {
        return configType.isHoldToThrow() && throwGrenade(player.level(), player, stack, true, underhand, charge);
    }

    private static boolean roundAllowsThrow(Level level, Player player, ItemStack stack)
    {
        if (AbilityVictims.isHeld(player))
            return false;
        if (level.isClientSide)
            return true;
        var rules = FlansMod.teamsManager.getRoundRuleRuntime();
        return !rules.blocksCombat(player) && !rules.blocksItemUse(player, stack);
    }

    private boolean throwGrenade(Level level, Player player, ItemStack stack, boolean byHand, boolean underhand, float charge)
    {
        if (EraEnforcement.refuses(player, configType))
            return false;
        PlayerData data = PlayerData.getInstance(player);

        // If can throw grenade
        if (configType.isCanThrow() && !FlansMod.teamsManager.isPacifism() && roundAllowsThrow(level, player, stack) && data.getShootTimeRight() <= 0F && data.getShootTimeLeft() <= 0F)
        {
            // Delay the next throw / weapon fire / whatnot
            data.setShootTimeRight(configType.getThrowDelay());

            // Spawn the entity server side
            if (!level.isClientSide)
            {
                Grenade grenade = byHand ? Grenade.thrownByHand(level, configType, player, underhand, charge) : new Grenade(level, configType, player);
                grenade.setPaintjobId(configType.getPaintjobId(stack));
                level.addFreshEntity(grenade);
                TeamsSpawnProtection.end(player);
            }

            // Consume an item (non-creative)
            if (!player.getAbilities().instabuild)
                stack.shrink(1);

            // Drop an item upon throwing if necessary
            if (StringUtils.isNotBlank(configType.getDropItemOnThrow()))
            {
                String itemName = configType.getDropItemOnDetonate();
                ItemStack dropStack = InfoType.getRecipeElement(itemName, configType.getContentPack());

                if (!level.isClientSide && dropStack != null && !dropStack.isEmpty())
                {
                    ItemEntity itemEntity = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), dropStack);
                    level.addFreshEntity(itemEntity);
                }
            }

            // We successfully used the item (threw a grenade)
            return true;
        }
        return false;
    }
}
