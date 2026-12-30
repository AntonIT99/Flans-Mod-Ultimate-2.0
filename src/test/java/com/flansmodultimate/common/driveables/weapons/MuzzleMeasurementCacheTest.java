package com.flansmodultimate.common.driveables.weapons;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.types.*;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.platform.PlatformPaths;
import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * The cache has to hand a restarted game exactly what measuring gave the last
 * one, and nothing when it was stored for other content.
 */
class MuzzleMeasurementCacheTest
{
    private static final IContentProvider PACK = new ContentPack("cachePack", Path.of("build", "test-packs", "cache"));

    private static VehicleType vehicle()
    {
        VehicleType vehicle = new VehicleType();
        vehicle.load(new TypeFile("cacheVehicle", EnumType.VEHICLE, PACK, List.of("ShortName cacheVehicle", "Driver 0 0 0", "BarrelPosition 10 20 0")));
        return vehicle;
    }

    private static AAGunType aaGun()
    {
        AAGunType aaGun = new AAGunType();
        aaGun.load(new TypeFile("cacheAaGun", EnumType.AA_GUN, PACK, List.of("ShortName cacheAaGun", "NumBarrels 2")));
        return aaGun;
    }

    private static GunType deployedGun()
    {
        GunType gun = new GunType();
        gun.load(new TypeFile("cacheDeployedGun", EnumType.GUN, PACK, List.of("ShortName cacheDeployedGun", "Deployable True")));
        return gun;
    }

    @Test
    void storedResultsReplayOntoFreshlyReadTypes()
    {
        MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
        MuzzleMeasurementCache.recordMove(results, vehicle(), new MuzzleMeasurementCache.Move(false, false, 0, 30F, 22F, -4F));
        MuzzleMeasurementCache.recordBarrels(results, aaGun(), new Vec3[]{new Vec3(1, 2, 3), new Vec3(1, 2, -3)}, new Vec3[]{new Vec3(20, 2, 3), new Vec3(20, 2, -3)});
        MuzzleMeasurementCache.recordDeployedGunMuzzle(results, deployedGun(), new Vec3(0, 6, 0), new Vec3(0, 6, 20));

        MuzzleMeasurementCache.Results restored = roundTrip(results);
        VehicleType vehicle = vehicle();
        AAGunType aaGun = aaGun();
        GunType deployedGun = deployedGun();
        int moved = MuzzleMeasurementCache.apply(restored, List.of(vehicle, aaGun, deployedGun));

        assertEquals(1, moved);
        ShootPoint point = vehicle.shootPoints(false).get(0);
        Vector3f root = point.getRootPos().getPosition();
        assertEquals(30F, (root.x + point.getOffPos().x) * 16F, 1.0E-4F);
        assertEquals(-4F, (root.z + point.getOffPos().z) * 16F, 1.0E-4F);
        assertTrue(aaGun.hasMeasuredBarrels());
        assertEquals(new Vec3(20, 2, -3), aaGun.getMeasuredBarrelMuzzles()[1]);
        assertTrue(deployedGun.hasMeasuredDeployableMuzzle());
        assertEquals(new Vec3(0, 6, 20), deployedGun.getMeasuredDeployableMuzzle());
    }

    @Test
    void resultsMeasuredPerTypeMergeIntoOnePassOfResults()
    {
        MuzzleMeasurementCache.Results single = new MuzzleMeasurementCache.Results();
        MuzzleMeasurementCache.Results vehicleResults = new MuzzleMeasurementCache.Results();
        MuzzleMeasurementCache.Results aaGunResults = new MuzzleMeasurementCache.Results();
        for (MuzzleMeasurementCache.Results results : List.of(single, vehicleResults))
        {
            MuzzleMeasurementCache.recordMove(results, vehicle(), new MuzzleMeasurementCache.Move(false, false, 0, 30F, 22F, -4F));
            MuzzleMeasurementCache.recordPivot(results, vehicle(), new MuzzleMeasurementCache.Pivot(1, 2F, 3F, 4F));
        }
        for (MuzzleMeasurementCache.Results results : List.of(single, aaGunResults))
            MuzzleMeasurementCache.recordBarrels(results, aaGun(), new Vec3[]{new Vec3(1, 2, 3)}, new Vec3[]{new Vec3(20, 2, 3)});

        MuzzleMeasurementCache.Results merged = new MuzzleMeasurementCache.Results();
        merged.addAll(aaGunResults);
        merged.addAll(vehicleResults);

        MuzzleMeasurementCache.State expected = new MuzzleMeasurementCache.State();
        expected.packs.put("pack", new MuzzleMeasurementCache.Entry(Map.of(), single));
        MuzzleMeasurementCache.State actual = new MuzzleMeasurementCache.State();
        actual.packs.put("pack", new MuzzleMeasurementCache.Entry(Map.of(), merged));
        assertEquals(MuzzleMeasurementCache.toJson(expected), MuzzleMeasurementCache.toJson(actual));
    }

