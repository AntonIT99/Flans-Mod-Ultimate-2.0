package com.flansmodultimate.common.guns.parts;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.item.FlanItemStandIns;
import com.flansmodultimate.common.item.GunItem;
import com.flansmodultimate.common.item.ReplacedGunItem;
import com.flansmodultimate.common.types.AttachmentType;
import com.flansmodultimate.common.types.BladeEffects;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.GunType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PaintedType;
import com.flansmodultimate.common.types.TypeFile;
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

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Weapons that are put together from parts; the parts are named like the vanilla items that stand in for theirs. */
class WeaponPartsTest
{
    private static final ContentPack PACK = new ContentPack("Weapon Part Test", Path.of("build/test-packs/weapon-parts"));
    private static final String[] SLOTS = {"PartSlot grip", "PartSlot emitter Top", "PartSlot pommel Bottom", "PartSlot crystal Required", "PartSlot lens Optional"};
    private static final String[] PRESETS = {"Preset partBlue brick stick bone diamond", "Preset partRed brick stick bone redstone", "PresetName partRed Red Saber"};
    private static final float EPSILON = 1E-5F;

    @TempDir
    static Path gameFolder;
    private static MockedStatic<ContentManager> content;
    private static MockedStatic<ModUtils> utils;
    private static final Map<InfoType, Item> ITEMS = new HashMap<>();
    private static final Map<String, DynamicReference> REFERENCES = new HashMap<>();
    private static AttachmentType blue;
    private static AttachmentType red;
    private static AttachmentType green;
    private static AttachmentType scope;
    private static GunType saber;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            content = mockStatic(ContentManager.class);
        }
        content.when(() -> ContentManager.getShortnameAliasInContentPack(anyString(), any())).thenAnswer(call -> call.getArgument(0));
        content.when(ContentManager::getShortnameReferences).thenReturn(Map.of(PACK, REFERENCES));
        utils = mockStatic(ModUtils.class, CALLS_REAL_METHODS);
        utils.when(() -> ModUtils.getItem(any(InfoType.class))).thenAnswer(call -> Optional.ofNullable(ITEMS.get(call.<InfoType>getArgument(0))));

        part("brick", Items.BRICK, "PartSlot grip", "JointTop 1.75", "JointBottom -2", "Icon brick");
        part("stick", Items.STICK, "Icon stick", "PartSlot Emitter", "BladeStart 1.25", "BladeLength 16.9");
        part("bone", Items.BONE, "PartSlot pommel", "Icon bone");
        blue = part("diamond", Items.DIAMOND, "PartSlot crystal", "BladeGlowColor 0 0.2 1", "BladeColor 0 51 255");
        red = part("redstone", Items.REDSTONE, "PartSlot crystal", "BladeGlowColor 1 0 0", "BladeTrailColor 1 0.5 0", "BladeFlicker 0.5", "HeldLight 4");
        green = part("emerald", Items.EMERALD, "PartSlot crystal", "BladeGlowColor 0 1 0", "WeaponName Green %s");
        scope = part("spyglass", Items.SPYGLASS);
        saber = saber("partSaber");
    }

    @AfterAll
    static void releaseMocks()
    {
        utils.close();
        content.close();
    }

    private static AttachmentType part(String name, Item item, String... lines)
    {
        AttachmentType type = new AttachmentType();
        load(type, EnumType.ATTACHMENT, name, lines);
        ITEMS.put(type, item);
        return type;
    }

    private static GunType saber(String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of(SLOTS));
        all.addAll(List.of(PRESETS));
        all.addAll(List.of("BladeGlowColor 1 1 1", "BladeGlowSize 3", "BladeTrailTime 4", "HeldLight 11", "Toggleable true"));
        all.addAll(List.of(lines));
        return gun(name, all.toArray(String[]::new));
    }

    private static GunType gun(String name, String... lines)
    {
        GunType type = new GunType();
        load(type, EnumType.GUN, name, lines);
        ITEMS.put(type, Items.IRON_SWORD);
        return type;
    }

    private static void load(InfoType type, EnumType kind, String name, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("ShortName " + name, "Name " + name));
        all.addAll(List.of(lines));
        REFERENCES.put(name.toLowerCase(Locale.ROOT), new DynamicReference(name.toLowerCase(Locale.ROOT)));
        type.load(new TypeFile(name, kind, PACK, all));
        type.onItemRegistration(name.toLowerCase(Locale.ROOT));
    }

    private static List<String> names(GunType type, ItemStack stack)
    {
        return type.getWeaponParts().of(stack).parts().stream().map(part -> part.type().getShortName()).toList();
    }

    private static ItemStack bare()
    {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        ItemStackData.update(stack, tag -> tag.put(WeaponParts.NBT_PARTS, new CompoundTag()));
        return stack;
    }

    private static void assertAt(float x, float y, float z, Vector3f position)
    {
        assertEquals(x / 16F, position.x, EPSILON);
        assertEquals(y / 16F, position.y, EPSILON);
        assertEquals(z / 16F, position.z, EPSILON);
    }

    @Test
    void aStackWithoutDataHasThePartsOfTheFirstPreset()
    {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        assertEquals(List.of("brick", "stick", "bone", "diamond"), names(saber, stack));
        assertFalse(WeaponParts.hasOwn(stack));
        assertTrue(saber.isToggledOn(stack));
        assertEquals("partblue", saber.getWeaponParts().of(stack).preset().name());
        assertSame(saber.getWeaponParts().of(stack), saber.getWeaponParts().of(new ItemStack(Items.IRON_SWORD)));
    }

    @Test
    void aStackWithoutItsNeededPartStaysOff()
    {
        ItemStack stack = bare();
        assertEquals(List.of(), names(saber, stack));
        assertEquals("crystal", saber.getWeaponParts().of(stack).missing().name());
        assertFalse(saber.isToggledOn(stack));
        assertTrue(saber.isPoweredOff(stack));

        assertTrue(saber.getWeaponParts().fit(stack, blue, new ItemStack(Items.DIAMOND)));
        assertNull(saber.getWeaponParts().of(stack).missing(), "the other slots may stay empty");
        assertTrue(saber.isToggledOn(stack));
    }

    @Test
    void onlyAPartForTheSlotFits()
    {
        GunType gun = gun("partPlainGun", "AllowAllAttachments true");
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        assertFalse(gun.getWeaponParts().fit(stack, blue, new ItemStack(Items.DIAMOND)));
        assertFalse(saber.getWeaponParts().fit(stack, scope, new ItemStack(Items.SPYGLASS)));
        assertFalse(WeaponParts.hasOwn(stack));
        assertTrue(blue.isPart());
        assertFalse(scope.isPart());
    }

    @Test
    void anExchangedPartKeepsItsItemAndTheOthers()
    {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        ItemStackData.update(stack, tag -> tag.putInt("Own", 1));
        ItemStack crystals = new ItemStack(Items.REDSTONE, 5);
        ItemStackData.update(crystals, tag -> tag.putInt("Kept", 7));
        assertTrue(saber.getWeaponParts().fit(stack, red, crystals));

        WeaponAssembly assembly = saber.getWeaponParts().of(stack);
        assertEquals(List.of("brick", "stick", "bone", "redstone"), names(saber, stack));
        FittedPart crystal = assembly.getPart(assembly.parts().get(3).slot());
        assertEquals(1, crystal.stack().getCount());
        assertEquals(7, ItemStackData.view(crystal.stack()).getInt("Kept"));
        assertEquals(5, crystals.getCount());
        assertEquals(1, ItemStackData.view(stack).getInt("Own"));
        assertEquals("partred", assembly.preset().name(), "a combination that a preset has is that preset");
        assertEquals(List.of("brick", "stick", "bone", "redstone"), saber.getCurrentAttachments(stack).stream().map(InfoType::getShortName).toList());
    }

    @Test
    void theBladeStandsOnTheEmitterAndTheEmitterOnTheGrip()
    {
        WeaponAssembly assembly = saber.getWeaponParts().of(new ItemStack(Items.IRON_SWORD));
        assertEquals(4, assembly.placedParts().size());
        assertEquals(1, assembly.blades().size());
        assertAt(0F, 3F, 0F, assembly.blades().get(0).base());
        assertAt(0F, 19.9F, 0F, assembly.blades().get(0).tip());
        assertEquals(-2F / 16F, assembly.placedParts().get(2).placement().m31(), EPSILON, "the pommel hangs on the lower end");
        assertEquals(0F, assembly.placedParts().get(3).placement().m31(), EPSILON);
    }

    @Test
    void aDoubleBladedWeaponHasItsUpperEndTwice()
    {
        GunType staff = saber("partStaff", "DoubleBladed true", "BladeLengthFactor 0.5", "PartAxis 1 2");
        WeaponAssembly assembly = staff.getWeaponParts().of(new ItemStack(Items.IRON_SWORD));
        assertEquals(5, assembly.placedParts().size());
        assertEquals(2, assembly.blades().size());
        assertAt(1F, 3F, 2F, assembly.blades().get(0).base());
        assertAt(1F, 11.45F, 2F, assembly.blades().get(0).tip());
        assertAt(1F, -3.25F, 2F, assembly.blades().get(1).base());
        assertAt(1F, -11.7F, 2F, assembly.blades().get(1).tip());
        assertEquals(1F, assembly.placedParts().get(2).placement().determinant3x3(), EPSILON, "a mirrored part would show its inside");
    }

    @Test
    void aBentGripTurnsBothEnds()
    {
        part("bow", Items.BOW, "PartSlot grip", "JointTop 1", "JointBottom -1", "JointAngle 90", "JointBottomAngle -90");
        GunType bent = gun("partBent", "PartSlot grip", "PartSlot emitter Top", "PartSlot pommel Bottom", "PartSlot crystal", "Preset partBentOne bow stick bone diamond");
        WeaponAssembly assembly = bent.getWeaponParts().of(new ItemStack(Items.IRON_SWORD));
        assertAt(-1.25F, 1F, 0F, assembly.blades().get(0).base());
        assertAt(-18.15F, 1F, 0F, assembly.blades().get(0).tip());
        org.joml.Vector3f end = assembly.placedParts().get(2).placement().transformPosition(new org.joml.Vector3f(0F, -1F / 16F, 0F));
        assertAt(-1F, -1F, 0F, new Vector3f(end.x, end.y, end.z));
    }

    @Test
    void aCrossguardHasTwoThinBladesBesideTheMainOne()
    {
        part("anvil", Items.ANVIL, "PartSlot emitter", "BladeStart 2", "BladeLength 16", "SideBlades 1 4 1.5", "BladeIcon Crossguard");
        GunType guarded = saber("partGuarded", "IconLayers Saber", "DoubleBladed true", "BladeLengthFactor 0.5", "Preset partGuardedOne brick anvil bone diamond");
        WeaponParts parts = guarded.getWeaponParts();
        WeaponAssembly assembly = parts.of(PaintedType.resolve("partGuarded@partGuardedOne", PACK).createStack());
        assertEquals(List.of(false, true, true, false, true, true), assembly.blades().stream().map(WeaponAssembly.Blade::side).toList());
        assertAt(0F, 3.75F, 0F, assembly.blades().get(0).base());
        assertAt(-1.5F, 2.75F, 0F, assembly.blades().get(1).base());
        assertAt(-3.5F, 2.75F, 0F, assembly.blades().get(1).tip());
        assertAt(3.5F, 2.75F, 0F, assembly.blades().get(2).tip());
        assertTrue(assembly.blades().get(1).width() < assembly.blades().get(0).width());
        assertEquals("layers/saber_blade_crossguard", IconLayer.of(parts, assembly, icon -> !icon.equals("partguardedone")).get(0).icon());
    }

    @Test
    void aLensChangesTheBladeOfAnyCrystal()
    {
        part("glass", Items.GLASS, "PartSlot lens", "BladeWidth 0.5", "BladeLightning 3", "BladeLightningSize 1.5", "InvertBladeCore True");
        GunType focused = gun("partFocused", "PartSlot grip", "PartSlot crystal", "PartSlot lens Optional", "BladeGlowSize 3", "Preset partFocusedOne brick diamond glass", "Preset partFocusedTwo brick diamond");
        BladeEffects effects = focused.getBladeEffects(new ItemStack(Items.IRON_SWORD));
        assertEquals(new BladeEffects.Glow(0F, 0.2F, 1F, 3F, 0F), effects.glow(), "the colour stays that of the crystal");
        assertEquals(new BladeEffects.Lightning(0F, 0.2F, 1F, 3, 1.5F), effects.lightning());
        assertEquals(new BladeEffects.Tint(new BladeEffects.Colour(0F, 0.2F, 1F), new BladeEffects.Colour(0F, 0F, 0F)), effects.tint());
        assertEquals(0.5F, effects.width());
        assertEquals(1F, focused.getBladeEffects(PaintedType.resolve("partFocused@partFocusedTwo", PACK).createStack()).width());
    }

    @Test
    void theCrystalColoursTheBladeAndKeepsItsSize()
    {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        BladeEffects effects = saber.getBladeEffects(stack);
        assertEquals(new BladeEffects.Glow(0F, 0.2F, 1F, 3F, saber.getBladeEffects().glow().flicker()), effects.glow());
        assertEquals(new BladeEffects.Trail(0F, 0.2F, 1F, 4F), effects.trail(), "the rest follows the glow");
        assertEquals(new BladeEffects.Tint(new BladeEffects.Colour(0F, 0.2F, 1F), BladeEffects.Colour.WHITE), effects.tint());
        assertEquals(11, effects.heldLight());

        saber.getWeaponParts().fit(stack, red, new ItemStack(Items.REDSTONE));
        effects = saber.getBladeEffects(stack);
        assertEquals(new BladeEffects.Glow(1F, 0F, 0F, 3F, 0.5F), effects.glow());
        assertEquals(new BladeEffects.Trail(1F, 0.5F, 0F, 4F), effects.trail());
        assertEquals(4, effects.heldLight());
    }

    @Test
    void theNameComesFromThePresetElseFromAPart()
    {
        Component plain = Component.literal("Saber");
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        assertEquals("Saber", saber.getWeaponParts().getName(stack, plain).getString(), "this preset has no title");
        saber.getWeaponParts().fit(stack, red, new ItemStack(Items.REDSTONE));
        assertEquals("Red Saber", saber.getWeaponParts().getName(stack, plain).getString());
        saber.getWeaponParts().fit(stack, green, new ItemStack(Items.EMERALD));
        assertNull(saber.getWeaponParts().of(stack).preset());
        assertEquals("Green Saber", saber.getWeaponParts().getName(stack, plain).getString());
    }

    @Test
    void theIconIsThatOfThePresetWithTheSameCrystal()
    {
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        assertEquals(0, saber.getWeaponParts().getIconPreset(stack));
        saber.getWeaponParts().fit(stack, red, new ItemStack(Items.REDSTONE));
        assertEquals(1, saber.getWeaponParts().getIconPreset(stack));
        ItemStack own = bare();
        assertEquals(2, saber.getWeaponParts().getIconPreset(own), "the number after the presets shows the bare core");
        saber.getWeaponParts().fit(own, red, new ItemStack(Items.REDSTONE));
        assertNull(saber.getWeaponParts().of(own).preset());
        assertEquals(1, saber.getWeaponParts().getIconPreset(own), "a hilt without its other parts");
        saber.getWeaponParts().fit(own, green, new ItemStack(Items.EMERALD));
        assertEquals(0, saber.getWeaponParts().getIconPreset(own), "no preset has this crystal");
    }

    @Test
    void freelyChosenPartsMakeTheIconInLayers()
    {
        GunType layered = saber("partSaberLayered", "IconLayers Saber");
        WeaponParts parts = layered.getWeaponParts();
        ItemStack stack = new ItemStack(Items.IRON_SWORD);
        assertEquals(List.of(), icons(parts, stack, "none"), "the preset has an icon of its own");
        List<String> whole = List.of("layers/saber_blade", "layers/saber_bladecore", "layers/brick_saber", "layers/stick_saber", "layers/bone_saber");
        assertEquals(whole, icons(parts, stack, "partblue"), "a preset without an icon");
        parts.fit(stack, green, new ItemStack(Items.EMERALD));
        assertEquals(whole, icons(parts, stack, "none"), "the crystal has no layer of its own");
        assertEquals(List.of(), icons(parts, stack, "layers/bone_saber"), "an image is missing");
        assertEquals(List.of(), IconLayer.of(saber.getWeaponParts(), saber.getWeaponParts().of(stack), icon -> true), "a weapon without layers");

        parts.remove(stack, parts.findSlot(green));
        assertEquals(whole.subList(2, 5), icons(parts, stack, "none"), "no crystal, no blade");
        ItemStack own = bare();
        assertEquals(List.of(), icons(parts, own, "none"), "the bare core has an icon of its own");
        parts.fit(own, red, new ItemStack(Items.REDSTONE));
        assertEquals(List.of("layers/saber_inside"), icons(parts, own, "none"));
    }

    private static List<String> icons(WeaponParts parts, ItemStack stack, String missing)
    {
        return IconLayer.of(parts, parts.of(stack), icon -> !icon.equals(missing)).stream().map(IconLayer::icon).toList();
    }

    @Test
    void theCrystalColoursTheLayersOfTheBlade()
    {
        BladeEffects effects = saber.getBladeEffects(new ItemStack(Items.IRON_SWORD));
        assertEquals(0x0033FF, IconLayer.Tint.BLADE.getColour(effects));
        assertEquals(0xFFFFFF, IconLayer.Tint.BLADE_CORE.getColour(effects));
        assertEquals(0xFFFFFF, IconLayer.Tint.NONE.getColour(effects));
    }

    @Test
    void definitionsNameAPresetLikeAPaintjob()
    {
        PaintedType painted = PaintedType.resolve("partSaber@PartRed", PACK);
        assertEquals("partred", painted.mergedName());
        assertEquals("partsaber@partred", painted.reference().toLowerCase(Locale.ROOT));
        assertEquals(painted, PaintedType.resolve(painted.reference(), PACK));
        ItemStack stack = painted.createStack();
        assertEquals(List.of("brick", "stick", "bone", "redstone"), names(saber, stack));

        PaintedType first = PaintedType.resolve("partSaber@partBlue", PACK);
        assertEquals(PaintedType.resolve("partSaber", PACK), first, "the first preset is the weapon itself");
        assertFalse(WeaponParts.hasOwn(first.createStack()));
    }

    @Test
    void partsThatDoNotFitAreLeftOutOfAPreset()
    {
        GunType odd = gun("partOdd", "PartSlot crystal", "PartSlot grip", "Preset partOddOne spyglass brick diamond redstone unknownPart");
        assertEquals(List.of("diamond", "brick"), names(odd, new ItemStack(Items.IRON_SWORD)), "in the order of the slots, one for each");
    }

    @Test
    void weaponsWithoutSlotsStayAsTheyAre()
    {
        GunType gun = gun("partOldBlade", "Toggleable true", "BladeGlowColor 0 0 1", "BladeGlowSize 3", "Preset partIgnored diamond");
        ItemStack stack = bare();
        assertFalse(gun.getWeaponParts().isModular());
        assertNull(gun.getWeaponParts().findPreset("partIgnored"));
        assertSame(gun.getBladeEffects(), gun.getBladeEffects(stack));
        assertTrue(gun.getWeaponParts().of(stack).placedParts().isEmpty());
        assertTrue(gun.isToggledOn(stack));
        assertEquals(List.of(), gun.getCurrentAttachments(stack));
        assertEquals("Blade", gun.getWeaponParts().getName(stack, Component.literal("Blade")).getString());
    }

    @Test
    void anOldWeaponTurnsIntoThePresetThatTookItsPlace() throws ReflectiveOperationException
    {
        GunType merged = saber("partMerged", "Replaces partOldRed partRed", "Replaces partOldBlue");
        Map<String, String> replaced = new HashMap<>(merged.getReplacedNames());
        assertEquals("partRed", replaced.remove("partoldred"));
        assertEquals(1, replaced.size());

        ReplacedGunItem old = FlanItemStandIns.replacedGun(merged, "partred");
        ItemStack stack = new ItemStack(Items.STONE_SWORD);
        ItemStackData.update(stack, tag -> tag.putBoolean(GunItem.NBT_TOGGLED_OFF, true));
        ItemStack converted = old.convert(stack);
        assertSame(Items.IRON_SWORD, converted.getItem());
        assertEquals(List.of("brick", "stick", "bone", "redstone"), names(merged, converted));
        assertFalse(merged.isToggledOn(converted), "it stays switched off");

        ItemStack changed = new ItemStack(Items.STONE_SWORD);
        merged.getWeaponParts().fit(changed, green, new ItemStack(Items.EMERALD));
        assertEquals("emerald", names(merged, old.convert(changed)).get(3), "own parts stay");
        assertFalse(WeaponParts.hasOwn(FlanItemStandIns.replacedGun(merged, null).convert(new ItemStack(Items.STONE_SWORD))));
    }
}
