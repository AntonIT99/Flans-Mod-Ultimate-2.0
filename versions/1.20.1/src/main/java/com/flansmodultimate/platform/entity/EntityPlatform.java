package com.flansmodultimate.platform.entity;

import com.mojang.authlib.GameProfile;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ForgeEventFactory;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ProtectionEnchantment;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Version boundary for small entity API calls whose names or signatures changed. */
public final class EntityPlatform
{
    /** Command slot number of the armor in a horse's inventory. */
    private static final int HORSE_ARMOR_SLOT = 401;
    /** The change of speed abilities make */
    private static final UUID ABILITY_SPEED = UUID.fromString("5b0e2f0c-6f0d-4a86-9a39-1f5c2c0d7e41");
    /** The firm stand abilities give */
    private static final UUID ABILITY_STAND = UUID.fromString("c2a7f1de-3b58-4c0e-8d6b-7a94e05b1f36");
    /** What a species does to health, speed and knockback */
    private static final UUID SPECIES_HEALTH = UUID.fromString("0f6d9f0a-7c1e-4b7a-9a55-3d2e8c51b604");
    private static final UUID SPECIES_SPEED = UUID.fromString("8a3b5d27-e2f4-4c19-b0c6-51f7a9e4d382");
    private static final UUID SPECIES_KNOCKBACK = UUID.fromString("e47c1b92-06ad-4d3f-8f7b-c92d60a5b713");

    private EntityPlatform()
    {}

    /** Runs the mob's own spawn initialisation without spawn-group or NBT data. */
    public static void finalizeSpawn(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType)
    {
        mob.finalizeSpawn(level, difficulty, spawnType, null, null);
    }

    public static void igniteForSeconds(Entity entity, int seconds)
    {
        entity.setSecondsOnFire(seconds);
    }

