package com.flansmodultimate.common.types;

import com.flansmodultimate.common.recipe.RecipeIngredient;
import com.flansmodultimate.common.recipe.RecipeParser;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.content.IContentProvider;
import lombok.Getter;

import net.minecraft.world.item.ItemStack;

import java.util.*;

import static com.flansmodultimate.util.TypeReaderUtils.*;

@Getter
public class PartType extends InfoType
{
    private static final String KEY_PART_BOX_RECIPE = "PartBoxRecipe";

    public enum Category
    {
        COCKPIT, WING, ENGINE, PROPELLER, BAY, TAIL, WHEEL, CHASSIS, TURRET, FUEL, MISC
    }

    /** The default engine (normally the first one read by the type loader) for driveables with corrupt nbt or those spawned in creative */
    protected static final List<PartType> defaultEngineCandidates = new ArrayList<>();
    /** Prefer an engine shipped alongside the driveable before using the legacy global fallback. */
    protected static final Map<IContentProvider, Map<EnumType, PartType>> packDefaultEngines = new HashMap<>();

    /** Category */
    @Getter
    protected Category category = Category.COCKPIT;
    /** Max stack size of item */
    protected int stackSize = 1;
    /** (Engine) Multiplier applied to the thrust of the driveable */
    protected float engineSpeed = 1.0F;
    /** (Engine) Rate at which this engine consumes fuel */
    protected float fuelConsumption = 1.0F;
    /** (Engine) Power output of the engine - if using realistic acceleration. */
    protected float enginePower = 10F;
    /** (Fuel) The amount of fuel this fuel tank gives */
    @Getter
    protected int fuel = 0;
    /** (Fuel) Units one item gives to the hyperdrive of a ship, which it is used up for as a whole */
    protected int hyperdriveFuel;
    /** Power of the explosion with which the dropped item goes off when fire, lava or another explosion destroys it, or 0 */
    protected float volatilePower;
    /** The types of driveables that this engine works with. Used to designate some engines as mecha CPUs and what not */
    protected Set<EnumType> worksWith = EnumSet.of(EnumType.MECHA, EnumType.PLANE, EnumType.VEHICLE);
    protected List<RecipeIngredient> partBoxRecipeRefs = new ArrayList<>();
    protected boolean partBoxRecipeResolved;
    protected TypeFile partBoxRecipeSourceFile;
    /** If true, then this engine will draw from RedstoneFlux power source items such as power cubes. Otherwise it will draw from Flan's Mod fuel items */
    protected boolean useRFPower = false;
    /** Whether this engine may be auto-selected for newly spawned creative driveables. */
    protected boolean canBeDefaultEngine = true;
    /** The power draw rate for RF (per tick) */
    protected int rfDrawRate = 1;
    /** Legacy apocalypse AI chip marker. Used by apocalypse integration and content compatibility. */
    @Getter
    protected boolean aiChip = false;

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        // Generic
        category = readCategory(file);
        stackSize = Math.max(1, Math.min(64, readValue("StackSize", stackSize, file)));

        // Engine
        fuelConsumption = Math.max(0F, readValue("FuelConsumption", fuelConsumption, file));
        engineSpeed = readValue("EngineSpeed", engineSpeed, file);
        enginePower = Math.max(0F, readValue("EnginePower", enginePower, file));

        // RedstoneFlux, for engines
        useRFPower = readValue("UseRF", useRFPower, file);
        useRFPower = readValue("UseRFPower", useRFPower, file);
        canBeDefaultEngine = readValue("CanBeDefaultEngine", canBeDefaultEngine, file);
        rfDrawRate = Math.max(1, readValue("RFDrawRate", rfDrawRate, file));
        aiChip = readValue("IsAIChip", aiChip, file);

        // Engine compatibility
        if (file.hasConfigLine("WorksWith"))
        {
            EnumSet<EnumType> configuredTypes = EnumSet.noneOf(EnumType.class);
            readValuesInLines("WorksWith", file).ifPresent(lines -> lines.forEach(split ->
            {
                for (String rawType : split)
                    EnumType.getType(rawType).ifPresentOrElse(configuredTypes::add, () -> logError("Unknown type '" + rawType + "' in WorksWith", file));
            }));
            worksWith = configuredTypes;
        }

        // Fuel cans
        fuel = readValue("Fuel", fuel, file);
        hyperdriveFuel = Math.max(0, readValue("HyperdriveFuel", hyperdriveFuel, file));
        volatilePower = Math.max(0F, readValue("VolatilePower", volatilePower, file));

        // Recipe
        if (hasValueForConfigField(KEY_PART_BOX_RECIPE, file))
        {
            partBoxRecipeSourceFile = file;
            partBoxRecipeRefs.addAll(RecipeParser.parseAmountThenItemReferences(readValues(KEY_PART_BOX_RECIPE, file), 2, contentPack, file, KEY_PART_BOX_RECIPE));
        }

