package com.wolffsmod.npcs.soldier;

import com.flansmodultimate.api.species.FlansSpecies;
import com.flansmodultimate.api.teams.IPlayerClass;
import com.flansmodultimate.api.teams.SkinOverrideVariant;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import noppes.npcs.ModelData;
import noppes.npcs.api.NpcAPI;
import noppes.npcs.api.item.IItemStack;
import noppes.npcs.entity.EntityCustomNpc;
import noppes.npcs.entity.EntityNPCInterface;
import noppes.npcs.entity.data.DataAI;
import noppes.npcs.entity.data.DataInventory;
import noppes.npcs.entity.data.DataStats;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Twi'leks here are tougher and faster than humans, and an iron helmet is the body of a droid. */
class NpcSpeciesTest
{
    /** Custom NPCs counts the armor slots from the head down. */
    private static final int HEAD = 0;
    private static final int CHEST = 1;
    private static final String DROID = "droid/b1";

    private MockedStatic<FlansSpecies> species;
    private MockedStatic<NpcAPI> npcs;
    private EntityCustomNpc npc;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        species = mockStatic(FlansSpecies.class, CALLS_REAL_METHODS);
        species.when(() -> FlansSpecies.createBody(anyString())).thenAnswer(call -> DROID.equals(call.getArgument(0)) ? new ItemStack(Items.IRON_HELMET) : ItemStack.EMPTY);
        species.when(() -> FlansSpecies.isBody(any())).thenAnswer(call -> ((ItemStack) call.getArgument(0)).is(Items.IRON_HELMET));
        species.when(() -> FlansSpecies.get(any())).thenAnswer(call -> speciesOf(call.getArgument(0)));
        species.when(() -> FlansSpecies.getHealthFactor(any())).thenAnswer(call -> speciesOf(call.getArgument(0)).startsWith("twilek") ? 1.5F : 1F);
        species.when(() -> FlansSpecies.getSpeedFactor(any())).thenAnswer(call -> speciesOf(call.getArgument(0)).startsWith("twilek") ? 1.2F : 1F);
        NpcAPI api = mock(NpcAPI.class);
        when(api.getIItemStack(any(ItemStack.class))).thenAnswer(call -> wrapped(call.getArgument(0)));
        npcs = mockStatic(NpcAPI.class);
        npcs.when(NpcAPI::Instance).thenReturn(api);
        npc = npc(new CompoundTag(), new CompoundTag());
        npc.stats.setMaxHealth(20);
        npc.ais.setWalkingSpeed(5);
    }

    @AfterEach
    void tearDown()
    {
        species.close();
        npcs.close();
    }

    @Test
    void aPickFillsInHealthAndSpeedOnce()
    {
        NpcSpecies.become(npc, "twilek/blue");
        assertEquals("twilek/blue", NpcSpecies.of(npc));
        assertEquals(30, npc.stats.getMaxHealth());
        assertEquals(6, npc.ais.getWalkingSpeed());
        assertTrue(npc.updateClient);

        npc.stats.setMaxHealth(44);
        npc.ais.setWalkingSpeed(3);
        NpcSpecies.become(npc, "twilek/red");
        assertEquals("twilek/red", NpcSpecies.of(npc));
        assertEquals(44, npc.stats.getMaxHealth());
        assertEquals(3, npc.ais.getWalkingSpeed());

        NpcSpecies.become(npc, FlansSpecies.HUMAN);
        assertEquals("", NpcSpecies.of(npc));
        assertEquals(20, npc.stats.getMaxHealth());
        assertEquals(5, npc.ais.getWalkingSpeed());
    }

    @Test
    void aHumanKeepsItsValuesAsAHuman()
    {
        npc.stats.setMaxHealth(80);
        NpcSpecies.become(npc, FlansSpecies.HUMAN);
        assertEquals(80, npc.stats.getMaxHealth());
    }

    @Test
    void editedValuesOutliveARestart()
    {
        NpcSpecies.become(npc, "twilek/blue");
        npc.stats.setMaxHealth(44);
        EntityCustomNpc loaded = npc(npc.modelData.extra.copy(), npc.getPersistentData().copy());
        loaded.stats.setMaxHealth(44);
        NpcSpecies.fillStatistics(loaded);
        assertEquals("twilek/blue", NpcSpecies.of(loaded));
        assertEquals(44, loaded.stats.getMaxHealth());
    }

    @Test
    void aDroidIsTheArmorInTheHelmetSlot()
    {
        NpcSpecies.become(npc, "twilek/blue");
        npc.inventory.armor.put(CHEST, wrapped(new ItemStack(Items.IRON_CHESTPLATE)));
        NpcSpecies.become(npc, DROID);
        assertEquals("", NpcSpecies.of(npc));
        assertTrue(npc.inventory.armor.get(HEAD).getMCItemStack().is(Items.IRON_HELMET));
        assertEquals(20, npc.stats.getMaxHealth());

        NpcSpecies.become(npc, "twilek/blue");
        assertFalse(npc.inventory.armor.containsKey(HEAD));
        assertTrue(npc.inventory.armor.containsKey(CHEST));
        assertEquals(30, npc.stats.getMaxHealth());
    }

    @Test
    void aDroidArmorLeftOutMakesAHumanOfAnotherSpecies()
    {
        NpcSpecies.become(npc, "twilek/blue");
        NpcSpecies.dropOwn(npc);
        assertEquals("", NpcSpecies.of(npc));
        assertEquals(20, npc.stats.getMaxHealth());
        assertEquals(5, npc.ais.getWalkingSpeed());

        NpcSpecies.become(npc, DROID);
        NpcSpecies.dropOwn(npc);
        assertTrue(npc.inventory.armor.containsKey(HEAD));
    }

    @Test
    void theBodyOfAnotherEntityHasNoSpecies()
    {
        NpcSpecies.become(npc, "twilek/blue");
        when(npc.modelData.hasEntity()).thenReturn(true);
        assertEquals("", NpcSpecies.of(npc));
        npc.modelData = null;
        assertEquals("", NpcSpecies.of(npc));
    }

    @Test
    void aSoldierDrawsOneOfTheSpeciesOfItsClass()
    {
        IPlayerClass scout = mock(IPlayerClass.class);
        when(scout.getSpeciesChoices()).thenReturn(List.of("human", "twilek/blue"));
        when(scout.getSkinOverrideVariants()).thenReturn(List.of(new SkinOverrideVariant("scout", null)));
        when(scout.chooseUniform(anyString(), anyString(), any())).thenAnswer(call -> FlansSpecies.ofUniform(call.getArgument(0)).isEmpty() && call.getArgument(2) != null
            ? FlansSpecies.withSpecies(call.getArgument(0), "twilek/blue")
            : call.getArgument(0));
        FlanSoldierSelection open = new FlanSoldierSelection(null, scout);
        assertEquals("", open.species());
        FlanSoldierSelection drawn = open.drawSpecies(RandomSource.create());
        assertEquals("twilek/blue", drawn.species());
        assertFalse(drawn.wearsClassSkin());
        FlanSoldierSelection human = drawn.withSpecies("human");
        assertSame(human, human.drawSpecies(RandomSource.create()));
        assertTrue(human.wearsClassSkin());
    }

    @Test
    void aTypeOfOneSpeciesNeedsNoDraw()
    {
        IPlayerClass bot = mock(IPlayerClass.class);
        when(bot.getSpeciesChoices()).thenReturn(List.of(DROID));
        // A bot type has no uniforms that could name the species.
        when(bot.chooseUniform(anyString(), anyString(), any())).thenReturn("");
        FlanSoldierSelection drawn = new FlanSoldierSelection(null, bot).drawSpecies(RandomSource.create());
        assertEquals(DROID, drawn.species());
        assertEquals("", drawn.uniform());
    }

    private static String speciesOf(LivingEntity entity)
    {
        EntityCustomNpc npc = (EntityCustomNpc) entity;
        if (npc.inventory.armor.values().stream().anyMatch(worn -> worn.getMCItemStack().is(Items.IRON_HELMET)))
            return DROID;
        String own = NpcSpecies.of(npc);
        return own.isEmpty() ? FlansSpecies.HUMAN : own;
    }

    private static EntityCustomNpc npc(CompoundTag extra, CompoundTag persistent)
    {
        EntityCustomNpc npc = mock(EntityCustomNpc.class);
        npc.modelData = mock(ModelData.class);
        npc.modelData.extra = extra;
        npc.inventory = new DataInventory(npc);
        npc.stats = mock(DataStats.class);
        try
        {
            var ai = EntityNPCInterface.class.getField("ais");
            ai.setAccessible(true);
            ai.set(npc, mock(DataAI.class));
        }
        catch (ReflectiveOperationException exception)
        {
            throw new AssertionError(exception);
        }
        when(npc.getPersistentData()).thenReturn(persistent);
        doAnswer(call -> doReturn(call.<Integer>getArgument(0)).when(npc.stats).getMaxHealth()).when(npc.stats).setMaxHealth(anyInt());
        doAnswer(call -> doReturn(call.<Integer>getArgument(0)).when(npc.ais).getWalkingSpeed()).when(npc.ais).setWalkingSpeed(anyInt());
        return npc;
    }

    private static IItemStack wrapped(ItemStack stack)
    {
        IItemStack item = mock(IItemStack.class);
        when(item.getMCItemStack()).thenReturn(stack);
        return item;
    }
}
