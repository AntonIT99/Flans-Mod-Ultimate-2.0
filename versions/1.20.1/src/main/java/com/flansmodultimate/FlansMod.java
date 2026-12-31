package com.flansmodultimate;

import com.flansmodultimate.apocalyse.ApocalypseContent;
import com.flansmodultimate.apocalyse.ApocalypseWorldAddition;
import com.flansmodultimate.common.entity.FriendlyFireRules;
import com.flansmodultimate.common.entity.bot.FlanBot;
import com.flansmodultimate.common.eras.EraRestrictions;
import com.flansmodultimate.common.eras.IssueDates;
import com.flansmodultimate.common.teams.TeamsEraScope;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.*;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.platform.ModBootstrap;
import com.flansmodultimate.platform.registry.RegistryEntry;
import com.flansmodultimate.util.ModLogFile;
import lombok.Getter;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.*;
import java.util.function.Supplier;

@Mod(FlansMod.MOD_ID)
public class FlansMod
{
    public static final String MOD_ID = "flansmodultimate";
    public static final String FLANSMOD_ID = "flansmod";
    public static final String APOCALYPSE_ID = "flansmodapocalypse";
    public static final String PACKS_MANAGER_ID = "flansmodultimate_packs_manager";

    public static final TeamsManager teamsManager = new TeamsManager();
    public static final int DUNGEON_LOOT_CHANCE = 500;

    // Resource Locations
    public static final ResourceLocation PAINTJOB = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "paintjob");
    public static final ResourceLocation THROWING = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, "throwing");

    private static final Map<EnumType, List<RegistryEntry<Item>>> items = new EnumMap<>(EnumType.class);
    @Getter
    private static final Map<EnumType, Map<String, RegistryEntry<Block>>> blocks = new EnumMap<>(EnumType.class);
    private static final Map<ResourceLocation, RegistryEntry<SoundEvent>> sounds = new HashMap<>();
    @Getter
    private static final Map<ResourceLocation, TypeFile> soundsOrigins = new HashMap<>();

    @SuppressWarnings("java:S1118")
    public FlansMod(FMLJavaModLoadingContext context)
    {
        ModLogFile.initialize(MOD_ID);
        Arrays.stream(EnumType.values()).filter(EnumType::isHasItem).forEach(type -> items.put(type, new ArrayList<>()));
        Arrays.stream(EnumType.values()).filter(EnumType::isHasBlock).forEach(type -> blocks.put(type, new HashMap<>()));

        // Loader setup: mixins, configs and mod-bus listeners
        IEventBus modEventBus = ModBootstrap.initialize(context);

        ApocalypseContent.register(modEventBus);
        ApocalypseWorldAddition.register();

        // Init Registries
        FlansModRegistries.register(modEventBus);

        PacksManagerExtraction.waitForPacksManagerExtractionIfPresent();

        // Register Everything
        IssueDates.loadAll();
        EraRestrictions.addProvider(new TeamsEraScope());
        FriendlyFireRules.add(FlanBot::sparesFriendly);
        CategoryManager.loadAll();
        ForeignMappings.load();
        ContentManager.reconcileContentPackLocations();
        ContentManager.findContentInFlanFolder();
        ContentManager.readContentPacks();
        FlansModSounds.registerSounds();
        FlansModCreativeTabs.registerCreativeModeTabs();
    }

    static Block[] getRegisteredBlocks(EnumType type)
    {
        Map<String, RegistryEntry<Block>> registeredBlocks = blocks.get(type);
        if (registeredBlocks == null)
            return new Block[0];
        return registeredBlocks.values().stream().map(RegistryEntry::get).toArray(Block[]::new);
    }

    public static void registerItem(String itemName, EnumType type, Supplier<? extends Item> initItem)
    {
        items.get(type).add(RegistryEntry.of(FlansModRegistries.itemRegistry.register(itemName, initItem)));
    }

    /** Registers an item that worlds may still hold but that is offered nowhere, so {@link #getItems()} leaves it out. */
    public static void registerHiddenItem(String itemName, Supplier<? extends Item> initItem)
    {
        FlansModRegistries.itemRegistry.register(itemName, initItem);
    }

    public static void registerBlock(String blockName, EnumType type, Supplier<? extends Block> initItem)
    {
        blocks.get(type).put(blockName, RegistryEntry.of(FlansModRegistries.blockRegistry.register(blockName, initItem)));
    }

    public static void registerSound(String soundName, @Nullable TypeFile typeFile)
    {
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, soundName);
        if (sounds.containsKey(rl))
            return;

        RegistryEntry<SoundEvent> soundEvent = RegistryEntry.of(FlansModRegistries.soundEventRegistry.register(soundName, () -> SoundEvent.createVariableRangeEvent(rl)));
        sounds.put(rl, soundEvent);
        if (typeFile != null)
            soundsOrigins.put(rl, typeFile);
    }

    @Unmodifiable
    public static List<RegistryEntry<Item>> getItems()
    {
        return items.values().stream().flatMap(List::stream).toList();
    }

    public static List<RegistryEntry<Item>> getItems(EnumType type)
    {
        return items.get(type);
    }

    @Unmodifiable
    public static List<RegistryEntry<Item>> getItems(Set<EnumType> types)
    {
        return types.stream().map(items::get).flatMap(List::stream).toList();
    }

    public static Optional<RegistryEntry<SoundEvent>> getSoundEvent(String soundName)
    {
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(FlansMod.FLANSMOD_ID, soundName);
        return Optional.ofNullable(sounds.get(rl));
    }
}
