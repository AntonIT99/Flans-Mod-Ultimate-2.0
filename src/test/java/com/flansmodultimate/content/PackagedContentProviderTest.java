package com.flansmodultimate.content;

import com.flansmodultimate.util.TapCompatModels;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class PackagedContentProviderTest
{
    @TempDir
    Path tempDir;

    @Test
    void developmentProviderUsesResolvedResourceDirectories() throws Exception
    {
        Path content = Files.createDirectories(tempDir.resolve("resources/flans_content/parts"));
        Path assets = Files.createDirectories(tempDir.resolve("resources/assets/flansmod"));
        Path models = Files.createDirectories(tempDir.resolve("resources/flans_models"));
        PackagedContentProvider provider = provider(tempDir, content, assets, models, false);

        assertTrue(provider.isDirectory());
        assertFalse(provider.isArchive());
        assertEquals("Flan's Mod Official Content Packs", provider.getConflictDisplayName());
        assertEquals(content, provider.getContentRoot(null));
        assertEquals(assets.resolve("textures"), provider.getTextureSourcePath(null));
        assertEquals(models.resolve("com/flansmod/client/model/ModelTest.class"), provider.getModelPath("com.flansmod.client.model.ModelTest", null));
    }

    @Test
    void developmentPathsLeaveTheLoaderFileSystemForTheModuleFolder() throws Exception
    {
        Path module = Files.createDirectories(tempDir.resolve("module/resources"));
        Path assets = Files.createDirectories(module.resolve("assets/flansmod"));
        Path jar = tempDir.resolve("union-stand-in.jar");
        try (FileSystem fs = FileSystems.newFileSystem(URI.create("jar:" + jar.toUri()), Map.of("create", "true")))
        {
            Path virtualAssets = Files.createDirectories(fs.getPath("/assets/flansmod"));
            Path virtualClasses = Files.createDirectories(fs.getPath("/com/flansmod"));

            assertEquals(assets, PackagedContentLoader.developmentPath(module, virtualAssets, false));
            // Classes live in another output folder, and production reads the installed JAR.
            assertEquals(virtualClasses, PackagedContentLoader.developmentPath(module, virtualClasses, false));
            assertEquals(virtualAssets, PackagedContentLoader.developmentPath(module, virtualAssets, true));
            assertEquals(assets, PackagedContentLoader.developmentPath(module, assets, false));
        }
    }

    @Test
    void productionProviderResolvesStablePathsInsideJarFileSystem() throws Exception
    {
        Path jar = tempDir.resolve("official-packs.jar");
        try (FileSystem fs = FileSystems.newFileSystem(URI.create("jar:" + jar.toUri()), Map.of("create", "true")))
        {
            Files.createDirectories(fs.getPath("/flans_content/parts"));
            Files.createDirectories(fs.getPath("/assets/flansmod"));
            Files.createDirectories(fs.getPath("/flans_models"));
        }

        PackagedContentProvider provider = provider(jar, tempDir, tempDir, tempDir, true);
        assertTrue(provider.isArchive());
        assertFalse(provider.isDirectory());
        assertThrows(IllegalStateException.class, () -> provider.getContentRoot(null));

        try (FileSystem fs = FileSystems.newFileSystem(jar))
        {
            assertEquals(fs.getPath("/flans_content/parts"), provider.getContentRoot(fs));
            assertEquals(fs.getPath("/assets/flansmod/textures"), provider.getTextureSourcePath(fs));
            assertEquals(fs.getPath("/flans_models/com/flansmod/client/model/ModelTest.class"), provider.getModelPath("com.flansmod.client.model.ModelTest", fs));
        }
    }

    @Test
    void packAssetsComeAfterTheSharedAssetsAndAreAlwaysIndexed() throws Exception
    {
        Path content = Files.createDirectories(tempDir.resolve("resources/flans_content/ww2/definitions"));
        Path shared = Files.createDirectories(tempDir.resolve("resources/assets/flansmod"));
        Path local = Files.createDirectories(tempDir.resolve("resources/flans_content/ww2/assets/flansmod"));
        Path models = Files.createDirectories(tempDir.resolve("resources/flans_models"));
        PackagedContentProvider provider = new PackagedContentProvider("WW2", "Official", "ww2", tempDir, content, shared, models, "flans_content/ww2/definitions", "assets/flansmod",
            "flans_models", local, "flans_content/ww2/assets/flansmod", false, false, true);

        assertTrue(provider.hasLocalAssets());
        assertTrue(provider.shouldIndexAssetsForConflicts());
        assertEquals(List.of(shared, local), provider.getAssetsPaths(null));
        assertEquals(List.of(local), provider.getIndexedAssetsPaths(null));
        assertEquals(List.of("/flans_content/ww2/assets/flansmod"), provider.getIndexedArchiveAssetsRoots());
        assertFalse(provider(tempDir, content, shared, models, false).hasLocalAssets());
        assertEquals(List.of(shared), provider(tempDir, content, shared, models, false).getAssetsPaths(null));
    }

    @Test
    void packWithItsOwnModelsFolderLoadsItsClassesApart() throws Exception
    {
        Path moduleModels = Files.createDirectories(tempDir.resolve("resources/flans_models"));
        Path ww1 = Files.createDirectories(tempDir.resolve("resources/flans_content/ww1"));
        Path ww2 = Files.createDirectories(tempDir.resolve("resources/flans_content/ww2"));
        Path ww2Models = Files.createDirectories(ww2.resolve("models"));

        PackagedContentLoader.ModelRoots shared = PackagedContentLoader.modelRoots(ww1, "flans_content/ww1", moduleModels, "flans_models");
        PackagedContentLoader.ModelRoots own = PackagedContentLoader.modelRoots(ww2, "flans_content/ww2", moduleModels, "flans_models");

        assertEquals(new PackagedContentLoader.ModelRoots(moduleModels, "flans_models"), shared);
        assertEquals(new PackagedContentLoader.ModelRoots(ww2Models, "flans_content/ww2/models"), own);
        Path content = Files.createDirectories(ww2.resolve("definitions"));
        Path assets = Files.createDirectories(tempDir.resolve("resources/assets/flansmod"));
        PackagedContentProvider sharedProvider = provider(tempDir, content, assets, shared.root(), false);
        PackagedContentProvider ownProvider = provider(tempDir, content, assets, own.root(), false);
        assertNotEquals(sharedProvider.getModelSourceId(), ownProvider.getModelSourceId());
        assertEquals(ww2Models.resolve("com/flansmod/client/model/ww2/ModelHelmet.class"), ownProvider.getModelPath("com.flansmod.client.model.ww2.ModelHelmet", null));
    }

    @Test
    void bundledTapPackIsRecognisedByThePackMcmetaOfItsDefinitions() throws Exception
    {
        Path assets = Files.createDirectories(tempDir.resolve("resources/assets/flansmod"));
        Path tap = Files.createDirectories(tempDir.resolve("resources/flans_content/redemption/definitions"));
        Path other = Files.createDirectories(tempDir.resolve("resources/flans_content/ww2/definitions"));
        Files.writeString(tap.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":1,\"description\":\"Tyrants And Plebeians Exorcism\"}}");

        assertTrue(TapCompatModels.isTapPack(provider(tempDir, tap, assets, Files.createDirectories(tap.resolveSibling("models")), false)));
        assertFalse(TapCompatModels.isTapPack(provider(tempDir, other, assets, Files.createDirectories(other.resolveSibling("models")), false)));
    }

    @Test
    void indexesTheSharedAndPackAssetsOfAPackTogether() throws Exception
    {
        ContentFileCache.configure(tempDir.resolve("cache"));
        try
        {
            Path content = Files.createDirectories(tempDir.resolve("resources/flans_content/ww2/definitions"));
            Path shared = tempDir.resolve("resources/assets/flansmod");
            Path local = tempDir.resolve("resources/flans_content/ww2/assets/flansmod");
            for (Path texture : List.of(shared.resolve("textures/item/rifle.png"), local.resolve("textures/item/tank.png"), shared.resolve("textures/skins/rifle_skin.png"),
                local.resolve("textures/skins/tank_skin.png")))
            {
                Files.createDirectories(texture.getParent());
                Files.write(texture, new byte[] {1, 2, 3});
            }
            PackagedContentProvider provider = new PackagedContentProvider("WW2", "Official", "ww2", tempDir, content, shared, tempDir, "flans_content/ww2/definitions", "assets/flansmod",
                "flans_models", local, "flans_content/ww2/assets/flansmod", false, true, true);

            assertEquals(Set.of("item/rifle", "item/tank"), PackAssetIndex.modern(provider).textures().keySet());
            assertEquals(Set.of("rifle_skin", "tank_skin"), PackAssetIndex.legacyNames(provider).get(ContentPackPaths.FOLDER_TEXTURES_SKINS).keySet());
        }
        finally
        {
            ContentFileCache.configure(null);
        }
    }

    /** Required TOP packs stack in key order, the first highest: encrypted overlay, shared assets, then each pack's own. */
    @Test
    void packAssetPacksSortBelowTheSharedAndEncryptedPacks()
    {
        String shared = "flansmodultimate_officialpacks:assets";
        String local = PackagedContentRepositorySource.localAssetsPackId("flansmodultimate_officialpacks", "ww2");

        assertTrue(PackagedContentRepositorySource.encryptedPackId("flansmodultimate_officialpacks").compareTo(shared) < 0);
        assertTrue(shared.compareTo(local) < 0);
        assertTrue(local.compareTo("flansmodultimate_warfare44:assets") < 0);
    }

    @Test
    void readsJsonPackDisplayNames() throws Exception
    {
        Path mapping = tempDir.resolve("pack_names.json");
        Files.writeString(mapping, """
            {
              "modernwarfare": "Modern Warfare Content Pack",
              "parts": "Parts Content Pack"
            }
            """);

        assertEquals(Map.of("modernwarfare", "Modern Warfare Content Pack", "parts", "Parts Content Pack"), PackagedContentLoader.loadDisplayNames(mapping));
    }

    @Test
    void rewritesPackSelectionInIdOrderWithDisplayNamesAndPreservesDisabledPacks() throws Exception
    {
        Path selection = tempDir.resolve("example-content-packs.toml");
        Files.writeString(selection, """
            [contentPacks]
            #Load the packaged content pack 'zpack'.
            zpack = false
            apack2 = true
            """);

        Set<String> enabled = PackagedContentLoader.loadEarlySelection(mock(FMLJavaModLoadingContext.class), selection,
            List.of("apack1", "apack2", "required", "zpack"), Set.of("required"), Map.of("apack1", "Zulu Pack", "apack2", "Beta Pack"));

        assertEquals(Set.of("apack1", "apack2", "required"), enabled);
        assertEquals(List.of(
            "#Pack selection is applied during item registration and therefore requires a game restart.",
            "[contentPacks]",
            "#Load the packaged content pack 'Zulu Pack'.",
            "apack1 = true",
            "#Load the packaged content pack 'Beta Pack'.",
            "apack2 = true",
            "#Load the packaged content pack 'Zpack'.",
            "zpack = false"), Files.readAllLines(selection).stream().map(String::strip).filter(line -> !line.isEmpty()).toList());
    }

    private static PackagedContentProvider provider(Path modulePath, Path content, Path assets, Path models, boolean archiveBacked)
    {
        return new PackagedContentProvider("Parts (Official)", "Flan's Mod Official Content Packs", "parts", modulePath, content, assets, models, "flans_content/parts", "assets/flansmod",
            "flans_models", archiveBacked, true);
    }
}
