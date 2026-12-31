package com.flansmodultimate.common.species;

import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * How someone looks within their species, besides the skin: a male or a female body, a little shorter or taller than others, and
 * what they picked of the options the species has, such as hair and clothes. An option that is not named is as the species has it
 * by default.
 *
 * @param female
 *            whether the body is a female one
 * @param size
 *            how much taller than the species usually is, in percent; negative for shorter
 * @param options
 *            what was picked, by option group
 * @param texture
 *            the player skin they picked in place of one of the species, see {@link SkinTexture}, or an empty string for none
 */
public record SpeciesLook(boolean female, int size, Map<String, Pick> options, String texture)
{
    public static final SpeciesLook DEFAULT = new SpeciesLook(false, 0, Map.of());
    /** The entry that leaves a group out. */
    public static final String NONE = "none";
    /** How long the text of a look can be. */
    public static final int MAX_TEXT = 3072;

    static final int MAX_OPTIONS = 64;
    private static final String FEMALE_KEY = "female";
    private static final String SIZE_KEY = "size";
    private static final String TEXTURE_KEY = "texture";
    private static final char ENTRY_SEPARATOR = ',';
    private static final char VALUE_SEPARATOR = '=';
    private static final char COLOUR_SEPARATOR = '@';
    private static final Pattern NAME = Pattern.compile("[a-z0-9_:/.\\-]+");

    /**
     * What was picked in one group.
     *
     * @param name
     *            the entry, or {@link #NONE} for nothing
     * @param colour
     *            the name of the colour, or an empty string for the one the entry has by itself
     */
    public record Pick(String name, String colour)
    {
        public static final Pick NOTHING = new Pick(NONE, StringUtils.EMPTY);

        public Pick
        {
            name = name.toLowerCase(Locale.ROOT);
            colour = StringUtils.defaultString(colour).toLowerCase(Locale.ROOT);
        }

        public boolean isNothing()
        {
            return NONE.equals(name);
        }

        /** The pick {@link #text} stands for, or null when it is not written as one. */
        @Nullable
        public static Pick parse(String text)
        {
            Pick pick = new Pick(StringUtils.substringBefore(text, COLOUR_SEPARATOR), StringUtils.substringAfter(text, COLOUR_SEPARATOR));
            return NAME.matcher(pick.name).matches() && (pick.colour.isEmpty() || NAME.matcher(pick.colour).matches()) ? pick : null;
        }

        public String text()
        {
            return colour.isEmpty() ? name : name + COLOUR_SEPARATOR + colour;
        }
    }

    public SpeciesLook
    {
        // Sorted, so that equal looks are written the same way.
        options = options.isEmpty() ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(options));
        texture = SkinTexture.of(texture);
    }

    public SpeciesLook(boolean female, int size, Map<String, Pick> options)
    {
        this(female, size, options, StringUtils.EMPTY);
    }

    /** Whether a name can be written in the text of a look. */
    static boolean isName(String name)
    {
        return NAME.matcher(name).matches();
    }

    public boolean isDefault()
    {
        return !female && size == 0 && options.isEmpty() && texture.isEmpty();
    }

    /** The look {@link #text} stands for. What cannot be read is left out. */
    public static SpeciesLook parse(@Nullable String text)
    {
        if (StringUtils.isBlank(text) || text.length() > MAX_TEXT)
            return DEFAULT;
        boolean female = false;
        int size = 0;
        String texture = StringUtils.EMPTY;
        Map<String, Pick> options = new TreeMap<>();
        for (String entry : StringUtils.split(text, ENTRY_SEPARATOR))
        {
            String key = StringUtils.substringBefore(entry, VALUE_SEPARATOR).trim().toLowerCase(Locale.ROOT);
            String value = StringUtils.substringAfter(entry, VALUE_SEPARATOR).trim();
            if (key.equals(FEMALE_KEY))
                female = true;
            else if (key.equals(SIZE_KEY))
                size = parseSize(value);
            else if (key.equals(TEXTURE_KEY))
                texture = value;
            else if (options.size() < MAX_OPTIONS && isName(key))
            {
                Pick pick = Pick.parse(value);
                if (pick != null)
                    options.put(key, pick);
            }
        }
        return new SpeciesLook(female, size, options, texture);
    }

    private static int parseSize(String value)
    {
        try
        {
            return Integer.parseInt(value);
        }
        catch (NumberFormatException exception)
        {
            return 0;
        }
    }

    /** The look as one word, such as {@code female,size=-3,hair=long@brown}, or an empty string for the usual one. */
    public String text()
    {
        if (isDefault())
            return StringUtils.EMPTY;
        StringBuilder text = new StringBuilder();
        if (female)
            text.append(FEMALE_KEY);
        if (size != 0)
            append(text, SIZE_KEY, String.valueOf(size));
        options.forEach((group, pick) -> append(text, group, pick.text()));
        if (!texture.isEmpty())
            append(text, TEXTURE_KEY, SkinTexture.write(texture));
        return text.toString();
    }

    private static void append(StringBuilder text, String key, String value)
    {
        if (!text.isEmpty())
            text.append(ENTRY_SEPARATOR);
        text.append(key).append(VALUE_SEPARATOR).append(value);
    }

    /** What is painted on the skin and the model: everything but the size, the parts of other mods and another skin. */
    public SpeciesLook onlyPaint()
    {
        Map<String, Pick> kept = new TreeMap<>(options);
        kept.keySet().removeIf(group -> group.startsWith(SpeciesOptions.FOREIGN_PREFIX));
        return new SpeciesLook(female, 0, kept);
    }

    /**
     * Male or female, the size, and what is not painted on the skin: the parts of other mods and what is worn.
     *
     * @param worn
     *            tells the groups that have something to wear
     */
    public SpeciesLook withoutPaint(Predicate<String> worn)
    {
        if (options.isEmpty())
            return this;
        Map<String, Pick> kept = new TreeMap<>(options);
        kept.keySet().removeIf(group -> !group.startsWith(SpeciesOptions.FOREIGN_PREFIX) && !worn.test(group));
        return new SpeciesLook(female, size, kept, texture);
    }

    public SpeciesLook withFemale(boolean newFemale)
    {
        return new SpeciesLook(newFemale, size, options, texture);
    }

    public SpeciesLook withSize(int newSize)
    {
        return new SpeciesLook(female, newSize, options, texture);
    }

    /** The look with another player skin in place of one of the species, or without one for an empty string. */
    public SpeciesLook withTexture(String newTexture)
    {
        return new SpeciesLook(female, size, options, newTexture);
    }

    /**
     * The look with another pick in one group.
     *
     * @param pick
     *            what is picked, or null for what the species has by default
     */
    public SpeciesLook with(String group, @Nullable Pick pick)
    {
        Map<String, Pick> changed = new TreeMap<>(options);
        if (pick == null)
            changed.remove(group);
        else
            changed.put(group, pick);
        return new SpeciesLook(female, size, changed, texture);
    }
}
