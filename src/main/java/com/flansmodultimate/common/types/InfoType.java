package com.flansmodultimate.common.types;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.FlansModTextures;
import com.flansmodultimate.api.content.IContentType;
import com.flansmodultimate.common.eras.IssueDates;
import com.flansmodultimate.common.eras.ServicePeriod;
import com.flansmodultimate.common.eras.ServicePeriodReader;
import com.flansmodultimate.common.guns.AmmoOverrides;
import com.flansmodultimate.common.recipe.RecipeResolver;
import com.flansmodultimate.content.*;
import com.flansmodultimate.platform.PlatformEnvironment;
import com.flansmodultimate.platform.entity.EffectPlatform;
import com.flansmodultimate.util.*;
import lombok.*;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.regex.Pattern;

import static com.flansmodultimate.util.TypeReaderUtils.*;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class InfoType implements IContentType
{
    /** The value a sound key takes for no sound. An empty value means the same; see {@link #isNoSound}. */
    public static final String NO_SOUND = "None";
    private static final String KEY_RECIPE = "Recipe";
    private static final String KEY_SHAPELESS_RECIPE = "ShapelessRecipe";
    private static final String RECIPE_ROW_COMMENT = "//";
    private static final String MODEL_CLASS_PREFIX = ".Model";
    private static final String LOOT_POOL_NAME = "FlansMod";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /** A timer telling the mod when to play a sound again, paired with the sound it plays. */
    private record SoundTimer(String parameterName, Supplier<String> sound, IntSupplier length, IntConsumer applyLength)
    {}

    /** Populated while reading a type and cleared once the measured sound lengths have been applied. */
    private final List<SoundTimer> soundTimers = new ArrayList<>();

    @Getter
    private static final Map<String, InfoType> infoTypes = new HashMap<>();
    /** What the short names of definitions merged into others stand for now. */
    private static final Map<String, PaintedType> replacements = new HashMap<>();
    @Getter @Setter
    private static int totalDungeonChance = 0;
    private static final ThreadLocal<LootBuildContext> activeLootBuildContext = new ThreadLocal<>();
    private static boolean lootReflectionFailureLogged;

    @Getter
    protected String fileName;
    @Getter
    protected EnumType type;
    @Getter
    protected IContentProvider contentPack;
    @Getter
    protected String name = StringUtils.EMPTY;
    @Getter
    @Setter
    protected String originalShortName;
    /**
     * Unique name of an item-less type, assigned by its {@link ItemlessTypeRegistry} and differing
     * from {@link #originalShortName} only when two content packs picked the same shortname.
     * Types that have an item take their unique name from the item registry instead.
     */
    @Nullable
    protected String uniqueShortName;
    @Getter
    protected String icon;
    @Getter
    protected String description = StringUtils.EMPTY;
    /** Labjac Edition technology tier shown in the tooltip, or NaN when the pack gives none. */
    @Getter
    protected float tier = Float.NaN;
    @Getter
    protected String modelName;
    @Getter
    protected String modelClassName;
    protected String textureName;
    protected String overlayName;
    @Getter
    protected float modelScale = 1F;
    @Getter
    protected int colour = 0xFFFFFF;
    @Getter
    protected final List<String> recipeTokens = new ArrayList<>();
    @Getter
    protected final List<String> recipePattern = new ArrayList<>(3);
    @Getter
    protected char[][] recipeGrid = new char[3][3];
    @Getter
    protected int recipeOutput = 1;
    @Getter
    protected boolean shapeless;
    @Getter
    protected String smeltableFrom;
    /** If this is set to false, then this item cannot be dropped */
    @Getter
    protected boolean canDrop = true;
    /**
     * The probability that this item will appear in a dungeon chest.
     * Scaled so that each chest is likely to have a fixed number of Flan's Mod items.
     * Must be greater than or equal to 0, and should probably not exceed 100
     */
    @Getter
    protected int dungeonChance = 1;

    @Getter
    protected ResourceLocation texture;
    @Nullable
    protected ResourceLocation overlay;
    @Getter
    protected RenderOptions renderOptions = RenderOptions.DEFAULT;
    /**
     * If true, entities holding this item are not frustum culled, so oversized parts such as laser beams stay visible
     * when the holder itself is off-screen
     */
    @Getter
    protected boolean disableFrustumCulling;
    /**
     * When this type entered and left service, from its {@code IssueDate} and {@code RetirementDate}; {@code null} when
     * undated. A server override can replace it, so gameplay reads {@link IssueDates#periodOf} instead.
     */
    @Getter
    @Nullable
    protected ServicePeriod servicePeriod;

    public record RenderOptions(boolean translucentRendering, boolean additiveBlending, boolean disableCulling)
    {
        public static final RenderOptions DEFAULT = new RenderOptions(false, false, false);
    }

    /**
     * Reads the optional per-ammunition override keys and reports any malformed line
     * as an ordinary content warning. Shared by every weapon type that can fire.
     */
    protected AmmoOverrides readAmmoOverrides(TypeFile file)
    {
        AmmoOverrides.Result result = AmmoOverrides.read(file);
        for (String warning : result.warnings())
            TypeReaderUtils.logError(warning, file);
        return result.overrides();
    }

    /**
     * The name this type is uniquely reachable under across every loaded content pack. It equals
     * {@link #getOriginalShortName()} unless another pack claimed that shortname first, in which
     * case this carries the {@code _2} alias. Always prefer it over the original shortname when
     * storing an identifier in a save, a packet or a command.
     */
    public String getShortName()
    {
        if (type != null && type.isHasItem())
            return Objects.requireNonNull(ContentManager.getShortnameReferences().get(contentPack).get(originalShortName)).get();
        return uniqueShortName != null ? uniqueShortName : originalShortName;
    }

    /** Item and block keys retain their registered aliases and existing resource-pack translations. */
    @Override
    public String getNameTranslationKey()
    {
        if (type == null || StringUtils.isBlank(originalShortName))
            return StringUtils.EMPTY;
        if (type.isHasBlock())
            return "block.flansmod." + getShortName();
        if (type.isHasItem())
            return "item.flansmod." + getShortName();
        return type.getIdentifier() + ".flansmod." + originalShortName.toLowerCase(Locale.ROOT);
    }

    @Override
    @Nullable
    public Item getItem()
    {
        if (type == null || !type.isHasItem())
            return null;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, getShortName()));
        return item == Items.AIR ? null : item;
    }

    /**
     * Whether an entity holding this stack must skip frustum culling
     */
    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    public boolean isFrustumCullingDisabled(ItemStack stack)
    {
        return disableFrustumCulling;
    }

    public Optional<ResourceLocation> getOverlay()
    {
        return Optional.ofNullable(overlay);
    }

    @Override
    public String toString()
    {
        return String.format("%s item '%s' [%s] in [%s]", type, originalShortName, fileName, contentPack.getName());
    }

    public void onItemRegistration(String registeredItemId)
    {
        infoTypes.put(registeredItemId, this);
    }

    public void load(TypeFile file)
    {
        fileName = file.getName();
        contentPack = file.getContentPack();
        type = file.getType();
        read(file);
        // Few types read their lines in order, and the others need none of them split.
        if (readsLinesInOrder())
        {
            List<String> lines = file.getLines();
            for (int i = 0; i < lines.size(); i++)
            {
                String[] split = WHITESPACE.split(lines.get(i));
                readLine(split, i, file);
            }
        }
        if (PlatformEnvironment.isClient())
            readClient(file);
    }

    protected void read(TypeFile file)
    {
        name = readValues("Name", name, file);
        originalShortName = readResource("ShortName", originalShortName, file);
        description = readValues("Descriptions", description, file);
        description = readValues("Description", description, file);
        float authoredTier = readValue("Tier", tier, file);
        tier = Float.isFinite(authoredTier) ? authoredTier : Float.NaN;
        icon = readResource("Icon", icon, file);
        textureName = readResource("Texture", textureName, file);
        overlayName = readResource("Overlay", overlayName, file);
        modelName = readValue("Model", modelName, file);
        modelScale = readValue("ModelScale", modelScale, file);
        boolean translucentRendering = readValue("TranslucentRendering", false, file);
        boolean additiveBlending = readValue("AdditiveBlending", false, file);
        boolean disableCulling = readValue("DisableCulling", false, file);
        renderOptions = new RenderOptions(translucentRendering, additiveBlending, disableCulling);
        disableFrustumCulling = readValue("DisableFrustumCulling", disableFrustumCulling, file);

        dungeonChance = readValue("DungeonProbability", dungeonChance, file);
        dungeonChance = readValue("DungeonLootChance", dungeonChance, file);

        recipeOutput = readValue("RecipeOutput", recipeOutput, file);

        smeltableFrom = readResource("SmeltableFrom", smeltableFrom, file);
        canDrop = readValue("CanDrop", canDrop, file);

        readIntValues("Colour", file, 3).ifPresent(c -> colour = (c[0] << 16) + (c[1] << 8) + c[2]);
        readIntValues("Color", file, 3).ifPresent(c -> colour = (c[0] << 16) + (c[1] << 8) + c[2]);

        readRecipeDefinitions(file);

        ServicePeriodReader.Result serviceDates = ServicePeriodReader.read(file, IssueDates.eras());
        serviceDates.warnings().forEach(warning -> logError(warning, file));
        servicePeriod = serviceDates.period();
    }

    /** Whether {@link #readLine} is to be called for every line; a type overriding it answers {@code true}. */
    protected boolean readsLinesInOrder()
    {
        return false;
    }

    protected void readLine(String[] split, int lineIndex, TypeFile file)
    {}

    // A recipe definition consumes its three following pattern lines.
    @SuppressWarnings("java:S127")
    private void readRecipeDefinitions(TypeFile file)
    {
        clearRecipeDefinition();

        List<String> lines = file.getLines();
        for (int i = 0; i < lines.size(); i++)
        {
            String line = lines.get(i).trim();
            // Nearly every line is something else, a comment or blank, and is not worth splitting to find that out.
            boolean recipe = startsWithKey(line, KEY_RECIPE);
            if (!recipe && !startsWithKey(line, KEY_SHAPELESS_RECIPE))
                continue;

            String[] split = WHITESPACE.split(line);
            if (recipe)
            {
                clearRecipeDefinition();
                recipeTokens.addAll(Arrays.asList(split).subList(1, split.length));
                shapeless = false;

                // Some packs declare one symbol per Recipe line and put the grid after the last of them.
                while (i + 1 < lines.size() && isRecipeSymbolContinuation(lines.get(i + 1).trim()))
                {
                    i++;
                    String[] continuation = WHITESPACE.split(lines.get(i).trim());
                    recipeTokens.addAll(Arrays.asList(continuation).subList(1, continuation.length));
                    TypeReaderUtils.logRecoverable("Recipe of " + originalShortName + " names its symbols on more than one line; reading them as one recipe", file);
                }

                List<String> rows = new ArrayList<>();
                boolean commentedOut = false;
                for (int row = 0; row < 3 && i + row + 1 < lines.size(); row++)
                {
                    String recipeRow = getRecipeRow(lines.get(i + row + 1));
                    boolean comment = recipeRow.trim().startsWith(RECIPE_ROW_COMMENT);
                    if (comment && row == 0)
                    {
                        commentedOut = true;
                        break;
                    }
                    if (comment || isDefinitionLine(recipeRow))
                    {
                        TypeReaderUtils.logRecoverable("Recipe of " + originalShortName + " has fewer than three rows; '" + recipeRow + "' is not part of its grid", file);
                        break;
                    }
                    rows.add(recipeRow);
                }
                if (commentedOut)
                {
                    // Authors disable a recipe by commenting out its grid; the remaining Recipe line has no shape.
                    TypeReaderUtils.logRecoverable("Recipe grid of " + originalShortName + " is commented out; the recipe is not registered", file);
                    clearRecipeDefinition();
                    continue;
                }
                removeCommonIndent(rows, file);

                for (int row = 0; row < 3; row++)
                {
                    String recipeRow = row < rows.size() ? rows.get(row) : StringUtils.EMPTY;
                    if (hasRecipeContentAfterGrid(recipeRow))
                        TypeReaderUtils.logError("Looks like a bad recipe in " + originalShortName + ". Double check whether '" + recipeRow + "' is supposed to be part of the recipe", file);

                    recipePattern.add(padRecipeRow(recipeRow));
                }
                addToRecipeGrid(recipePattern);
                i += rows.size();
            }
            else
            {
                clearRecipeDefinition();
                recipeTokens.addAll(Arrays.asList(split).subList(1, split.length));
                shapeless = true;
            }
        }
    }

    /** Whether the first whitespace-separated token of a trimmed line is the key, whatever its case. */
    private static boolean startsWithKey(String trimmedLine, String key)
    {
        if (!trimmedLine.regionMatches(true, 0, key, 0, key.length()))
            return false;
        return trimmedLine.length() == key.length() || isSeparator(trimmedLine.charAt(key.length()));
    }

    /** The characters {@link #WHITESPACE} splits on. */
    private static boolean isSeparator(char c)
    {
        return c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\f' || c == '\r';
    }

    private void clearRecipeDefinition()
    {
        recipeTokens.clear();
        recipePattern.clear();
        clearRecipeGrid();
        shapeless = false;
    }

    private void clearRecipeGrid()
    {
        for (int i = 0; i < 3; i++)
        {
            for (int j = 0; j < 3; j++)
                recipeGrid[i][j] = ' ';
        }
    }

    private static String padRecipeRow(String recipeRow)
    {
        recipeRow = recipeRow.replace('.', ' ');
        if (recipeRow.length() >= 3)
            return recipeRow.substring(0, 3);
        return StringUtils.rightPad(recipeRow, 3);
    }

    /**
     * Legacy content packs use both bare recipe rows and rows prefixed with
     * {@code Recipe}. The latter must not be interpreted as a new declaration.
     */
    /**
     * Whether a further {@code Recipe} line declares another symbol instead of being one of the grid rows that
     * the same keyword also prefixes in established packs. Only a symbol declaration names an item for its
     * single-character symbol, and a grid row never holds a word next to its three slots.
     */
    private static boolean isRecipeSymbolContinuation(String line)
    {
        if (!startsWithKey(line, KEY_RECIPE))
            return false;
        String[] split = WHITESPACE.split(getRecipeRow(line).trim());
        return split.length > 1 && split[0].length() == 1 && split[1].length() > 1;
    }

    private static String getRecipeRow(String recipeRow)
    {
        String row = Objects.requireNonNullElse(recipeRow, StringUtils.EMPTY);
        if (row.regionMatches(true, 0, KEY_RECIPE, 0, KEY_RECIPE.length()) && row.length() > KEY_RECIPE.length() && Character.isWhitespace(row.charAt(KEY_RECIPE.length())))
            return row.substring(KEY_RECIPE.length() + 1);
        return row;
    }

    /** A grid row holds at most three symbols, so a longer first word starts an ordinary definition line. */
    private static boolean isDefinitionLine(String recipeRow)
    {
        return WHITESPACE.split(recipeRow.trim())[0].length() > 3;
    }

    private static boolean hasRecipeContentAfterGrid(String recipeRow)
    {
        return recipeRow.length() > 3 && StringUtils.isNotBlank(recipeRow.substring(3));
    }

    /**
     * A grid indented as a whole, such as {@code " CIC"}, is one column too wide to mean a leading empty slot, so the
     * shared indentation is dropped when that makes every row fit.
     */
    private void removeCommonIndent(List<String> rows, TypeFile file)
    {
        if (rows.stream().noneMatch(InfoType::hasRecipeContentAfterGrid))
            return;
        int indent = rows.stream().filter(StringUtils::isNotBlank).mapToInt(row -> row.length() - StringUtils.stripStart(row, StringUtils.SPACE).length()).min().orElse(0);
        if (indent == 0 || rows.stream().anyMatch(row -> row.length() > indent && hasRecipeContentAfterGrid(row.substring(indent))))
            return;
        rows.replaceAll(row -> row.length() > indent ? row.substring(indent) : StringUtils.EMPTY);
        TypeReaderUtils.logRecoverable("Recipe grid of " + originalShortName + " is indented by " + indent + "; ignoring the indentation", file);
    }

    private void addToRecipeGrid(List<String> recipeRows)
    {
        for (int i = 0; i < recipeRows.size(); i++)
        {
            String recipeRow = recipeRows.get(i);
            for (int j = 0; j < 3; j++)
            {
                recipeGrid[i][j] = j < recipeRow.length() ? recipeRow.charAt(j) : ' ';
            }
        }
    }

    public boolean hasCraftingRecipe()
    {
        return !recipeTokens.isEmpty();
    }

    public boolean hasSmeltingRecipe()
    {
        return StringUtils.isNotBlank(smeltableFrom);
    }

    protected static String readResource(String key, String defaultValue, TypeFile file)
    {
        return ResourceUtils.sanitize(readValue(key, defaultValue, file));
    }

    protected static String readFileNameResource(String key, String defaultValue, TypeFile file)
    {
        return ResourceUtils.sanitizeFileNameStem(readValue(key, defaultValue, file));
    }

    /**
     * Legacy packs commonly leave optional scalar fields present but empty.
     * For those explicitly optional call sites, an empty field is equivalent
     * to omitting it and must not be reported as corrupt data.
     */
    protected static String readOptionalValue(String key, String defaultValue, TypeFile file)
    {
        return hasValueForConfigField(key, file) ? readValue(key, defaultValue, file) : defaultValue;
    }

    protected static int readOptionalValue(String key, int defaultValue, TypeFile file)
    {
        return hasValueForConfigField(key, file) ? readValue(key, defaultValue, file) : defaultValue;
    }

    protected static float readOptionalValue(String key, float defaultValue, TypeFile file)
    {
        return hasValueForConfigField(key, file) ? readValue(key, defaultValue, file) : defaultValue;
    }

    protected static String readSound(String key, String defaultValue, TypeFile file)
    {
        if (!file.hasConfigLine(key))
            return defaultValue;

        // A key without a value disables the sound, like "None" does.
        if (!hasValueForConfigField(key, file))
            return StringUtils.EMPTY;

        return registerConfiguredSound(readValue(key, defaultValue, file), file);
    }

    /**
     * Whether a configured sound value means "no sound". The accepted forms are an empty value and
     * {@value #NO_SOUND}, in any case; every other value names a sound.
     */
    public static boolean isNoSound(@Nullable String configuredSound)
    {
        return StringUtils.isBlank(configuredSound) || StringUtils.equalsIgnoreCase(configuredSound.trim(), NO_SOUND);
    }

    /**
     * Turns a configured sound name into the registered sound it plays. Every sound a content pack
     * names must pass through here, or the client has no sound event for it and plays nothing.
     */
    protected static String registerConfiguredSound(String configuredSound, TypeFile file)
    {
        if (isNoSound(configuredSound))
            return StringUtils.EMPTY;

        String sound = ResourceUtils.sanitize(configuredSound);
        if (StringUtils.isNotBlank(sound))
            FlansMod.registerSound(sound, file);
        return sound;
    }

    /** Reads legacy sound timer fields, where blank and {@code None} mean disabled. */
    protected static int readSoundLength(String key, int defaultValue, TypeFile file)
    {
        if (!file.hasConfigLine(key))
            return defaultValue;
        if (!hasValueForConfigField(key, file))
            return 0;

        String configuredLength = readValue(key, (String) null, file);
        if (isNoSound(configuredLength))
            return 0;
        try
        {
            return Integer.parseInt(configuredLength);
        }
        catch (NumberFormatException exception)
        {
            String message = "Incorrect format for '" + key + "': expected an integer but found '" + configuredLength + "'";
            Integer recovered = TypeReaderUtils.recoverInteger(configuredLength);
            if (recovered != null)
            {
                TypeReaderUtils.logRecoverable(message + "; using '" + recovered + "'", file);
                return recovered;
            }
            TypeReaderUtils.logError(message, file);
            return defaultValue;
        }
    }

    /**
     * Declares that a sound timer plays the given sound, so it can be replaced with the measured
     * length of that sound file once every content pack has been read.
     *
     * @param parameterName
     *            the config parameter the timer is read from, for logging
     * @param sound
     *            the sound the timer plays, read at resolution time
     * @param length
     *            reads the configured timer value
     * @param applyLength
     *            replaces the timer value
     */
    protected void registerSoundTimer(String parameterName, Supplier<String> sound, IntSupplier length, IntConsumer applyLength)
    {
        soundTimers.add(new SoundTimer(parameterName, sound, length, applyLength));
    }

    /**
     * Replaces every registered sound timer with the real length of the sound it plays.
     * <p>
     * Only timers that a content pack actually configured are touched. A timer left at zero means the
     * sound is not repeated at all, either because the pack disabled it with {@code None} or because
     * the parameter defaults to zero, and filling one in would start repeating a sound that is meant
     * to play once.
     *
     * @return how many timers were replaced
     */
    public int resolveSoundLengths()
    {
        int resolved = 0;
        for (SoundTimer timer : soundTimers)
        {
            String sound = timer.sound().get();
            int configuredLength = timer.length().getAsInt();
            if (StringUtils.isBlank(sound) || configuredLength <= 0)
                continue;

            OptionalInt measuredLength = SoundLengthIndex.getSoundLength(sound);
            if (measuredLength.isEmpty() || measuredLength.getAsInt() == configuredLength)
                continue;

            timer.applyLength().accept(measuredLength.getAsInt());
            resolved++;
            FlansLog.log.debug("{}: {} of sound '{}' changed from {} to the measured {} tick(s)", originalShortName, timer.parameterName(), sound, configuredLength, measuredLength.getAsInt());
        }

        soundTimers.clear();
        return resolved;
    }

    protected static void addEffects(String key, List<MobEffectInstance> effects, TypeFile file, boolean ambient, boolean visible)
    {
        addEffects(key, effects, file, ambient, visible, 250, 0);
    }

    protected static void addEffects(String key, List<MobEffectInstance> effects, TypeFile file, boolean ambient, boolean visible, int defaultDuration, int defaultAmplifier)
    {
        readValuesInLines(key, file).ifPresent(lines -> lines.forEach(effectValues ->
        {
            if (effectValues.length > 0)
            {
                try
                {
                    int duration = (effectValues.length > 1) ? Integer.parseInt(effectValues[1]) : defaultDuration;
                    int amplifier = (effectValues.length > 2) ? Integer.parseInt(effectValues[2]) : defaultAmplifier;
                    boolean isAmbient = (effectValues.length > 3) ? Boolean.parseBoolean(effectValues[3]) : ambient;
                    boolean isVisible = (effectValues.length > 4) ? Boolean.parseBoolean(effectValues[4]) : visible;
                    // Definitions name an effect either by its legacy numeric potion ID or by its registry name.
                    MobEffectInstance effect = TypeReaderUtils.isPlainNumber(effectValues[0])
                        ? EffectPlatform.legacyEffect(Integer.parseInt(effectValues[0]), duration, amplifier, isAmbient, isVisible)
                        : EffectPlatform.namedEffect(effectValues[0], duration, amplifier, isAmbient, isVisible);
                    if (effect != null)
                    {
                        effects.add(effect);
                    }
                    else
                    {
                        TypeReaderUtils.logError(String.format("Potion '%s' does not exist in '%s %s'", effectValues[0], key, String.join(StringUtils.SPACE, effectValues)), file);
                    }
                }
                catch (NumberFormatException e)
                {
                    TypeReaderUtils.logError(String.format("NumberFormatException in '%s %s'", key, String.join(StringUtils.SPACE, effectValues)), file);
                }
            }
        }));
    }

    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    protected void readClient(TypeFile file)
    {
        modelClassName = findModelClass(modelName, contentPack);
        texture = loadTexture(textureName, this);
        overlay = loadOverlay(overlayName, this).orElse(null);
    }

    /**
     * The model class this type's {@code Model} entry names. The client resolves it
     * while reading the type; a dedicated server, which reads no client data, resolves
     * it here without storing it, so other server code keeps seeing no model class.
     */
    public String resolveModelClassName()
    {
        return StringUtils.isNotBlank(modelClassName) ? modelClassName : findModelClass(modelName, contentPack);
    }

    protected String getTexturePath(String textureName)
    {
        return "textures/" + type.getTextureFolderName() + "/" + textureName + FileUtils.PNG_EXTENSION;
    }

    /**
     * Whether a {@code Model} entry can name a class at all. Definitions are written by hand, and a name
     * carrying characters no Java name holds, such as a colon or a path separator, names no class file in
     * any pack; resolving it anyway would build a path that platforms like Windows reject outright.
     * <p>
     * Leading digits stay allowed: the resolved class names prefix the entry with {@code Model}.
     */
    static boolean isValidModelName(String modelName)
    {
        if (modelName.isEmpty() || modelName.startsWith(".") || modelName.endsWith(".") || modelName.contains(".."))
            return false;

        for (int i = 0; i < modelName.length(); i++)
        {
            char character = modelName.charAt(i);
            if (character != '.' && !Character.isJavaIdentifierPart(character))
                return false;
        }
        return true;
    }

    /**
     * Drops the characters a {@code Model} entry cannot hold, so a name a pack author pasted its display
     * name into, such as {@code 155mm_3rdYear:Type} for {@code Model155mm_3rdYearType}, still finds its
     * class. Only characters no class and no file name can carry are removed, never legal ones.
     */
    private static String repairModelName(String modelName)
    {
        StringBuilder repaired = new StringBuilder(modelName.length());
        for (int i = 0; i < modelName.length(); i++)
        {
            char character = modelName.charAt(i);
            if (character == '.' || Character.isJavaIdentifierPart(character))
                repaired.append(character);
        }
        return repaired.toString();
    }

    /**
     * Resolves the model class name a {@code Model} entry refers to inside its own content pack. Content
     * packs are free to ship equally named model classes, every pack loads its own class files.
     */
    protected static String findModelClass(String modelName, IContentProvider contentPack)
    {
        String modelClassName = StringUtils.EMPTY;
        if (StringUtils.isNotBlank(modelName) && !modelName.equalsIgnoreCase("null") && !modelName.equalsIgnoreCase("none"))
        {
            String resolvedModelName = modelName;
            if (!isValidModelName(resolvedModelName))
            {
                resolvedModelName = repairModelName(modelName);
                if (!isValidModelName(resolvedModelName))
                {
                    FlansLog.log.error("'{}' of content pack {} cannot name a model class; no model is loaded for it.", modelName, contentPack.getName());
                    return StringUtils.EMPTY;
                }
                FlansLog.log.warn("Model '{}' of content pack {} carries characters no class name holds; reading it as '{}'.", modelName, contentPack.getName(), resolvedModelName);
            }

            String[] modelNameSplit = resolvedModelName.split("\\.");
            Optional<FileSystem> fs = Optional.ofNullable(FileUtils.createFileSystem(contentPack));

            if (modelNameSplit.length > 1)
            {
                String modelPackageName = String.join(".", Arrays.copyOf(modelNameSplit, modelNameSplit.length - 1));
                String modelSimpleName = modelNameSplit[modelNameSplit.length - 1];
                modelClassName = "com." + FlansMod.FLANSMOD_ID + ".client.model." + modelPackageName + MODEL_CLASS_PREFIX + modelSimpleName;

                // Try 1.12.2 package format
                if (!contentPack.hasModelPath(modelClassName, fs.orElse(null)))
                {
                    if (modelNameSplit[0].equals("jamespostmodernweapons"))
                        modelNameSplit[0] = "modernweapons";

                    modelPackageName = String.join(".", Arrays.copyOf(modelNameSplit, modelNameSplit.length - 1));
                    modelClassName = "com." + FlansMod.FLANSMOD_ID + "." + modelPackageName + ".client.model.Model" + modelSimpleName;
                    Path redirectFile = contentPack.getContentRoot(fs.orElse(null)).resolve("redirect.info");

                    if (Files.exists(redirectFile))
                    {
                        try
                        {
                            List<String> lines = Files.readAllLines(redirectFile);
                            if (lines.size() > 1 && modelNameSplit[0].equals(lines.get(0)))
                            {
                                String redirectedPackageName = lines.get(1);
                                if (modelNameSplit.length > 2)
                                    redirectedPackageName += "." + String.join(".", Arrays.copyOfRange(modelNameSplit, 1, modelNameSplit.length - 1));
                                modelClassName = redirectedPackageName + MODEL_CLASS_PREFIX + modelSimpleName;
                            }
                        }
                        catch (IOException e)
                        {
                            FlansLog.log.error("Could not open {}", redirectFile, e);
                        }
                    }

                    // Fallback to default
                    if (!contentPack.hasModelPath(modelClassName, fs.orElse(null)))
                        modelClassName = "com." + FlansMod.FLANSMOD_ID + ".client.model." + modelPackageName + MODEL_CLASS_PREFIX + modelSimpleName;
                }
            }
            else
            {
                modelClassName = "com." + FlansMod.FLANSMOD_ID + ".client.model.Model" + resolvedModelName;
            }

            FileUtils.closeFileSystem(fs.orElse(null), contentPack);
        }
        return modelClassName;
    }

    public static ResourceLocation loadTexture(String textureName, InfoType type)
    {
        if (type instanceof ArmorType)
            return loadTexture(textureName, ContentManager.getArmorTextureReferences().get(type.getContentPack()), type::getTexturePath);
        return loadTexture(textureName, ContentManager.getSkinsTextureReferences().get(type.getContentPack()), type::getTexturePath);
    }

    /** Like {@link #loadTexture}, for a texture of the skins folder whatever folder the type's own textures live in. */
    public static ResourceLocation loadSkinTexture(String textureName, InfoType type)
    {
        return loadTexture(textureName, ContentManager.getSkinsTextureReferences().get(type.getContentPack()),
            name -> "textures/" + ContentPackPaths.FOLDER_TEXTURES_SKINS + "/" + name + FileUtils.PNG_EXTENSION);
    }

    private static ResourceLocation loadTexture(String textureName, Map<String, DynamicReference> refsMap, UnaryOperator<String> texturePath)
    {
        ResourceLocation texture = FlansModTextures.FALLBACK_TEXTURE;
        if (StringUtils.isNotBlank(textureName))
        {
            refsMap.putIfAbsent(textureName, new DynamicReference(textureName));
            DynamicReference ref = refsMap.get(textureName);

            if (ref != null)
                texture = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, texturePath.apply(ref.get()));
        }
        return texture;
    }

    public static Optional<ResourceLocation> loadOverlay(String overlayName, InfoType type)
    {
        if (StringUtils.isNotBlank(overlayName) && !overlayName.equalsIgnoreCase("none"))
        {
            var refsMap = ContentManager.getGuiTextureReferences().get(type.getContentPack());

            refsMap.putIfAbsent(overlayName, new DynamicReference(overlayName));
            DynamicReference ref = refsMap.get(overlayName);

            if (ref != null)
                return Optional.of(ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/" + ref.get() + FileUtils.PNG_EXTENSION));
        }
        return Optional.empty();
    }

    protected ResourceLocation loadGuiTextureLocation(String textureName, ResourceLocation defaultTexture)
    {
        if (StringUtils.isBlank(textureName) || textureName.equalsIgnoreCase("none"))
            return defaultTexture;

        var refsMap = ContentManager.getGuiTextureReferences().get(contentPack);
        if (refsMap != null)
        {
            refsMap.putIfAbsent(textureName, new DynamicReference(textureName));
            DynamicReference ref = refsMap.get(textureName);
            if (ref != null)
                textureName = ref.get();
        }

        return ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "textures/gui/" + textureName + FileUtils.PNG_EXTENSION);
    }

    public static ItemStack getRecipeElement(String str, @Nullable IContentProvider provider)
    {
        return RecipeResolver.resolve(str, provider);
    }

    public static ItemStack getRecipeElement(String id, int amount, int damage, @Nullable IContentProvider provider)
    {
        return RecipeResolver.resolve(id, amount, damage, provider);
    }

    public static void beginLootTableLoad(LootTable table)
    {
        activeLootBuildContext.set(new LootBuildContext(table));
    }

    public static void finishLootTableLoad(LootTable table)
    {
        LootBuildContext context = activeLootBuildContext.get();
        activeLootBuildContext.remove();
        if (context == null || context.table != table || context.entryCount == 0)
            return;

        LootPool pool = table.getPool(LOOT_POOL_NAME);
        if (pool == null)
        {
            table.addPool(context.builder.build());
            return;
        }

        Optional<LootPool> appendedPool = Optional.of(pool);
        for (LootPoolEntryContainer entry : context.entries)
        {
            LootPool poolToAppend = appendedPool.orElse(null);
            if (poolToAppend == null)
                return;
            appendedPool = createAppendedPool(poolToAppend, entry);
        }

        if (appendedPool.isPresent())
        {
            table.removePool(LOOT_POOL_NAME);
            table.addPool(appendedPool.get());
        }
    }

    public void addLoot(LootTable table)
    {
        if (dungeonChance <= 0 || !type.isHasItem())
            return;

        ModUtils.getItem(this).map(item -> createDungeonLootEntry(item, FlansMod.DUNGEON_LOOT_CHANCE * dungeonChance)).ifPresent(entry -> addLootEntry(table, entry));
    }

    protected LootPoolEntryContainer createDungeonLootEntry(Item item, int weight)
    {
        return LootItem.lootTableItem(item).setWeight(weight).setQuality(1).build();
    }

    protected void addLootEntry(LootTable table, LootPoolEntryContainer entry)
    {
        LootBuildContext context = activeLootBuildContext.get();
        if (context != null && context.table == table)
        {
            context.add(entry);
            return;
        }

        LootPool pool = table.getPool(LOOT_POOL_NAME);
        if (pool == null)
        {
            table.addPool(LootPool.lootPool().name(LOOT_POOL_NAME).setRolls(ConstantValue.exactly(1F)).setBonusRolls(ConstantValue.exactly(1F)).add(new ExistingLootEntryBuilder(entry)).build());
            return;
        }

        Optional<LootPool> appendedPool = createAppendedPool(pool, entry);
        if (appendedPool.isPresent())
        {
            table.removePool(LOOT_POOL_NAME);
            table.addPool(appendedPool.get());
        }
    }

    // Forge exposes no API to append entries to an existing loot pool.
    @SuppressWarnings("java:S3011")
    private static Optional<LootPool> createAppendedPool(LootPool pool, LootPoolEntryContainer entry)
    {
        try
        {
            Field entriesField = LootPool.class.getDeclaredField("entries");
            Field conditionsField = LootPool.class.getDeclaredField("conditions");
            Field functionsField = LootPool.class.getDeclaredField("functions");
            entriesField.setAccessible(true);
            conditionsField.setAccessible(true);
            functionsField.setAccessible(true);

            LootPoolEntryContainer[] oldEntries = (LootPoolEntryContainer[]) entriesField.get(pool);
            LootPoolEntryContainer[] newEntries = Arrays.copyOf(oldEntries, oldEntries.length + 1);
            newEntries[oldEntries.length] = entry;

            Constructor<LootPool> constructor = LootPool.class.getDeclaredConstructor(LootPoolEntryContainer[].class, LootItemCondition[].class, LootItemFunction[].class, NumberProvider.class,
                NumberProvider.class, String.class);
            constructor.setAccessible(true);

            return Optional.of(constructor.newInstance(newEntries, conditionsField.get(pool), functionsField.get(pool), pool.getRolls(), pool.getBonusRolls(), LOOT_POOL_NAME));
        }
        catch (Exception ex)
        {
            if (!lootReflectionFailureLogged)
            {
                FlansLog.log.error("Could not append Flan's Mod dungeon loot entries", ex);
                lootReflectionFailureLogged = true;
            }
            return Optional.empty();
        }
    }

    private static class LootBuildContext
    {
        private final LootTable table;
        private final LootPool.Builder builder = LootPool.lootPool().name(LOOT_POOL_NAME).setRolls(ConstantValue.exactly(1F)).setBonusRolls(ConstantValue.exactly(1F));
        private final List<LootPoolEntryContainer> entries = new ArrayList<>();
        private int entryCount;

        private LootBuildContext(LootTable table)
        {
            this.table = table;
        }

        private void add(LootPoolEntryContainer entry)
        {
            entries.add(entry);
            builder.add(new ExistingLootEntryBuilder(entry));
            entryCount++;
        }
    }

    private static class ExistingLootEntryBuilder extends LootPoolEntryContainer.Builder<ExistingLootEntryBuilder>
    {
        private final LootPoolEntryContainer entry;

        private ExistingLootEntryBuilder(LootPoolEntryContainer entry)
        {
            this.entry = entry;
        }

        @Override
        protected ExistingLootEntryBuilder getThis()
        {
            return this;
        }

        @Override
        public LootPoolEntryContainer build()
        {
            return entry;
        }
    }

    @Nullable
    public static InfoType getInfoType(String id)
    {
        InfoType type = infoTypes.get(id);
        if (type != null)
            return type;
        PaintedType replacement = replacements.get(id);
        return replacement == null ? null : replacement.type();
    }

    /** Makes the short name of a definition that no longer exists stand for the one it was merged into. */
    public static void registerReplacement(String oldName, PaintedType replacement)
    {
        replacements.put(oldName, replacement);
    }

    /** @return what the short name of a merged definition stands for now, or null for any other name */
    @Nullable
    static PaintedType getReplacement(String id, @Nullable IContentProvider provider)
    {
        return find(id, provider, replacements::get);
    }

    @Nullable
    public static InfoType getInfoType(String id, @Nullable IContentProvider provider)
    {
        return find(id, provider, InfoType::getInfoType);
    }

    /** Looks a name up as definitions of a pack write it: with or without namespace, and by the ID the pack's item got in a conflict. */
    @Nullable
    private static <T> T find(String id, @Nullable IContentProvider provider, Function<String, T> lookup)
    {
        if (StringUtils.isBlank(id))
            return null;

        String rawId = id.trim();
        if (rawId.contains(":"))
        {
            String[] split = rawId.split(":", 2);
            if (!ResourceUtils.sanitize(split[0]).equals(FlansMod.FLANSMOD_ID))
                return null;
            rawId = split[1];
        }

        String sanitizedId = ResourceUtils.sanitize(rawId);
        String aliasedId = ContentManager.getShortnameAliasInContentPack(sanitizedId, provider);
        T found = lookup.apply(aliasedId);
        if (found == null && !aliasedId.equals(sanitizedId))
            found = lookup.apply(sanitizedId);
        return found;
    }

}
