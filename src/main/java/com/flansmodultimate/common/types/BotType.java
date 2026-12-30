package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.api.entity.IBotType;
import com.flansmodultimate.api.teams.SkinOverrideVariant;
import com.flansmodultimate.common.item.BotItem;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.common.species.ClassSpecies;
import com.flansmodultimate.common.species.SpeciesChoice;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.ModUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.*;

import static com.flansmodultimate.util.TypeReaderUtils.readValue;

/**
 * A soldier of a content pack's {@code bots} folder, as the Labjac Edition defines them: the armour it wears, the guns
 * it may carry, its health, speed and protection, how well it shoots and whether it is hostile to everyone. Its item
 * places a {@link com.flansmodultimate.common.entity.bot.FlanBot}.
 */
@NoArgsConstructor
public class BotType extends InfoType implements IBotType
{
    private static final double DEFAULT_MAX_HEALTH = 20D;
    private static final double DEFAULT_MOVEMENT_SPEED = 0.3D;
    /**
     * The fastest movement speed a definition may give. The Labjac Edition read the key as a whole number, so the decimals
     * its packs write, such as 0.5 or 0.7, never applied there. Taken at face value they would make a soldier several times
     * faster than a running player, as a mob's pace grows with the square of the attribute.
     */
    private static final double MAX_MOVEMENT_SPEED = 0.35D;
    private static final float MIN_INTELLIGENCE = 1F;
    /** The highest IQ on record, which the Labjac Edition caps the level at. */
    private static final float MAX_INTELLIGENCE = 300F;
    /** Spare magazines that come with the common weapon in {@link #createStartingItems()}. */
    private static final int STARTING_SPARE_MAGAZINES = 4;
    /** A placed soldier rolls one of nine: the super-rare weapon on the last, the rare one on the two before. */
    private static final int WEAPON_ROLLS = 9;
    private static final int SUPER_RARE_ROLL = 8;
    private static final int LAST_COMMON_ROLL = 5;

