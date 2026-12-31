package com.flansmodultimate.common.cartridge;

import lombok.Getter;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The generic cartridges of the mod, one per caliber in its ordinary service load. Ammunition names the one it is
 * made of with {@code Cartridge <key>}, normally through the built-in bullet categories.
 */
@Getter
public enum EnumCartridge
{
    C_4_6X30("4.6x30mm", "4.6x30mm HK", 16),
    C_5_45X39("5.45x39mm", "5.45x39mm", 12),
    C_5_56X45("5.56x45mm", "5.56x45mm NATO", 12),
    C_5_7X28("5.7x28mm", "5.7x28mm FN", 16),
    C_5_8X42("5.8x42mm", "5.8x42mm", 12),
    C_6_5X50SR("6.5x50mmSR", "6.5x50mmSR Arisaka", 8),
    C_7_5X54("7.5x54mm", "7.5x54mm French", 8),
    C_7_62X25("7.62x25mm", "7.62x25mm Tokarev", 16),
    C_7_62X33("7.62x33mm", ".30 Carbine", 12),
    C_7_62X39("7.62x39mm", "7.62x39mm", 12),
    C_7_62X51("7.62x51mm", "7.62x51mm NATO", 8),
    C_7_62X54R("7.62x54mmR", "7.62x54mmR", 8),
    C_7_62X63("7.62x63mm", ".30-06 Springfield", 8),
    C_7_62X67("7.62x67mm", ".300 Winchester Magnum", 8),
    C_7_63X25("7.63x25mm", "7.63x25mm Mauser", 16),
    C_7_65X17("7.65x17mm", ".32 ACP", 16),
    C_7_7X56R("7.7x56mmR", ".303 British", 8),
    C_7_7X58("7.7x58mm", "7.7x58mm Arisaka", 8),
    C_7_92X33("7.92x33mm", "7.92x33mm Kurz", 12),
    C_7_92X57("7.92x57mm", "7.92x57mm Mauser", 8),
    C_8X22("8x22mm", "8x22mm Nambu", 16),
    C_8X50R_LEBEL("8x50mmR-Lebel", "8x50mmR Lebel", 8),
    C_8_6X70("8.6x70mm", ".338 Lapua Magnum", 8),
    C_9X18("9x18mm", "9x18mm Makarov", 16),
    C_9X19("9x19mm", "9x19mm Parabellum", 16),
    C_9X33R("9x33mmR", ".357 Magnum", 16),
    C_9X39("9x39mm", "9x39mm", 12),
    C_10X22("10x22mm", ".40 S&W", 16),
    C_10_36X77("10.36x77mm", ".408 CheyTac", 8),
    C_10_9X33R("10.9x33mmR", ".44 Magnum", 16),
    C_11_43X23("11.43x23mm", ".45 ACP", 16),
    C_12_7X33RB("12.7x33mmRB", ".50 Action Express", 16),
    C_12_7X99("12.7x99mm", ".50 BMG", 4),
    C_12_7X108("12.7x108mm", "12.7x108mm", 4),
    C_14_5X114("14.5x114mm", "14.5x114mm", 4),
    C_18_5X70R("18.5x70mmR", "12 Gauge 00 Buckshot", 8);

    private static final Map<String, EnumCartridge> BY_KEY = new HashMap<>();

    static
    {
        Arrays.stream(values()).forEach(cartridge -> BY_KEY.put(normalize(cartridge.key), cartridge));
    }

    /** The name used in definitions and categories; matched case-insensitively. */
    private final String key;
    /** The usual name of the cartridge, the same in every language. */
    private final String displayName;
    /** How many are made at the ammo bench from one set of materials; larger cartridges need more of them. */
    private final int batchSize;
    private final String itemId;
    /** Length of the empty case in blocks, which are metres: the second number of the caliber, in millimetres. */
    private final float caseLength;

    EnumCartridge(String key, String displayName, int batchSize)
    {
        this.key = key;
        this.displayName = displayName;
        this.batchSize = batchSize;
        this.itemId = "cartridge_" + key.toLowerCase(Locale.ROOT).replace('.', '_').replace('-', '_');
        this.caseLength = readCaseLength(key);
    }

    private static float readCaseLength(String key)
    {
        // Enum constants are built before the static fields of their class, so the pattern cannot be one of them.
        Matcher matcher = Pattern.compile("x(\\d+)").matcher(key);
        if (!matcher.find())
            throw new IllegalArgumentException("No case length in " + key);
        return Integer.parseInt(matcher.group(1)) / 1000F;
    }

    public static Optional<EnumCartridge> byKey(String key)
    {
        return Optional.ofNullable(BY_KEY.get(normalize(key)));
    }

    private static String normalize(String key)
    {
        return key.trim().toLowerCase(Locale.ROOT);
    }
}
