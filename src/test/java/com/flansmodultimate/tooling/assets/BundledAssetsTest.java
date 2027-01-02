package com.flansmodultimate.tooling.assets;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BundledAssetsTest
{
    private static final String OFFICIAL = "src/officialpacks/resources/";
    private static final String WARFARE = "src/warfare44pack/resources/";

    @TempDir
    Path repository;

    /** Every bundled module and the main mod share one game, so their assets must not disagree. Scans every pack, so it runs only before a release. */
    @Test
    @Tag("release")
    void bundledAssetsHaveNoConflicts() throws IOException
    {
        List<String> violations = BundledAssets.scan(Path.of("")).violations();

        assertTrue(violations.isEmpty(), () -> "Bundled asset conflicts:\n" + String.join("\n", violations));
    }

    @Test
    void measurementsOfTheSamePackInTwoModulesAreAConflict() throws IOException
    {
        write(OFFICIAL + "assets/flansmod/muzzle-measurements.json", "{\"version\":2,\"inputs\":{},\"packs\":{\"Shared Pack\":{\"trees\":\"a\"},\"Own Pack\":{\"trees\":\"b\"}}}");
        write(WARFARE + "assets/flansmod/muzzle-measurements.json", "{\"version\":2,\"inputs\":{},\"packs\":{\"Shared Pack\":{\"trees\":\"c\"},\"Another Pack\":{\"trees\":\"d\"}}}");

        // Each module ships the measurements of its own packs, so only the pack both claim is a conflict.
        assertEquals(List.of("flansmod/muzzle-measurements.json > Shared Pack differs between officialpacks, warfare44pack"), scan().violations());
    }

    @Test
    void packFileDifferingFromSharedFileIsAConflict() throws IOException
    {
        write(OFFICIAL + "assets/flansmod/textures/item/ak47.png", "shared");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/textures/item/ak47.png", "pack");

        assertEquals(List.of("flansmod/textures/item/ak47.png differs between officialpacks, officialpacks/ww2"), scan().violations());
    }

    @Test
    void identicalCopiesAreAllowedAndReportedAcrossModules() throws IOException
    {
        write(OFFICIAL + "assets/flansmod/textures/item/ak47.png", "same");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/textures/item/ak47.png", "same");
        write(WARFARE + "assets/flansmod/textures/item/ak47.png", "same");

        BundledAssets assets = scan();

        assertEquals(List.of(), assets.violations());
        assertEquals(1, assets.getDuplicates().size());
    }

    @Test
    void soundsMayDifferBetweenModulesButNotWithinOne() throws IOException
    {
        write(OFFICIAL + "assets/flansmod/sounds/bullet.ogg", "official");
        write(WARFARE + "assets/flansmod/sounds/bullet.ogg", "warfare");
        write(OFFICIAL + "assets/flansmod/sounds.json", "{\"bullet\": {\"sounds\": [\"flansmod:bullet\"]}}");
        write(WARFARE + "assets/flansmod/sounds.json", "{\"bullet\": {\"sounds\": [\"flansmod:other\"]}}");
        write(WARFARE + "flans_content/warfare44/assets/flansmod/sounds/bullet.ogg", "pack");

        BundledAssets assets = scan();

        assertEquals(List.of("flansmod/sounds/bullet.ogg differs between officialpacks, warfare44pack, warfare44pack/warfare44"), assets.violations());
        assertTrue(assets.getDifferences().stream().anyMatch(difference -> difference.allowed() && difference.item().name().equals("bullet")));
    }

    @Test
    void mergedFilesAreComparedPerKey() throws IOException
    {
        write(OFFICIAL + "assets/flansmod/lang/en_us.json", "{\"item.ak47\": \"AK-47\", \"item.m4\": \"M4\"}");
        write(WARFARE + "assets/flansmod/lang/en_us.json", "{\"item.ak47\": \"AK47\", \"item.mp40\": \"MP 40\"}");
        write(OFFICIAL + "assets/flansmod/sound-lengths.json", "{\"version\": 2, \"sounds\": {\"a.ogg\": {\"key\": \"a\", \"ticks\": 3}}}");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/sound-lengths.json", "{\"version\": 2, \"sounds\": {\"a.ogg\": {\"ticks\": 3, \"key\": \"a\"}}}");

        assertEquals(List.of("flansmod/lang/en_us.json > item.ak47 differs between officialpacks, warfare44pack"), scan().violations());
    }

    @Test
    void referencesToAnotherPacksOwnAssetsFail() throws IOException
    {
        write(OFFICIAL + "assets/flansmod/textures/item/shared.png", "shared");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/textures/item/tiger.png", "tiger");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/sounds/tigershoot.ogg", "shot");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/models/item/tiger.json", "{\"textures\": {\"layer0\": \"flansmod:item/tiger\"}}");
        write(OFFICIAL + "flans_content/modern/assets/flansmod/models/item/t90.json", "{\"textures\": {\"layer0\": \"flansmod:item/tiger\", \"layer1\": \"flansmod:item/shared\"}}");
        write(OFFICIAL + "flans_content/modern/definitions/vehicles/T90.txt", "ShortName t90\nIcon shared\nShootSound TigerShoot\nAddItem tigershoot\n");

        assertEquals(
            List.of("officialpacks/modern flansmod/models/item/t90.json refers to flansmod/textures/item/tiger.png, which only officialpacks/ww2 ship in their own assets; move it to shared assets",
                "officialpacks/modern definitions/vehicles/T90.txt:3 names 'TigerShoot', which only officialpacks/ww2 ship in their own assets; move it to shared assets"),
            scan().violations());
    }

    @Test
    void packsOfOtherModulesAreNotCheckedForReferences() throws IOException
    {
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/sounds/tigershoot.ogg", "shot");
        write(WARFARE + "flans_content/warfare44/definitions/vehicles/Tiger.txt", "ShortName tiger\nShootSound TigerShoot\n");

        assertEquals(List.of(), scan().violations());
    }

    @Test
    void noneAndPaintjobDyesAreNoAssetReferences() throws IOException
    {
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/sounds/none.ogg", "silence");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/textures/item/16.png", "icon");
        write(OFFICIAL + "flans_content/ww2/assets/flansmod/textures/skins/orange.png", "skin");
        write(OFFICIAL + "flans_content/modern/definitions/guns/Deagle.txt",
            "ShortName deagle\nShootSound None\nPaintjob Gold Gold orange 16\nAdvPaintjob Tiger Gold Gold orange 16\nPaintjob Pink orange\n");

        assertEquals(List.of("officialpacks/modern definitions/guns/Deagle.txt:5 names 'orange', which only officialpacks/ww2 ship in their own assets; move it to shared assets"),
            scan().violations());
    }

    @Test
    void defaultSoundPriorityFollowsModIdsThenMainMod() throws IOException
    {
        write("src/main/resources/assets/flansmod/sounds/bullet.ogg", "main");
        write(WARFARE + "assets/flansmod/sounds/bullet.ogg", "warfare");
        write(WARFARE + "flans_content/warfare44/definitions/guns/Kar98k.txt", "ShortName kar98k\n");
        write(OFFICIAL + "flans_content/ww2/definitions/guns/M1.txt", "ShortName m1\n");
        write("src/warfare44pack/fmu-module.gradle", "registerFmuModule(sourceSet: 'warfare44pack', modId: 'flansmodultimate_warfare44')");
        write("src/officialpacks/fmu-module.gradle", "registerFmuModule(sourceSet: 'officialpacks', modId: 'flansmodultimate_officialpacks')");

        BundledAssets assets = scan();

        assertEquals(List.of("officialpacks", "warfare44pack", "main"), assets.soundPriorityOrder());
        BundledAssets.Difference bullet = assets.getDifferences().get(0);
        assertEquals("warfare44pack", assets.defaultWinner(bullet.occurrences()).tree().label());
        assertTrue(AssetConflictReport.write(assets).contains("| `flansmod/sounds/bullet.ogg` | warfare44pack | main |"));
    }

    @Test
    void pngsWithTheSamePixelsInAnotherEncodingAreDuplicatesNotConflicts() throws IOException
    {
        // A grey texture stored as greyscale and as RGB: other bytes, same pixels, as after lossless recompression.
        BufferedImage grey = new BufferedImage(2, 1, BufferedImage.TYPE_BYTE_GRAY);
        grey.getRaster().setSamples(0, 0, 2, 1, 0, new int[]{0x83, 0x20});
        BufferedImage rgb = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
        rgb.setRGB(0, 0, 0x838383);
        rgb.setRGB(1, 0, 0x202020);
        png(OFFICIAL + "assets/flansmod/textures/item/ak47.png", grey);
        png(WARFARE + "assets/flansmod/textures/item/ak47.png", rgb);
        png(WARFARE + "assets/flansmod/textures/item/m1.png", rgb);
        rgb.setRGB(1, 0, 0x212121);
        png(OFFICIAL + "assets/flansmod/textures/item/m1.png", rgb);

        BundledAssets assets = scan();

        assertEquals(List.of("flansmod/textures/item/m1.png differs between officialpacks, warfare44pack"), assets.violations());
        assertEquals(1, assets.getDuplicates().size());
    }

    @Test
    void modulesSharingOneRepositoryAreScannedWithTheirOwnModIds() throws IOException
    {
        write("src/archive/fmu-module.gradle", "['first', 'second'].each { apply from: file(\"src/archive/${it}/fmu-module.gradle\") }");
        write("src/archive/first/fmu-module.gradle", "registerFmuModule(sourceSet: 'first', modId: 'flansmodultimate_first')");
        write("src/archive/second/fmu-module.gradle", "registerFmuModule(sourceSet: 'second', modId: 'flansmodultimate_second')");
        write("src/archive/first/resources/assets/flansmod/textures/item/ak47.png", "first");
        write("src/archive/second/resources/flans_content/pack/assets/flansmod/textures/item/ak47.png", "second");

        BundledAssets assets = scan();

        assertEquals(List.of("flansmod/textures/item/ak47.png differs between first, second/pack"), assets.violations());
        assertEquals("flansmodultimate_second", assets.modId("second"));
    }

    private BundledAssets scan() throws IOException
    {
        return BundledAssets.scan(repository);
    }

    private void png(String relative, BufferedImage image) throws IOException
    {
        Path file = repository.resolve(relative);
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private void write(String relative, String content) throws IOException
    {
        Path file = repository.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
