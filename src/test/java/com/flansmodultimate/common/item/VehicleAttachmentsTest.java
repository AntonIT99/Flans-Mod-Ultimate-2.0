package com.flansmodultimate.common.item;

import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.armor.EnumArmorFacing;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.common.types.VehicleAttachmentType;
import com.flansmodultimate.common.types.VehicleType;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
import com.flansmodultimate.util.DynamicReference;
import com.flansmodultimate.util.ModUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** What a tank carries on its points; the attachments are named like the vanilla items that stand in for theirs. */
class VehicleAttachmentsTest
{
    private static final ContentPack PACK = new ContentPack("Vehicle Attachment Test", Path.of("build/test-packs/vehicle-attachments"));

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static MockedStatic<ModUtils> utils;
    private static HolderLookup.Provider registries;
    private static VehicleAttachmentType plates;
    private static VehicleAttachmentType mesh;
    private static VehicleAttachmentType stowage;
    private static VehicleAttachmentType foreignSkirts;
    private static VehicleAttachmentType weighedSkirts;
    private static VehicleAttachmentType weighedStowage;
    private static VehicleType tank;
    private static VehicleType bareTank;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        registries = ItemStackData.builtInRegistries();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, Map.of("attachmenttank", new DynamicReference("attachmenttank"), "attachmenttankbare", new DynamicReference("attachmenttankbare"))));

        plates = attachment("iron_ingot", "Point Skirts", "ModelOnVehicle attachmentTank test.Plates", "SetupPart leftSkirt 150 -40 0 -28 80 16 1", "SetupPart rightSkirt 150 -40 0 27 80 16 1 0.5",
            "PartArmorMm leftSkirt 10", "PartArmorVsHeatMm leftSkirt 25");
        mesh = attachment("iron_bars", "Point skirts", "Model test.Mesh", "SetupPart leftSkirt 75 -40 0 -28 80 16 1");
        stowage = attachment("chest", "Point stowage", "Model test.Boxes");
        foreignSkirts = attachment("gold_ingot", "Point skirts", "ModelOnVehicle otherTank test.Plates");
        weighedSkirts = attachment("copper_ingot", "Point skirts", "Model test.Plates", "SetupPart leftSkirt 300 -40 0 -28 80 16 1", "SetupPart rightSkirt 100 -40 0 27 80 16 1", "RealMassKg 400");
        weighedStowage = attachment("barrel", "Point stowage", "Model test.Boxes", "RealMassKg 50");
        String[] hull = {"Driver 0 0 0", "SetupPart core 1000 0 0 0 80 16 48", "ArmorSideMm 30", "RealMassKg 25000", "UseRealisticVehicleHealth true"};
        List<String> lines = new ArrayList<>(List.of(hull));
        lines.addAll(List.of("AttachmentPoint skirts", "AttachmentPoint Stowage 2", "DefaultAttachment iron_ingot"));
        tank = load(new VehicleType(), EnumType.VEHICLE, "attachmentTank", lines.toArray(String[]::new));
        bareTank = load(new VehicleType(), EnumType.VEHICLE, "attachmentTankBare", hull);

        Map<InfoType, Item> items = Map.of(plates, Items.IRON_INGOT, mesh, Items.IRON_BARS, stowage, Items.CHEST, foreignSkirts, Items.GOLD_INGOT, weighedSkirts, Items.COPPER_INGOT, weighedStowage, Items.BARREL);
        utils = mockStatic(ModUtils.class, CALLS_REAL_METHODS);
        utils.when(() -> ModUtils.getItemStack(any(VehicleAttachmentType.class))).thenAnswer(call -> Optional.of(new ItemStack(items.get(call.<InfoType>getArgument(0)))));
    }

    @AfterAll
    static void releaseMocks()
    {
        utils.close();
        content.close();
    }

    private static VehicleAttachmentType attachment(String name, String... lines)
    {
        return load(new VehicleAttachmentType(), EnumType.VEHICLE_ATTACHMENT, name, lines);
    }

    private static <T extends InfoType> T load(T type, EnumType kind, String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name));
        all.addAll(List.of(lines));
        type.load(new TypeFile(name, kind, PACK, all));
        type.onItemRegistration(name.toLowerCase(Locale.ROOT));
        return type;
    }

    private static DriveableData fresh(VehicleType type)
    {
        return new DriveableData(type, registries);
    }

    @Test
    void anAttachmentFitsOnlyVehiclesWithItsPointAndAModelForThem()
    {
        assertTrue(tank.takesAttachment(plates));
        assertTrue(tank.takesAttachment(mesh));
        assertFalse(tank.takesAttachment(foreignSkirts), "its model was made for another tank");
        assertFalse(bareTank.takesAttachment(mesh));
        assertEquals(2, tank.getAttachmentRoom("stowage"));
    }

    @Test
    void aNewVehicleCarriesItsDefaultAttachmentsWithTheirBoxesAndArmour()
    {
        DriveableData data = fresh(tank);
        assertEquals(List.of(plates), data.getMountedAttachments().types());
        var skirt = data.getPart(EnumDriveablePart.LEFT_SKIRT);
        float expected = 150F * tank.getResolvedHealth().totalHp() / 1000F;
        assertEquals(expected, skirt.getMaxHealth(), 0.01F, "without a mass of its own it is scaled like the parts of the tank");
        assertEquals(expected, skirt.getHealth(), 0.01F);
        var plate = data.getResolvedArmor().plate(EnumDriveablePart.LEFT_SKIRT, EnumArmorFacing.LEFT).authored();
        assertEquals(10F, plate.thicknessMm());
        assertEquals(25F, plate.heatThicknessMm());
        assertFalse(data.getResolvedArmor().plate(EnumDriveablePart.RIGHT_SKIRT, EnumArmorFacing.RIGHT).authored().isArmoured(), "a skirt never takes over the armour of the hull");
        assertEquals(30F, data.getResolvedArmor().plate(EnumDriveablePart.CORE, EnumArmorFacing.LEFT).authored().thicknessMm());
    }

    @Test
    void skirtsDeriveTheirHealthFromTheirOwnMassAndLeaveThePartsOfTheTankAlone()
    {
        DriveableData data = fresh(tank);
        data.detachLast();
        float bareCore = data.getPart(EnumDriveablePart.CORE).getMaxHealth();
        float bareTotal = totalMaxHealth(data);
        assertEquals(tank.getTotalHp(), bareTotal, 0.01F);
        assertEquals(0F, data.getMountedAttachments().massKg());

        data.attach(new ItemStack(Items.COPPER_INGOT));
        float skirts = (float) (ModCommonConfig.realisticVehicleHealthScale() * Math.pow(400D, 2D / 3D));
        assertEquals(skirts, data.getMountedAttachments().totalHp(), 0.01F, "the formula of the tank, on the mass of the skirts");
        assertEquals(skirts * 0.75F, data.getPart(EnumDriveablePart.LEFT_SKIRT).getMaxHealth(), 0.01F, "shared out by the health of its lines");
        assertEquals(skirts * 0.25F, data.getPart(EnumDriveablePart.RIGHT_SKIRT).getMaxHealth(), 0.01F);
        assertEquals(bareCore, data.getPart(EnumDriveablePart.CORE).getMaxHealth());
        assertEquals(bareTotal + skirts, totalMaxHealth(data), 0.01F);
    }

    @Test
    void theVehicleCarriesTheMassOfEverythingMounted()
    {
        DriveableData data = fresh(tank);
        data.detachLast();
        data.attach(new ItemStack(Items.COPPER_INGOT));
        data.attach(new ItemStack(Items.BARREL));
        data.attach(new ItemStack(Items.BARREL));
        assertEquals(500F, data.getMountedAttachments().massKg());
        data.detachLast();
        assertEquals(450F, data.getMountedAttachments().massKg());
    }

    private static float totalMaxHealth(DriveableData data)
    {
        float total = 0F;
        for (var part : data.getParts().values())
            total += part.getMaxHealth();
        return total;
    }

    @Test
    void aVehicleWithoutPointsKeepsItsOwnArmour()
    {
        DriveableData data = fresh(bareTank);
        assertSame(bareTank.getResolvedArmor(), data.getResolvedArmor());
        assertTrue(data.detachLast().isEmpty());
    }

    @Test
    void takingAnAttachmentOffRemovesItsPartsAndASavedVehicleRemembersIt()
    {
        DriveableData data = fresh(tank);
        assertEquals(Items.IRON_INGOT, data.detachLast().getItem());
        assertEquals(0F, data.getPart(EnumDriveablePart.LEFT_SKIRT).getMaxHealth());
        assertTrue(data.hasRoomFor(mesh));

        ItemStack bare = data.copyToStack(new ItemStack(Items.STICK));
        assertTrue(VehicleAttachments.getAttached(tank, bare).isEmpty());
        DriveableData loaded = DriveableData.fromStack(tank, bare, registries);
        assertTrue(loaded.getMountedAttachments().types().isEmpty());

        loaded.attach(new ItemStack(Items.IRON_BARS));
        assertEquals(List.of(mesh), loaded.getMountedAttachments().types());
        assertFalse(loaded.hasRoomFor(plates), "the only point for skirts is taken");
        assertEquals(List.of(mesh), VehicleAttachments.getAttached(tank, loaded.copyToStack(new ItemStack(Items.STICK))));
    }

    @Test
    void aDamagedAttachmentStaysOnUntilItIsRepairedAndItsDamageIsSaved()
    {
        DriveableData data = fresh(tank);
        var skirt = data.getPart(EnumDriveablePart.LEFT_SKIRT);
        skirt.damage(skirt.getMaxHealth() - 1F, false);
        assertFalse(data.isLastAttachmentWhole());
        assertTrue(data.detachLast().isEmpty());

        DriveableData loaded = DriveableData.fromStack(tank, data.copyToStack(new ItemStack(Items.STICK)), registries);
        assertEquals(1F, loaded.getPart(EnumDriveablePart.LEFT_SKIRT).getHealth(), 0.01F);
        loaded.getPart(EnumDriveablePart.LEFT_SKIRT).repair(skirt.getMaxHealth());
        assertEquals(Items.IRON_INGOT, loaded.detachLast().getItem());
    }

    @Test
    void stowageOnlyChangesTheLook()
    {
        DriveableData data = fresh(tank);
        data.attach(new ItemStack(Items.CHEST));
        data.attach(new ItemStack(Items.CHEST));
        assertFalse(data.hasRoomFor(stowage));
        assertEquals(List.of(plates, stowage, stowage), data.getMountedAttachments().types());
        assertEquals(2, data.getMountedAttachments().boxes().size(), "only the skirts add boxes");
    }

    @Test
    void theCreativeVariantIsListedWithoutAttachments()
    {
        assertEquals(List.of(plates), VehicleAttachments.getAttached(tank, new ItemStack(Items.STICK)));
        ItemStack bare = DriveableData.fillUpNew(tank, VehicleAttachments.strip(new ItemStack(Items.STICK)));
        assertTrue(VehicleAttachments.getAttached(tank, bare).isEmpty());
        assertTrue(DriveableData.fromStack(tank, bare, registries).getMountedAttachments().types().isEmpty());
    }
}
