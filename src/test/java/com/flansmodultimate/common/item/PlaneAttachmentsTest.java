package com.flansmodultimate.common.item;

import com.flansmodultimate.common.driveables.DriveableData;
import com.flansmodultimate.common.driveables.EnumWeaponType;
import com.flansmodultimate.common.driveables.weapons.DriveableAmmoLoader;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.types.DriveableType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlaneType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.common.types.VehicleAttachmentType;
import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.item.ItemStackData;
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

import java.lang.reflect.Field;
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

/** Guns, racks and tanks that an aircraft carries as attachments, named like the vanilla items that stand in for theirs. */
class PlaneAttachmentsTest
{
    private static final ContentPack PACK = new ContentPack("Plane Attachment Test", Path.of("build/test-packs/plane-attachments"));
    private static final int CANNON = 0;
    private static final int GONDOLA = 1;
    private static final int RACK = 2;

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static MockedStatic<ModUtils> utils;
    private static HolderLookup.Provider registries;
    private static PlaneType fighter;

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
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of());

        load(new GunType(), EnumType.GUN, "attachmentCannon", "RoundsPerMin 600");
        load(new GunType(), EnumType.GUN, "attachmentMachineGun", "RoundsPerMin 1200");
        load(new GunType(), EnumType.GUN, "attachmentRack", "RoundsPerMin 60");
        VehicleAttachmentType gondolas = attachment("iron_ingot", "Point wings", "Model test.Gondolas", "RealMassKg 200", "RealSpeedLossKmh 10");
        VehicleAttachmentType rack = attachment("gold_ingot", "Point belly", "Model test.Rack", "RealMassKg 30");
        VehicleAttachmentType tank = attachment("barrel", "Point belly", "Model test.Tank", "RealMassKg 250", "RealSpeedLossKmh 30", "FuelTankSize 300");
        fighter = load(new PlaneType(), EnumType.PLANE, "attachmentFighter", "Driver 0 0 0", "SetupPart core 1000 0 0 0 80 16 48", "FuelTankSize 400", "RealMaxSpeedKmh 600", "RealMassKg 3000", "Primary Gun",
            "Secondary Bomb", "GunsFireIndependently true", "AttachmentPoint wings", "AttachmentPoint belly", "AttachmentShootPoint iron_ingot Primary 0 0 40 leftWing attachmentMachineGun",
            "AttachmentShootPoint gold_ingot Secondary 0 -10 0 core attachmentRack", "ShootPointPrimary 50 0 0 core attachmentCannon");

        Map<InfoType, Item> items = Map.of(gondolas, Items.IRON_INGOT, rack, Items.GOLD_INGOT, tank, Items.BARREL);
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

    private static DriveableData with(Item... attachments)
    {
        DriveableData data = new DriveableData(fighter, registries);
        for (Item attachment : attachments)
            data.attach(new ItemStack(attachment));
        return data;
    }

    @Test
    void gunsOfAttachmentsComeAfterThoseOfTheAircraftAndAreNotInItsRecipe() throws ReflectiveOperationException
    {
        assertEquals(3, fighter.getNumAmmoSlots());
        assertEquals("attachmentcannon", fighter.getGunTypeForAmmoSlot(CANNON).getOriginalShortName());
        assertEquals("attachmentmachinegun", fighter.getGunTypeForAmmoSlot(GONDOLA).getOriginalShortName());
        assertEquals("", fighter.getAttachmentOfAmmoSlot(CANNON));
        assertEquals("iron_ingot", fighter.getAttachmentOfAmmoSlot(GONDOLA));
        assertEquals(EnumWeaponType.BOMB, fighter.weaponType(true), "a rack does not make a gun bank of it");
        assertEquals(List.of(RACK), fighter.getAttachmentStoreSlots());
        // The stacks of a recipe need registered items, so this looks at the unresolved ingredients.
        Field recipe = DriveableType.class.getDeclaredField("driveableRecipe");
        recipe.setAccessible(true);
        assertEquals(1, ((List<?>) recipe.get(fighter)).size());
    }

    @Test
    void aGunIsThereOnlyWhileItsAttachmentIsMounted()
    {
        ShootPoint gondola = fighter.shootPoints(false).get(1);
        DriveableData bare = with();
        assertTrue(bare.getMountedAttachments().brings(fighter.shootPoints(false).get(0)));
        assertFalse(bare.getMountedAttachments().brings(gondola));
        assertFalse(bare.isAmmoSlotIdle(CANNON));
        assertTrue(bare.isAmmoSlotIdle(GONDOLA));
        DriveableData armed = with(Items.IRON_INGOT);
        assertTrue(armed.getMountedAttachments().brings(gondola));
        assertFalse(armed.isAmmoSlotIdle(GONDOLA));
        assertTrue(armed.isAmmoSlotIdle(RACK));
        assertTrue(DriveableAmmoLoader.slotsFor(fighter, bare, mock(com.flansmodultimate.common.types.BulletType.class)).isEmpty());
    }

    @Test
    void takingAnAttachmentOffGivesItsRoundsBack()
    {
        DriveableData data = with(Items.GOLD_INGOT);
        data.applyRenderSlot(RACK, new ItemStack(Items.TNT, 1));
        assertEquals(List.of(), data.takeIdleRounds());
        assertTrue(data.detachLast().is(Items.GOLD_INGOT));
        List<ItemStack> rounds = data.takeIdleRounds();
        assertEquals(1, rounds.size());
        assertTrue(rounds.get(0).is(Items.TNT));
        assertTrue(data.getAmmo(RACK).isEmpty());
    }

    @Test
    void aDropTankHoldsFuelWeighsAndSlowsTheAircraft()
    {
        DriveableData data = with(Items.BARREL, Items.IRON_INGOT);
        assertEquals(700, data.getFuelCapacity());
        assertEquals(450F, data.getMountedAttachments().massKg());
        assertEquals(560D / 600D, data.getMountedAttachments().speedShare(600F), 1.0E-6D);
        data.setFuelInTank(700F);
        data.detachLast();
        assertEquals(700F, data.getFuelInTank(), "the gondolas hold no fuel");
        data.detachLast();
        assertEquals(400, data.getFuelCapacity());
        assertEquals(400F, data.getFuelInTank(), "its fuel leaves with the tank");
    }

    @Test
    void gunsThatFireIndependentlyKeepTheirOwnDelay()
    {
        assertTrue(fighter.firesIndependently(false));
        assertFalse(fighter.firesIndependently(true), "bombs are released together");
        List<ShootPoint> guns = fighter.shootPoints(false);
        assertEquals(2F, fighter.gunDelay(guns.get(0)));
        assertEquals(1F, fighter.gunDelay(guns.get(1)));
        assertEquals(2F, fighter.shootDelay(false), "the gondolas do not count without being mounted");
    }
}
