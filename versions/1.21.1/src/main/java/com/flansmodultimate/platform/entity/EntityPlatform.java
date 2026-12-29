package com.flansmodultimate.platform.entity;

import com.flansmodultimate.FlansMod;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/** Version boundary for small entity API calls whose names or signatures changed. */
public final class EntityPlatform
{
    /** The change of speed abilities make */
    private static final ResourceLocation ABILITY_SPEED = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "ability_speed");
    /** The firm stand abilities give */
    private static final ResourceLocation ABILITY_STAND = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "ability_stand");
    /** What a species does to health, speed and knockback */
    private static final ResourceLocation SPECIES_HEALTH = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "species_health");
    private static final ResourceLocation SPECIES_SPEED = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "species_speed");
    private static final ResourceLocation SPECIES_KNOCKBACK = ResourceLocation.fromNamespaceAndPath(FlansMod.MOD_ID, "species_knockback");

    private EntityPlatform()
    {}

    /** Runs the mob's own spawn initialisation without spawn-group or NBT data. */
    @SuppressWarnings("deprecation") // NeoForge marks this as override-only; this keeps the direct call of 1.20.1.
    public static void finalizeSpawn(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType)
    {
        mob.finalizeSpawn(level, difficulty, spawnType, null);
    }

    public static void igniteForSeconds(Entity entity, int seconds)
    {
        entity.igniteForSeconds(seconds);
    }

    /** Makes the entity faster by this share of its speed through abilities, slower where it is negative, and as fast as usual with 0. */
    public static void setAbilitySpeed(LivingEntity entity, float bonus)
    {
        AttributeInstance attribute = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null)
            return;
        attribute.removeModifier(ABILITY_SPEED);
        if (bonus != 0F)
            attribute.addTransientModifier(new AttributeModifier(ABILITY_SPEED, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** Lets no hit throw the entity back through an ability, or as many as usual again. */
    public static void setAbilityStand(LivingEntity entity, boolean firm)
    {
        AttributeInstance attribute = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (attribute == null)
            return;
        attribute.removeModifier(ABILITY_STAND);
        if (firm)
            attribute.addTransientModifier(new AttributeModifier(ABILITY_STAND, 1D, AttributeModifier.Operation.ADD_VALUE));
    }

    /** Whether the entity's maximum health is that of a species. */
    public static boolean hasSpeciesHealth(LivingEntity entity)
    {
        AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
        return health != null && health.hasModifier(SPECIES_HEALTH);
    }

    /** Gives the entity the health and speed of a species as factors and its knockback resistance as an amount. */
    public static void setSpeciesAttributes(LivingEntity entity, float health, float speed, float knockback)
    {
        setSpeciesAttribute(entity, Attributes.MAX_HEALTH, SPECIES_HEALTH, health - 1D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setSpeciesAttribute(entity, Attributes.MOVEMENT_SPEED, SPECIES_SPEED, speed - 1D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        setSpeciesAttribute(entity, Attributes.KNOCKBACK_RESISTANCE, SPECIES_KNOCKBACK, knockback, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void setSpeciesAttribute(LivingEntity entity, Holder<Attribute> attribute, ResourceLocation id, double change, AttributeModifier.Operation operation)
    {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null)
            return;
        instance.removeModifier(id);
        // Saved with the entity, or the health above that of a player would be cut off while it loads.
        if (change != 0D)
            instance.addPermanentModifier(new AttributeModifier(id, change, operation));
    }

    /** The player's connection latency in milliseconds. */
    public static int latency(ServerPlayer player)
    {
        return player.connection.latency();
    }

    /** Effective step height, including the step-height attribute of living entities. */
    public static float stepHeight(Entity entity)
    {
        return entity.maxUpStep();
    }

    /** Whether the entity is unaffected by explosions. */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static boolean ignoresExplosion(Entity entity, Explosion explosion)
    {
        return entity.ignoreExplosion(explosion);
    }

    /** Explosion knockback after the Blast Protection reduction of 15% per level. */
    public static double explosionKnockback(LivingEntity entity, double knockback)
    {
        int level = EnchantmentHelper.getEnchantmentLevel(entity.level().registryAccess().holderOrThrow(Enchantments.BLAST_PROTECTION), entity);
        return knockback * Math.max(0.0, 1.0 - level * 0.15);
    }

    /** Runs the mob's spawn initialisation through the loader's finalize-spawn event, as vanilla spawn paths do. */
    public static void finalizeSpawnWithEvent(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType)
    {
        EventHooks.finalizeMobSpawn(mob, level, difficulty, spawnType, null);
    }

    /** The equipment slot the item is worn in by the entity. */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static EquipmentSlot equipmentSlotFor(LivingEntity entity, ItemStack stack)
    {
        return entity.getEquipmentSlotForItem(stack);
    }

    /** Whether a curse keeps the worn piece from being taken off. */
    public static boolean isBoundToWearer(ItemStack armor)
    {
        return EnchantmentHelper.has(armor, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
    }

    /** Whether the slot is one of the four worn armor slots, not a hand or a body slot. */
    public static boolean isHumanoidArmor(EquipmentSlot slot)
    {
        return slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
    }

    public static float width(EntityDimensions dimensions)
    {
        return dimensions.width();
    }

    public static float height(EntityDimensions dimensions)
    {
        return dimensions.height();
    }

    /** Whether the size is one that nothing scales, as that of a sleeping body. */
    public static boolean isFixed(EntityDimensions dimensions)
    {
        return dimensions.fixed();
    }

    /** The size with another height and the eyes at a height of their own. */
    public static EntityDimensions scaleHeight(EntityDimensions dimensions, float heightScale, float eyeScale)
    {
        return dimensions.fixed() ? dimensions : dimensions.scale(1F, heightScale).withEyeHeight(dimensions.eyeHeight() * eyeScale);
    }

    /** Whether the entity has been added to a level, as opposed to only constructed. */
    public static boolean isAddedToLevel(Entity entity)
    {
        return entity.isAddedToLevel();
    }

    /** Offset from a vehicle seat position to where the passenger stands. */
    public static Vec3 riderOffset(Entity passenger, Entity vehicle)
    {
        // Minecraft 1.21 replaced the rider's own riding offset with its attachment point on the vehicle.
        return passenger.getVehicleAttachmentPoint(vehicle).reverse();
    }

    /** Whether the stack is armor made for horses. */
    public static boolean isHorseArmor(ItemStack stack)
    {
        return stack.getItem() instanceof AnimalArmorItem armor && armor.getBodyType() == AnimalArmorItem.BodyType.EQUESTRIAN;
    }

    /** Saddles the horse and puts the armor on it, if it is horse armor. */
    public static void equipHorse(Horse horse, ItemStack armor)
    {
        horse.equipSaddle(new ItemStack(Items.SADDLE), null);
        if (isHorseArmor(armor))
            horse.setBodyArmorItem(armor);
    }

    /** Ticks a crossbow takes to charge for the entity. */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static int crossbowChargeDuration(ItemStack crossbow, LivingEntity entity)
    {
        return CrossbowItem.getChargeDuration(crossbow, entity);
    }

    /** The loader's shared fake player for the profile, reused for every call with the same identity. */
    public static ServerPlayer fakePlayer(ServerLevel level, GameProfile profile)
    {
        return FakePlayerFactory.get(level, profile);
    }
}