    @Getter
    private boolean hostile;
    @Getter
    private double maxHealth = DEFAULT_MAX_HEALTH;
    @Getter
    private double movementSpeed = DEFAULT_MOVEMENT_SPEED;
    /** The Labjac Edition's default of 5 is beyond the attribute's range, which is complete resistance. */
    @Getter
    private double knockbackResistance = 1D;
    @Getter
    private float armorRating = 5F;
    @Getter
    private float armorCoverage = 0.6F;
    @Getter
    private float intelligence = 100F;
    private final Map<EquipmentSlot, String> armour = new EnumMap<>(EquipmentSlot.class);
    @Nullable
    private String commonWeapon;
    @Nullable
    private String rareWeapon;
    @Nullable
    private String superRareWeapon;
    private List<SkinOverrideVariant> skinVariants = List.of();
    private ClassSpecies species = ClassSpecies.NONE;

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        hostile = readValue("evil", hostile, file);
        maxHealth = positive(readValue("maxHealth", maxHealth, file), DEFAULT_MAX_HEALTH);
        knockbackResistance = Mth.clamp(finite(readValue("knockbackResistance", knockbackResistance, file), 1D), 0D, 1D);
        movementSpeed = Mth.clamp(finite(readValue("movementSpeed", movementSpeed, file), DEFAULT_MOVEMENT_SPEED), 0D, MAX_MOVEMENT_SPEED);
        armorRating = Math.max(0F, (float) finite(readValue("armor", armorRating, file), 0D));
        armorCoverage = Mth.clamp((float) finite(readValue("coverage", armorCoverage, file), 0D), 0F, 1F);
        intelligence = Mth.clamp((float) finite(readValue("IQlevel", intelligence, file), MIN_INTELLIGENCE), MIN_INTELLIGENCE, MAX_INTELLIGENCE);
        readArmour(file, EquipmentSlot.HEAD, "Hat", "Helmet");
        readArmour(file, EquipmentSlot.CHEST, "Chest", "Top");
        readArmour(file, EquipmentSlot.LEGS, "Legs", "Bottom");
        readArmour(file, EquipmentSlot.FEET, "Shoes", "Boots");
        // AddGun is the older spelling of CommonGun.
        commonWeapon = weaponName(readValue("CommonGun", readValue("AddGun", null, file), file));
        rareWeapon = weaponName(readValue("RareGun", null, file));
        superRareWeapon = weaponName(readValue("SuperRareGun", null, file));
        species = ClassSpecies.read(file, contentPack);
    }

    @Override
    protected void readClient(TypeFile file)
    {
        super.readClient(file);
        skinVariants = StringUtils.isBlank(textureName) ? List.of() : List.of(new SkinOverrideVariant(textureName, texture));
    }

    private void readArmour(TypeFile file, EquipmentSlot slot, String... names)
    {
        String value = null;
        for (String name : names)
            value = readValue(name, value, file);
        if (StringUtils.isNotBlank(value) && !"none".equalsIgnoreCase(value))
            armour.put(slot, value);
    }

    @Nullable
    private static String weaponName(@Nullable String value)
    {
        return StringUtils.isBlank(value) || "none".equalsIgnoreCase(value) ? null : value;
    }

    private static double positive(double value, double fallback)
    {
        return Double.isFinite(value) && value > 0D ? value : fallback;
    }

    private static double finite(double value, double fallback)
    {
        return Double.isFinite(value) ? value : fallback;
    }

    @Override
    public ItemStack getArmour(EquipmentSlot slot)
    {
        ArmorType body = getSpecies().findArmor();
        if (body != null && body.getArmorItemType().getSlot() == slot)
            return ModUtils.getItemStack(body).orElse(ItemStack.EMPTY);
        return JetpackAttachment.createLoadoutArmor(armour.get(slot), contentPack);
    }

    /** The species its {@code Species} line names, in the first of the skins or armors named with it, or human. */
    public SpeciesChoice getSpecies()
    {
        return species.getChoices().stream().findFirst().orElse(SpeciesChoice.HUMAN);
    }

    /** A soldier of the type is always the first of what its {@code Species} line names. */
    @Override
    public List<String> getSpeciesChoices()
    {
        return species.getChoices().stream().limit(1).map(SpeciesChoice::text).toList();
    }

    @Override
    public List<ItemStack> createStartingItems()
    {
        Optional<GunType> gun = weapon(commonWeapon);
        Optional<ItemStack> gunStack = gun.flatMap(ModUtils::getItemStack);
        if (gun.isEmpty() || gunStack.isEmpty() || !(gunStack.get().getItem() instanceof GunItem gunItem))
            return List.of();
        List<ItemStack> items = new ArrayList<>();
        ItemStack loaded = gunStack.get();
        Optional<ShootableType> ammo = gun.get().getDefaultAmmo();
        ammo.flatMap(ModUtils::getItemStack).ifPresent(magazine ->
        {
            for (int slot = 0; slot < Math.max(1, gun.get().getNumAmmoItemsInGun(loaded)); slot++)
                gunItem.setBulletItemStack(loaded, magazine.copy(), slot, ItemStackData.builtInRegistries());
        });
        items.add(loaded);
        ammo.flatMap(type -> ModUtils.getItemStack(type, Math.min(STARTING_SPARE_MAGAZINES, Math.max(1, type.getMaxStackSize())))).ifPresent(items::add);
        return List.copyOf(items);
    }

    /**
     * Picks the gun a newly placed soldier carries: the super-rare one on one roll in nine, the rare one on two, and the
     * common one otherwise. A rarity the type leaves out falls back to the next more common one.
     *
     * @return the chosen gun, or empty when that weapon names no loaded gun
     */
    public Optional<GunType> rollWeapon(RandomSource random)
    {
        int roll = random.nextInt(WEAPON_ROLLS);
        String chosen;
        if (roll == SUPER_RARE_ROLL && superRareWeapon != null)
            chosen = superRareWeapon;
        else if (roll > LAST_COMMON_ROLL && rareWeapon != null)
            chosen = rareWeapon;
        else
            chosen = commonWeapon;
        return weapon(chosen);
    }

    private Optional<GunType> weapon(@Nullable String name)
    {
        return name != null && InfoType.getInfoType(name, contentPack) instanceof GunType gun ? Optional.of(gun) : Optional.empty();
    }

    @Override
    @Nullable
    public ResourceLocation getSkinOverrideTexture()
    {
        return skinVariants.isEmpty() ? null : skinVariants.get(0).texture();
    }

    @Override
    public List<SkinOverrideVariant> getSkinOverrideVariants()
    {
        return skinVariants;
    }

    /** @return the loaded bot types in loading order */
    public static List<BotType> values()
    {
        return FlansMod.getItems(EnumType.BOT).stream().map(entry -> entry.get() instanceof BotItem item ? item.getConfigType() : null).filter(Objects::nonNull).toList();
    }

    @Nullable
    public static BotType getBotType(@Nullable String shortName)
    {
        return shortName != null && InfoType.getInfoType(shortName) instanceof BotType type ? type : null;
    }
}
