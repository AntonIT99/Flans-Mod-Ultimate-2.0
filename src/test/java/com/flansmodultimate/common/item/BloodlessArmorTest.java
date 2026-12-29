package com.flansmodultimate.common.item;

import com.flansmodultimate.api.entity.ILivingVisualEffects;
import com.flansmodultimate.common.PlayerData;
import com.flansmodultimate.common.entity.BloodEffects;
import com.flansmodultimate.common.medicine.Bleeding;
import com.flansmodultimate.common.medicine.BleedingState;
import com.flansmodultimate.common.teams.TeamsManager;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.network.PacketHandler;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Armor with {@code Bloodless}, such as a droid, on players and NPCs. */
class BloodlessArmorTest
{
    private final ArmorType droidType = mock(ArmorType.class);
    private final CustomArmorItem droid = mock(CustomArmorItem.class);
    private final ItemStack droidStack = mock(ItemStack.class);
    private final ServerPlayer player = mock(ServerPlayer.class);
    private final LivingEntity npc = mock(LivingEntity.class, withSettings().extraInterfaces(ILivingVisualEffects.class));

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @BeforeEach
    void wear()
    {
        when(droid.getConfigType()).thenReturn(droidType);
        when(droidStack.getItem()).thenReturn(droid);
        when(player.getArmorSlots()).thenReturn(List.of(droidStack));
        when(player.isAlive()).thenReturn(true);
        when(npc.getArmorSlots()).thenReturn(List.of(droidStack));
        when(((ILivingVisualEffects) npc).flansmodultimateBloodEffects()).thenReturn(true);
    }

    @Test
    void theKeyIsReadAndOffByDefault()
    {
        assertTrue(armor("Type Head", "Bloodless True").isBloodless());
        assertFalse(armor("Type Head").isBloodless());
    }

    @Test
    void neitherPlayersNorNpcsShowBloodInIt()
    {
        assertTrue(BloodEffects.enabled(player, true));
        assertTrue(BloodEffects.enabled(npc, true));

        when(droidType.isBloodless()).thenReturn(true);

        assertFalse(BloodEffects.enabled(player, true));
        assertFalse(BloodEffects.enabled(npc, true));
    }

    @Test
    void aBrokenPieceLetsItsWearerBleedAgain()
    {
        when(droidType.isBloodless()).thenReturn(true);
        when(droid.isInactive(droidStack, npc)).thenReturn(true);

        assertTrue(BloodEffects.enabled(npc, true));
    }

    @Test
    void bulletsOpenNoWoundInItAndOlderWoundsWait()
    {
        BleedingState state = new BleedingState();
        PlayerData data = mock(PlayerData.class);
        when(data.getBleeding()).thenReturn(state);
        TeamsManager manager = mock(TeamsManager.class);
        when(manager.isBleeding()).thenReturn(true);
        try (var teams = mockStatic(TeamsManager.class); var players = mockStatic(PlayerData.class); var packets = mockStatic(PacketHandler.class))
        {
            teams.when(TeamsManager::getInstance).thenReturn(manager);
            players.when(() -> PlayerData.getInstance(player)).thenReturn(data);

            when(droidType.isBloodless()).thenReturn(true);
            Bleeding.wound(player, 4F, 1F, null);
            assertTrue(state.isHealthy());

            when(droidType.isBloodless()).thenReturn(false);
            Bleeding.wound(player, 4F, 1F, null);
            assertEquals(BleedingState.Severity.LIGHT, state.getSeverity());

            when(droidType.isBloodless()).thenReturn(true);
            tick(600);
            assertEquals(BleedingState.FULL_BLOOD, state.getBlood());
            assertEquals(BleedingState.Severity.LIGHT, state.getSeverity());

            when(droidType.isBloodless()).thenReturn(false);
            tick(120);
            assertTrue(state.getBlood() < BleedingState.FULL_BLOOD);
        }
    }

    private void tick(int ticks)
    {
        for (int i = 0; i < ticks; i++)
            Bleeding.tick(player);
    }

    private static ArmorType armor(String... lines)
    {
        ArmorType type = new ArmorType();
        type.load(new TypeFile("droid", EnumType.ARMOR, new ContentPack("test", Path.of("build", "test-packs", "bloodless")), List.of(lines)));
        return type;
    }
}
