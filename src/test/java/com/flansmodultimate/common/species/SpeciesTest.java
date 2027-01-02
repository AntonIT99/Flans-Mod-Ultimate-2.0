package com.flansmodultimate.common.species;

import com.flansmodultimate.api.entity.HumanoidBody;
import com.flansmodultimate.api.entity.IBreathingEntity;
import com.flansmodultimate.api.equipment.IEquipmentPolicy;
import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.species.ISpeciesEntity;
import com.flansmodultimate.common.entity.Seat;
import com.flansmodultimate.common.entity.Vehicle;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.raytracing.EnumHitboxType;
import com.flansmodultimate.common.raytracing.PlayerSnapshot;
import com.flansmodultimate.common.types.ArmorSpeciesModel;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.network.client.PacketSpeciesChoices;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityPlatform;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SpeciesTest
{
    @TempDir
    static Path gameFolder;

    private static SpeciesType droid;
    private static SpeciesType lizard;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(gameFolder);
            paths.when(PlatformPaths::configDir).thenReturn(gameFolder.resolve("config"));
            ContentLoadingConfig.isShowAllParsingIssuesInErrorLog();
        }
        droid = species("speciesTestDroid", "Body Armor", "Bloodless True", "NeedsAir False");
        lizard = species("speciesTestLizard", "Height 2.1", "MaxHealth 30", "Skin green lizard_green", "Skin brown lizard_brown");
    }

    @AfterEach
    void forgetClientChoices()
    {
        SpeciesChoices.clearClient();
    }

    @Test
    void aSpeciesReadsItsKeys()
    {
        assertTrue(droid.isArmorBody());
        assertTrue(droid.isBloodless());
        assertFalse(droid.isNeedsAir());
        assertTrue(lizard.isNeedsAir());
        assertFalse(lizard.isArmorBody());
        assertEquals(1.5F, lizard.getHealthModifier());
        assertEquals(2.1F, lizard.getBody().height());
        assertEquals(List.of("green", "brown"), List.copyOf(lizard.getSkinNames()));
        assertSame(lizard, SpeciesType.find("speciesTestLizard"));
        assertEquals("", lizard.withSkin("blue").skin());
    }

    @Test
    void onlyASpeciesWithLessHealthIsFrailer()
    {
        assertTrue(SpeciesTraits.isFrailer(null, lizard));
        assertFalse(SpeciesTraits.isFrailer(lizard, null));
        assertFalse(SpeciesTraits.isFrailer(lizard, lizard));
        assertFalse(SpeciesTraits.isFrailer(null, null));
    }

    @Test
    void humanIsBuiltIn()
    {
        species("Human", "Height 3");
        assertNull(SpeciesType.find("human"));
        assertSame(BodyState.HUMAN, new SpeciesChoice("Human", "").resolve());
    }

    @Test
    void aMissingSpeciesAndOneMadeOfArmorCountAsHuman()
    {
        assertSame(BodyState.HUMAN, new SpeciesChoice("speciesTestNotInstalled", "").resolve());
        assertSame(BodyState.HUMAN, new SpeciesChoice("speciesTestDroid", "").resolve());
        assertSame(lizard, new SpeciesChoice("speciesTestLizard", "green").resolve().species());
    }

    @Test
    void anArmorWithAModelForTheSpeciesFitsIt()
    {
        SpeciesType slug = species("speciesTestSlug", "HideArmor Chest");
        LivingEntity mob = humanoid(LivingEntity.class);
        ItemStack body = stack(mock(CustomArmorItem.class), armor("Species speciesTestSlug"));
        when(mob.getArmorSlots()).thenReturn(List.of(body));
        ItemStack plain = stack(mock(CustomArmorItem.class), armor("Bloodless True"));
        ArmorType fitted = armor("SpeciesModel speciesTestLizard,SpeciesTestSlug test.Slug TextureSuffix=_slug Layout=slug");
        ItemStack fitting = stack(mock(CustomArmorItem.class), fitted);
        assertTrue(Species.hidesArmor(mob, EquipmentSlot.CHEST, plain));
        assertFalse(Species.hidesArmor(mob, EquipmentSlot.CHEST, fitting));
        assertEquals(new ArmorSpeciesModel("test.Slug", "_slug", List.of("slug")), fitted.getSpeciesModel(slug));
        assertSame(fitted.getSpeciesModel(slug), fitted.getSpeciesModel(lizard));
        assertNull(fitted.getSpeciesModel(droid));
        assertNull(fitted.getSpeciesModel(null));
    }

    @Test
    void wornArmorMakesAnyoneItsSpecies()
    {
        ArmorType type = armor("Species speciesTestDroid", "BodyHeight 0.96", "DrawOtherArmor False");
        CustomArmorItem item = mock(CustomArmorItem.class);
        ItemStack stack = stack(item, type);
        ItemStack other = stack(mock(CustomArmorItem.class), armor("Bloodless True"));
        LivingEntity mob = humanoid(LivingEntity.class);
        assertSame(BodyState.HUMAN, Species.of(mob));

        when(mob.getArmorSlots()).thenReturn(List.of(other, stack));
        assertSame(droid, Species.of(mob).species());
        assertEquals(0.96F, Species.of(mob).body().height());
        assertTrue(Species.hidesBody(mob));
        assertTrue(Species.hidesArmor(mob, EquipmentSlot.CHEST, other));
        assertFalse(Species.hidesArmor(mob, EquipmentSlot.HEAD, stack));

        when(item.isInactive(stack, mob)).thenReturn(true);
        assertSame(BodyState.HUMAN, Species.of(mob));
        assertFalse(Species.hidesBody(mob));
    }

    @Test
    void everyoneNeedsAirButDroidsUndeadAndThoseWhoSayOtherwise()
    {
        LivingEntity mob = humanoid(LivingEntity.class);
        doReturn(EntityType.PIG).when(mob).getType();
        assertTrue(Breathing.needsAir(mob));
        ItemStack body = stack(mock(CustomArmorItem.class), armor("Species speciesTestDroid"));
        when(mob.getArmorSlots()).thenReturn(List.of(body));
        assertFalse(FlansSpecies.needsAir(mob));
        assertEquals("", FlansSpecies.ofBody(ItemStack.EMPTY));
        assertTrue(FlansSpecies.needsAir(FlansSpecies.HUMAN));
        assertTrue(FlansSpecies.needsAir("speciesTestNotInstalled"));

        when(mob.getArmorSlots()).thenReturn(List.of());
        when(mob.isInvertedHealAndHarm()).thenReturn(true);
        assertFalse(Breathing.needsAir(mob));

        LivingEntity addon = mock(LivingEntity.class, withSettings().extraInterfaces(IBreathingEntity.class));
        assertFalse(Breathing.needsAir(addon));
        when(((IBreathingEntity) addon).flansmodultimateNeedsAir()).thenReturn(true);
        assertTrue(Breathing.needsAir(addon));
    }

    @Test
    void wornArmorComesBeforeTheChoice()
    {
        UUID id = UUID.randomUUID();
        Player player = clientPlayer(id);
        SpeciesChoices.receive(Map.of(id, new SpeciesChoice("speciesTestLizard", "brown")), true);
        assertSame(lizard, Species.of(player).species());
        assertEquals("brown", Species.of(player).skin());

        ItemStack helmet = stack(mock(CustomArmorItem.class), armor("Species speciesTestDroid"));
        when(player.getArmorSlots()).thenReturn(List.of(helmet));
        assertSame(droid, Species.of(player).species());

        when(player.getArmorSlots()).thenReturn(List.of());
        assertSame(lizard, Species.of(player).species());
    }

    @Test
    void aSingleChangeLeavesTheOthersAndAFullTableDoesNot()
    {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        SpeciesChoice choice = new SpeciesChoice("speciesTestLizard", "");
        SpeciesChoices.receive(Map.of(first, choice), true);
        SpeciesChoices.receive(Map.of(second, choice), false);
        assertSame(lizard, SpeciesChoices.get(clientPlayer(first)).species());

        SpeciesChoices.receive(Map.of(first, SpeciesChoice.HUMAN), false);
        assertSame(BodyState.HUMAN, SpeciesChoices.get(clientPlayer(first)));

        SpeciesChoices.receive(Map.of(first, choice), true);
        assertSame(BodyState.HUMAN, SpeciesChoices.get(clientPlayer(second)));
    }

    @Test
    void armorNamingAnUnknownSpeciesIsPlainArmor()
    {
        assertNull(armor("Species speciesTestNotInstalled").getBodyState());
        assertNull(armor("Bloodless True").getBodyState());
    }

    @Test
    void choicesSurviveASaveEvenWithoutTheirPack()
    {
        UUID id = UUID.randomUUID();
        UUID human = UUID.randomUUID();
        SpeciesChoice missing = new SpeciesChoice("speciesTestNotInstalled", "red");
        SpeciesSavedData data = new SpeciesSavedData();
        data.set(id, missing);
        data.set(human, missing);
        data.set(human, SpeciesChoice.HUMAN);
        CompoundTag saved = data.save(new CompoundTag(), null);
        saved.getCompound("players").put("nobody", new CompoundTag());

        SpeciesSavedData loaded = SpeciesSavedData.load(saved);
        assertEquals(missing, loaded.get(id));
        assertSame(SpeciesChoice.HUMAN, loaded.get(human));
        assertEquals(1, saved.getCompound("players").getAllKeys().stream().filter(key -> !key.equals("nobody")).count());
    }

    @Test
    void choicesTravelToClients()
    {
        UUID id = UUID.randomUUID();
        Player player = clientPlayer(id);
        PacketBuffer buffer = new PacketBuffer(TestPacketBuffers.buffer());
        try
        {
            new PacketSpeciesChoices(Map.of(id, new SpeciesChoice("speciesTestLizard", "green")), true).encodeInto(buffer);
            PacketSpeciesChoices decoded = new PacketSpeciesChoices();
            decoded.decodeInto(buffer);
            assertEquals(0, buffer.readableBytes());
            decoded.handleClientSide(player, player.level());
        }
        finally
        {
            buffer.release();
        }
        assertSame(lizard, Species.of(player).species());
        assertEquals("green", Species.of(player).skin());
    }

    @Test
    void aBodyWithBoxesOfItsOwnIsHitInThem()
    {
        LivingEntity mob = humanoid(LivingEntity.class);
        ItemStack helmet = stack(mock(CustomArmorItem.class),
            armor("Species speciesTestDroid", "BodyHeight 0.96", "BodyHitbox Head -4 8 -4 8 6 8", "BodyHitbox Body -4 14 -4 8 10 8"));
        when(mob.getArmorSlots()).thenReturn(List.of(helmet));
        PlayerSnapshot snapshot = snapshot(mob);

        assertEquals(List.of(EnumHitboxType.HEAD, EnumHitboxType.BODY), snapshot.hitboxes.stream().map(hitbox -> hitbox.type).toList());
        assertFalse(snapshot.raytrace(new Vector3f(0F, 0.7F, -2F), new Vector3f(0F, 0F, 4F)).isEmpty());
        assertTrue(snapshot.raytrace(new Vector3f(0F, 1.2F, -2F), new Vector3f(0F, 0F, 4F)).isEmpty());
    }

    @Test
    void aBodyWithoutBoxesOfItsOwnIsHitAsAScaledPlayer()
    {
        LivingEntity mob = humanoid(LivingEntity.class);
        Vector3f across = new Vector3f(0F, 0F, 4F);
        assertTrue(snapshot(mob).raytrace(new Vector3f(0F, 3F, -2F), across).isEmpty());

        ItemStack helmet = stack(mock(CustomArmorItem.class), armor("Species speciesTestDroid", "BodyHeight 3.6"));
        when(mob.getArmorSlots()).thenReturn(List.of(helmet));
        assertFalse(snapshot(mob).raytrace(new Vector3f(0F, 3F, -2F), across).isEmpty());
    }

    @Test
    void armorThatDoesNotFitIsNotDrawn()
    {
        SpeciesType horned = species("speciesTestHorned", "HideArmor Helmet speciesTestArmor", "ShowArmor speciesTestCrown");
        Player player = chosen("speciesTestHorned");
        ItemStack plain = stack(mock(CustomArmorItem.class), armor("Bloodless True"));
        ItemStack crown = stack(mock(CustomArmorItem.class), armor("ShortName speciesTestCrown"));
        ItemStack vanilla = new ItemStack(Items.IRON_CHESTPLATE);
        assertSame(horned, Species.of(player).species());
        assertFalse(Species.hidesBody(player));
        assertTrue(Species.hidesArmor(player, EquipmentSlot.CHEST, plain));
        assertTrue(Species.hidesArmor(player, EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)));
        assertFalse(Species.hidesArmor(player, EquipmentSlot.HEAD, crown));
        assertFalse(Species.hidesArmor(player, EquipmentSlot.CHEST, vanilla));
    }

    @Test
    void theArmorThatMakesASpeciesAlwaysFits()
    {
        species("speciesTestBareHead", "HideArmor Head");
        ItemStack helmet = stack(mock(CustomArmorItem.class), armor("Species speciesTestBareHead"));
        LivingEntity mob = humanoid(LivingEntity.class);
        when(mob.getArmorSlots()).thenReturn(List.of(helmet));
        assertFalse(Species.hidesArmor(mob, EquipmentSlot.HEAD, helmet));
        assertTrue(Species.hidesArmor(mob, EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)));
    }

    @Test
    void aBodyOfAnotherShapeTakesTheWholePlaceOfThePlayer()
    {
        SpeciesType crawler = species("speciesTestCrawler", "Body Free", "Model speciestest.TestCrawler", "Height 1", "ShowArmor speciesTestArmor", "PartScale Head 2 2 2");
        Player player = chosen("speciesTestCrawler");
        assertTrue(crawler.isFreeBody());
        assertTrue(crawler.getBody().proportions().isStandard());
        assertTrue(Species.hidesBody(player));
        assertTrue(Species.hidesArmor(player, EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS)));
        assertFalse(Species.hidesArmor(player, EquipmentSlot.CHEST, stack(mock(CustomArmorItem.class), armor("Bloodless True"))));
        // The model is built at the size it has.
        assertEquals(1F, Species.of(player).drawnScale());
    }

    @Test
    void aBodyOfAnotherShapeNeedsAModel()
    {
        SpeciesType shapeless = species("speciesTestShapeless", "Body Free");
        assertTrue(shapeless.isHumanoidBody());
        assertFalse(Species.hidesBody(chosen("speciesTestShapeless")));
    }

    @Test
    void aHumanoidIsDrawnAtItsHeight()
    {
        assertEquals(2.1F / SpeciesBody.PLAYER_HEIGHT, Species.of(chosen("speciesTestLizard")).drawnScale());
        assertEquals(1F, BodyState.HUMAN.drawnScale());
        LivingEntity mob = humanoid(LivingEntity.class);
        ItemStack helmet = stack(mock(CustomArmorItem.class), armor("Species speciesTestDroid", "BodyHeight 0.96"));
        when(mob.getArmorSlots()).thenReturn(List.of(helmet));
        assertEquals(1F, Species.of(mob).drawnScale());
    }

    @Test
    void aPartIsHitWhereItIsDrawn()
    {
        species("speciesTestLongNeck", "PartOffset Head 0 -12 0");
        LivingEntity mob = humanoid(LivingEntity.class);
        Vector3f across = new Vector3f(0F, 0F, 4F);
        Vector3f above = new Vector3f(0F, 2.4F, -2F);
        assertTrue(snapshot(mob).raytrace(above, across).isEmpty());
        ItemStack helmet = stack(mock(CustomArmorItem.class), armor("Species speciesTestLongNeck"));
        when(mob.getArmorSlots()).thenReturn(List.of(helmet));
        assertFalse(snapshot(mob).raytrace(above, across).isEmpty());
        assertTrue(Species.of(mob).body().hitHeight() > 2.4F);
    }

    private static Player chosen(String species)
    {
        UUID id = UUID.randomUUID();
        SpeciesChoices.receive(Map.of(id, new SpeciesChoice(species, "")), true);
        return clientPlayer(id);
    }

    private static SpeciesType species(String name, String... lines)
    {
        SpeciesType type = new SpeciesType();
        type.load(file(name, EnumType.SPECIES, lines));
        return type;
    }

    /** A Custom NPC: an entity with a species of its own whose health and speed the editor decides. */
    private static LivingEntity npc(String[] own)
    {
        LivingEntity npc = mock(LivingEntity.class, withSettings().extraInterfaces(ISpeciesEntity.class, ISpeciesHolder.class, IEquipmentPolicy.class));
        when(((ISpeciesEntity) npc).flansmodultimateSpecies()).thenAnswer(call -> own[0]);
        when(npc.getArmorSlots()).thenReturn(List.of());
        return npc;
    }

    @Test
    void anAddonEntityIsTheSpeciesItNames()
    {
        String[] own = {""};
        LivingEntity npc = npc(own);
        assertSame(BodyState.HUMAN, Species.of(npc));
        own[0] = "speciesTestLizard/brown";
        assertSame(lizard, Species.of(npc).species());
        assertEquals("brown", Species.of(npc).skin());
        assertEquals(lizard.getShortName() + "/brown", FlansSpecies.get(npc));
        assertEquals(1.5F, FlansSpecies.getHealthFactor(npc));
        // Only worn armor makes a droid, and a content pack can be gone.
        own[0] = "speciesTestDroid";
        assertSame(BodyState.HUMAN, Species.of(npc));
        own[0] = "speciesTestGone/blue";
        assertSame(BodyState.HUMAN, Species.of(npc));

        ItemStack helmet = stack(mock(CustomArmorItem.class), armor("Species speciesTestDroid"));
        when(npc.getArmorSlots()).thenReturn(List.of(helmet));
        own[0] = "speciesTestLizard/brown";
        assertSame(droid, Species.of(npc).species());
        assertTrue(FlansSpecies.isBody(helmet));
    }

    @Test
    void theEditorOfAnNpcDecidesItsHealthAndSpeed()
    {
        LivingEntity npc = npc(new String[] {"speciesTestLizard/green"});
        try (MockedStatic<EntityPlatform> platform = mockStatic(EntityPlatform.class))
        {
            SpeciesTraits.tick(npc);
            platform.verify(() -> EntityPlatform.setSpeciesAttributes(npc, 1F, 1F, lizard.getKnockbackModifier()));
        }
        // A fixed health of a round is for a human, whoever fills it in.
        assertEquals(150F, SpeciesTraits.maximumHealth(npc, 100F));
    }

    private static ArmorType armor(String... lines)
    {
        ArmorType type = new ArmorType();
        type.load(file("speciesTestArmor", EnumType.ARMOR, lines));
        return type;
    }

    private static TypeFile file(String name, EnumType type, String... lines)
    {
        List<String> all = new ArrayList<>(List.of("Name " + name, "ShortName " + name));
        all.addAll(List.of(lines));
        return new TypeFile(name, type, new ContentPack("test", Path.of("build", "test-packs", "species")), all);
    }

    private static ItemStack stack(CustomArmorItem item, ArmorType type)
    {
        ItemStack stack = mock(ItemStack.class);
        when(item.getConfigType()).thenReturn(type);
        when(stack.getItem()).thenReturn(item);
        return stack;
    }

    private static Player clientPlayer(UUID id)
    {
        Player player = mock(Player.class);
        Level level = mock(Level.class);
        try
        {
            var side = Level.class.getField("isClientSide");
            side.setAccessible(true);
            side.setBoolean(level, true);
        }
        catch (ReflectiveOperationException exception)
        {
            throw new AssertionError(exception);
        }
        when(player.level()).thenReturn(level);
        when(player.getUUID()).thenReturn(id);
        when(player.getArmorSlots()).thenReturn(List.of());
        return player;
    }

    private static PlayerSnapshot snapshot(LivingEntity entity)
    {
        return new PlayerSnapshot(entity, 1F, HumanoidBody.standard(HumanoidBody.PLAYER_SCALE, 0F));
    }

    private static <T extends LivingEntity> T humanoid(Class<T> type)
    {
        T entity = mock(type);
        Level level = mock(Level.class);
        when(entity.level()).thenReturn(level);
        when(entity.getMainArm()).thenReturn(HumanoidArm.RIGHT);
        when(entity.getMainHandItem()).thenReturn(ItemStack.EMPTY);
        when(entity.getOffhandItem()).thenReturn(ItemStack.EMPTY);
        when(entity.getItemInHand(any())).thenReturn(ItemStack.EMPTY);
        when(entity.getDeltaMovement()).thenReturn(Vec3.ZERO);
        when(entity.getArmorSlots()).thenReturn(List.of());
        return entity;
    }

    @Test
    void theCrewOfASubmarineBreathesItsAirUntilThatIsUsedUp()
    {
        LivingEntity sailor = mock(LivingEntity.class, withSettings().extraInterfaces(IBreathingEntity.class));
        when(((IBreathingEntity) sailor).flansmodultimateNeedsAir()).thenReturn(true);
        assertFalse(Breathing.breathesUnderWater(sailor), "a swimmer");

        Seat seat = mock(Seat.class);
        Vehicle boat = mock(Vehicle.class);
        when(sailor.getVehicle()).thenReturn(seat);
        when(seat.getDriveable()).thenReturn(boat);
        assertFalse(Breathing.breathesUnderWater(sailor), "a boat without air");
        when(boat.hasCrewAir()).thenReturn(true);
        assertTrue(Breathing.breathesUnderWater(sailor));
    }
}
