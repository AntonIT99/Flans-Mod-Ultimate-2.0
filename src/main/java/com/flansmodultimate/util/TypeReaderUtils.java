package com.flansmodultimate.util;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.ContentLoadingConfig;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public class TypeReaderUtils
{
    private static final String A_FLOAT = "a float";
    private static final String A_BOOLEAN = "a boolean";
    private static final String FLOAT_VALUES_USAGE = "<float values>";
    private static final String KEY_SHORT_NAME = "ShortName";
    private static final String INVALID_PATH_PREFIX = "Invalid path in pack: ";
    private static final String INVALID_PATH_SUFFIX = ", ignoring";
    private static final Pattern LEADING_INTEGER = Pattern.compile("^[+-]?\\d+");
    private static final Pattern LEADING_DECIMAL = Pattern.compile("^[+-]?(\\d+(\\.\\d*)?|\\.\\d+)");
    private static final Pattern NUMBER_THEN_NAME = Pattern.compile("([+-]?\\d+(?:\\.\\d*)?)([A-Za-z]\\S*)");
    private static final Pattern PLAIN_NUMBER = Pattern.compile("[+-]?(\\d+(\\.\\d*)?|\\.\\d+)");
    private static final Set<String> TRUE_TYPOS = Set.of("ture", "treu", "tru");
    private static final Set<String> FALSE_TYPOS = Set.of("flase", "fasle", "fales", "flse", "fals", "faslse");
    /** Words established packs write in place of true and false for a switch. */
    private static final Set<String> TRUE_WORDS = Set.of("yes", "on", "enabled", "enable");
    private static final Set<String> FALSE_WORDS = Set.of("no", "off", "none", "null", "disabled", "disable");

    private TypeReaderUtils()
    {}

    public static boolean hasValueForConfigField(String key, TypeFile file)
    {
        if (file.hasConfigLine(key))
        {
            return file.getConfigLines(key).stream().anyMatch(StringUtils::isNotBlank);
        }
        return false;
    }

    public static boolean hasConfigFieldWithoutValue(String key, TypeFile file)
    {
        if (file.hasConfigLine(key))
        {
            return file.getConfigLines(key).stream().noneMatch(StringUtils::isNotBlank);
        }
        return false;
    }

    public static boolean readFieldWithOptionalValue(String key, boolean defaultValue, TypeFile file)
    {
        if (hasConfigFieldWithoutValue(key, file))
            return true;
        else if (file.hasConfigLine(key))
            return readValue(key, defaultValue, file);
        else
            return defaultValue;
    }

    public static String readValue(String key, String defaultValue, TypeFile file)
    {
        if (file.hasConfigLine(key))
        {
            List<String> lines = file.getConfigLines(key);

            if (!lines.isEmpty())
            {
                // Priority to the last line
                String line = lastNonNull(lines);
                if (line != null)
                {
                    String[] split = splitValues(line);
                    if (split.length == 0)
                    {
                        logRecoverable(incorrectFormat(key, "<single value>"), file);
                        return defaultValue;
                    }
                    if (split.length > 1 && key.equalsIgnoreCase(split[0]))
                    {
                        logRecoverable("Incorrect format for '" + key + "': the key is repeated before its value", file);
                        split = Arrays.copyOfRange(split, 1, split.length);
                    }
                    if (split.length > 1)
                    {
                        // Keeping only the first word of a name would give unrelated items the same identifier.
                        String value = KEY_SHORT_NAME.equalsIgnoreCase(key) ? String.join(StringUtils.EMPTY, split) : split[0];
                        logRecoverable("Incorrect format for '" + key + "': expected one value but found " + split.length + "; using '" + value + "'", file);
                        return value;
                    }
                    return split[0];
                }
                else
                {
                    // A key without a value carries no data and is equivalent to omitting it.
                    logRecoverable(incorrectFormat(key, "<single value>"), file);
                }
            }
        }
        return defaultValue;
    }

    public static int readValue(String key, int defaultValue, TypeFile file)
    {
        Integer value = readInteger(key, file);
        return value != null ? value : defaultValue;
    }

    @Nullable
    public static Integer readInteger(String key, TypeFile file)
    {
        String strValue = readValue(key, null, file);
        if (strValue != null)
        {
            try
            {
                return Integer.parseInt(strValue);
            }
            catch (NumberFormatException e)
            {
                Integer recovered = recoverInteger(strValue);
                if (recovered != null)
                    logRecoverable(recoveredValue(key, strValue, recovered), file);
                else
                    logError(incorrectFormatWrongType(key, strValue, "an integer"), file);
                return recovered;
            }
        }
        return null;
    }

    public static float readValue(String key, float defaultValue, TypeFile file)
    {
        Float value = readFloat(key, file);
        return value != null ? value : defaultValue;
    }

    @Nullable
    public static Float readFloat(String key, TypeFile file)
    {
        String strValue = readValue(key, null, file);
        if (strValue != null)
        {
            try
            {
                return Float.parseFloat(strValue);
            }
            catch (NumberFormatException e)
            {
                Double recovered = recoverDecimal(strValue, key, file);
                return recovered != null ? recovered.floatValue() : null;
            }
        }
        return null;
    }

    public static double readValue(String key, double defaultValue, TypeFile file)
    {
        Double value = readDouble(key, file);
        return value != null ? value : defaultValue;
    }

    @Nullable
    public static Double readDouble(String key, TypeFile file)
    {
        String strValue = readValue(key, null, file);
        if (strValue != null)
        {
            try
            {
                return Double.parseDouble(strValue);
            }
            catch (NumberFormatException e)
            {
                return recoverDecimal(strValue, key, file);
            }
        }
        return null;
    }

    public static boolean readValue(String key, boolean defaultValue, TypeFile file)
    {
        Boolean value = readBoolean(key, file);
        return value != null ? value : defaultValue;
    }

    @Nullable
    public static Boolean readBoolean(String key, TypeFile file)
    {
        String strValue = readValue(key, null, file);
        if (strValue != null)
        {
            strValue = strValue.equals("1") ? Boolean.TRUE.toString() : strValue;
            strValue = strValue.equals("0") ? Boolean.FALSE.toString() : strValue;
            if (!Boolean.TRUE.toString().equalsIgnoreCase(strValue) && !Boolean.FALSE.toString().equalsIgnoreCase(strValue))
            {
                Boolean recovered = recoverBoolean(strValue);
                if (recovered != null)
                    logRecoverable(recoveredValue(key, strValue, recovered), file);
                else
                    logError(incorrectFormatWrongType(key, strValue, A_BOOLEAN), file);
                return recovered;
            }
            return Boolean.parseBoolean(strValue);
        }
        return null;
    }

    public static <E extends Enum<E>> E readValue(String key, E defaultValue, Class<E> enumType, TypeFile file)
    {
        String strValue = readValue(key, null, file);
        if (strValue != null)
        {
            try
            {
                // Exact: case-sensitive (fast path)
                return Enum.valueOf(enumType, strValue.toUpperCase(Locale.ROOT));
            }
            catch (IllegalArgumentException ignored)
            {
                // Fallback: case-insensitive
                for (E enumValue : enumType.getEnumConstants())
                {
                    if (enumValue.toString().equalsIgnoreCase(strValue))
                        return enumValue;
                }
                String allowed = Arrays.stream(enumType.getEnumConstants()).map(Enum::toString).collect(Collectors.joining(", "));
                logError(incorrectFormatWrongType(key, strValue, "one of: " + allowed), file);
            }
        }
        return defaultValue;
    }

    public static Vector3f readVector(String key, Vector3f defaultValue, TypeFile file)
    {
        String strValue = readValues(key, null, file);
        if (strValue != null)
        {
            try
            {
                return parseVectorValue(strValue);
            }
            catch (Exception ex)
            {
                logError(incorrectFormat(key, "<vector value: [float float float]>"), file);
            }
        }
        return defaultValue;
    }

    @Nullable
    public static Vector3f readVector(String key, TypeFile file)
    {
        String strValue = readValues(key, null, file);
        if (strValue != null)
        {
            try
            {
                return parseVectorValue(strValue);
            }
            catch (Exception ex)
            {
                logError(incorrectFormat(key, "<vector value: [float float float]>"), file);
            }
        }
        return null;
    }

    private static Vector3f parseVectorValue(String raw)
    {
        String value = raw.trim();
        int comment = value.indexOf("//");
        if (comment >= 0)
            value = value.substring(0, comment).trim();
        if (value.startsWith("="))
            value = value.substring(1).trim();
        value = value.replace('[', ' ').replace(']', ' ').replace('(', ' ').replace(')', ' ').trim();

        String[] split = value.split("\\s+");
        if (split.length == 3)
            return new Vector3f(parseVectorComponent(split[0]), parseVectorComponent(split[1]), parseVectorComponent(split[2]));

        // Compact legacy vectors commonly use commas as separators, e.g.
        // "1,2,3". Decimal commas remain supported when whitespace already
        // made the three components unambiguous.
        split = value.replace(',', ' ').trim().split("\\s+");
        if (split.length != 3)
            throw new IllegalArgumentException("Expected exactly three vector components");
        return new Vector3f(Float.parseFloat(split[0]), Float.parseFloat(split[1]), Float.parseFloat(split[2]));
    }

    private static float parseVectorComponent(String raw)
    {
        String value = raw.trim();

        int start = 0;
        int end = value.length();

        while (start < end && value.charAt(start) == ',')
            start++;
        while (end > start && value.charAt(end - 1) == ',')
            end--;

        value = value.substring(start, end);

        int comma = value.indexOf(',');
        if (comma >= 0 && comma == value.lastIndexOf(',') && value.indexOf('.') < 0)
        {
            value = value.replace(',', '.');
        }

        try
        {
            return Float.parseFloat(value);
        }
        catch (NumberFormatException exception)
        {
            Double recovered = recoverDecimal(value);
            if (recovered == null)
                throw exception;
            logRecoverable("vector '" + raw + "': reading it as " + recovered);
            return recovered.floatValue();
        }
    }

    public static String readValues(String key, String defaultValue, TypeFile file)
    {
        if (file.hasConfigLine(key))
        {
            List<String> lines = file.getConfigLines(key);

            if (!lines.isEmpty())
            {
                // Priority to the last line
                String line = lastNonNull(lines);
                if (line != null)
                    return line;
                else
                    logRecoverable(incorrectFormat(key, "<values separated by whitespaces>"), file);
            }

        }
        return defaultValue;
    }

    public static String[] readValues(String key, TypeFile file)
    {
        return Optional.ofNullable(readValues(key, null, file)).map(TypeReaderUtils::splitValues).orElse(new String[0]);
    }

    public static Optional<String[]> readValues(String key, TypeFile file, int minNumExpectedValues)
    {
        String[] values = readValues(key, file);
        if (values.length < minNumExpectedValues)
        {
            if (values.length > 0)
                logError(incorrectFormatWrongNumberOfValues(key, values, minNumExpectedValues), file);
            return Optional.empty();
        }
        return Optional.of(values);
    }

    public static Optional<int[]> readIntValues(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValues(key, file, minNumExpectedValues).map(values ->
        {
            int[] result = new int[values.length];

            for (int i = 0; i < values.length; i++)
            {
                try
                {
                    result[i] = Integer.parseInt(values[i]);
                }
                catch (NumberFormatException e)
                {
                    logError(incorrectFormat(key, "<integer values>"), file);
                    return null;
                }
            }
            return result;
        });
    }

    public static Optional<float[]> readFloatValues(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValues(key, file, minNumExpectedValues).map(values ->
        {
            float[] result = new float[values.length];

            for (int i = 0; i < values.length; i++)
            {
                try
                {
                    result[i] = Float.parseFloat(values[i]);
                }
                catch (NumberFormatException e)
                {
                    logError(incorrectFormat(key, FLOAT_VALUES_USAGE), file);
                    return null;
                }
            }
            return result;
        });
    }

    public static Optional<double[]> readDoubleValues(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValues(key, file, minNumExpectedValues).map(values ->
        {
            double[] result = new double[values.length];

            for (int i = 0; i < values.length; i++)
            {
                try
                {
                    result[i] = Float.parseFloat(values[i]);
                }
                catch (NumberFormatException e)
                {
                    logError(incorrectFormat(key, FLOAT_VALUES_USAGE), file);
                    return null;
                }
            }
            return result;
        });
    }

    public static Optional<boolean[]> readBooleanValues(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValues(key, file, minNumExpectedValues).map(values ->
        {
            boolean[] result = new boolean[values.length];

            for (int i = 0; i < values.length; i++)
            {
                values[i] = values[i].equals("1") ? Boolean.TRUE.toString() : values[i];
                values[i] = values[i].equals("0") ? Boolean.FALSE.toString() : values[i];
                if (!values[i].equalsIgnoreCase(Boolean.TRUE.toString()) && !values[i].equalsIgnoreCase(Boolean.FALSE.toString()))
                {
                    logError(incorrectFormatWrongType(key, "... " + values[i] + " ...", A_BOOLEAN), file);
                    return null;
                }
                result[i] = Boolean.parseBoolean(values[i]);
            }
            return result;
        });
    }

    @Unmodifiable
    public static List<String> readValuesToList(String key, TypeFile file)
    {
        return Arrays.stream(readValues(key, file)).toList();
    }

    public static Optional<List<String>> readLines(String key, TypeFile file)
    {
        if (file.hasConfigLine(key))
        {
            List<String> lines = file.getConfigLines(key);
            if (!lines.isEmpty())
                return Optional.of(lines);

        }
        return Optional.empty();
    }

    public static Optional<List<String[]>> readValuesInLines(String key, TypeFile file)
    {
        return readLines(key, file).map(lines -> lines.stream().map(TypeReaderUtils::splitValues).toList());
    }

    public static Optional<List<String[]>> readValuesInLines(String key, TypeFile file, int minNumExpectedValues)
    {
        return readLines(key, file).map(lines -> lines.stream().map(TypeReaderUtils::splitValues).filter(split ->
        {
            if (split.length < minNumExpectedValues)
            {
                // A key without values carries no data and is equivalent to omitting the line.
                if (split.length == 0)
                    logRecoverable(incorrectFormat(key, "<values separated by whitespaces>"), file);
                else
                    logError(incorrectFormatWrongNumberOfValues(key, split, minNumExpectedValues), file);
                return false;
            }
            return true;
        }).toList());
    }

    /**
     * Tokenizes a legacy config value while preserving bracketed vectors and
     * discarding inline comments. Type files historically mix "[x y z]" and
     * "x y z" syntax, so a plain whitespace split is not sufficient.
     */
    static String[] splitValues(@Nullable String raw)
    {
        return tokenize(raw, () -> logRecoverable("value '" + raw + "': repaired mistyped vector brackets"));
    }

    /**
     * @param onBracketRepair
     *            notified for each mistyped vector bracket the tokenizer repairs
     */
    static String[] tokenize(@Nullable String raw, Runnable onBracketRepair)
    {
        if (StringUtils.isBlank(raw))
            return new String[0];

        String value = raw.trim();
        if (value.startsWith("="))
            value = value.substring(1).trim();

        List<String> tokens = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        int bracketDepth = 0;
        char quote = 0;
        for (int i = 0; i < value.length(); i++)
        {
            char c = value.charAt(i);
            if (quote != 0)
            {
                if (c == quote)
                    quote = 0;
                else
                    token.append(c);
                continue;
            }
            // Apostrophes are common inside legacy projectile names such as
            // Pzgr.L'Spur. They are only quoting delimiters when they begin a
            // value, not when they occur inside an unquoted token.
            if ((c == '\'' || c == '"') && bracketDepth == 0 && token.isEmpty())
            {
                quote = c;
                continue;
            }
            if (c == '/' && i + 1 < value.length() && value.charAt(i + 1) == '/' && bracketDepth == 0)
                break;
            // Some long-lived content packs omit the closing ']' before the
            // next vector. Legacy tokenization still treated those as separate
            // comma vectors, so recover that unambiguous form here as well.
            if (c == '[' && bracketDepth > 0)
            {
                String completedToken = token.toString().trim();
                // A lone opening bracket is a doubled "[[" rather than an unclosed vector.
                if ("[".equals(completedToken))
                    onBracketRepair.run();
                else if (!completedToken.isEmpty())
                    tokens.add(completedToken);
                token.setLength(0);
                bracketDepth = 0;
            }
            if (c == '[' || c == '(' || c == '{')
                bracketDepth++;
            else if (c == ']' || c == ')' || c == '}')
                bracketDepth = Math.max(0, bracketDepth - 1);

            if (Character.isWhitespace(c) && bracketDepth == 0)
            {
                if (!token.isEmpty())
                {
                    tokens.add(token.toString());
                    token.setLength(0);
                }
            }
            else
            {
                token.append(c);
                // Adjacent vectors sometimes lack the whitespace between them.
                if (c == ']' && bracketDepth == 0 && i + 1 < value.length() && value.charAt(i + 1) == '[')
                {
                    tokens.add(token.toString());
                    token.setLength(0);
                    onBracketRepair.run();
                }
            }
        }
        if (!token.isEmpty())
            tokens.add(token.toString());
        return tokens.toArray(String[]::new);
    }

    public static Optional<List<int[]>> readIntValuesInLines(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValuesInLines(key, file, minNumExpectedValues).map(lines -> lines.stream().map(values ->
        {
            int[] result = new int[values.length];

            for (int i = 0; i < values.length; i++)
            {
                try
                {
                    result[i] = Integer.parseInt(values[i]);
                }
                catch (NumberFormatException e)
                {
                    logError(incorrectFormat(key, "<integer values>"), file);
                    return null;
                }
            }
            return result;
        }).toList());
    }

    public static Optional<List<float[]>> readFloatValuesInLines(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValuesInLines(key, file, minNumExpectedValues).map(lines -> lines.stream().map(values ->
        {
            float[] result = new float[values.length];

            for (int i = 0; i < values.length; i++)
            {
                try
                {
                    result[i] = Float.parseFloat(values[i]);
                }
                catch (NumberFormatException e)
                {
                    logError(incorrectFormat(key, FLOAT_VALUES_USAGE), file);
                    return null;
                }
            }
            return result;
        }).toList());
    }

    public static Optional<List<double[]>> readDoubleValuesInLines(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValuesInLines(key, file, minNumExpectedValues).map(lines -> lines.stream().map(values ->
        {
            double[] result = new double[values.length];

            for (int i = 0; i < values.length; i++)
            {
                try
                {
                    result[i] = Float.parseFloat(values[i]);
                }
                catch (NumberFormatException e)
                {
                    logError(incorrectFormat(key, FLOAT_VALUES_USAGE), file);
                    return null;
                }
            }
            return result;
        }).toList());
    }

    public static Optional<List<boolean[]>> readBooleanValuesInLines(String key, TypeFile file, int minNumExpectedValues)
    {
        return readValuesInLines(key, file, minNumExpectedValues).map(lines -> lines.stream().map(values ->
        {
            boolean[] result = new boolean[values.length];

            for (int i = 0; i < values.length; i++)
            {
                values[i] = values[i].equals("1") ? Boolean.TRUE.toString() : values[i];
                values[i] = values[i].equals("0") ? Boolean.FALSE.toString() : values[i];
                if (!values[i].equalsIgnoreCase(Boolean.TRUE.toString()) && !values[i].equalsIgnoreCase(Boolean.FALSE.toString()))
                {
                    logError(incorrectFormatWrongType(key, "... " + values[i] + " ...", A_BOOLEAN), file);
                    return null;
                }
                result[i] = Boolean.parseBoolean(values[i]);
            }
            return result;
        }).toList());
    }

    @Nullable
    private static String lastNonNull(List<String> list)
    {
        return IntStream.iterate(list.size() - 1, i -> i >= 0, i -> i - 1).mapToObj(list::get).filter(StringUtils::isNotBlank).findFirst().orElse(null);
    }

    /** Whether a vanilla invalid path message concerns a content pack file the mod reads directly rather than as a resource. */
    public static boolean isDirectlyReadPackFileMessage(String message)
    {
        return message.startsWith(INVALID_PATH_PREFIX) && message.endsWith(INVALID_PATH_SUFFIX)
            && isDirectlyReadPackFile(message.substring(INVALID_PATH_PREFIX.length(), message.length() - INVALID_PATH_SUFFIX.length()));
    }

    /** Whether a resource location, such as "flansmod:animations/AUGReload.json", names a content pack file the mod reads directly rather than as a resource. */
    public static boolean isDirectlyReadPackFile(String location)
    {
        return location.startsWith("flansmod:animations/") || (location.startsWith("flansmod:models/") && location.endsWith(".obj"));
    }

    /** Separates a number and a name missing the space between them, such as "-0leftWing", or returns null for anything else. */
    public static String @Nullable [] splitNumberThenName(String raw)
    {
        Matcher matcher = NUMBER_THEN_NAME.matcher(raw);
        return matcher.matches() ? new String[]{matcher.group(1), matcher.group(2)} : null;
    }

    /** Whether a value is only a number, for keys whose meaning depends on the form of their value. */
    public static boolean isPlainNumber(@Nullable String raw)
    {
        return raw != null && PLAIN_NUMBER.matcher(raw.trim()).matches();
    }

    /** Reads the integer a mistyped value such as "80s" clearly starts with, or null when it has none. */
    @Nullable
    public static Integer recoverInteger(String raw)
    {
        if (meansNoAmount(raw))
            return 0;
        Matcher matcher = LEADING_INTEGER.matcher(raw.trim());
        if (!matcher.find())
            return null;
        try
        {
            return Integer.valueOf(matcher.group());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    /** Reads a decimal comma, or the number a mistyped value such as "1.75.2" clearly starts with; null when it has none. */
    @Nullable
    public static Double recoverDecimal(String raw)
    {
        if (meansNoAmount(raw))
            return 0D;
        String value = raw.trim();
        if (value.indexOf('.') < 0)
            value = value.replace(',', '.');
        Matcher matcher = LEADING_DECIMAL.matcher(value);
        return matcher.find() ? Double.valueOf(matcher.group()) : null;
    }

    /** Whether a value names the absence of an amount, which established packs write where a number belongs. */
    private static boolean meansNoAmount(@Nullable String raw)
    {
        return raw != null && FALSE_WORDS.contains(raw.trim().toLowerCase(Locale.ROOT));
    }

    /** Reads common misspellings of true and false, or returns null for anything else. */
    @Nullable
    public static Boolean recoverBoolean(String raw)
    {
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("true") || TRUE_TYPOS.contains(value) || TRUE_WORDS.contains(value))
            return Boolean.TRUE;
        if (value.startsWith("false") || FALSE_TYPOS.contains(value) || FALSE_WORDS.contains(value))
            return Boolean.FALSE;
        // Some packs write the 0 and 1 the parser accepts as decimals, e.g. "NegateFallDamage 1.0", and some
        // write a count or a strength where the field only switches the behaviour on, e.g. "DistortSound 9".
        // A fraction is neither, so it stays unrecognized rather than becoming a guess.
        try
        {
            double number = Double.parseDouble(value);
            if (number == 0D)
                return Boolean.FALSE;
            if (Double.isFinite(number) && number == Math.rint(number))
                return Boolean.TRUE;
        }
        catch (NumberFormatException ignored)
        {
            // Not a number either.
        }
        return null;
    }

    @Nullable
    private static Double recoverDecimal(String raw, String key, TypeFile file)
    {
        Double recovered = recoverDecimal(raw);
        if (recovered != null)
            logRecoverable(recoveredValue(key, raw, recovered), file);
        else
            logError(incorrectFormatWrongType(key, raw, A_FLOAT), file);
        return recovered;
    }

    private static String recoveredValue(String key, String raw, Object recovered)
    {
        return String.format("Incorrect format for '%s %s': using '%s'", key, raw, recovered);
    }

    /** Reports an issue the parser repaired or could ignore without side effects. */
    public static void logRecoverable(String s, TypeFile file)
    {
        logRecoverable(String.format("%s/%s/%s: %s", file.getContentPack().getName(), file.getType().getConfigFolderName(), file.getName(), s));
    }

    /** Reports a recovered issue where the parser has no file context. */
    public static void logRecoverable(String s)
    {
        if (ContentLoadingConfig.isShowAllParsingIssuesInErrorLog())
            FlansLog.log.error("Error in {}", s);
        else
            FlansLog.log.debug("Recovered parsing issue in {}", s);
    }

    public static void logError(String s, TypeFile file)
    {
        FlansLog.log.error("Error in {}/{}/{}: {}", file.getContentPack().getName(), file.getType().getConfigFolderName(), file.getName(), s);
    }

    public static void logError(String s, TypeFile file, Exception exception)
    {
        FlansLog.log.error("Error in {}/{}/{}: {}", file.getContentPack().getName(), file.getType().getConfigFolderName(), file.getName(), s, exception);
    }

    private static String incorrectFormat(String key, String valuePattern)
    {
        return String.format("Incorrect format for '%s': Should be '%s %s'", key, key, valuePattern);
    }

    private static String incorrectFormatWrongType(String key, String value, String type)
    {
        return String.format("Incorrect format for '%s %s': Not %s", key, value, type);
    }

    private static String incorrectFormatWrongNumberOfValues(String key, String[] values, int minNumExpectedValues)
    {
        return String.format("Incorrect format for '%s %s': Expected at least %d values separated by whitespaces", key, String.join(StringUtils.SPACE, values), minNumExpectedValues);
    }
}
