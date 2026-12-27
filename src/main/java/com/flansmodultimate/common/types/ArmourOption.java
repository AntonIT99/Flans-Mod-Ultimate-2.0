package com.flansmodultimate.common.types;

import com.flansmodultimate.api.teams.ArmourVariant;
import com.flansmodultimate.common.item.JetpackAttachment;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.FlansLog;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * One piece a class can wear in a slot instead of its uniform's own, from an {@code ArmourOption} line such as
 * {@code ArmourOption Hat=PlainHelmet Hat=FieldCap For=Feldgrau Bots=FieldTunic}.
 *
 * <p>
 * Players may combine the options of a uniform freely. Soldiers that dress themselves at random follow {@code Bots}.
 * </p>
 *
 * @param slot
 *            the slot it is worn in
 * @param piece
 *            the short name of the armour, or {@code none} for an empty slot
 * @param uniforms
 *            the variants and sets it can be worn with; empty for all of them
 * @param bots
 *            whether soldiers may pick it on their own
 * @param botsWith
 *            the pieces of other slots of which such a soldier must wear one; empty for no condition
 * @param provider
 *            the content pack that defines the class, which resolves the piece
 */
public record ArmourOption(EquipmentSlot slot, String piece, List<String> uniforms, boolean bots, List<String> botsWith, @Nullable IContentProvider provider)
{
    private static final String KEY_FOR = "For";
    private static final String KEY_BOTS = "Bots";

    static List<ArmourOption> read(TypeFile file)
    {
        List<ArmourOption> options = new ArrayList<>();
        for (String[] values : readValuesInLines("ArmourOption", file, 1).orElse(List.of()))
        {
            // The conditions hold for every piece of the line, wherever they stand in it.
            List<String> uniforms = names(condition(values, KEY_FOR));
            String rule = condition(values, KEY_BOTS);
            boolean bots = !"false".equalsIgnoreCase(rule);
            List<String> botsWith = !bots || "true".equalsIgnoreCase(rule) ? List.of() : names(rule);
            for (String entry : values)
            {
                String key = StringUtils.substringBefore(entry, "=");
                String piece = StringUtils.substringAfter(entry, "=");
                EquipmentSlot slot = ArmourVariants.slot(key);
                if (KEY_FOR.equalsIgnoreCase(key) || KEY_BOTS.equalsIgnoreCase(key))
                    continue;
                if (slot == null || piece.isBlank() || piece.indexOf(ArmourVariants.PIECE_SEPARATOR) >= 0)
                    FlansLog.log.warn("Unknown entry '{}' of an ArmourOption in {}", entry, file.getName());
                else
                    options.add(new ArmourOption(slot, piece, uniforms, bots, botsWith, file.getContentPack()));
            }
        }
        return List.copyOf(options);
    }

    private static String condition(String[] values, String key)
    {
        return Arrays.stream(values).filter(entry -> key.equalsIgnoreCase(StringUtils.substringBefore(entry, "="))).map(entry -> StringUtils.substringAfter(entry, "=")).findFirst().orElse("");
    }

    private static List<String> names(String list)
    {
        return List.of(StringUtils.split(list, ','));
    }

    /** @param variant the variant worn, or null for a class without variants */
    boolean fits(@Nullable ArmourVariant variant)
    {
        return fits(uniforms, variant);
    }

    /** Whether a variant is one of the uniforms named, by its own name or that of its set; no names stand for all. */
    static boolean fits(List<String> uniforms, @Nullable ArmourVariant variant)
    {
        return uniforms.isEmpty() || variant != null && uniforms.stream().anyMatch(name -> name.equalsIgnoreCase(variant.name()) || name.equalsIgnoreCase(variant.set()));
    }

    public boolean leavesEmpty()
    {
        return ArmourVariants.NONE.equalsIgnoreCase(piece);
    }

    public boolean isAllowed(Predicate<InfoType> allowed)
    {
        return leavesEmpty() || JetpackAttachment.getLoadoutTypes(piece, provider).stream().allMatch(allowed);
    }

    /** @return a new stack, empty for {@code none} */
    public ItemStack createStack()
    {
        return leavesEmpty() ? ItemStack.EMPTY : JetpackAttachment.createLoadoutArmor(piece, provider);
    }
}
