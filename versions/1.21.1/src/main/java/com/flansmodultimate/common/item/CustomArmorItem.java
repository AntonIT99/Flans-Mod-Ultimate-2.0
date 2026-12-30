package com.flansmodultimate.common.item;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.common.FlanDamageSources;
import com.flansmodultimate.common.ForeignWeapons;
import com.flansmodultimate.common.guns.DeflectorShields;
import com.flansmodultimate.common.item.tooltip.TooltipKeys;
import com.flansmodultimate.common.species.Species;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.DeflectorType;
import com.flansmodultimate.common.types.JetpackType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.PaintableType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.config.EnumBreakableArmor;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.platform.damage.MutableDamageContext;
import com.flansmodultimate.platform.item.ItemAttributes;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.common.eras.EraEnforcement;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Consumer;

public class CustomArmorItem extends ArmorItem implements IPaintableItem<ArmorType>
{
    /** Modifier that takes back what switched-off pieces give, see {@link #handleSwitchedOffArmor} */
    private static final ResourceLocation SWITCHED_OFF = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "armor_switched_off");
    private static final int EFFECT_CHECK_PERIOD = 40; // every 2 seconds
    /** Deepest water an OnWaterWalking wearer may stand in; standing on a still surface is about 0.39 blocks. */
    private static final double WATER_WALKING_MAX_DEPTH = 0.5;
    private static final float VANILLA_AIR_SECONDS = 15F;
    private static final int AIR_REFILL_PER_TICK = 4; // as LivingEntity.increaseAirSupply
    protected static final int EFFECT_DURATION = 600; // 30 seconds
    protected static final int EFFECT_REFRESH_THRESHOLD = 60; // refresh when < 3 seconds remaining
    protected static final Map<UUID, Set<Holder<MobEffect>>> LAST_ARMOR_EFFECTS = new HashMap<>();
    private static final String DEPLETED_TAG = "FlansDepleted";
    /** The pieces {@link #wearArmor} wore for the hit being resolved on this thread. */
    private static final ThreadLocal<LegacyWear> LEGACY_WEAR = new ThreadLocal<>();

    private record LegacyWear(LivingEntity entity, long tick, Set<ItemStack> stacks)
    {}

    protected static final UUID[] armor_uuid = new UUID[]{UUID.fromString("845DB27C-C624-495F-8C9F-6020A9A58B6B"), UUID.fromString("D8499B04-0E66-4726-AB29-64469D734E0D"),
        UUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"), UUID.fromString("2AD3F246-FEE1-4E67-B886-69FD380BB150")};
    protected static final UUID[] speed_uuid = new UUID[]{UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()};
    protected static final UUID[] kb_uuid = new UUID[]{UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()};

    @Getter
    protected final ArmorType configType;
    protected final String shortname;

    public CustomArmorItem(ArmorType configType)
    {
        // Minecraft 1.21 only wears a stack whose item declares a maximum damage, and breaks it once its damage reaches that
        // maximum, so armor without durability would break on its first hit. Every piece declares one; whether it wears, and
        // how far, is decided by isDamageable and getMaxDamage under the server's armor breaking rule.
        super(CustomArmorMaterial.create(configType), configType.getArmorItemType(), new Properties().durability(Math.max(1, configType.getDurability())));
        this.configType = configType;
        shortname = configType.getShortName();
    }

    @Override
    public PaintableType getPaintableType()
    {
        return configType;
    }

    @Override
    public int getEnchantmentValue(ItemStack stack)
    {
        if (!configType.isReadEnchantability())
            return ModCommonConfig.get().defaultArmorEnchantability();
        return configType.getEnchantability();
    }

    /** @return whether an anvil turns away this input: armor that takes no enchantments can only be repaired, with its material or another of the same piece */
    public boolean refusesAnvilInput(ItemStack stack, ItemStack input)
    {
        return getEnchantmentValue() == 0 && !input.isEmpty() && !isValidRepairItem(stack, input) && !input.is(this);
    }

    @Override
    public @NotNull Component getName(@NotNull ItemStack stack)
    {
        return ArmorAttachments.getName(Component.translatableWithFallback(getDescriptionId(stack), configType.getName()), ArmorAttachments.getAttached(stack));
    }

    @Override
    public boolean isDamageable(ItemStack stack)
    {
        return switch (ModCommonConfig.breakableArmor())
        {
            case UNBREAKABLE -> false;
            case ALL_BREAKABLE -> true;
            case CONTENT_PACK -> configType.hasDurability();
        };
    }

    /** Armor that does not wear never reaches its maximum damage, which is what breaks a stack in Minecraft 1.21. */
    @Override
    public int getMaxDamage(ItemStack stack)
    {
        if (!isDamageable(stack))
            return Integer.MAX_VALUE;
        if (ModCommonConfig.breakableArmor() == EnumBreakableArmor.ALL_BREAKABLE)
        {
            return ModCommonConfig.get().defaultArmorDurability();
        }
        return super.getMaxDamage(stack);
    }

    /** Hides the durability bar and tooltip of armor that does not wear, which may still carry damage from before. */
    @Override
    public boolean isDamaged(ItemStack stack)
    {
        return isDamageable(stack) && super.isDamaged(stack);
    }

    /**
     * @return whether this piece ran out of durability under the Teams {@code keepBrokenArmor} rule: it stays worn for its look but
     *         gives no protection or bonuses, and keeps only its weight penalties, until it is repaired
     */
    public boolean isDepleted(ItemStack stack)
    {
        return ItemStackData.view(stack).getBoolean(DEPLETED_TAG) && isDamageable(stack) && stack.getDamageValue() >= getMaxDamage(stack) - 1;
    }

    /** @return whether the worn piece currently gives no protection or bonuses: it is depleted, or switched off by what its wearer does */
    public boolean isInactive(ItemStack stack, LivingEntity wearer)
    {
        return isDepleted(stack) || isSwitchedOff(stack, wearer);
    }

    /**
     * @return whether the worn piece is off for now and is not drawn either: {@code DisabledWhileSprinting} armor of a sprinting
     *         wearer, or a deflector shield that broke down
     */
    public static boolean isSwitchedOff(ItemStack stack, LivingEntity wearer)
    {
        return stack.getItem() instanceof CustomArmorItem armorItem && (armorItem.getConfigType().isDisabledWhileSprinting() && wearer.isSprinting()
            || armorItem.getConfigType().getDeflector() != null && DeflectorShields.isDown(wearer));
    }

    @Override
    public <T extends LivingEntity> int damageItem(@NotNull ItemStack stack, int amount, @Nullable T entity, @NotNull Consumer<Item> onBroken)
    {
        // Minecraft 1.21 wears a stack by its components alone, without asking isDamageable.
        if (!isDamageable(stack) || entity != null && wornThisHit(stack, entity))
            return 0;
        return wear(stack, amount, FlansMod.teamsManager.keepsBrokenArmor());
    }

    /** @return the wear to apply, which stops at the last point of durability and marks the piece depleted when {@code keep} spares it from breaking */
    int wear(ItemStack stack, int amount, boolean keep)
    {
        int remaining = getMaxDamage(stack) - 1 - stack.getDamageValue();
        if (!keep || amount <= remaining)
            return amount;
        ItemStackData.update(stack, tag -> tag.putBoolean(DEPLETED_TAG, true));
        return Math.max(0, remaining);
    }

    @Override
    public void setDamage(ItemStack stack, int damage)
    {
        super.setDamage(stack, damage);
        if (damage < getMaxDamage(stack) - 1 && ItemStackData.view(stack).contains(DEPLETED_TAG))
            ItemStackData.update(stack, tag -> tag.remove(DEPLETED_TAG));
    }

    @Override
    public int getEnchantmentLevel(@NotNull ItemStack stack, @NotNull Holder<Enchantment> enchantment)
    {
        return isDepleted(stack) ? 0 : super.getEnchantmentLevel(stack, enchantment);
    }

    @Override
    public @NotNull ItemEnchantments getAllEnchantments(@NotNull ItemStack stack, @NotNull HolderLookup.RegistryLookup<Enchantment> lookup)
    {
        return isDepleted(stack) ? ItemEnchantments.EMPTY : super.getAllEnchantments(stack, lookup);
    }

    /** Puts a carried attachment or jetpack onto the piece, or takes the last one off again. */
    @Override
    public boolean overrideOtherStackedOnMe(@NotNull ItemStack stack, @NotNull ItemStack other, @NotNull Slot slot, @NotNull ClickAction action, @NotNull Player player, @NotNull SlotAccess access)
    {
        return ArmorAttachments.click(stack, other, slot, action, player, access) || JetpackAttachment.click(stack, other, slot, action, player, access);
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, net.minecraft.world.item.Item.TooltipContext context, @NotNull List<Component> tooltipComponents, @NotNull TooltipFlag isAdvanced)
    {
        appendContentPackNameAndItemDescription(stack, tooltipComponents);
        if (isDepleted(stack))
            tooltipComponents.add(Component.translatable(TooltipKeys.DEPLETED).withStyle(ChatFormatting.RED));
        JetpackAttachment.appendHoverText(stack, tooltipComponents);
        ArmorAttachments.appendHoverText(stack, tooltipComponents);
        if (!IFlanItem.showDetailedDescriptions())
            return;
        tooltipComponents.add(Component.empty());

        int armorPoints = configType.getMinecraftArmorPoints();
        double damageAbsorption = configType.getDefence();
        double bulletAbsorption = configType.getBulletDefence();

        if (armorPoints > 0 || damageAbsorption <= 0.0)
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.ARMOR_POINTS), String.valueOf(armorPoints)));
        if (damageAbsorption > 0.0)
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.DAMAGE_ABSORPTION), formatAbsorption(damageAbsorption)));
        if (Math.abs(bulletAbsorption - damageAbsorption) > 0.0001)
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.BULLET_ABSORPTION), formatAbsorption(bulletAbsorption)));

        if (isDamageable(stack))
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.DURABILITY), IFlanItem.formatDouble(getMaxDamage(stack))));
        if (configType.getEnchantability() > 0F)
            tooltipComponents.add(IFlanItem.statLine(Component.translatable(TooltipKeys.ENCHANTABILITY), IFlanItem.formatDouble(getEnchantmentValue(stack))));

        if (Math.abs(configType.getJumpModifier() - 1F) > 0F)
            tooltipComponents.add(IFlanItem.modifierLine(Component.translatable(TooltipKeys.JUMP_HEIGHT), configType.getJumpModifier(), false));

        DeflectorType deflector = configType.getDeflector();
        if (deflector != null)
        {
            tooltipComponents.add(Component.translatable(TooltipKeys.DEFLECTS_SHOTS, IFlanItem.formatDouble(deflector.getDamage())).withStyle(ChatFormatting.DARK_GREEN));
            if (deflector.getStrength() > 0F)
                tooltipComponents.add(Component.translatable(TooltipKeys.DEFLECTOR_STRENGTH, IFlanItem.formatDouble(deflector.getStrength())).withStyle(ChatFormatting.GRAY));
        }
        if (configType.isDisabledWhileSprinting())
            tooltipComponents.add(Component.translatable(TooltipKeys.DISABLED_WHILE_SPRINTING).withStyle(ChatFormatting.GRAY));
        if (configType.isProtectsAlone())
            tooltipComponents.add(Component.translatable(TooltipKeys.PROTECTS_ALONE).withStyle(ChatFormatting.GRAY));
        if (configType.isHeadHitsAsBody())
            tooltipComponents.add(Component.translatable(TooltipKeys.HEAD_HITS_AS_BODY).withStyle(ChatFormatting.GRAY));
        if (configType.isBloodless())
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_NO_BLEEDING).withStyle(ChatFormatting.DARK_GREEN));
        if (configType.isSmokeProtection())
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_SMOKE_PROTECTION).withStyle(ChatFormatting.DARK_GREEN));
        if (configType.isNightVision())
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_NIGHT_VISION).withStyle(ChatFormatting.DARK_GREEN));
        if (configType.isInvisible())
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_INVISIBILITY).withStyle(ChatFormatting.DARK_GREEN));
        if (JetpackAttachment.negatesFallDamage(stack))
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_NEGATES_FALL_DAMAGE).withStyle(ChatFormatting.DARK_GREEN));
        JetpackType jetpack = JetpackAttachment.getJetpack(stack);
        if (jetpack != null)
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_JETPACK, IFlanItem.formatDouble(jetpack.getFuelSeconds())).withStyle(ChatFormatting.DARK_GREEN));
        if (configType.isFireResistance())
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_FIRE_RESISTANCE).withStyle(ChatFormatting.DARK_GREEN));
        if (configType.isWaterBreathing())
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_WATER_BREATHING).withStyle(ChatFormatting.DARK_GREEN));
        if (configType.getAirSupply() > 0F)
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_AIR_SUPPLY, IFlanItem.formatDouble(configType.getAirSupply())).withStyle(ChatFormatting.DARK_GREEN));
        if (configType.getSnorkelDepth() > 0F)
            tooltipComponents.add(Component.translatable(TooltipKeys.BONUS_SNORKEL, IFlanItem.formatDouble(configType.getSnorkelDepth())).withStyle(ChatFormatting.DARK_GREEN));
    }

    private static String formatAbsorption(double absorption)
    {
        return IFlanItem.formatDouble(Mth.clamp(absorption, 0.0, 1.0) * 100.0) + "%";
    }

    @Override
    @NotNull
    public ItemAttributeModifiers getDefaultAttributeModifiers(@NotNull ItemStack stack)
    {
        return ItemAttributes.armor(configType.getArmorItemType().getSlot(), super.getDefaultAttributeModifiers(stack), modifiers -> addAttributeModifiers(modifiers, isDepleted(stack)));
    }


    private void addAttributeModifiers(ItemAttributes.Modifiers modifiers, boolean depleted)
    {
        EquipmentSlot slot = configType.getArmorItemType().getSlot();
        String slotName = slot.getName();
        int index = slot.getIndex();
        float speed = configType.getMoveSpeedModifier() - 1F;
        modifiers.add(Attributes.ARMOR, "armor/" + slotName, () -> armor_uuid[index], "Armor modifier", depleted ? 0 : getDefense(), ItemAttributes.Operation.ADD_VALUE);
        modifiers.add(Attributes.ARMOR_TOUGHNESS, "armor_toughness/" + slotName, () -> armor_uuid[index], "Armor toughness", depleted ? 0F : getToughness(), ItemAttributes.Operation.ADD_VALUE);
        modifiers.add(Attributes.MOVEMENT_SPEED, "movement_speed/" + slotName, () -> speed_uuid[index], "Movement Speed", depleted ? Math.min(0F, speed) : speed,
            ItemAttributes.Operation.ADD_MULTIPLIED_TOTAL);
        modifiers.add(Attributes.KNOCKBACK_RESISTANCE, "knockback_resistance/" + slotName, () -> kb_uuid[index], "Knockback Resistance", depleted ? 0F : configType.getKnockbackModifier(),
            ItemAttributes.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public int getDefense()
    {
        return configType.getMinecraftArmorPoints();
    }

    @Override
    public float getToughness()
    {
        return configType.getToughness();
    }

    /**
     * Takes off worn pieces an era restriction blocks, about once a second, so they give no protection or effects. A
     * player gets them back in the inventory, or dropped at their feet when it is full; nothing is deleted.
     */
    public static void removeEraBlockedArmor(LivingEntity entity)
    {
        if (!(entity instanceof ServerPlayer player) || (player.tickCount + (player.getUUID().hashCode() & 0x7fffffff)) % 20 != 0)
            return;
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR)
                continue;
            ItemStack worn = player.getItemBySlot(slot);
            if (!(worn.getItem() instanceof CustomArmorItem armor))
                continue;
            // Whoever may be a droid of any era keeps the one they are.
            if (armor.getConfigType().getBodyState() != null && Species.ignoresEras(player) || !EraEnforcement.refuses(player, armor.getConfigType()))
            {
                JetpackAttachment.removeEraBlocked(player, worn);
                ArmorAttachments.removeEraBlocked(player, worn);
                continue;
            }
            player.setItemSlot(slot, ItemStack.EMPTY);
            if (!player.getInventory().add(worn))
                player.drop(worn, false);
        }
    }

    /** Takes the armor points and toughness of worn pieces that are switched off or overridden back from their wearer, and returns them afterwards. */
    public static void handleSwitchedOffArmor(LivingEntity entity)
    {
        withholdSwitchedOff(entity, Attributes.ARMOR, "armor/");
        withholdSwitchedOff(entity, Attributes.ARMOR_TOUGHNESS, "armor_toughness/");
    }

    private static void withholdSwitchedOff(LivingEntity entity, Holder<Attribute> attribute, String idPath)
    {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null)
            return;
        double granted = 0D;
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR)
                continue;
            ItemStack stack = entity.getItemBySlot(slot);
            if (isSwitchedOff(stack, entity) || SoleProtection.isOverridden(stack, entity))
                granted += grantedBy(stack, slot, instance, attribute, idPath);
        }
        AttributeModifier withheld = instance.getModifier(SWITCHED_OFF);
        if ((withheld == null ? 0D : -withheld.amount()) == granted)
            return;
        instance.removeModifier(SWITCHED_OFF);
        if (granted != 0D)
            instance.addTransientModifier(new AttributeModifier(SWITCHED_OFF, -granted, AttributeModifier.Operation.ADD_VALUE));
    }

    /** @return what the worn piece really gave: an NPC may keep its own armor values instead */
    private static double grantedBy(ItemStack stack, EquipmentSlot slot, AttributeInstance instance, Holder<Attribute> attribute, String idPath)
    {
        if (stack.getItem() instanceof CustomArmorItem)
        {
            AttributeModifier modifier = instance.getModifier(ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, idPath + slot.getName()));
            return modifier == null ? 0D : modifier.amount();
        }
        double[] granted = {0D};
        stack.forEachModifier(slot, (changed, modifier) ->
        {
            if (changed.equals(attribute) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE && instance.hasModifier(modifier.id()))
                granted[0] += modifier.amount();
        });
        return granted[0];
    }

    /**
     * Whether nothing of the wearer's own body is drawn, even for viewers who see invisible entities: a worn piece makes it
     * disappear, or is itself the body of the wearer's species.
     */
    public static boolean hidesBody(LivingEntity entity)
    {
        if (Species.hidesBody(entity))
            return true;
        for (ItemStack armor : entity.getArmorSlots())
        {
            if (armor.getItem() instanceof CustomArmorItem armorItem && armorItem.getConfigType().isInvisible() && !armorItem.isInactive(armor, entity))
                return true;
        }
        return false;
    }

    public static void handleMobEffects(LivingEntity entity)
    {
        boolean armorCounts = effectsEnabled(entity) && !(entity instanceof IEquipmentPolicy policy && !policy.flansmodultimateArmorPotionEffects());
        // What the body itself gives does not depend on whether armor may give anything.
        SpeciesType species = Species.of(entity).species();
        if (!armorCounts && species == null)
        {
            removeNoLongerDesiredArmorEffects(entity, Collections.emptySet());
            return;
        }
        int offset = (entity.getUUID().hashCode() & 0x7fffffff) % EFFECT_CHECK_PERIOD;
        if (((entity.tickCount + offset) % EFFECT_CHECK_PERIOD) != 0)
            return;

        // If nothing gives effects now, remove only those effects we previously applied.
        if (species == null && !hasCustomArmor(entity))
        {
            removeNoLongerDesiredArmorEffects(entity, Collections.emptySet());
            return;
        }

        Map<Holder<MobEffect>, Integer> counts = new HashMap<>();
        Map<Holder<MobEffect>, MobEffectInstance> desiredExtra = new HashMap<>();

        for (ItemStack armor : entity.getArmorSlots())
        {
            if (!armorCounts || !(armor.getItem() instanceof CustomArmorItem armorItem) || armorItem.isInactive(armor, entity))
                continue;

            collectArmorEffects(armorItem.configType, counts, desiredExtra);
        }
        if (species != null)
            collectSpeciesEffects(species, counts);

        Set<Holder<MobEffect>> desiredNow = new HashSet<>(desiredExtra.keySet());
        desiredNow.addAll(counts.keySet());
        for (Holder<MobEffect> effect : List.of(MobEffects.NIGHT_VISION, MobEffects.INVISIBILITY, MobEffects.FIRE_RESISTANCE, MobEffects.WATER_BREATHING, MobEffects.HUNGER, MobEffects.REGENERATION))
            ensureEffectLevel(entity, effect, counts.getOrDefault(effect, 0));
        applyDesiredExtraEffects(entity, desiredExtra, desiredNow);
    }

    private static boolean hasCustomArmor(LivingEntity entity)
    {
        for (ItemStack armor : entity.getArmorSlots())
        {
            if (armor.getItem() instanceof CustomArmorItem)
                return true;
        }
        return false;
    }

    private static void collectArmorEffects(ArmorType type, Map<Holder<MobEffect>, Integer> counts, Map<Holder<MobEffect>, MobEffectInstance> extra)
    {
        countArmorEffect(counts, MobEffects.NIGHT_VISION, type.isNightVision());
        countArmorEffect(counts, MobEffects.INVISIBILITY, type.isInvisible());
        countArmorEffect(counts, MobEffects.FIRE_RESISTANCE, type.isFireResistance());
        countArmorEffect(counts, MobEffects.WATER_BREATHING, type.isWaterBreathing());
        countArmorEffect(counts, MobEffects.HUNGER, type.isHunger());
        countArmorEffect(counts, MobEffects.REGENERATION, type.isRegeneration());
        Collection<MobEffectInstance> effects = type.getEffects();
        if (effects == null)
            return;
        for (MobEffectInstance effect : effects)
        {
            if (effect != null)
                mergeBestOf(extra, new MobEffectInstance(effect.getEffect(), EFFECT_DURATION, effect.getAmplifier(), true, effect.isVisible(), effect.showIcon()));
        }
    }

    /** What the species can do by itself. Armor that gives the same makes it no stronger. */
    private static void collectSpeciesEffects(SpeciesType species, Map<Holder<MobEffect>, Integer> counts)
    {
        if (species.isNightVision())
            counts.putIfAbsent(MobEffects.NIGHT_VISION, 1);
        if (species.isFireResistance())
            counts.putIfAbsent(MobEffects.FIRE_RESISTANCE, 1);
        if (species.isWaterBreathing())
            counts.putIfAbsent(MobEffects.WATER_BREATHING, 1);
    }

    private static void countArmorEffect(Map<Holder<MobEffect>, Integer> counts, Holder<MobEffect> effect, boolean enabled)
    {
        if (enabled)
            counts.merge(effect, 1, Integer::sum);
    }

    /**
     * Best-of merge: choose higher amplifier; if tie, prefer longer duration (mostly irrelevant since we normalize).
     */
    private static void mergeBestOf(Map<Holder<MobEffect>, MobEffectInstance> out, MobEffectInstance incoming)
    {
        out.merge(incoming.getEffect(), incoming, (cur, inc) ->
        {
            if (inc.getAmplifier() > cur.getAmplifier())
                return inc;
            if (inc.getAmplifier() < cur.getAmplifier())
                return cur;
            return (inc.getDuration() > cur.getDuration()) ? inc : cur;
        });
    }

    private static void ensureEffectLevel(LivingEntity entity, Holder<MobEffect> effect, int piecesGivingIt)
    {
        if (piecesGivingIt <= 0)
        {
            MobEffectInstance cur = entity.getEffect(effect);
            if (cur != null && cur.isAmbient())
                entity.removeEffect(effect);
            // Track that we are not applying this built-in effect anymore
            rememberAppliedEffect(entity, effect, false);
            return;
        }

        int amp = piecesGivingIt - 1;

        MobEffectInstance currentEffect = entity.getEffect(effect);
        if (currentEffect == null || currentEffect.getAmplifier() != amp || currentEffect.getDuration() < EFFECT_REFRESH_THRESHOLD)
            entity.addEffect(new MobEffectInstance(effect, EFFECT_DURATION, amp, true, false, false));

        rememberAppliedEffect(entity, effect, true);
    }

    /**
     * Applies desired extra effects and removes extra effects we previously applied but are no longer desired.
     */
    private static void applyDesiredExtraEffects(LivingEntity entity, Map<Holder<MobEffect>, MobEffectInstance> desiredExtra, Set<Holder<MobEffect>> desiredNow)
    {
        for (MobEffectInstance desiredInst : desiredExtra.values())
        {
            Holder<MobEffect> eff = desiredInst.getEffect();
            MobEffectInstance cur = entity.getEffect(eff);

            if (cur == null || cur.getAmplifier() != desiredInst.getAmplifier() || cur.getDuration() < EFFECT_REFRESH_THRESHOLD || !cur.isAmbient())
                entity.addEffect(desiredInst);

            rememberAppliedEffect(entity, eff, true);
        }

        // Remove previously applied armor effects that are no longer desired
        removeNoLongerDesiredArmorEffects(entity, desiredNow);
    }

    /**
     * Removes effects that our armor system applied previously but are not desired anymore.
     * Uses "ambient" as a heuristic marker to avoid removing potion/beacon effects.
     */
    private static void removeNoLongerDesiredArmorEffects(LivingEntity entity, Set<Holder<MobEffect>> desiredNow)
    {
        UUID uuid = entity.getUUID();
        Set<Holder<MobEffect>> last = LAST_ARMOR_EFFECTS.get(uuid);
        if (last == null || last.isEmpty())
            return;

        // Copy to avoid concurrent modification
        Set<Holder<MobEffect>> toRemove = new HashSet<>(last);
        toRemove.removeAll(desiredNow);

        for (Holder<MobEffect> eff : toRemove)
        {
            MobEffectInstance cur = entity.getEffect(eff);
            if (cur != null && cur.isAmbient())
                entity.removeEffect(eff);

            last.remove(eff);
        }

        if (last.isEmpty())
            LAST_ARMOR_EFFECTS.remove(uuid);
    }

    /**
     * Tracks which effects were applied by armor system.
     * We add/remove from LAST_ARMOR_EFFECTS based on whether we're actively applying it.
     */
    private static void rememberAppliedEffect(LivingEntity entity, Holder<MobEffect> effect, boolean applied)
    {
        UUID uuid = entity.getUUID();
        if (applied)
        {
            LAST_ARMOR_EFFECTS.computeIfAbsent(uuid, k -> new HashSet<>()).add(effect);
        }
        else
        {
            Set<Holder<MobEffect>> set = LAST_ARMOR_EFFECTS.get(uuid);
            if (set != null)
            {
                set.remove(effect);
                if (set.isEmpty())
                    LAST_ARMOR_EFFECTS.remove(uuid);
            }
        }
    }

    public static void handleSpecialEffects(LivingEntity entity)
    {
        if (Species.has(entity, SpeciesType::isNegateFallDamage))
            entity.fallDistance = 0F;
        if (!effectsEnabled(entity))
            return;
        for (ItemStack armor : entity.getArmorSlots())
        {
            if (armor.getItem() instanceof CustomArmorItem armorItem && !armorItem.isInactive(armor, entity) && JetpackAttachment.negatesFallDamage(armor))
            {
                entity.fallDistance = 0F;
                return;
            }
        }
    }

    /**
     * Whether {@code entity} can stand on the surface of {@code fluid} because it wears
     * {@code OnWaterWalking} armor. Runs on both sides from collision and travel code.
     *
     * <p>
     * Only an entity that is at most ankle-deep qualifies, so a wearer who is already
     * submerged keeps normal swimming physics and can still reach the surface.
     * </p>
     */
    @SuppressWarnings("deprecation") // Preserve legacy water-tag depth, including water-tagged mod fluids.
    public static boolean canWalkOnFluid(LivingEntity entity, FluidState fluid)
    {
        if (!effectsEnabled(entity) || !fluid.is(FluidTags.WATER) || entity.getFluidHeight(FluidTags.WATER) > WATER_WALKING_MAX_DEPTH)
            return false;

        for (ItemStack armor : entity.getArmorSlots())
        {
            if (armor.getItem() instanceof CustomArmorItem armorItem && !armorItem.isInactive(armor, entity) && armorItem.configType.isOnWaterWalking())
                return true;
        }
        return false;
    }

    /**
     * Air left after one tick underwater, or {@code -1} when worn armour does not change vanilla's air loss. A snorkel whose tip reaches open air refills air as on land; otherwise
     * {@code AirSupply} seconds, summed over worn pieces, skip air loss with the chance {@code bonus / (15 s + bonus)}, which stretches vanilla's 15 seconds like Respiration does.
     */
    public static int adjustUnderwaterAir(LivingEntity entity, int air)
    {
        if (!effectsEnabled(entity))
            return -1;
        float airSupply = 0F;
        float snorkelDepth = 0F;
        for (ItemStack armor : entity.getArmorSlots())
        {
            if (armor.getItem() instanceof CustomArmorItem armorItem && !armorItem.isInactive(armor, entity))
            {
                airSupply += armorItem.configType.getAirSupply();
                snorkelDepth = Math.max(snorkelDepth, armorItem.configType.getSnorkelDepth());
            }
        }
        if (snorkelDepth > 0F && snorkelReachesAir(entity, snorkelDepth))
            return Math.min(air + AIR_REFILL_PER_TICK, entity.getMaxAirSupply());
        if (airSupply > 0F && entity.getRandom().nextFloat() * (VANILLA_AIR_SECONDS + airSupply) < airSupply)
            return air;
        return -1;
    }

    private static boolean snorkelReachesAir(LivingEntity entity, float depth)
    {
        Level level = entity.level();
        double eyeY = entity.getEyeY();
        for (double offset = 0.5; offset < depth + 0.5; offset += 0.5)
        {
            BlockPos pos = BlockPos.containing(entity.getX(), eyeY + Math.min(offset, depth), entity.getZ());
            if (level.getBlockState(pos).isAir())
                return true;
            if (!level.getFluidState(pos).is(FluidTags.WATER))
                return false;
        }
        return false;
    }

    public static void handleJumpModifier(LivingEntity entity)
    {
        boolean armorCounts = effectsEnabled(entity);
        float mul = 1F;
        for (ItemStack armor : entity.getArmorSlots())
        {
            if (armorCounts && armor.getItem() instanceof CustomArmorItem armorItem)
                mul *= armorItem.isInactive(armor, entity) ? Math.min(1F, armorItem.configType.getJumpModifier()) : armorItem.configType.getJumpModifier();
        }
        SpeciesType species = Species.of(entity).species();
        if (species != null)
            mul *= species.getJumpModifier();

        if (Math.abs(mul - 1F) < 1e-6f)
            return;

        Vec3 v = entity.getDeltaMovement();
        double newY = v.y * mul;
        entity.setDeltaMovement(v.x, newY, v.z);
        entity.hurtMarked = true;
    }

    public static void applyOldArmorRatioSystem(MutableDamageContext event, LivingEntity entity)
    {
        if (ignoresArmor(entity, event.source()))
            return;
        float incoming = event.amount();
        if (incoming <= 0F)
            return;

        double rSum = 0.0;

        for (ItemStack stack : entity.getArmorSlots())
        {
            if (stack.getItem() instanceof CustomArmorItem armorItem && SoleProtection.protects(stack, entity))
            {
                double r = armorItem.getConfigType().getDefence();
                if (r > 0.0)
                    rSum += r;
            }
        }

        if (rSum <= 0.0)
            return;

        // Clamp so you never “heal” damage by accident
        rSum = Math.min(1.0, Math.max(0.0, rSum));

        float absorbed = (float) (incoming * rSum);
        float remaining = incoming - absorbed;

        event.setAmount(remaining);
    }

    public static boolean tryApplyIgnoreArmorShot(MutableDamageContext event, LivingEntity entity, DamageSource source)
    {
        float damage = event.amount();
        if (damage <= 0.0F)
            return false;

        ShootableType shootableType = FlanDamageSources.getShootableTypeFromSource(source).orElse(null);
        if (shootableType == null)
            return false;

        // No ignore-armor behavior configured
        if (shootableType.getIgnoreArmorProbability() <= 0.0F)
            return false;

        // Random roll failed → fall back to normal armor handling
        if (entity.getRandom().nextFloat() >= shootableType.getIgnoreArmorProbability())
            return false;

        float originalDamage = damage;

        // Strip absorption hearts first
        float absorption = entity.getAbsorptionAmount();
        damage = Math.max(damage - absorption, 0.0F);
        entity.setAbsorptionAmount(absorption - (originalDamage - damage));

        // Apply ignore-armor damage multiplier
        damage *= shootableType.getIgnoreArmorDamageFactor();

        if (damage > 0.0F)
        {
            float health = entity.getHealth();

            // Directly hurt the entity (armor is 100% bypassed here)
            entity.setHealth(health - damage);

            // Update combat tracker (for death messages, stats, etc.)
            entity.getCombatTracker().recordDamage(source, damage);

            // Optionally adjust absorption again (mirroring the old logic)
            entity.setAbsorptionAmount(entity.getAbsorptionAmount() - damage);
        }

        // Cancel the event so vanilla damage and your armor scaling don't run
        event.cancel();
        return true;
    }

    public static void applyArmorBulletDefense(MutableDamageContext event, LivingEntity entity)
    {
        if (ignoresArmor(entity, event.source()))
            return;
        float totalNormalDef = 0.0F;
        float totalBulletDef = 0.0F;

        // Sum up defences from all 4 armor slots
        for (ItemStack stack : entity.getArmorSlots())
        {
            if (!(stack.getItem() instanceof CustomArmorItem armorItem) || !SoleProtection.protects(stack, entity))
                continue;
            totalNormalDef += (float) armorItem.getConfigType().getDefence();
            totalBulletDef += (float) armorItem.getConfigType().getBulletDefence();
        }

        totalNormalDef = Mth.clamp(totalNormalDef, 0F, 1F);
        totalBulletDef = Mth.clamp(totalBulletDef, 0F, 1F);

        float current = event.amount();
        float denom = 1.0F - totalNormalDef;
        float target = 1.0F - totalBulletDef;

        // If denom is 0, normal defence would be "100%". Just fall back to using bulletDef directly.
        float factor = (denom <= 0.0001F) ? target : (target / denom);

        float finalDamage = current * factor;
        if (finalDamage < 0.0F)
            finalDamage = 0.0F;

        event.setAmount(finalDamage);
    }

    /**
     * Wears the armor a hit reaches, before Flan defense reduces it. A Flan piece with defense against the hit loses what it absorbs, at
     * least 1 point, as in 1.7.10, whose pack durabilities assume this rather than vanilla's quarter of the whole hit on every piece;
     * the later vanilla wear passes over it. Other pieces keep vanilla's wear, and take its 1 point when Flan defense absorbed the
     * whole hit, which vanilla then skips. Only those whose armor vanilla wears at all are affected.
     *
     * @param incoming
     *            the damage before Flan defense
     * @param absorbedWhole
     *            whether Flan defense reduced the hit to nothing
     */
    public static void wearArmor(LivingEntity entity, DamageSource source, float incoming, boolean absorbedWhole)
    {
        LEGACY_WEAR.remove();
        if (incoming <= 0F || source.is(DamageTypeTags.BYPASSES_ARMOR) || !(entity instanceof Player || entity instanceof IEquipmentPolicy policy && policy.flansArmorWears()))
            return;
        boolean bullet = ForeignWeapons.isBulletOfAnyMod(source);
        Set<ItemStack> worn = Collections.newSetFromMap(new IdentityHashMap<>());
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR)
                continue;
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ArmorItem) || !stack.canBeHurtBy(source))
                continue;
            float ratio = stack.getItem() instanceof CustomArmorItem armor && SoleProtection.protects(stack, entity) ? armor.wearRatio(bullet) : 0F;
            if (ratio > 0F)
            {
                worn.add(stack);
                ItemStackData.hurtAndBreak(stack, Math.max(1, (int) (incoming * Math.min(1F, ratio))), entity, slot);
            }
            else if (absorbedWhole)
                ItemStackData.hurtAndBreak(stack, 1, entity, slot);
        }
        if (!worn.isEmpty())
            LEGACY_WEAR.set(new LegacyWear(entity, entity.level().getGameTime(), worn));
    }

    /** @return the share of a hit this piece absorbs, which is also the share of it that wears the piece */
    float wearRatio(boolean bullet)
    {
        return (float) (bullet ? configType.getBulletDefence() : configType.getDefence());
    }

    /** @return whether {@link #wearArmor} already wore this piece for the entity's current hit, so vanilla's armor wear passes over it */
    static boolean wornThisHit(ItemStack stack, LivingEntity entity)
    {
        LegacyWear wear = LEGACY_WEAR.get();
        return wear != null && wear.entity() == entity && wear.tick() == entity.level().getGameTime() && wear.stacks().contains(stack);
    }

    private static boolean effectsEnabled(LivingEntity entity)
    {
        return !(entity instanceof IEquipmentPolicy policy) || policy.flansArmorEffects();
    }

    private static boolean ignoresArmor(LivingEntity entity, DamageSource source)
    {
        return entity instanceof IEquipmentPolicy policy && !policy.flansArmorProtects(source);
    }
}