    @Test
    void storedBarrelsReplayAndFollowTheirPointWhenItMoves()
    {
        MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
        MuzzleMeasurementCache.recordSpread(results, vehicle(), new MuzzleMeasurementCache.Spread(false, false, 0, List.of(new Vector3f(0F, -2F, 6F), new Vector3f(0F, 2F, -6F))));
        MuzzleMeasurementCache.recordMove(results, vehicle(), new MuzzleMeasurementCache.Move(false, false, 0, 30F, 22F, 0F));

        MuzzleMeasurementCache.Results restored = roundTrip(results);
        VehicleType vehicle = vehicle();
        MuzzleMeasurementCache.apply(restored, List.of(vehicle));

        assertEquals(1, restored.mountCount());
        ShootPoint point = vehicle.shootPoints(false).get(0);
        assertEquals(2, point.getBarrelCount());
        Vector3f root = point.getRootPos().getPosition();
        Vector3f second = point.getBarrelOffPos(1);
        assertEquals(30F, (root.x + second.x) * 16F, 1.0E-4F);
        assertEquals(24F, (root.y + second.y) * 16F, 1.0E-4F);
        assertEquals(-6F, (root.z + second.z) * 16F, 1.0E-4F);

        // A later move, such as a debug override, carries the barrels with the point.
        vehicle.setDebugShootPoint(false, 0, new Vector3f(40F, 22F, 0F));
        assertEquals(2, vehicle.shootPoints(false).get(0).getBarrelCount());
    }

    @Test
    void storedSeatGunPivotsReplay()
    {
        MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
        MuzzleMeasurementCache.Pivot pivot = new MuzzleMeasurementCache.Pivot(2, 12F, 30F, -4F);
        MuzzleMeasurementCache.recordPivot(results, vehicle(), pivot);

        MuzzleMeasurementCache.Results restored = roundTrip(results);

        assertNotNull(restored);
        assertEquals(List.of(pivot), restored.pivots.get(MuzzleMeasurementCache.typeKey(vehicle())));
        // A seat without a gun takes none, and applying stored pivots onto it leaves it alone.
        VehicleType vehicle = vehicle();
        assertEquals(0, MuzzleMeasurementCache.apply(restored, List.of(vehicle)));
        assertFalse(vehicle.applyMeasuredGunPivot(2, new Vector3f(12F, 30F, -4F)));
    }

    @Test
    void resultsStoredForOtherContentAreIgnored()
    {
        MuzzleMeasurementCache.State state = new MuzzleMeasurementCache.State();
        state.packs.put("pack", new MuzzleMeasurementCache.Entry(Map.of("definitions", "before"), new MuzzleMeasurementCache.Results()));
        String json = MuzzleMeasurementCache.toJson(state);

        assertNull(MuzzleMeasurementCache.matching(MuzzleMeasurementCache.fromJson(json).packs.get("pack"), Map.of("definitions", "after")));
        assertNotNull(MuzzleMeasurementCache.matching(MuzzleMeasurementCache.fromJson(json).packs.get("pack"), Map.of("definitions", "before")));
    }

