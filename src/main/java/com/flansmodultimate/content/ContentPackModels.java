package com.flansmodultimate.content;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.guns.parts.WeaponPreset;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.util.*;
import com.google.gson.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.flansmodultimate.content.ContentPackPaths.*;

/** Generates item/block JSON and preserves supplied custom model geometry and variants. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ContentPackModels
{
    private static final String KEY_PARENT = "parent";
    private static final String BLOCK_INFIX = ":block/";
    private static final String KEY_TEXTURES = "textures";
    private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();

    static void generate(IContentProvider provider, List<InfoType> items, List<InfoType> blocks)
    {
        generate(provider, items, blocks, Map.of());
    }

    /**
     * @param replacedItems
     *            the item IDs of merged definitions, which show the icon of the paintjob that stands for them
     */
    static void generate(IContentProvider provider, List<InfoType> items, List<InfoType> blocks, Map<String, PaintedType> replacedItems)
    {
        Path jsonBlockstatesFolderPath = provider.getAssetsPath().resolve(FOLDER_BLOCKSTATES);
        Path jsonModelsFolderPath = provider.getAssetsPath().resolve(FOLDER_MODELS);
        Path jsonItemModelsFolderPath = jsonModelsFolderPath.resolve(FOLDER_MODELS_ITEM);
        Path jsonBlockModelsFolderPath = jsonModelsFolderPath.resolve(FOLDER_MODELS_BLOCK);

        // Recover packs processed by the previous destructive migration before writing a new ID map.
        try (AliasFileManager aliases = new AliasFileManager(ID_ALIAS_FILE, provider))
        {
            aliases.readFile().ifPresent(previous ->
            {
                for (InfoType config : items)
                    restoreOriginal(jsonItemModelsFolderPath, config, previous);
                for (InfoType config : blocks)
                {
                    restoreOriginal(jsonBlockModelsFolderPath, config, previous);
                    restoreOriginal(jsonBlockstatesFolderPath, config, previous);
                }
            });
        }

        convertExistingJsonFiles(jsonBlockstatesFolderPath);
        convertExistingJsonFiles(jsonModelsFolderPath);

        boolean blockstatesExist = FileUtils.tryCreateDirectories(jsonBlockstatesFolderPath);
        boolean blockModelsExist = FileUtils.tryCreateDirectories(jsonBlockModelsFolderPath);
        boolean itemModelsExist = FileUtils.tryCreateDirectories(jsonItemModelsFolderPath);

        if (itemModelsExist)
        {
            for (InfoType config : items)
            {
                generateItemModelJson(config, jsonItemModelsFolderPath);
            }
            generateReplacedItemModels(replacedItems, jsonItemModelsFolderPath);
        }

        if (blockstatesExist || blockModelsExist)
        {
            for (InfoType config : blocks)
            {
                if (blockstatesExist)
                    generateBlockstateJson(config, jsonBlockstatesFolderPath);
                if (blockModelsExist)
                    generateBlockModelJson(config, jsonBlockModelsFolderPath);
            }
        }
    }

    private static void convertExistingJsonFiles(Path jsonFolderPath)
    {
        if (!Files.isDirectory(jsonFolderPath))
            return;

        try (Stream<Path> walk = Files.walk(jsonFolderPath))
        {
            walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(FileUtils.JSON_EXTENSION)).forEach(ContentPackModels::processJsonItemFile);
        }
        catch (IOException e)
        {
            FlansLog.log.error("Could not open {}", jsonFolderPath, e);
        }
    }

    private static void processJsonItemFile(Path jsonFile)
    {
        try
        {
            // 1) Rename the file itself to lowercase (safe even on case-insensitive FS)
            FileUtils.renameToLowercase(jsonFile);

            // Resource references are normalized in the view; custom JSON strings stay authored.
        }
        catch (IOException e)
        {
            FlansLog.log.error("Failed to process file: {}", jsonFile, e);
        }
    }

    private static void generateReplacedItemModels(Map<String, PaintedType> replacedItems, Path outputFolder)
    {
        replacedItems.forEach((oldName, replacement) ->
        {
            if (replacement.type() instanceof GunType gun && replacement.mergedName() != null)
                writePresetModelJson(outputFolder, oldName, replacement.mergedName(), gun);
            else if (replacement.paintjob() != null)
                writePaintjobModelJson(outputFolder, oldName, replacement.paintjob(), replacement.type());
        });
    }

    private static void writePaintjobModelJson(Path outputFolder, String modelName, Paintjob paintjob, InfoType config)
    {
        String icon = hasItemIcon(config.getContentPack(), paintjob.getIcon()) ? paintjob.getIcon() : config.getIcon();
        writeGeneratedItemModelJson(outputFolder.resolve(modelName + FileUtils.JSON_EXTENSION), ResourceUtils.ModelJson.createItemModel(config, icon), config);
    }

    private static void generateItemModelJson(InfoType config, Path outputFolder)
    {
        ResourceUtils.ModelJson model = ResourceUtils.ModelJson.createItemModel(config);
        String shortName = config.getOriginalShortName();
        if (config instanceof GunType gun)
            generatePresetModels(gun, model, outputFolder);

        Path outputFile = outputFolder.resolve(shortName + FileUtils.JSON_EXTENSION);
        writeGeneratedItemModelJson(outputFile, model, config);

        if (config instanceof PaintableType paintableType)
        {
            for (Paintjob p : paintableType.getPaintjobs().values())
            {
                if (!p.equals(paintableType.getDefaultPaintjob()))
                {
                    writePaintjobModelJson(outputFolder, p.getIcon(), p, config);
                }
            }
        }
    }

    /** A preset of a weapon that is put together from parts shows the icon of its own name, or that of the weapon if there is none. So does the bare core. */
    private static void generatePresetModels(GunType weapon, ResourceUtils.ModelJson model, Path outputFolder)
    {
        List<WeaponPreset> presets = weapon.getWeaponParts().getPresets();
        if (presets.isEmpty())
            return;
        for (int i = 1; i < presets.size(); i++)
        {
            String name = presets.get(i).name();
            model.addPreset(i, name);
            writePresetModelJson(outputFolder, name, name, weapon);
        }
        String core = weapon.getWeaponParts().getCoreIcon();
        model.addPreset(presets.size(), core);
        writePresetModelJson(outputFolder, core, core, weapon);
    }

    private static void writePresetModelJson(Path outputFolder, String modelName, String presetName, InfoType config)
    {
        String icon = hasItemIcon(config.getContentPack(), presetName) ? presetName : config.getIcon();
        writeGeneratedItemModelJson(outputFolder.resolve(modelName + FileUtils.JSON_EXTENSION), ResourceUtils.ModelJson.createItemModel(config, icon), config);
    }

    private static boolean hasItemIcon(IContentProvider provider, String icon)
    {
        String fileName = ResourceUtils.sanitize(icon) + FileUtils.PNG_EXTENSION;
        Path textures = provider.getAssetsPath().resolve(FOLDER_TEXTURES);
        return Files.isRegularFile(textures.resolve(FOLDER_TEXTURES_ITEMS).resolve(fileName)) || Files.isRegularFile(textures.resolve(FOLDER_TEXTURES_ITEM).resolve(fileName));
    }

    private static void writeGeneratedItemModelJson(Path outputFile, ResourceUtils.ModelJson model, InfoType config)
    {
        if (shouldPreserveExistingItemModel(outputFile, config))
            return;

        FileUtils.writeString(outputFile, canonicalIds(gson.toJson(model), config));
    }

    private static boolean shouldPreserveExistingItemModel(Path modelFile, InfoType config)
    {
        if (!Files.isRegularFile(modelFile))
            return false;

        try
        {
            JsonObject model = JsonParser.parseString(Files.readString(modelFile, StandardCharsets.UTF_8)).getAsJsonObject();
            return !isGeneratedSimpleItemModel(model) && !isOutdatedGeneratedGloveModel(model, config);
        }
        catch (IOException | IllegalStateException | JsonSyntaxException e)
        {
            return false;
        }
    }

    private static boolean isGeneratedSimpleItemModel(JsonObject model)
    {
        if (model.has("elements") || model.has("display") || model.has("loader"))
            return false;
        if (!model.has(KEY_PARENT) || !model.get(KEY_PARENT).isJsonPrimitive())
            return false;

        String parent = model.get(KEY_PARENT).getAsString();
        return parent.equals("minecraft:item/generated") || parent.equals("minecraft:item/handheld") || parent.startsWith(FlansMod.FLANSMOD_ID + BLOCK_INFIX);
    }

    /**
     * Earlier versions replaced the model shipped by the content pack with a hardcoded glove shape whose UVs were
     * mapped onto the flat item icon, which rendered as garbage. Such a model is recognizable by its two texture
     * slots both pointing at the item icon, and is regenerated instead of preserved.
     */
    private static boolean isOutdatedGeneratedGloveModel(JsonObject model, InfoType config)
    {
        if (!(config instanceof GloveType) || model.has(KEY_PARENT) || !model.has("elements"))
            return false;
        if (!model.has(KEY_TEXTURES) || !model.get(KEY_TEXTURES).isJsonObject())
            return false;

        JsonObject textures = model.getAsJsonObject(KEY_TEXTURES);
        if (textures.size() != 2 || !textures.has("0") || !textures.has("particle"))
            return false;

        String icon = FlansMod.FLANSMOD_ID + ":" + FOLDER_TEXTURES_ITEM + "/" + ResourceUtils.sanitize(config.getIcon());
        return icon.equals(textures.get("0").getAsString()) && icon.equals(textures.get("particle").getAsString());
    }

    private static void generateBlockModelJson(InfoType config, Path outputFolder)
    {
        Map<String, ResourceUtils.ModelJson> models;
        if (config instanceof ItemHolderType || config instanceof PackBlockType)
            models = ResourceUtils.ModelJson.createBlockModels(config);
        else if (config instanceof BlockType blockConfig)
            models = Map.of("", ResourceUtils.ModelJson.createBlockModel(blockConfig));
        else
            return;

        models.forEach((ending, model) ->
        {
            Path outputFile = outputFolder.resolve(config.getOriginalShortName() + ending + FileUtils.JSON_EXTENSION);
            if (!shouldPreserveExistingBlockModel(outputFile))
                FileUtils.writeString(outputFile, canonicalIds(gson.toJson(model), config));
        });
    }

    private static void generateBlockstateJson(InfoType config, Path outputFolder)
    {
        ResourceUtils.BlockStateJson model = ResourceUtils.BlockStateJson.create(config);
        String jsonContent = canonicalIds(gson.toJson(model), config);
        String shortName = config.getOriginalShortName();

        Path outputFile = outputFolder.resolve(shortName + FileUtils.JSON_EXTENSION);
        if (shouldPreserveExistingBlockstate(outputFile, config, jsonContent))
            return;
        FileUtils.writeString(outputFile, jsonContent);
    }

    private static String canonicalIds(String json, InfoType config)
    {
        String canonical = json;
        for (String ending : List.of("\"", "_inner\"", "_outer\"", "_top\"", "_double\"", "_connected\"", "_frame\""))
            canonical = canonical.replace(FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getShortName() + ending, FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getOriginalShortName() + ending);
        return canonical;
    }

    private static void restoreOriginal(Path folder, InfoType config, java.util.Map<String, String> previous)
    {
        String alias = previous.get(config.getOriginalShortName());
        if (alias == null || alias.equals(config.getOriginalShortName()))
            return;
        Path original = folder.resolve(config.getOriginalShortName() + FileUtils.JSON_EXTENSION);
        Path old = folder.resolve(alias + FileUtils.JSON_EXTENSION);
        try
        {
            if (!Files.exists(original) && Files.isRegularFile(old))
                Files.copy(old, original);
        }
        catch (IOException e)
        {
            FlansLog.log.error("Could not restore authored asset '{}' from '{}'", original, old, e);
        }
    }

    private static boolean shouldPreserveExistingBlockModel(Path file)
    {
        if (!Files.isRegularFile(file))
            return false;
        try
        {
            JsonObject model = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            return !ResourceUtils.isGeneratedBlockModel(model);
        }
        catch (IOException | IllegalStateException | JsonSyntaxException e)
        {
            return false;
        }
    }

    private static boolean shouldPreserveExistingBlockstate(Path file, InfoType config, String generatedJson)
    {
        if (!Files.isRegularFile(file))
            return false;
        try
        {
            JsonObject existing = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            String originalJson = generatedJson.replace(FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getShortName(), FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getOriginalShortName());
            // The state of a block without any properties is a generated one too, from before its definition gave it some.
            JsonElement plain = gson.toJsonTree(ResourceUtils.BlockStateJson.single(FlansMod.FLANSMOD_ID + BLOCK_INFIX + config.getOriginalShortName()));
            return !existing.equals(plain) && !existing.equals(JsonParser.parseString(generatedJson)) && !existing.equals(JsonParser.parseString(originalJson));
        }
        catch (IOException | IllegalStateException | JsonSyntaxException e)
        {
            return false;
        }
    }
}
