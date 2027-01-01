package com.flansmodultimate.content;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.flag.FeatureFlagSet;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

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
                addPack(acceptor, packType, module.modId() + ":assets", "Official Flan content assets",
                    packId -> new FilteringPackResources(new PathPackResources(packId, module.resourceRoot(), true), packType, ModernAssetAliases.forRenamedEntries(module.providers())));
                for (PackagedContentProvider provider : module.providers())
                {
                    // Enabled packs only: a disabled pack's own textures, models and sounds stay unloaded.
                    if (provider.hasLocalAssets())
                    {
                        Path root = module.contentRoot().resolve(provider.getPackId());
                        // An entry renamed for an ID another pack holds still finds its model under the new ID.
                        addPack(acceptor, packType, localAssetsPackId(module.modId(), provider.getPackId()), provider.getName() + " assets",
                            packId -> new FilteringPackResources(new PathPackResources(packId, root, true), packType, ModernAssetAliases.forRenamedEntries(List.of(provider))));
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
                    addPack(acceptor, packType, module.modId() + ":" + provider.getPackId(), provider.getName(), logicalPackRoot);
                }
            }
        }
    }

    private static void addEncryptedResourcePack(Consumer<Pack> acceptor, PackagedContentLoader.RegisteredModule module)
    {
        Path bundlePath = module.resourceRoot().resolve(EncryptedResourcePack.BUNDLE_RESOURCE_PATH);
        if (!java.nio.file.Files.isRegularFile(bundlePath))
            return;

        // PackRepository stores discovered packs in a sorted map and inserts required TOP packs
        // in reverse key order. The leading underscore makes this pack sort before ":assets",
        // which places the encrypted overlay after the normal assets in the effective stack.
        String id = encryptedPackId(module.modId());
        int packFormat = SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
        Pack.Info info = new Pack.Info(Component.literal("Optional uncensored Flan content"), packFormat, packFormat, FeatureFlagSet.of(), false);
        Pack.ResourcesSupplier resources = packId -> new EncryptedResourcePack(packId, module.modId(), bundlePath);
        Pack pack = Pack.create(id, Component.literal("Optional uncensored Flan content"), true, resources, info, PackType.CLIENT_RESOURCES, Pack.Position.TOP, true,
            PackSource.BUILT_IN);
        acceptor.accept(pack);
    }

    /** Unlike the packs above, these are off until the player selects them. */
    private static void addSelectableSoundPacks(Consumer<Pack> acceptor, PackagedContentLoader.RegisteredModule module)
    {
        for (SelectableSoundPacks.SoundPack soundPack : SelectableSoundPacks.find(module.modId(), module.resourceRoot()))
        {
            Pack pack = Pack.readMetaAndCreate(soundPack.id(), Component.literal(soundPack.title()), false, id -> soundPack.open(), PackType.CLIENT_RESOURCES, Pack.Position.TOP,
                PackSource.BUILT_IN);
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

    private static void addPack(Consumer<Pack> acceptor, PackType packType, String id, String displayName, Path root)
    {
        addPack(acceptor, packType, id, displayName, packId -> new PathPackResources(packId, root, true));
    }

    private static void addPack(Consumer<Pack> acceptor, PackType packType, String id, String displayName, Pack.ResourcesSupplier resources)
    {
        int packFormat = SharedConstants.getCurrentVersion().getPackVersion(packType);
        Pack.Info info = new Pack.Info(Component.literal(displayName), packFormat, packFormat, FeatureFlagSet.of(), false);
        Pack pack = Pack.create(id, Component.literal(displayName), true, resources, info, packType, Pack.Position.TOP, true, PackSource.BUILT_IN);
        acceptor.accept(pack);
    }
}
