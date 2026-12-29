package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.collision.CollisionBox;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ShipCrewTest
{
    @Test
    void lossesSlowTheReload()
    {
        assertEquals(1F, ShipCrew.reloadFactor(0F, 0), "a ship without a crew reloads as authored");
        assertEquals(0.9F, ShipCrew.reloadFactor(1F, 1000), 0.001F);
        assertEquals(3.6F, ShipCrew.reloadFactor(0.5F, 1000), 0.01F);
        assertEquals(ShipCrew.MAX_RELOAD_FACTOR, ShipCrew.reloadFactor(0F, 1000));
        assertEquals(ShipCrew.MAX_RELOAD_FACTOR, ShipCrew.reloadFactor(Float.NaN, 1000));
    }

    @Test
    void lossesSlowRepairsAndPumps()
    {
        assertEquals(20, ShipCrew.repairInterval(1F, 1F));
        assertEquals(566, ShipCrew.repairInterval(0F, 0F));
        assertEquals(157, ShipCrew.repairInterval(0F, 1F));
        assertEquals(20, ShipCrew.pumpInterval(1F));
        assertEquals(400, ShipCrew.pumpInterval(-1F));
    }

    @Test
    void largerCrewsReplaceTheirMenSooner()
    {
        assertEquals(110, ShipCrew.replacementTicks(1));
        assertEquals(110, ShipCrew.replacementTicks(100));
        assertEquals(90, ShipCrew.replacementTicks(101));
        assertEquals(6, ShipCrew.replacementTicks(1000));
        assertEquals(3, ShipCrew.replacementTicks(1001));
    }

    @Test
    void hitsKillCrewButFireAndWearDoNot()
    {
        DriveablePart bow = part(EnumDriveablePart.BOW, 1000F, 100, 50F);
        bow.damage(1F, true);
        assertEquals(99.95F, bow.getCrew(), 0.001F);
        for (int tick = 0; tick < 10; tick++)
            bow.tick();
        bow.wear(100F);
        assertTrue(bow.getHealth() < 900F);
        assertEquals(99.95F, bow.getCrew(), 0.001F);
        assertEquals(100, ShipCrew.living(List.of(bow)), "a wounded man still counts");
        bow.damage(400F, false);
        assertEquals(80, ShipCrew.living(List.of(bow)));
    }

    @Test
    void aDestroyedPartLosesItsWholeCrewUntilItIsRepaired()
    {
        DriveablePart bow = part(EnumDriveablePart.BOW, 1000F, 100, 50F);
        DriveablePart stern = part(EnumDriveablePart.STERN, 1000F, 60, 50F);
        bow.damage(1000F, false);
        assertEquals(60, ShipCrew.living(List.of(bow, stern)));
        assertEquals(160, ShipCrew.complement(List.of(bow, stern)));
        bow.replaceCrewman();
        assertEquals(0F, bow.getCrew());
        bow.repair(100F);
        bow.replaceCrewman();
        assertEquals(1F, bow.getCrew());
    }

    @Test
    void savesTheCrewAndTakesOlderSavesAsFullyCrewed()
    {
        DriveablePart bow = part(EnumDriveablePart.BOW, 1000F, 100, 200F);
        bow.damage(250F, false);
        CompoundTag saved = bow.save(new CompoundTag());
        DriveablePart loaded = part(EnumDriveablePart.BOW, 1000F, 100, 200F);
        loaded.load(saved);
        assertEquals(50F, loaded.getCrew(), 0.001F);

        saved.remove("crew_fraction");
        loaded.load(saved);
        assertEquals(100F, loaded.getCrew());
        assertFalse(new DriveablePart(EnumDriveablePart.BOW, box(1000F)).save(new CompoundTag()).contains("crew_fraction"));
    }

    private static DriveablePart part(EnumDriveablePart type, float health, int crew, float lossOverHealth)
    {
        DriveablePart part = new DriveablePart(type, box(health));
        part.setCrewComplement(crew, lossOverHealth);
        return part;
    }

    private static CollisionBox box(float health)
    {
        return new CollisionBox(health, 0F, 0F, 0F, 16F, 16F, 16F);
    }
}
