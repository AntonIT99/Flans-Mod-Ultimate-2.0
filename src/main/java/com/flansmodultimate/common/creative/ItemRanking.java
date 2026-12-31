package com.flansmodultimate.common.creative;

import com.flansmodultimate.common.abilities.AbilitySide;
import com.flansmodultimate.common.guns.EnumFireMode;
import com.flansmodultimate.common.guns.EnumFunction;
import com.flansmodultimate.common.types.AAGunType;
import com.flansmodultimate.common.types.AbilityType;
import com.flansmodultimate.common.types.ArmorAttachmentType;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.BulletType;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.GrenadeType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.MechaItemType;
import com.flansmodultimate.common.types.PackBlockType;
import com.flansmodultimate.common.types.PartType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.common.types.ShootableType;
import com.flansmodultimate.common.types.ToolType;
import com.flansmodultimate.common.types.VehicleAttachmentType;
import com.flansmodultimate.common.types.VehicleType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import net.minecraft.world.item.ItemStack;

import java.util.Comparator;

/** Tells what kind of thing an item is and how strong it is, to sort the creative tabs by it. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ItemRanking
{
    /** The strength of items that have none, such as attachments. Sorts behind every other when the strongest come first. */
    public static final double NO_STRENGTH = -1D;

    private static final int GUN_SINGLE_SHOT = 0;
    private static final int GUN_AUTOMATIC = 1;
    private static final int GUN_SHOTGUN = 2;
    private static final int GUN_HEAVY = 3;
    private static final int GUN_LAUNCHER = 4;
    private static final int GUN_THROWN_OR_DRAWN = 5;
    private static final int GUN_MELEE = 6;
    private static final int GUN_SHIELD = 7;

    /**
     * Items of the same kind are equal.
     *
     * @param type
     *            what the definition is: armor, gun, vehicle and so on
     * @param group
     *            the kind within the type
     * @param name
     *            the kind where the content packs name it themselves, otherwise empty
     */
    public record Kind(int type, int group, String name) implements Comparable<Kind>
    {
        private static final Comparator<Kind> ORDER = Comparator.comparingInt(Kind::type).thenComparingInt(Kind::group).thenComparing(Kind::name);

        @Override
        public int compareTo(Kind other)
        {
            return ORDER.compare(this, other);
        }
    }

    public static Kind kindOf(InfoType type)
    {
        // Guns share their tab with ammunition and come before it
        return new Kind(type instanceof GunType ? -1 : type.getType().ordinal(), groupOf(type), pointOf(type));
    }

    private static String pointOf(InfoType type)
    {
        if (type instanceof ArmorAttachmentType attachment)
            return attachment.getPoint();
        return type instanceof VehicleAttachmentType attachment ? attachment.getPoint() : StringUtils.EMPTY;
    }

    private static int groupOf(InfoType type)
    {
        if (type instanceof ArmorType armor)
            return ArmorSets.getSlot(armor);
        if (type instanceof GunType gun)
            return groupOf(gun);
        if (type instanceof BulletType bullet)
            return bullet.getWeaponType().ordinal();
        if (type instanceof GrenadeType grenade)
            return groupOf(grenade);
        if (type instanceof AttachmentType attachment)
            return attachment.getEnumAttachmentType().ordinal();
        if (type instanceof PlaneType plane)
            return plane.getMode().ordinal();
        if (type instanceof VehicleType vehicle)
            return groupOf(vehicle);
        if (type instanceof PartType part)
            return part.getCategory().ordinal();
        if (type instanceof MechaItemType mechaItem)
            return mechaItem.getMechaItemType().ordinal();
        if (type instanceof PackBlockType block)
            return block.getShape().ordinal();
        if (type instanceof AbilityType ability)
            return ability.getKind().ordinal() * AbilitySide.values().length + ability.getSide().ordinal();
        return 0;
    }

    private static int groupOf(GunType gun)
    {
        if (gun.isShield())
            return GUN_SHIELD;
        if (gun.getPrimaryFunction() == EnumFunction.MELEE || gun.getPrimaryFunction() == EnumFunction.CUSTOM_MELEE)
            return GUN_MELEE;
        if (gun.isThrowable() || gun.isDrawn())
            return GUN_THROWN_OR_DRAWN;
        if (gun.getDefaultAmmo().filter(ItemRanking::explodes).isPresent())
            return GUN_LAUNCHER;
        if (gun.isDeployable() || gun.getMode() == EnumFireMode.MINIGUN)
            return GUN_HEAVY;
        if (gun.getNumBullets(null, gun.getDefaultAmmo().orElse(null)) > 1)
            return GUN_SHOTGUN;
        return gun.getMode() == EnumFireMode.SEMIAUTO ? GUN_SINGLE_SHOT : GUN_AUTOMATIC;
    }

    /** Explosive grenades come first, then flash bangs, then smoke and everything else. */
    private static int groupOf(GrenadeType grenade)
    {
        if (grenade.isFlashBang())
            return 1;
        return explodes(grenade) ? 0 : 2;
    }

    /** Vehicles on wheels come first, then those on tracks, then boats. */
    private static int groupOf(VehicleType vehicle)
    {
        if (vehicle.isFloatOnWater() && !vehicle.isPlaceableOnLand())
            return 2;
        return vehicle.isTracked() ? 1 : 0;
    }

    /**
     * @param plain
     *            the item without any attachments
     * @return the protection of armor against bullets and everything else, the damage of a weapon's hit or of a round, or the health of a vehicle, else {@link #NO_STRENGTH}. Only comparable
     *         between definitions of the same type.
     */
    public static double strengthOf(InfoType type, ItemStack plain)
    {
        if (type instanceof ArmorType armor)
            return (Math.min(1D, armor.getDefence()) + Math.min(1D, armor.getBulletDefence())) / 2D + armor.getMinecraftArmorPoints() / ArmorType.ARMOR_POINT_FACTOR;
        if (type instanceof GunType gun)
            return Math.max(gun.getMeleeDamage(plain, false), shotDamage(gun, plain));
        if (type instanceof ShootableType shootable)
            return shootable.getDamage().getDamage() + blastDamage(shootable);
        if (type instanceof DriveableType driveable)
            return driveable.getResolvedHealth().totalHp();
        if (type instanceof AAGunType aaGun)
            return aaGun.getHealth();
        if (type instanceof ToolType tool && tool.getHealAmount() > 0)
            return tool.getHealAmount();
        return NO_STRENGTH;
    }

    /** What all projectiles of one shot do together with the ammunition the gun comes with. */
    private static double shotDamage(GunType gun, ItemStack plain)
    {
        if (gun.isThrowable())
            return gun.getThrowDamage(plain);
        return gun.getDefaultAmmo().map(ammo -> (double) gun.getDamageForDisplay(ammo, plain) * gun.getNumBullets(plain, ammo) + blastDamage(ammo)).orElse(0D);
    }

    private static double blastDamage(ShootableType shootable)
    {
        return explodes(shootable) ? shootable.getExplosionBlastDamage().getDamage() : 0D;
    }

    private static boolean explodes(ShootableType shootable)
    {
        return shootable.useNewExplosionSystem() || shootable.getExplosionRadius() > 0F;
    }
}
