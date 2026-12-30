package com.flansmodultimate.common.species;

import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.TypeFile;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * Which armor fits a body. A piece that does not can be worn and protects as usual, but is not drawn.
 *
 * @param slots
 *            the slots whose armor does not fit
 * @param hidden
 *            pieces that do not fit, by their lower case short name, or item id for armor that is not from a content pack
 * @param shown
 *            pieces that fit all the same, named the same way
 */
public record SpeciesArmorFit(Set<EquipmentSlot> slots, Set<String> hidden, Set<String> shown)
{
    public static final SpeciesArmorFit EVERYTHING = new SpeciesArmorFit(Set.of(), Set.of(), Set.of());

    public SpeciesArmorFit
    {
        slots = Set.copyOf(slots);
        hidden = Set.copyOf(hidden);
        shown = Set.copyOf(shown);
    }

    /**
     * Reads {@code HideArmor}, which names slots and pieces, and {@code ShowArmor}, which names pieces.
     *
     * @param shapeless
     *            whether the body has a shape no armor is made for
     */
    public static SpeciesArmorFit read(TypeFile file, boolean shapeless)
    {
        Set<EquipmentSlot> slots = EnumSet.noneOf(EquipmentSlot.class);
        if (shapeless)
            slots.addAll(List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET));
        Set<String> hidden = new HashSet<>();
        for (String[] names : readValuesInLines("HideArmor", file).orElse(List.of()))
        {
            for (String name : names)
            {
                EquipmentSlot slot = slot(name);
                if (slot != null)
                    slots.add(slot);
                else
                    hidden.add(name.toLowerCase(Locale.ROOT));
            }
        }
        Set<String> shown = new HashSet<>();
        for (String[] names : readValuesInLines("ShowArmor", file).orElse(List.of()))
            for (String name : names)
                shown.add(name.toLowerCase(Locale.ROOT));
        return slots.isEmpty() && hidden.isEmpty() && shown.isEmpty() ? EVERYTHING : new SpeciesArmorFit(slots, hidden, shown);
    }

    /** Reads a line that names slots. */
    public static Set<EquipmentSlot> readSlots(String key, TypeFile file)
    {
        Set<EquipmentSlot> slots = EnumSet.noneOf(EquipmentSlot.class);
        for (String[] names : readValuesInLines(key, file).orElse(List.of()))
        {
            for (String name : names)
            {
                EquipmentSlot slot = slot(name);
                if (slot == null)
                    logError("Unknown armor slot '" + name + "' in " + key, file);
                else
                    slots.add(slot);
            }
        }
        return Set.copyOf(slots);
    }

    @Nullable
    private static EquipmentSlot slot(String name)
    {
        return switch (name.toLowerCase(Locale.ROOT))
        {
            case "head", "helmet" -> EquipmentSlot.HEAD;
            case "chest", "chestplate" -> EquipmentSlot.CHEST;
            case "legs", "leggings" -> EquipmentSlot.LEGS;
            case "feet", "boots" -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    public boolean hides(EquipmentSlot slot, ItemStack piece)
    {
        if (shown.isEmpty() && hidden.isEmpty())
            return slots.contains(slot);
        String name = name(piece);
        return !shown.contains(name) && (slots.contains(slot) || hidden.contains(name));
    }

    private static String name(ItemStack piece)
    {
        String name = piece.getItem() instanceof CustomArmorItem armor ? armor.getConfigType().getOriginalShortName() : BuiltInRegistries.ITEM.getKey(piece.getItem()).toString();
        return name.toLowerCase(Locale.ROOT);
    }
}