    @Test
    void digestedDefinitionsAreNotReadAgainButModelsStillAre(@TempDir Path folder) throws IOException, NoSuchAlgorithmException
    {
        IContentProvider pack = new ContentPack("keyPack", folder);
        Path definition = Files.createDirectories(folder.resolve("vehicles")).resolve("tank.txt");
        Path model = folder.resolve("ModelTank.class");
        Files.writeString(definition, "ShortName tank");
        Files.writeString(model, "model");

        String digested = packsKey(pack, Map.of(pack, "definitions"));
        String undigested = packsKey(pack, Map.of());
        Files.writeString(definition, "ShortName tank2");

        // The digest stands for the definitions, which only a pack without one has read from its folder.
        assertEquals(digested, packsKey(pack, Map.of(pack, "definitions")));
        assertNotEquals(digested, packsKey(pack, Map.of(pack, "other definitions")));
        assertNotEquals(undigested, packsKey(pack, Map.of()));

        Files.writeString(model, "other model");
        assertNotEquals(digested, packsKey(pack, Map.of(pack, "definitions")));
    }

    @Test
    void rebuiltArchivesIgnoreTimestampsEntryOrderAndTexturesButDetectModelChanges(@TempDir Path folder) throws IOException, NoSuchAlgorithmException
    {
        Path archive = folder.resolve("pack.zip");
        IContentProvider pack = new ContentPack("zipPack", archive);
        writeArchive(archive, "model", false);
        String before = packsKey(pack, Map.of(pack, "definitions"));
        writeArchive(archive, "model", true);
        Files.setLastModifiedTime(archive, FileTime.fromMillis(1000));
        assertEquals(before, packsKey(pack, Map.of(pack, "definitions")));

        writeArchive(archive, "changed model", true);
        assertNotEquals(before, packsKey(pack, Map.of(pack, "definitions")));
    }

    @Test
    void warmFingerprintsReusePersistedFileHashesAndRebuildsKeepContentIdentity(@TempDir Path folder) throws IOException, NoSuchAlgorithmException
    {
        Path model = folder.resolve("ModelTank.class");
        Files.writeString(model, "model");
        MuzzleMeasurementCache.State state = new MuzzleMeasurementCache.State();
        String before = fingerprint(folder, state);
        state = MuzzleMeasurementCache.fromJson(MuzzleMeasurementCache.toJson(state));
        String fileKey = model.toAbsolutePath().normalize().toString();
        MuzzleMeasurementCache.FileHash stored = state.files.get(fileKey);

        assertEquals(before, fingerprint(folder, state));
        assertSame(stored, state.files.get(fileKey));
        Files.setLastModifiedTime(model, FileTime.fromMillis(1000));
        assertEquals(before, fingerprint(folder, state));
        assertNotEquals(stored.modified(), state.files.get(fileKey).modified());

        Files.writeString(model, "changed model");
        assertNotEquals(before, fingerprint(folder, state));
        Files.delete(model);
        assertNotEquals(before, fingerprint(folder, state));
    }

    @Test
    void warmArchivesReuseTheirEntryIndex(@TempDir Path folder) throws IOException, NoSuchAlgorithmException
    {
        Path archive = folder.resolve("pack.zip");
        writeArchive(archive, "model", false);
        MuzzleMeasurementCache.State state = new MuzzleMeasurementCache.State();
        String before = fingerprint(archive, state);
        Map<String, MuzzleMeasurementCache.FileHash> stored = new TreeMap<>(state.files);

        assertEquals(before, fingerprint(archive, state));
        stored.forEach((key, value) -> assertSame(value, state.files.get(key)));

        writeArchive(archive, "model", true);
        Files.setLastModifiedTime(archive, FileTime.fromMillis(1000));
        assertEquals(before, fingerprint(archive, state));
    }

