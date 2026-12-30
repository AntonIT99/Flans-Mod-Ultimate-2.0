package com.flansmodultimate.common.species;

import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.abilities.AbilityRounds;
import com.flansmodultimate.config.EnumFreeSpeciesArmor;
import com.flansmodultimate.config.EnumSpeciesChanges;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.network.client.PacketSpeciesChoices;
import com.flansmodultimate.network.client.PacketSpeciesSelection;
import com.flansmodultimate.network.server.PacketSpeciesRequest;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.flansmodultimate.platform.network.PacketBuffer;
import com.flansmodultimate.platform.network.TestPacketBuffers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.*;

/** When players may change their species, and what a change costs them. */
class SpeciesChangesTest
{
    private static final SpeciesChoice LIZARD = new SpeciesChoice("lizard", "green");

    private final UUID id = UUID.randomUUID();
    private final ServerPlayer player = mock(ServerPlayer.class);
    private SpeciesSavedData data = new SpeciesSavedData();
    private MockedStatic<ModCommonConfig> config;
    private MockedStatic<AbilityRounds> rounds;
    private MockedStatic<SpeciesSavedData> saved;
    private MockedStatic<SpeciesSize> size;
    private MockedStatic<PacketHandler> packets;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void setUp()
    {
        config = mockStatic(ModCommonConfig.class);
        rounds = mockStatic(AbilityRounds.class);
        saved = mockStatic(SpeciesSavedData.class, CALLS_REAL_METHODS);
        size = mockStatic(SpeciesSize.class);
        packets = mockStatic(PacketHandler.class);
        when(player.getUUID()).thenReturn(id);
        when(player.getArmorSlots()).thenReturn(List.of());
        saved.when(() -> SpeciesSavedData.get(nullable(MinecraftServer.class))).thenAnswer(ignored -> data);
        size.when(() -> SpeciesSize.fits(any(), any())).thenReturn(true);
        rule(EnumSpeciesChanges.ANYTIME);
    }

    @AfterEach
    void tearDown()
    {
        for (MockedStatic<?> mocked : List.of(config, rounds, saved, size, packets))
            mocked.close();
        SpeciesChoices.clearServer();
    }

    @Test
    void nothingChangesASpeciesInARound()
    {
        data.set(id, LIZARD);
        rounds.when(() -> AbilityRounds.isPlaying(player)).thenReturn(true);
        when(player.hasPermissions(anyInt())).thenReturn(true);
        assertEquals(EnumChangeVerdict.IN_ROUND, SpeciesChanges.verdict(player, false));
        assertTrue(SpeciesChanges.choose(player, SpeciesChoice.HUMAN, true).isPresent());
        assertEquals(LIZARD, data.get(id));
    }

    @Test
    void anOwnChoiceEndsTheSpeciesOfAClassThatWasTriedOut()
    {
        PlayerData playerData = PlayerData.getInstance(id);
        playerData.setClassSpecies(LIZARD);
        SpeciesChoices.tick(player);
        assertTrue(SpeciesChanges.choose(player, SpeciesChoice.HUMAN, false).isEmpty());
        assertNull(playerData.getClassSpecies());
        packets.verify(() -> PacketHandler.sendToAll(any(PacketSpeciesChoices.class)), times(2));
    }

    @Test
    void aBlockAndAnOperatorAreNeverLimited()
    {
        for (EnumSpeciesChanges rule : List.of(EnumSpeciesChanges.DISABLED, EnumSpeciesChanges.AFTER_DEATH))
        {
            rule(rule);
            data.set(id, LIZARD);
            assertTrue(SpeciesChanges.choose(player, SpeciesChoice.HUMAN, false).isPresent());
            assertEquals(LIZARD, data.get(id));
            assertTrue(SpeciesChanges.choose(player, SpeciesChoice.HUMAN, true).isEmpty());
            assertEquals(SpeciesChoice.HUMAN, data.get(id));
        }
        assertEquals(SpeciesSavedData.Uses.NONE, data.uses(id));
        when(player.hasPermissions(2)).thenReturn(true);
        assertEquals(EnumChangeVerdict.ALLOWED, SpeciesChanges.verdict(player, false));
    }

    @Test
    void creativeModeAloneDoesNotLiftTheLimit()
    {
        rule(EnumSpeciesChanges.DISABLED);
        when(player.isCreative()).thenReturn(true);
        assertEquals(EnumChangeVerdict.DISABLED, SpeciesChanges.verdict(player, false));
    }

    @Test
    void everyDeathBringsOneChange()
    {
        rule(EnumSpeciesChanges.AFTER_DEATH);
        assertEquals(EnumChangeVerdict.AFTER_DEATH, SpeciesChanges.verdict(player, false));
        SpeciesChanges.died(player);
        SpeciesChanges.died(player);
        assertEquals(EnumChangeVerdict.ALLOWED, SpeciesChanges.verdict(player, false));

        data.set(id, LIZARD);
        assertTrue(SpeciesChanges.choose(player, SpeciesChoice.HUMAN, false).isEmpty());
        assertEquals(EnumChangeVerdict.AFTER_DEATH, SpeciesChanges.verdict(player, false));
    }

    @Test
    void aDeathInARoundBringsNone()
    {
        rule(EnumSpeciesChanges.AFTER_DEATH);
        rounds.when(() -> AbilityRounds.isPlaying(player)).thenReturn(true);
        SpeciesChanges.died(player);
        assertFalse(data.uses(id).diedSince());
    }

