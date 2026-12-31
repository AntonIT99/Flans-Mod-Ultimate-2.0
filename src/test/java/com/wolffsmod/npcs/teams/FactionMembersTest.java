package com.wolffsmod.npcs.teams;

import com.flansmodultimate.platform.item.ItemStackData;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FactionMembersTest
{
    private static final int GERMANY = 4;
    private static final int BANDITS = 9;

    @Test
    void membersOfAnyFactionAndTheirDeparturesSurviveASave()
    {
        FactionMembers before = new FactionMembers();
        UUID soldier = UUID.randomUUID();
        UUID outlaw = UUID.randomUUID();
        before.set(soldier, GERMANY, true);
        before.set(soldier, BANDITS, true);
        before.set(outlaw, BANDITS, true);
        before.markLeft(outlaw, GERMANY, 1000);

        FactionMembers after = FactionMembers.load(before.save(new CompoundTag(), ItemStackData.builtInRegistries()), ItemStackData.builtInRegistries());

        assertEquals(Set.of(GERMANY, BANDITS), after.stored(soldier));
        assertEquals(Set.of(BANDITS), after.stored(outlaw));
        assertEquals(2, after.storedCount(BANDITS));
        assertEquals(OptionalLong.of(200), after.ticksSinceLeft(outlaw, GERMANY, 1200));
        assertEquals(OptionalLong.empty(), after.ticksSinceLeft(soldier, GERMANY, 1200));
    }

    @Test
    void leavingOneFactionKeepsTheOthers()
    {
        FactionMembers data = new FactionMembers();
        UUID player = UUID.randomUUID();
        data.set(player, GERMANY, true);
        data.set(player, BANDITS, true);
        data.set(player, GERMANY, false);
        assertEquals(Set.of(BANDITS), data.stored(player));
        assertEquals(0, data.storedCount(GERMANY));
        assertEquals(List.of(player), data.release(BANDITS));
        assertEquals(Set.of(), data.stored(player));
    }

    @Test
    void theOneFactionOfOlderWorldsIsKept()
    {
        UUID player = UUID.randomUUID();
        CompoundTag members = new CompoundTag();
        members.putInt(player.toString(), GERMANY);
        CompoundTag tag = new CompoundTag();
        tag.put("members", members);
        assertEquals(Set.of(GERMANY), FactionMembers.load(tag, ItemStackData.builtInRegistries()).stored(player));
    }

    @Test
    void membersSavedWithBattleFactionsAreHandedOverOnce()
    {
        UUID player = UUID.randomUUID();
        CompoundTag legacy = new CompoundTag();
        CompoundTag members = new CompoundTag();
        members.putInt(player.toString(), BANDITS);
        legacy.put("members", members);
        BattleFactions battles = BattleFactions.load(legacy, ItemStackData.builtInRegistries());

        Map<UUID, Integer> taken = battles.takeLegacyMembers();
        FactionMembers data = FactionMembers.adopting(taken);

        assertEquals(Set.of(BANDITS), data.stored(player), "a member of a faction that is not managed keeps it");
        assertTrue(data.isDirty());
        assertTrue(battles.takeLegacyMembers().isEmpty());
        assertFalse(battles.save(new CompoundTag(), ItemStackData.builtInRegistries()).contains("members"));
    }
}