    @Test
    void seatGunConsumersReuseMeasurementsUntilASeatBindingChanges(@TempDir Path folder) throws IOException
    {
        IContentProvider vehicles = new ContentPack("vehicles", folder.resolve("vehicles"));
        IContentProvider guns = new ContentPack("guns", folder.resolve("guns"));
        IContentProvider unrelated = new ContentPack("unrelated", folder.resolve("unrelated"));
        List<IContentProvider> packs = List.of(vehicles, guns, unrelated);
        VehicleType vehicle = mock(VehicleType.class);
        SeatInfo seat = mock(SeatInfo.class);
        GunType gun = mock(GunType.class);
        when(vehicle.getContentPack()).thenReturn(vehicles);
        when(vehicle.getNumPassengers()).thenReturn(1);
        when(vehicle.getSeat(1)).thenReturn(seat);
        when(seat.getGunType()).thenReturn(gun);
        when(seat.getGunName()).thenReturn("turret");
        when(gun.getContentPack()).thenReturn(guns);

        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(folder);
            paths.when(PlatformPaths::configDir).thenReturn(folder.resolve("config"));
            MuzzleMeasurementCache.Fingerprints before = fingerprints(packs, Map.of(vehicles, "v1", guns, "g1", unrelated, "u1"), vehicle);
            MuzzleMeasurementCache.Fingerprints after = fingerprints(packs, Map.of(vehicles, "v1", guns, "g2", unrelated, "u1"), vehicle);

            assertEquals(before.own(unrelated), after.own(unrelated));
            assertNotEquals(before.own(guns), after.own(guns));
            MuzzleMeasurementCache.Results results = new MuzzleMeasurementCache.Results();
            MuzzleMeasurementCache.Entry recorded = new MuzzleMeasurementCache.Entry(before.own(vehicles), results);
            assertSame(results, MuzzleMeasurementCache.matching(recorded, after.own(vehicles)));
            assertEquals(List.of(), MuzzleMeasurementCache.changedInputs(recorded, after.own(vehicles)));

            Map<String, String> legacy = new TreeMap<>(recorded.inputs());
            legacy.remove(MuzzleMeasurementCache.SEAT_GUN_INPUTS);
            MuzzleMeasurementCache.Entry oldEntry = new MuzzleMeasurementCache.Entry(legacy, results);
            assertSame(results, MuzzleMeasurementCache.matching(oldEntry, before.own(vehicles)));
            assertNull(MuzzleMeasurementCache.matching(oldEntry, after.own(vehicles)));

            when(seat.getGunType()).thenReturn(null);
            MuzzleMeasurementCache.Fingerprints missingGun = fingerprints(packs, Map.of(vehicles, "v1", guns, "g1", unrelated, "u1"), vehicle);
            assertNull(MuzzleMeasurementCache.matching(recorded, missingGun.own(vehicles)));
            assertEquals(List.of(MuzzleMeasurementCache.SEAT_GUN_INPUTS, MuzzleMeasurementCache.TYPE_VALUES), MuzzleMeasurementCache.changedInputs(recorded, missingGun.own(vehicles)));
        }
    }

    @Test
    void packsMeasuringOnlyTheirOwnModelsIgnoreTheOtherPacks(@TempDir Path folder) throws IOException
    {
        IContentProvider vehicles = new ContentPack("vehicles", folder.resolve("vehicles"));
        IContentProvider guns = new ContentPack("guns", folder.resolve("guns"));
        Map<IContentProvider, String> definitions = Map.of(vehicles, "v1", guns, "g1");
        Files.createDirectories(guns.getPath());
        Files.writeString(guns.getPath().resolve("ModelGun.class"), "model");

        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(folder);
            paths.when(PlatformPaths::configDir).thenReturn(folder.resolve("config"));
            MuzzleMeasurementCache.Fingerprints before = fingerprints(List.of(vehicles, guns), definitions);
            MuzzleMeasurementCache.Entry own = new MuzzleMeasurementCache.Entry(before.own(vehicles), new MuzzleMeasurementCache.Results());

            // Another pack changes a model and a third pack is installed.
            Files.writeString(guns.getPath().resolve("ModelGun.class"), "changed model");
            IContentProvider added = new ContentPack("added", folder.resolve("added"));
            Files.createDirectories(added.getPath());
            Files.writeString(added.getPath().resolve("ModelTank.class"), "model");
            MuzzleMeasurementCache.Fingerprints after = fingerprints(List.of(vehicles, guns, added), Map.of(vehicles, "v1", guns, "g1", added, "a1"));

            assertNotNull(MuzzleMeasurementCache.matching(own, after.like(own, vehicles)));
            assertNotEquals(before.own(guns), after.own(guns));

            // Its own models still count.
            Files.createDirectories(vehicles.getPath());
            Files.writeString(vehicles.getPath().resolve("ModelTank.class"), "model");
            MuzzleMeasurementCache.Fingerprints ownModelChanged = fingerprints(List.of(vehicles, guns, added), Map.of(vehicles, "v1", guns, "g1", added, "a1"));
            assertNull(MuzzleMeasurementCache.matching(own, ownModelChanged.like(own, vehicles)));
        }
    }

    @Test
    void aBorrowedModelCountsOnlyTheClassItResolvesTo(@TempDir Path folder) throws IOException
    {
        IContentProvider vehicles = new ContentPack("vehicles", folder.resolve("vehicles"));
        IContentProvider guns = new ContentPack("guns", folder.resolve("guns"));
        Files.createDirectories(guns.getPath());
        Files.writeString(guns.getPath().resolve("ModelBorrowed.class"), "model");
        Map<IContentProvider, String> definitions = Map.of(vehicles, "v1", guns, "g1");
        Set<String> borrowed = Set.of("ModelBorrowed");

        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            // ContentManager reads the game folder as it initializes, so the paths are stubbed before it is mocked.
            paths.when(PlatformPaths::gameDir).thenReturn(folder);
            paths.when(PlatformPaths::configDir).thenReturn(folder.resolve("config"));
            try (MockedStatic<ContentManager> content = mockStatic(ContentManager.class))
            {
            content.when(ContentManager::getContentPacks).thenReturn(List.of(vehicles, guns));
            MuzzleMeasurementCache.Entry entry = new MuzzleMeasurementCache.Entry(fingerprints(List.of(vehicles, guns), definitions).borrowing(vehicles, borrowed),
                new MuzzleMeasurementCache.Results());
            assertTrue(MuzzleMeasurementCache.borrowsModels(entry));

            // A pack that answers none of the borrowed names leaves the measurement alone.
            IContentProvider unrelated = new ContentPack("unrelated", folder.resolve("unrelated"));
            Files.createDirectories(unrelated.getPath());
            Files.writeString(unrelated.getPath().resolve("ModelOther.class"), "model");
            content.when(ContentManager::getContentPacks).thenReturn(List.of(vehicles, guns, unrelated));
            MuzzleMeasurementCache.Fingerprints added = fingerprints(List.of(vehicles, guns, unrelated), Map.of(vehicles, "v1", guns, "g1", unrelated, "u1"));
            assertNotNull(MuzzleMeasurementCache.matching(entry, added.like(entry, vehicles)));

            // The pack it borrows from changing that very class does not. A launch digests the model
            // sources of a pack once, so the test says what a restart would see.
            Files.writeString(guns.getPath().resolve("ModelBorrowed.class"), "changed model");
            BundledMuzzleMeasurements.forget();
            MuzzleMeasurementCache.Fingerprints changed = fingerprints(List.of(vehicles, guns, unrelated), Map.of(vehicles, "v1", guns, "g1", unrelated, "u1"));
            assertNull(MuzzleMeasurementCache.matching(entry, changed.like(entry, vehicles)));
            }
        }
    }

    @Test
    void aBorrowedModelFollowsTheClassToAnotherPack(@TempDir Path folder) throws IOException
    {
        IContentProvider vehicles = new ContentPack("vehicles", folder.resolve("vehicles"));
        IContentProvider guns = new ContentPack("guns", folder.resolve("guns"));
        Files.createDirectories(guns.getPath());
        Files.writeString(guns.getPath().resolve("ModelBorrowed.class"), "model");
        Set<String> borrowed = Set.of("ModelBorrowed");

        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            // ContentManager reads the game folder as it initializes, so the paths are stubbed before it is mocked.
            paths.when(PlatformPaths::gameDir).thenReturn(folder);
            paths.when(PlatformPaths::configDir).thenReturn(folder.resolve("config"));
            try (MockedStatic<ContentManager> content = mockStatic(ContentManager.class))
            {
            content.when(ContentManager::getContentPacks).thenReturn(List.of(vehicles, guns));
            MuzzleMeasurementCache.Entry entry = new MuzzleMeasurementCache.Entry(
                fingerprints(List.of(vehicles, guns), Map.of(vehicles, "v1", guns, "g1")).borrowing(vehicles, borrowed), new MuzzleMeasurementCache.Results());

            // Packs are searched by name, so one sorting earlier takes the class over.
            IContentProvider earlier = new ContentPack("earlier", folder.resolve("earlier"));
            Files.createDirectories(earlier.getPath());
            Files.writeString(earlier.getPath().resolve("ModelBorrowed.class"), "model");
            content.when(ContentManager::getContentPacks).thenReturn(List.of(vehicles, guns, earlier));
            MuzzleMeasurementCache.Fingerprints moved = fingerprints(List.of(vehicles, guns, earlier), Map.of(vehicles, "v1", guns, "g1", earlier, "e1"));
            assertNull(MuzzleMeasurementCache.matching(entry, moved.like(entry, vehicles)));
            }
        }
    }

    @Test
    void aModelClassNoPackListsAmongItsFilesCountsByItsContent(@TempDir Path folder) throws IOException
    {
        // As a bundled pack whose models are compiled from the Java sources of its module.
        IContentProvider vehicles = new ContentPack("vehicles", folder.resolve("vehicles"));
        Map<IContentProvider, String> definitions = Map.of(vehicles, "v1");
        Path model = folder.resolve("module/com/flansmod/client/model/ModelCompiled.class");
        Files.createDirectories(model.getParent());
        Files.writeString(model, "model");
        Set<String> names = Set.of("com.flansmod.client.model.ModelCompiled");

        ClassLoader original = Thread.currentThread().getContextClassLoader();
        try (URLClassLoader module = new URLClassLoader(new URL[]{folder.resolve("module").toUri().toURL()}, original);
            MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            Thread.currentThread().setContextClassLoader(module);
            paths.when(PlatformPaths::gameDir).thenReturn(folder);
            paths.when(PlatformPaths::configDir).thenReturn(folder.resolve("config"));
            try (MockedStatic<ContentManager> content = mockStatic(ContentManager.class))
            {
                content.when(ContentManager::getContentPacks).thenReturn(List.of(vehicles));
                MuzzleMeasurementCache.Entry entry = new MuzzleMeasurementCache.Entry(fingerprints(List.of(vehicles), definitions).borrowing(vehicles, names),
                    new MuzzleMeasurementCache.Results());
                BundledMuzzleMeasurements.forget();
                assertNotNull(MuzzleMeasurementCache.matching(entry, fingerprints(List.of(vehicles), definitions).like(entry, vehicles)));

                Files.writeString(model, "changed model");
                BundledMuzzleMeasurements.forget();
                assertNull(MuzzleMeasurementCache.matching(entry, fingerprints(List.of(vehicles), definitions).like(entry, vehicles)));
            }
        }
        finally
        {
            Thread.currentThread().setContextClassLoader(original);
        }
    }

    @Test
    void onlyDefinitionValuesThatMeasuringReadsCount(@TempDir Path folder)
    {
        List<String> base = List.of("ShortName cacheVehicle", "Model Tank", "Driver 0 0 0", "BarrelPosition 10 20 0");
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(folder);
            paths.when(PlatformPaths::configDir).thenReturn(folder.resolve("config"));
            MuzzleMeasurementCache.Entry recorded = new MuzzleMeasurementCache.Entry(vehicleInputs("before", base), new MuzzleMeasurementCache.Results());

            assertNotNull(MuzzleMeasurementCache.matching(recorded, vehicleInputs("after", with(base, "MaxThrottle 3"))));
            for (List<String> changed : List.of(with(base, "ModelScale 2"), with(base, "VehicleGunModelScale 2"), with(base, "ShootPointSecondary 1 2 3 core"),
                List.of("ShortName cacheVehicle", "Model Other", "Driver 0 0 0", "BarrelPosition 10 20 0"), List.of("ShortName cacheVehicle", "Model Tank", "Driver 0 0 0", "BarrelPosition 10 20 4")))
                assertNull(MuzzleMeasurementCache.matching(recorded, vehicleInputs("after", changed)), changed.toString());
        }
    }

    private static List<String> with(List<String> lines, String line)
    {
        List<String> result = new ArrayList<>(lines);
        result.add(line);
        return result;
    }

    private static Map<String, String> vehicleInputs(String definitions, List<String> lines)
    {
        VehicleType vehicle = new VehicleType();
        vehicle.load(new TypeFile("cacheVehicle", EnumType.VEHICLE, PACK, lines));
        return fingerprints(List.of(PACK), Map.of(PACK, definitions), vehicle).own(PACK);
    }

    @Test
    void digestsShippedByTheBuildReplaceTheClassFilesOnlyWhenTheyNameAllOfThem() throws IOException
    {
        Map<String, String> shipped = new TreeMap<>(MuzzleMeasurementCache.compiledCodeInputs());
        shipped.replaceAll((code, digest) -> "compiled " + digest);
        assertEquals(shipped, MuzzleMeasurementCache.readCodeInputs(new StringReader(new Gson().toJson(shipped))));

        shipped.remove(shipped.keySet().iterator().next());
        assertNull(MuzzleMeasurementCache.readCodeInputs(new StringReader(new Gson().toJson(shipped))));
        assertNull(MuzzleMeasurementCache.readCodeInputs(new StringReader("[]")));
    }

    @Test
    void oldCacheFormatRequiresOneNewMeasurementPass()
    {
        assertTrue(MuzzleMeasurementCache.fromJson("{\"version\":4,\"key\":\"old\",\"results\":{}}").packs.isEmpty());
    }

    @Test
    void explicitNullMapsInCacheAreRejected()
    {
        assertThrows(IllegalArgumentException.class, () -> MuzzleMeasurementCache.fromJson("{\"version\":" + MuzzleMeasurementCache.FORMAT_VERSION + ",\"state\":{\"packs\":null,\"files\":{}}}"));
        assertThrows(IllegalArgumentException.class, () -> MuzzleMeasurementCache.fromJson("{\"version\":" + MuzzleMeasurementCache.FORMAT_VERSION + ",\"state\":{\"packs\":{},\"files\":null}}"));
    }

    private static MuzzleMeasurementCache.Fingerprints fingerprints(List<IContentProvider> packs, Map<IContentProvider, String> definitions, InfoType... types)
    {
        return MuzzleMeasurementCache.fingerprints(packs, definitions, List.of(types), true, new MuzzleMeasurementCache.State());
    }

    private static String fingerprint(Path path, MuzzleMeasurementCache.State state) throws IOException, NoSuchAlgorithmException
    {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        MuzzleMeasurementCache.fingerprint(digest, path, false, false, state);
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void writeArchive(Path archive, String model, boolean reverse) throws IOException
    {
        List<String> names = new ArrayList<>(List.of("ModelTank.class", "assets/flansmod/textures/tank.png"));
        if (reverse)
            Collections.reverse(names);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(archive)))
        {
            for (String name : names)
            {
                ZipEntry entry = new ZipEntry(name);
                entry.setTime(reverse ? 2000 : 1000);
                out.putNextEntry(entry);
                out.write((name.endsWith(".class") ? model : "texture " + reverse).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }

    private static MuzzleMeasurementCache.Results roundTrip(MuzzleMeasurementCache.Results results)
    {
        MuzzleMeasurementCache.State state = new MuzzleMeasurementCache.State();
        state.packs.put("pack", new MuzzleMeasurementCache.Entry(Map.of("definitions", "key"), results));
        return MuzzleMeasurementCache.matching(MuzzleMeasurementCache.fromJson(MuzzleMeasurementCache.toJson(state)).packs.get("pack"), Map.of("definitions", "key"));
    }

    private static String packsKey(IContentProvider pack, Map<IContentProvider, String> definitionDigests) throws IOException, NoSuchAlgorithmException
    {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        MuzzleMeasurementCache.fingerprint(digest, pack.getPath(), !definitionDigests.containsKey(pack), false, new MuzzleMeasurementCache.State());
        digest.update(definitionDigests.getOrDefault(pack, "").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest.digest());
    }
}