    @Test
    void onlyARealChangeIsUsedUp()
    {
        rule(EnumSpeciesChanges.FIRST_JOIN);
        assertTrue(SpeciesChanges.choose(player, SpeciesChoice.HUMAN, false).isEmpty());
        assertEquals(EnumChangeVerdict.ALLOWED, SpeciesChanges.verdict(player, false));

        data.set(id, LIZARD);
        size.when(() -> SpeciesSize.fits(any(), any())).thenReturn(false);
        assertEquals(SpeciesArmors.NO_ROOM, SpeciesChanges.choose(player, SpeciesChoice.HUMAN, false).orElseThrow());
        assertEquals(LIZARD, data.get(id));
        assertEquals(EnumChangeVerdict.ALLOWED, SpeciesChanges.verdict(player, false));

        size.when(() -> SpeciesSize.fits(any(), any())).thenReturn(true);
        assertTrue(SpeciesChanges.choose(player, SpeciesChoice.HUMAN, false).isEmpty());
        assertEquals(EnumChangeVerdict.USED_UP, SpeciesChanges.verdict(player, false));
    }

    @Test
    void whatPlayersUsedIsSaved()
    {
        UUID other = UUID.randomUUID();
        data.addChange(id);
        data.addDeath(id);
        data.addAsked(other);
        data = SpeciesSavedData.load(data.save(new CompoundTag(), null));
        assertEquals(new SpeciesSavedData.Uses(true, true, false), data.uses(id));
        assertEquals(new SpeciesSavedData.Uses(false, false, true), data.uses(other));
        data.addChange(id);
        assertEquals(new SpeciesSavedData.Uses(true, false, false), data.uses(id));
        assertEquals(SpeciesSavedData.Uses.NONE, SpeciesSavedData.load(new CompoundTag()).uses(id));
    }

    @Test
    void theServerDecidesWhoGetsArmorForFree()
    {
        free(EnumFreeSpeciesArmor.CREATIVE_AND_OPERATORS);
        assertEquals(new ArmorAccess(false, false), ArmorAccess.of(player, false));
        assertEquals(new ArmorAccess(true, true), ArmorAccess.of(player, true));
        free(EnumFreeSpeciesArmor.EVERYONE);
        assertEquals(new ArmorAccess(true, false), ArmorAccess.of(player, false));

        when(player.isCreative()).thenReturn(true);
        free(EnumFreeSpeciesArmor.CREATIVE_AND_OPERATORS);
        assertEquals(new ArmorAccess(true, true), ArmorAccess.of(player, false));
        free(EnumFreeSpeciesArmor.NOBODY);
        assertEquals(new ArmorAccess(false, true), ArmorAccess.of(player, false));
    }

    @Test
    void aFarBlockDoesNotOpenAWay()
    {
        rule(EnumSpeciesChanges.DISABLED);
        free(EnumFreeSpeciesArmor.CREATIVE_AND_OPERATORS);
        data.set(id, LIZARD);
        when(player.isAlive()).thenReturn(true);
        ServerLevel level = mock(ServerLevel.class);
        when(player.level()).thenReturn(level);
        SpeciesSelection.choose(player, SpeciesChoice.HUMAN, new BlockPos(500, 64, 0));
        assertEquals(LIZARD, data.get(id));
        packets.verify(() -> PacketHandler.sendTo(argThatRefuses(), any(ServerPlayer.class)));
    }

    @Test
    void theScreenTravelsBothWays()
    {
        BlockPos block = new BlockPos(3, -20, 700);
        PacketSpeciesSelection answer = new PacketSpeciesSelection();
        PacketSpeciesRequest request = new PacketSpeciesRequest();
        PacketBuffer buffer = new PacketBuffer(TestPacketBuffers.buffer());
        try
        {
            new PacketSpeciesSelection(true, block, EnumChangeVerdict.USED_UP, Map.of("B1", EnumArmorOffer.WRONG_ERA), Component.literal("no")).encodeInto(buffer);
            answer.decodeInto(buffer);
            assertEquals(0, buffer.readableBytes());
            PacketSpeciesRequest.choose(new SpeciesChoice("droid", "B1"), block).encodeInto(buffer);
            request.decodeInto(buffer);
            assertEquals(0, buffer.readableBytes());
        }
        finally
        {
            buffer.release();
        }
        assertTrue(answer.isOpen());
        assertEquals(block, answer.getBlock());
        assertEquals(EnumChangeVerdict.USED_UP, answer.getVerdict());
        assertEquals(Map.of("B1", EnumArmorOffer.WRONG_ERA), answer.getArmors());
        assertEquals("no", answer.getRefusal().getString());
        assertEquals("droid", request.getSpecies());
        assertEquals("B1", request.getDetail());
        assertEquals(block, request.getBlock());
    }

    private static PacketSpeciesSelection argThatRefuses()
    {
        return argThat(packet -> packet.getBlock() == null && packet.getVerdict() == EnumChangeVerdict.DISABLED && packet.getRefusal() != null);
    }

    private void rule(EnumSpeciesChanges rule)
    {
        config.when(ModCommonConfig::speciesChanges).thenReturn(rule);
    }

    private void free(EnumFreeSpeciesArmor rule)
    {
        config.when(ModCommonConfig::freeSpeciesArmor).thenReturn(rule);
    }
}