    /** Makes the entity faster by this share of its speed through abilities, slower where it is negative, and as fast as usual with 0. */
    public static void setAbilitySpeed(LivingEntity entity, float bonus)
    {
        AttributeInstance attribute = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null)
            return;
        attribute.removeModifier(ABILITY_SPEED);
        if (bonus != 0F)
            attribute.addTransientModifier(new AttributeModifier(ABILITY_SPEED, "Ability speed", bonus, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** Lets no hit throw the entity back through an ability, or as many as usual again. */
    public static void setAbilityStand(LivingEntity entity, boolean firm)
    {
        AttributeInstance attribute = entity.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (attribute == null)
            return;
        attribute.removeModifier(ABILITY_STAND);
        if (firm)
            attribute.addTransientModifier(new AttributeModifier(ABILITY_STAND, "Ability stand", 1D, AttributeModifier.Operation.ADDITION));
    }

    /** Whether the entity's maximum health is that of a species. */
    public static boolean hasSpeciesHealth(LivingEntity entity)
    {
        AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
        return health != null && health.getModifier(SPECIES_HEALTH) != null;
    }

    /** Gives the entity the health and speed of a species as factors and its knockback resistance as an amount. */
    public static void setSpeciesAttributes(LivingEntity entity, float health, float speed, float knockback)
    {
        setSpeciesAttribute(entity, Attributes.MAX_HEALTH, SPECIES_HEALTH, health - 1D, AttributeModifier.Operation.MULTIPLY_TOTAL);
        setSpeciesAttribute(entity, Attributes.MOVEMENT_SPEED, SPECIES_SPEED, speed - 1D, AttributeModifier.Operation.MULTIPLY_TOTAL);
        setSpeciesAttribute(entity, Attributes.KNOCKBACK_RESISTANCE, SPECIES_KNOCKBACK, knockback, AttributeModifier.Operation.ADDITION);
    }

    private static void setSpeciesAttribute(LivingEntity entity, Attribute attribute, UUID id, double change, AttributeModifier.Operation operation)
    {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null)
            return;
        instance.removeModifier(id);
        // Saved with the entity, or the health above that of a player would be cut off while it loads.
        if (change != 0D)
            instance.addPermanentModifier(new AttributeModifier(id, "Species", change, operation));
    }

    /** The player's connection latency in milliseconds. */
    public static int latency(ServerPlayer player)
    {
        return player.latency;
    }

    /** Effective step height, including the step-height attribute of living entities. */
    public static float stepHeight(Entity entity)
    {
        return entity.getStepHeight();
    }

    /** Whether the entity is unaffected by explosions. */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static boolean ignoresExplosion(Entity entity, Explosion explosion)
    {
        return entity.ignoreExplosion();
    }

    /** Explosion knockback after the Blast Protection reduction of 15% per level. */
    public static double explosionKnockback(LivingEntity entity, double knockback)
    {
        return ProtectionEnchantment.getExplosionKnockbackAfterDampener(entity, knockback);
    }

    /** Runs the mob's spawn initialisation through the loader's finalize-spawn event, as vanilla spawn paths do. */
    public static void finalizeSpawnWithEvent(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType)
    {
        ForgeEventFactory.onFinalizeSpawn(mob, level, difficulty, spawnType, null, null);
    }

    /** The equipment slot the item is worn in by the entity. */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static EquipmentSlot equipmentSlotFor(LivingEntity entity, ItemStack stack)
    {
        return LivingEntity.getEquipmentSlotForItem(stack);
    }

    /** Whether a curse keeps the worn piece from being taken off. */
    public static boolean isBoundToWearer(ItemStack armor)
    {
        return EnchantmentHelper.hasBindingCurse(armor);
    }

    /** Whether the slot is one of the four worn armor slots, not a hand or a body slot. */
    public static boolean isHumanoidArmor(EquipmentSlot slot)
    {
        return slot.getType() == EquipmentSlot.Type.ARMOR;
    }

    public static float width(EntityDimensions dimensions)
    {
        return dimensions.width;
    }

    public static float height(EntityDimensions dimensions)
    {
        return dimensions.height;
    }

    /** Whether the size is one that nothing scales, as that of a sleeping body. */
    public static boolean isFixed(EntityDimensions dimensions)
    {
        return dimensions.fixed;
    }

    /** The size with another height. Here the eyes are placed on their own, see {@code LivingEntityWaterWalkingMixin}. */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static EntityDimensions scaleHeight(EntityDimensions dimensions, float heightScale, float eyeScale)
    {
        return dimensions.scale(1F, heightScale);
    }

    /** Whether the entity has been added to a level, as opposed to only constructed. */
    public static boolean isAddedToLevel(Entity entity)
    {
        return entity.isAddedToWorld();
    }

    /** Offset from a vehicle seat position to where the passenger stands. */
    // Part of the cross-version platform signature; 1.21 asks the passenger for its attachment point on the vehicle.
    @SuppressWarnings({"java:S1172", "unused"})
    public static Vec3 riderOffset(Entity passenger, Entity vehicle)
    {
        return new Vec3(0D, passenger.getMyRidingOffset(), 0D);
    }

    /** Whether the stack is armor made for horses. */
    public static boolean isHorseArmor(ItemStack stack)
    {
        return stack.getItem() instanceof HorseArmorItem;
    }

    /** Saddles the horse and puts the armor on it, if it is horse armor. */
    public static void equipHorse(Horse horse, ItemStack armor)
    {
        horse.equipSaddle(null);
        if (isHorseArmor(armor))
            horse.getSlot(HORSE_ARMOR_SLOT).set(armor);
    }

    /** Ticks a crossbow takes to charge for the entity. */
    // Part of the cross-version platform signature; other loader versions use the parameter.
    @SuppressWarnings("java:S1172")
    public static int crossbowChargeDuration(ItemStack crossbow, LivingEntity entity)
    {
        return CrossbowItem.getChargeDuration(crossbow);
    }

    /** The loader's shared fake player for the profile, reused for every call with the same identity. */
    public static ServerPlayer fakePlayer(ServerLevel level, GameProfile profile)
    {
        return FakePlayerFactory.get(level, profile);
    }
}
