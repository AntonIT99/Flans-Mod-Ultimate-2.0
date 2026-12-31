package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.parts.WeaponPreset;
import com.flansmodultimate.common.item.ArmorAttachments;
import com.flansmodultimate.common.item.IFlanItem;
import com.flansmodultimate.common.item.IPaintableItem;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import com.flansmodultimate.util.ResourceUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A type in one of its colours, as definitions name it: {@code <short name>} or {@code <short name>@<paintjob>}. A weapon that is put
 * together from parts is named with one of its presets instead: {@code <short name>@<preset>}. The short name of a definition that
 * was merged into another stands for that one in the paintjob or with the preset its {@code Replaces} line names.
 *
 * @param type
 *            the type named
 * @param paintjob
 *            the paintjob named, the default one when none is, or null for a type without paintjobs
 * @param mergedName
 *            the short name of the merged armour definition named, when it wore attachments the type does not come with, or the preset of a
 *            weapon, when it is not the default one; else null
 */
public record PaintedType(InfoType type, @Nullable Paintjob paintjob, @Nullable String mergedName)
{
    public static final char PAINTJOB_SEPARATOR = '@';
    /** References already reported, since loadouts are made up again for every player and bot. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    public PaintedType(InfoType type, @Nullable Paintjob paintjob)
    {
        this(type, paintjob, null);
    }

    /** @return what the reference names, or null for an unknown type; an unknown paintjob gives the default one */
    @Nullable
    public static PaintedType resolve(@Nullable String reference, @Nullable IContentProvider provider)
    {
        if (StringUtils.isBlank(reference))
            return null;
        String name = StringUtils.substringBefore(reference, PAINTJOB_SEPARATOR);
        String paintjobName = StringUtils.substringAfter(reference, PAINTJOB_SEPARATOR);
        // What follows a plus sign is attached to the piece, so the reference names more than one thing.
        InfoType type = paintjobName.indexOf('+') >= 0 ? null : InfoType.getInfoType(name, provider);
        if (type == null)
            return null;
        if (!(type instanceof PaintableType paintable) || !paintable.isPaintable())
            return new PaintedType(type, null);

        if (StringUtils.isBlank(paintjobName))
        {
            PaintedType replacement = InfoType.getReplacement(name, provider);
            return replacement != null && replacement.type == type ? replacement : new PaintedType(type, paintable.getDefaultPaintjob());
        }
        WeaponPreset preset = type instanceof GunType gun ? gun.getWeaponParts().findPreset(paintjobName) : null;
        if (preset != null)
            return of((GunType) type, preset);
        Paintjob paintjob = paintable.findPaintjob(paintjobName);
        if (paintjob == null && REPORTED.add(reference))
            FlansLog.log.warn("Unknown paintjob or preset '{}' of {}; using the default one", paintjobName, type);
        return new PaintedType(type, paintjob == null ? paintable.getDefaultPaintjob() : paintjob);
    }

    @Nullable
    public static InfoType resolveType(@Nullable String reference, @Nullable IContentProvider provider)
    {
        PaintedType painted = resolve(reference, provider);
        return painted == null ? null : painted.type;
    }

    /** The weapon with the parts of one of its presets. */
    public static PaintedType of(GunType gun, WeaponPreset preset)
    {
        return new PaintedType(gun, gun.getDefaultPaintjob(), gun.getWeaponParts().isDefault(preset) ? null : preset.name());
    }

    /** @return the type and colour of a stack and the preset its parts match, or null for an item without a type */
    @Nullable
    public static PaintedType of(ItemStack stack)
    {
        if (!(stack.getItem() instanceof IFlanItem<?> item))
            return null;
        Paintjob paintjob = item instanceof IPaintableItem<?> paintable ? paintable.getPaintjob(stack) : null;
        WeaponPreset preset = item.getConfigType() instanceof GunType gun ? gun.getWeaponParts().of(stack).preset() : null;
        return preset == null ? new PaintedType(item.getConfigType(), paintjob) : new PaintedType(item.getConfigType(), paintjob, of((GunType) item.getConfigType(), preset).mergedName);
    }

    /** Whether two references name the same thing, however they are spelled. */
    public static boolean isSame(@Nullable String first, @Nullable String second, @Nullable IContentProvider provider)
    {
        if (first == null || second == null)
            return false;
        if (first.equalsIgnoreCase(second))
            return true;
        PaintedType resolved = resolve(first, provider);
        return resolved != null && resolved.equals(resolve(second, provider));
    }

    /** Sanitizes the short name and the paintjob of a reference, and keeps what separates them. */
    public static String sanitize(String reference)
    {
        int separator = reference.indexOf(PAINTJOB_SEPARATOR);
        return separator < 0 ? ResourceUtils.sanitize(reference)
            : ResourceUtils.sanitize(reference.substring(0, separator)) + PAINTJOB_SEPARATOR + ResourceUtils.sanitize(reference.substring(separator + 1));
    }

    /** How a definition names this. */
    public String reference()
    {
        if (mergedName != null)
            return type instanceof GunType ? type.getShortName() + PAINTJOB_SEPARATOR + mergedName : mergedName;
        return paintjob == null || paintjob.isDefault() ? type.getShortName() : type.getShortName() + PAINTJOB_SEPARATOR + paintjob.getName();
    }

    public ItemStack createStack()
    {
        return createStack(1, 0);
    }

    /** @return a new stack in this colour and with what a merged definition wore, empty for a type without an item */
    public ItemStack createStack(int amount, int damage)
    {
        ItemStack stack = ModUtils.getItemStack(type, amount, damage).orElse(ItemStack.EMPTY);
        if (!stack.isEmpty() && paintjob != null && !paintjob.isDefault() && type instanceof PaintableType paintable)
            paintable.applyPaintjobToStack(stack, paintjob);
        if (!stack.isEmpty() && mergedName != null && type instanceof ArmorType armor)
            ArmorAttachments.equipReplaced(stack, armor, armor.getReplacedAttachments(mergedName), armor.getReplacedWithout(mergedName));
        WeaponPreset preset = !stack.isEmpty() && type instanceof GunType gun ? gun.getWeaponParts().findPreset(mergedName) : null;
        if (preset != null)
            ((GunType) type).getWeaponParts().applyPreset(stack, preset);
        return stack;
    }
}
