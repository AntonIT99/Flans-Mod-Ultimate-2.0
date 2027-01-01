package com.flansmodultimate.content;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/** Supplies enabled packaged assets and recipes as required, top-priority built-in packs. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PackagedContentRepositorySource
{
    public static RepositorySource create(PackType packType)
    {
        return acceptor -> loadPacks(packType, acceptor);
    }

    private static void loadPacks(PackType packType, Consumer<Pack> acceptor)
    {
        for (PackagedContentLoader.RegisteredModule module : PackagedContentLoader.getRegisteredModules())
        {
            if (packType == PackType.CLIENT_RESOURCES)
            {
                // Several packs of the module keep their item models in its shared assets.
                addPack(acceptor, module.modId() + ":assets", "Official Flan content assets",
                    location -> new FilteringPackResources(new PathPackResources(location, module.resourceRoot()), packType, ModernAssetAliases.forRenamedEntries(module.providers())));
                for (PackagedContentProvider provider : module.providers())
                {
                    // Enabled packs only: a disabled pack's own textures, models and sounds stay unloaded.
                    if (provider.hasLocalAssets())
                    {
                        Path root = module.contentRoot().resolve(provider.getPackId());
                        // An entry renamed for an ID another pack holds still finds its model under the new ID.
                        addPack(acceptor, localAssetsPackId(module.modId(), provider.getPackId()), provider.getName() + " assets",
                            location -> new FilteringPackResources(new PathPackResources(location, root), packType, ModernAssetAliases.forRenamedEntries(List.of(provider))));
                    }
                }
                addEncryptedResourcePack(acceptor, module);
                addSelectableSoundPacks(acceptor, module);
                continue;
            }

            for (PackagedContentProvider provider : module.providers())
            {
                Path logicalPackRoot = module.contentRoot().resolve(provider.getPackId());
                if (java.nio.file.Files.isDirectory(logicalPackRoot.resolve("data")))
                {
                    addPack(acceptor, module.modId() + ":" + provider.getPackId(), provider.getName(), logicalPackRoot);
                }
            }
        }
    }

    private static void addEncryptedResourcePack(Consumer<Pack> acceptor, PackagedContentLoader.RegisteredModule module)
    {
        Path bundlePath = module.resourceRoot().resolve(EncryptedResourcePack.BUNDLE_RESOURCE_PATH);
        if (!java.nio.file.Files.isRegularFile(bundlePath))
            return;

        // PackRepository sorts each repository source by ID and inserts required TOP packs
        // in reverse discovery order. The leading underscore makes this pack sort before ":assets",
        // which places the encrypted overlay after the normal assets in the effective stack.
        String id = encryptedPackId(module.modId());
        PackLocationInfo location = new PackLocationInfo(id, Component.literal("Optional uncensored Flan content"), PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier resources = new Pack.ResourcesSupplier()
        {
            @Override
            public PackResources openPrimary(PackLocationInfo info)
            {
                return new EncryptedResourcePack(info, module.modId(), bundlePath);
            }

            @Override
            public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata)
            {
                return new EncryptedResourcePack(info, module.modId(), bundlePath);
            }
        };
        PackSelectionConfig selection = new PackSelectionConfig(true, Pack.Position.TOP, true);
        Pack pack = Pack.readMetaAndCreate(location, resources, PackType.CLIENT_RESOURCES, selection);
        if (pack != null)
            acceptor.accept(pack);
    }

    /** Unlike the packs above, these are off until the player selects them. */
    private static void addSelectableSoundPacks(Consumer<Pack> acceptor, PackagedContentLoader.RegisteredModule module)
    {
        for (SelectableSoundPacks.SoundPack soundPack : SelectableSoundPacks.find(module.modId(), module.resourceRoot()))
        {
            PackLocationInfo location = new PackLocationInfo(soundPack.id(), Component.literal(soundPack.title()), PackSource.BUILT_IN, Optional.empty());
            Pack pack = Pack.readMetaAndCreate(location, new PathPackResources.PathResourcesSupplier(soundPack.root()), PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(false, Pack.Position.TOP, false));
            if (pack != null)
                acceptor.accept(pack);
        }
    }

    static String encryptedPackId(String modId)
    {
        return modId + ":_encrypted_assets";
    }

    /**
     * Required TOP packs are inserted in key order, each below the ones before it. Extending the
     * shared ":assets" ID sorts a pack's own assets after it, so the module's shared assets win.
     */
    static String localAssetsPackId(String modId, String packId)
    {
        return modId + ":assets/" + packId;
    }

    private static void addPack(Consumer<Pack> acceptor, String id, String displayName, Path root)
    {
        addPack(acceptor, id, displayName, location -> new PathPackResources(location, root));
    }

    private static void addPack(Consumer<Pack> acceptor, String id, String displayName, Function<PackLocationInfo, PackResources> opener)
    {
        Pack.ResourcesSupplier resources = new Pack.ResourcesSupplier()
        {
            @Override
            public PackResources openPrimary(PackLocationInfo location)
            {
                return opener.apply(location);
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata)
            {
                return opener.apply(location);
            }
        };
        PackLocationInfo location = new PackLocationInfo(id, Component.literal(displayName), PackSource.BUILT_IN, Optional.empty());
        PackSelectionConfig selection = new PackSelectionConfig(true, Pack.Position.TOP, true);
        // Logical pack directories contain data but no pack.mcmeta. Supply the
        // metadata here, as the 1.20.1 Pack.Info constructor did, so NeoForge
        // does not silently discard their recipes during repository discovery.
        Pack.Metadata metadata = new Pack.Metadata(Component.literal(displayName), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
        acceptor.accept(new Pack(location, resources, metadata, selection));
    }
}