        registerAsDefaultEngine();
    }

    /**
     * Community packs label parts with words of their own, such as a material or a wheel disc. The category only
     * decides which group of the part box a part is offered in, so a label none of the built-in categories holds
     * files the part under its nearest category instead of failing to read it.
     */
    private Category readCategory(TypeFile file)
    {
        String raw = readValue("Category", null, file);
        if (raw == null || raw.isBlank())
            return category;

        for (Category candidate : Category.values())
        {
            if (candidate.name().equalsIgnoreCase(raw.trim()))
                return candidate;
        }

        Category mapped = switch (raw.trim().toLowerCase(Locale.ROOT))
        {
            case "disk", "disc", "rim", "rims", "tyre", "tire", "track", "tracks" -> Category.WHEEL;
            default -> Category.MISC;
        };
        logRecoverable("Category '" + raw + "' is not one of the built-in part categories; filing the part under " + mapped, file);
        return mapped;
    }

    void registerAsDefaultEngine()
    {
        if (category == Category.ENGINE && !useRFPower && canBeDefaultEngine && contentPack != null)
        {
            defaultEngineCandidates.add(this);
            for (EnumType type : worksWith)
                selectDefault(packDefaultEngines.computeIfAbsent(contentPack, ignored -> new EnumMap<>(EnumType.class)), type);
        }
    }

    public boolean isInferiorEngine(PartType quitePossiblyAnInferiorEngine)
    {
        return engineSpeed > quitePossiblyAnInferiorEngine.engineSpeed;
    }

    public boolean worksWith(EnumType type)
    {
        return type != null && worksWith.contains(type);
    }

    public static PartType getDefaultEngine(EnumType type)
    {
        PartType configured = findConfiguredDefault(type, ModCommonConfig.defaultEngine(type));
        return configured != null ? configured : findGlobalFallback(type);
    }

    public static PartType getDefaultEngine(EnumType type, IContentProvider contentPack)
    {
        return getDefaultEngine(type, contentPack, "");
    }

    /** Resolves a driveable-level Engine value before the global configuration and automatic rules. */
    public static PartType getDefaultEngine(EnumType type, IContentProvider contentPack, String driveableEngine)
    {
        PartType configured = findConfiguredDefault(type, driveableEngine);
        if (configured != null)
            return configured;
        configured = findConfiguredDefault(type, ModCommonConfig.defaultEngine(type));
        if (configured != null)
            return configured;
        Map<EnumType, PartType> packDefaults = packDefaultEngines.get(contentPack);
        PartType packDefault = packDefaults == null ? null : packDefaults.get(type);
        return packDefault != null ? packDefault : findGlobalFallback(type);
    }

    public static void clearDefaultEngines()
    {
        defaultEngineCandidates.clear();
        packDefaultEngines.clear();
    }

    static PartType findConfiguredDefault(EnumType type, String requested)
    {
        if (type == null || requested == null || requested.isBlank())
            return null;
        String normalized = requested.trim();
        int separator = normalized.indexOf(':');
        String path = separator >= 0 ? normalized.substring(separator + 1) : normalized;
        return defaultEngineCandidates.stream().filter(engine -> engine.worksWith(type))
            .filter(engine -> path.equalsIgnoreCase(engine.getOriginalShortName()) || path.equalsIgnoreCase(engine.selectionShortName())).findFirst().orElse(null);
    }

    private static PartType findGlobalFallback(EnumType type)
    {
        List<PartType> compatible = defaultEngineCandidates.stream().filter(engine -> engine.worksWith(type)).toList();
        boolean hasOfficial = compatible.stream().anyMatch(engine -> engine.contentPack.isOfficial());
        Comparator<PartType> closestToStandard = Comparator.comparingDouble((PartType engine) -> Math.abs(engine.engineSpeed - 1F)).thenComparing(PartType::selectionShortName,
            String.CASE_INSENSITIVE_ORDER);
        return compatible.stream().filter(engine -> !hasOfficial || engine.contentPack.isOfficial()).min(closestToStandard).orElse(null);
    }

    private String selectionShortName()
    {
        try
        {
            return getShortName();
        }
        catch (RuntimeException ignored)
        {
            return originalShortName == null ? "" : originalShortName;
        }
    }

    private void selectDefault(Map<EnumType, PartType> defaults, EnumType type)
    {
        PartType current = defaults.get(type);
        if (current == null || isInferiorEngine(current))
            defaults.put(type, this);
    }

    public void validateRecipeIngredients()
    {
        getPartBoxRecipe();
    }

    public List<ItemStack> getPartBoxRecipe()
    {
        List<ItemStack> stacks = new ArrayList<>();
        for (RecipeIngredient recipeItem : partBoxRecipeRefs)
        {
            ItemStack stack = recipeItem.resolve();
            if (!stack.isEmpty())
            {
                stacks.add(stack);
                continue;
            }

            if (!partBoxRecipeResolved)
                logMissingPartBoxRecipeIngredient(recipeItem);
        }
        partBoxRecipeResolved = true;
        return stacks;
    }

    private void logMissingPartBoxRecipeIngredient(RecipeIngredient recipeItem)
    {
        if (partBoxRecipeSourceFile == null)
            return;

        logError("Could not resolve PartBoxRecipe ingredient '" + recipeItem.getItemName() + "' (amount " + recipeItem.getAmount() + ") for part '" + getShortName() + "', skipping ingredient.",
            partBoxRecipeSourceFile);
    }

}
